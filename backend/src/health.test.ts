import test from "node:test";
import assert from "node:assert/strict";
import { getReadiness } from "./health.js";

test("readiness succeeds when database is connected and Redis is not configured", async () => {
  const result = await getReadiness({ database: async () => 1 });
  assert.deepEqual(result, { ready: true, checks: { database: "connected", redis: "not_configured" } });
});

test("readiness succeeds when database and Redis respond", async () => {
  const result = await getReadiness({ database: async () => 1, redis: async () => "PONG" });
  assert.deepEqual(result, { ready: true, checks: { database: "connected", redis: "connected" } });
});

test("readiness fails when database query fails", async () => {
  const result = await getReadiness({ database: async () => { throw new Error("db offline"); } });
  assert.equal(result.ready, false);
  assert.equal(result.checks.database, "unavailable");
});

test("readiness fails when configured Redis is unavailable or unhealthy", async () => {
  const offline = await getReadiness({ database: async () => 1, redis: async () => { throw new Error("redis offline"); } });
  const unexpected = await getReadiness({ database: async () => 1, redis: async () => "LOADING" });
  assert.equal(offline.ready, false);
  assert.equal(offline.checks.redis, "unavailable");
  assert.equal(unexpected.ready, false);
  assert.equal(unexpected.checks.redis, "unavailable");
});

test("readiness probes PostgreSQL and Redis concurrently", async () => {
  let databaseStarted = false;
  let redisStarted = false;
  const resultPromise = getReadiness({
    database: async () => { databaseStarted = true; return 1; },
    redis: async () => { redisStarted = true; return "PONG"; }
  });
  const result = await resultPromise;
  assert.equal(databaseStarted, true);
  assert.equal(redisStarted, true);
  assert.equal(result.ready, true);
});

test("readiness marks a database probe timeout as unavailable", async () => {
  const result = await getReadiness({
    database: () => new Promise(() => undefined)
  }, 5);
  assert.equal(result.ready, false);
  assert.equal(result.checks.database, "unavailable");
});

test("readiness marks a Redis probe timeout as unavailable", async () => {
  const result = await getReadiness({
    database: async () => 1,
    redis: () => new Promise(() => undefined)
  }, 5);
  assert.equal(result.ready, false);
  assert.equal(result.checks.redis, "unavailable");
});

test("readiness starts both probes before either dependency resolves", async () => {
  let databaseStarted = false;
  let redisStarted = false;
  let releaseDatabase: (() => void) | undefined;
  let releaseRedis: (() => void) | undefined;
  const databasePromise = new Promise<void>(resolve => { releaseDatabase = resolve; });
  const redisPromise = new Promise<string>(resolve => { releaseRedis = resolve; });
  const pending = getReadiness({
    database: async () => { databaseStarted = true; await databasePromise; },
    redis: async () => { redisStarted = true; return redisPromise; }
  });
  await Promise.resolve();
  assert.equal(databaseStarted, true);
  assert.equal(redisStarted, true);
  releaseDatabase?.();
  releaseRedis?.("PONG");
  assert.equal((await pending).ready, true);
});
