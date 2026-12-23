import test from "node:test";
import assert from "node:assert/strict";

process.env.NODE_ENV = "test";
process.env.DATABASE_URL ??= "postgresql://joyo:joyo@localhost:5432/joyo_test";
process.env.JWT_ACCESS_SECRET ??= "test-secret-that-is-at-least-32-characters-long";
process.env.FCM_TOKEN_ENCRYPTION_KEY = Buffer.alloc(32, 7).toString("base64");

const { buildCallInviteMessage, encryptPushToken, hashPushToken, isUnregisteredFcmTokenResponse } = await import("./push.js");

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
  assert.equal("collapseKey" in payload.message.android, false);
});
test("direct-call FCM payload excludes caller identity and media credentials", () => {
  const serialized = JSON.stringify(buildCallInviteMessage("fcm-token-test", "invite-123"));
  for (const forbidden of ["callerName", "userId", "phone", "livekit", "accessToken", "messageBody"]) {
    assert.equal(serialized.toLowerCase().includes(forbidden.toLowerCase()), false);
  }
});

test("FCM removes a token only for a structured UNREGISTERED response", () => {
  const body = JSON.stringify({
    error: {
      code: 404,
      status: "NOT_FOUND",
      details: [{ "@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError", errorCode: "UNREGISTERED" }]
    }
  });
  assert.equal(isUnregisteredFcmTokenResponse(404, body), true);
});

test("FCM does not delete tokens for generic 404 responses", () => {
  assert.equal(isUnregisteredFcmTokenResponse(404, JSON.stringify({ error: { status: "NOT_FOUND", message: "project not found" } })), false);
});

test("FCM does not delete tokens for transient provider failures", () => {
  assert.equal(isUnregisteredFcmTokenResponse(429, JSON.stringify({ error: { status: "RESOURCE_EXHAUSTED" } })), false);
  assert.equal(isUnregisteredFcmTokenResponse(503, JSON.stringify({ error: { status: "UNAVAILABLE" } })), false);
});

test("FCM does not classify malformed provider bodies as unregistered", () => {
  assert.equal(isUnregisteredFcmTokenResponse(404, "UNREGISTERED"), false);
  assert.equal(isUnregisteredFcmTokenResponse(500, "{not-json"), false);
});

test("FCM successful responses are never stale-token signals", () => {
  assert.equal(isUnregisteredFcmTokenResponse(200, JSON.stringify({ name: "projects/demo/messages/1" })), false);
});

test("FCM unregistered classification requires both NOT_FOUND and UNREGISTERED detail", () => {
  assert.equal(isUnregisteredFcmTokenResponse(404, JSON.stringify({ error: { status: "NOT_FOUND", details: [{ errorCode: "INVALID_ARGUMENT" }] } })), false);
  assert.equal(isUnregisteredFcmTokenResponse(400, JSON.stringify({ error: { status: "INVALID_ARGUMENT", details: [{ errorCode: "UNREGISTERED" }] } })), false);
});
