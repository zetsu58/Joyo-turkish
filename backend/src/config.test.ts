import test from "node:test";
import assert from "node:assert/strict";

process.env.NODE_ENV = "test";
process.env.DATABASE_URL ??= "postgresql://joyo:joyo@localhost:5432/joyo_test";
process.env.JWT_ACCESS_SECRET ??= "test-secret-that-is-at-least-32-characters-long";

const { validateFcmEnvironment } = await import("./config.js");
const validKey = Buffer.alloc(32, 9).toString("base64");
const validCredentials = JSON.stringify({
  type: "service_account", project_id: "joyo-test",
  client_email: "firebase-admin@joyo-test.iam.gserviceaccount.com",
  private_key: "-----BEGIN PRIVATE KEY-----\\nTEST\\n-----END PRIVATE KEY-----"
});

test("FCM environment may remain entirely disabled", () => {
  assert.doesNotThrow(() => validateFcmEnvironment({}));
});

test("FCM environment rejects partial configuration", () => {
  assert.throws(() => validateFcmEnvironment({ FIREBASE_PROJECT_ID: "joyo-test" }), /configured together/);
  assert.throws(() => validateFcmEnvironment({ FIREBASE_PROJECT_ID: "joyo-test", FIREBASE_SERVICE_ACCOUNT_JSON: validCredentials }), /configured together/);
});

test("FCM environment accepts complete matching configuration", () => {
  assert.doesNotThrow(() => validateFcmEnvironment({
    FIREBASE_PROJECT_ID: "joyo-test",
    FIREBASE_SERVICE_ACCOUNT_JSON: validCredentials,
    FCM_TOKEN_ENCRYPTION_KEY: validKey
  }));
});

test("FCM encryption key must be valid base64 containing exactly 32 bytes", () => {
  assert.throws(() => validateFcmEnvironment({
    FIREBASE_PROJECT_ID: "joyo-test", FIREBASE_SERVICE_ACCOUNT_JSON: validCredentials,
    FCM_TOKEN_ENCRYPTION_KEY: Buffer.alloc(16, 1).toString("base64")
  }), /32-byte key/);
  assert.throws(() => validateFcmEnvironment({
    FIREBASE_PROJECT_ID: "joyo-test", FIREBASE_SERVICE_ACCOUNT_JSON: validCredentials,
    FCM_TOKEN_ENCRYPTION_KEY: "not-base64!"
  }), /32-byte key/);
});

test("FCM service-account JSON must be valid and match the configured project", () => {
  assert.throws(() => validateFcmEnvironment({
    FIREBASE_PROJECT_ID: "joyo-test", FIREBASE_SERVICE_ACCOUNT_JSON: "{bad-json",
    FCM_TOKEN_ENCRYPTION_KEY: validKey
  }), /valid JSON/);
  assert.throws(() => validateFcmEnvironment({
    FIREBASE_PROJECT_ID: "joyo-test",
    FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({ project_id: "other-project" }),
    FCM_TOKEN_ENCRYPTION_KEY: validKey
  }), /matching service account/);
});

test("FCM service account must contain a valid type, email and private key", () => {
  const base = { FIREBASE_PROJECT_ID: "joyo-test", FCM_TOKEN_ENCRYPTION_KEY: validKey };
  assert.throws(() => validateFcmEnvironment({
    ...base, FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({ type: "service_account", project_id: "joyo-test" })
  }), /client_email and private_key/);
  assert.throws(() => validateFcmEnvironment({
    ...base, FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({
      type: "service_account", project_id: "joyo-test", client_email: "bad-email", private_key: "PRIVATE KEY"
    })
  }), /client_email and private_key/);
});
