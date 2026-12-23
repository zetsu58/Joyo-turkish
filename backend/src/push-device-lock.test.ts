import test from "node:test";
import assert from "node:assert/strict";
import { pushDeviceLockKey } from "./push-device-lock.js";

test("push-device lock key is stable for the same account and installation", () => {
  assert.equal(pushDeviceLockKey("user-a", "device-a"), pushDeviceLockKey("user-a", "device-a"));
});

test("push-device lock key isolates accounts and installations", () => {
  const base = pushDeviceLockKey("user-a", "device-a");
  assert.notEqual(base, pushDeviceLockKey("user-b", "device-a"));
  assert.notEqual(base, pushDeviceLockKey("user-a", "device-b"));
});
