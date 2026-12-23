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
