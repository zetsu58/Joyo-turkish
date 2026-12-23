import test from "node:test";
import assert from "node:assert/strict";

process.env.NODE_ENV = "test";
process.env.DATABASE_URL ??= "postgresql://joyo:joyo@localhost:5432/joyo_test";
process.env.JWT_ACCESS_SECRET ??= "test-secret-that-is-at-least-32-characters-long";
process.env.FCM_TOKEN_ENCRYPTION_KEY = Buffer.alloc(32, 7).toString("base64");

const { buildCallInviteMessage, encryptPushToken, hashPushToken } = await import("./push.js");

test("push token hash is deterministic and fixed length", () => {
  const token = "fcm-registration-token-for-automated-test-1234567890";
  assert.equal(hashPushToken(token), hashPushToken(token));
  assert.match(hashPushToken(token), /^[a-f0-9]{64}$/);
});

test("push token ciphertext does not contain the raw registration token", () => {
  const token = "fcm-registration-token-for-automated-test-1234567890";
  const encrypted = encryptPushToken(token);
  assert.equal(encrypted.split(".").length, 3);
  assert.equal(encrypted.includes(token), false);
  assert.notEqual(encrypted, encryptPushToken(token));
});

test("direct-call FCM payload is data-only", () => {
  const payload = buildCallInviteMessage("fcm-token-test", "invite-123");
  assert.deepEqual(payload.message.data, { type: "DIRECT_CALL_INVITE", inviteId: "invite-123" });
  assert.equal("notification" in payload.message, false);
  assert.equal("notification" in payload.message.android, false);
});
test("direct-call FCM payload has bounded high-priority delivery", () => {
  const payload = buildCallInviteMessage("fcm-token-test", "invite-123");
  assert.equal(payload.message.android.priority, "HIGH");
  assert.equal(payload.message.android.ttl, "45s");
  assert.equal(payload.message.android.collapseKey, "joyo_direct_call_invites");
});
test("direct-call FCM payload excludes caller identity and media credentials", () => {
  const serialized = JSON.stringify(buildCallInviteMessage("fcm-token-test", "invite-123"));
  for (const forbidden of ["callerName", "userId", "phone", "livekit", "accessToken", "messageBody"]) {
    assert.equal(serialized.toLowerCase().includes(forbidden.toLowerCase()), false);
  }
});