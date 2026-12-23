import test from "node:test";
import assert from "node:assert/strict";
import type { Prisma } from "@prisma/client";
import { lockPushDevice, pushDeviceLockKey } from "./push-device-lock.js";

test("push-device lock key is stable for the same account and installation", () => {
  assert.equal(pushDeviceLockKey("user-a", "device-a"), pushDeviceLockKey("user-a", "device-a"));
});

test("push-device lock key isolates accounts and installations", () => {
  const base = pushDeviceLockKey("user-a", "device-a");
  assert.notEqual(base, pushDeviceLockKey("user-b", "device-a"));
  assert.notEqual(base, pushDeviceLockKey("user-a", "device-b"));
});

test("push-device lock uses a transaction-scoped PostgreSQL advisory lock", async () => {
  let capturedSql = "";
  let capturedValues: unknown[] = [];
  const tx = {
    $queryRaw: async (strings: TemplateStringsArray, ...values: unknown[]) => {
      capturedSql = Array.from(strings).join("?");
      capturedValues = values;
      return [];
    }
  } as unknown as Prisma.TransactionClient;
  await lockPushDevice(tx, "user-a", "device-a");
  assert.match(capturedSql, /pg_advisory_xact_lock\\(hashtextextended\\(\\?, \\?\\)\\)/);
  assert.deepEqual(capturedValues, ["joyo-push-device:user-a:device-a", 0]);
});
