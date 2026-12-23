import test from "node:test";
import assert from "node:assert/strict";

process.env.NODE_ENV = "test";
process.env.DATABASE_URL ??= "postgresql://joyo:joyo@localhost:5432/joyo_test";
process.env.JWT_ACCESS_SECRET ??= "test-secret-that-is-at-least-32-characters-long";
process.env.FCM_TOKEN_ENCRYPTION_KEY = Buffer.alloc(32, 7).toString("base64");

const { encryptPushToken, hashPushToken } = await import("./push.js");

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

test("push token encryption rejects an invalid key length", async () => {
  process.env.FCM_TOKEN_ENCRYPTION_KEY = Buffer.alloc(16, 3).toString("base64");
  const { encryptPushToken: encryptWithInvalidKey } = await import("./push.js?invalid-key-test");
  assert.throws(() => encryptWithInvalidKey("fcm-token-value-that-is-long-enough"), /32_BYTES_BASE64/);
});
