import test from "node:test";
import assert from "node:assert/strict";
import { validateIntegrationEnvironment } from "./integration-config-validation.js";

const serviceAccount = JSON.stringify({
  type: "service_account",
  project_id: "joyo-test",
  client_email: "joyo-play@joyo-test.iam.gserviceaccount.com",
  private_key: "-----BEGIN PRIVATE KEY-----\\nTEST\\n-----END PRIVATE KEY-----"
});

test("all external integrations may remain disabled for local API smoke tests", () => {
  assert.doesNotThrow(() => validateIntegrationEnvironment({}));
});

test("LiveKit must be configured as a complete triplet", () => {
  assert.throws(() => validateIntegrationEnvironment({ LIVEKIT_URL: "wss://voice.example.com" }), /configured together/);
  assert.throws(() => validateIntegrationEnvironment({ LIVEKIT_URL: "wss://voice.example.com", LIVEKIT_API_KEY: "key" }), /configured together/);
});

test("LiveKit accepts secure websocket endpoints", () => {
  assert.doesNotThrow(() => validateIntegrationEnvironment({
    LIVEKIT_URL: "wss://voice.example.com", LIVEKIT_API_KEY: "key", LIVEKIT_API_SECRET: "s".repeat(32)
  }));
});

test("LiveKit rejects insecure remote endpoints and URLs with embedded credentials", () => {
  assert.throws(() => validateIntegrationEnvironment({
    LIVEKIT_URL: "http://voice.example.com", LIVEKIT_API_KEY: "key", LIVEKIT_API_SECRET: "s".repeat(32)
  }), /https or wss/);
  assert.throws(() => validateIntegrationEnvironment({
    LIVEKIT_URL: "wss://user:pass@voice.example.com", LIVEKIT_API_KEY: "key", LIVEKIT_API_SECRET: "s".repeat(32)
  }), /without credentials/);
});

test("Play package and service credentials must be configured together", () => {
  assert.throws(() => validateIntegrationEnvironment({ GOOGLE_PLAY_SERVICE_ACCOUNT_JSON: serviceAccount }), /configured together/);
  assert.throws(() => validateIntegrationEnvironment({ GOOGLE_PLAY_PACKAGE_NAME: "com.joyo.app" }), /configured together/);
});

test("Play package name must be syntactically valid", () => {
  assert.throws(() => validateIntegrationEnvironment({ GOOGLE_PLAY_PACKAGE_NAME: "com..joyo" }), /valid Android application ID/);
});

test("Play service-account JSON must parse", () => {
  assert.throws(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_PACKAGE_NAME: "com.joyo.app", GOOGLE_PLAY_SERVICE_ACCOUNT_JSON: "{bad"
  }), /valid JSON/);
});

test("Play service-account JSON must contain required credential fields", () => {
  assert.throws(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_PACKAGE_NAME: "com.joyo.app", GOOGLE_PLAY_SERVICE_ACCOUNT_JSON: JSON.stringify({ type: "service_account" })
  }), /missing valid service-account fields/);
});

test("complete Play service-account configuration is accepted", () => {
  assert.doesNotThrow(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_PACKAGE_NAME: "com.joyo.app", GOOGLE_PLAY_SERVICE_ACCOUNT_JSON: serviceAccount
  }));
});

test("RTDN audience and service-account email must be configured together", () => {
  assert.throws(() => validateIntegrationEnvironment({ GOOGLE_PLAY_RTDN_PUSH_AUDIENCE: "https://api.joyoapp.com/rtdn" }), /configured together/);
});

test("RTDN requires HTTPS audience and valid service-account email", () => {
  assert.throws(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_RTDN_PUSH_AUDIENCE: "http://api.joyoapp.com/rtdn",
    GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL: "push@joyo.iam.gserviceaccount.com"
  }), /must use HTTPS/);
  assert.throws(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_RTDN_PUSH_AUDIENCE: "https://user:pass@api.joyoapp.com/rtdn",
    GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL: "push@joyo.iam.gserviceaccount.com"
  }), /without credentials/);
  assert.throws(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_RTDN_PUSH_AUDIENCE: "https://api.joyoapp.com/rtdn?token=secret",
    GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL: "push@joyo.iam.gserviceaccount.com"
  }), /without credentials/);
  assert.throws(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_RTDN_PUSH_AUDIENCE: "https://api.joyoapp.com/rtdn",
    GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL: "not-an-email"
  }), /valid email/);
});

test("valid RTDN configuration is accepted", () => {
  assert.doesNotThrow(() => validateIntegrationEnvironment({
    GOOGLE_PLAY_RTDN_PUSH_AUDIENCE: "https://api.joyoapp.com/api/v1/billing/play/rtdn",
    GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL: "push@joyo.iam.gserviceaccount.com"
  }));
});

test("payout encryption key must decode to exactly 32 bytes", () => {
  assert.throws(() => validateIntegrationEnvironment({ WALLET_PAYOUT_ENCRYPTION_KEY: Buffer.alloc(16).toString("base64") }), /exactly 32 bytes/);
  assert.doesNotThrow(() => validateIntegrationEnvironment({ WALLET_PAYOUT_ENCRYPTION_KEY: Buffer.alloc(32, 1).toString("base64") }));
});

test("S3 credentials must be configured as a complete triplet", () => {
  assert.throws(() => validateIntegrationEnvironment({ S3_BUCKET: "joyo-media" }), /configured together/);
});

test("S3 accepts HTTPS endpoints and local HTTP endpoints", () => {
  assert.doesNotThrow(() => validateIntegrationEnvironment({
    S3_BUCKET: "joyo-media", S3_ACCESS_KEY_ID: "key", S3_SECRET_ACCESS_KEY: "secret",
    S3_ENDPOINT: "https://account.r2.cloudflarestorage.com"
  }));
  assert.doesNotThrow(() => validateIntegrationEnvironment({
    S3_BUCKET: "joyo-media", S3_ACCESS_KEY_ID: "key", S3_SECRET_ACCESS_KEY: "secret",
    S3_ENDPOINT: "http://localhost:9000"
  }));
});

test("S3 rejects insecure remote endpoints and URL-embedded secrets", () => {
  assert.throws(() => validateIntegrationEnvironment({
    S3_BUCKET: "joyo-media", S3_ACCESS_KEY_ID: "key", S3_SECRET_ACCESS_KEY: "secret",
    S3_ENDPOINT: "http://storage.example.com"
  }), /must use HTTPS/);
  assert.throws(() => validateIntegrationEnvironment({
    S3_BUCKET: "joyo-media", S3_ACCESS_KEY_ID: "key", S3_SECRET_ACCESS_KEY: "secret",
    S3_ENDPOINT: "https://user:secret@storage.example.com"
  }), /must not contain credentials/);
  assert.throws(() => validateIntegrationEnvironment({
    S3_BUCKET: "joyo-media", S3_ACCESS_KEY_ID: "key", S3_SECRET_ACCESS_KEY: "secret",
    S3_ENDPOINT: "https://storage.example.com/?signature=leak"
  }), /must not contain credentials/);
  assert.throws(() => validateIntegrationEnvironment({
    S3_BUCKET: "joyo-media", S3_ACCESS_KEY_ID: "key", S3_SECRET_ACCESS_KEY: "secret",
    S3_ENDPOINT: "https://storage.example.com/#fragment"
  }), /must not contain credentials/);
});

test("blank optional integration values are treated as unset", () => {
  assert.doesNotThrow(() => validateIntegrationEnvironment({
    LIVEKIT_URL: "   ", LIVEKIT_API_KEY: "", LIVEKIT_API_SECRET: "",
    GOOGLE_PLAY_SERVICE_ACCOUNT_JSON: " ", S3_BUCKET: ""
  }));
});

test("Play service account rejects malformed email and private key fields", () => {
  const base = { GOOGLE_PLAY_PACKAGE_NAME: "com.joyo.app" };
  assert.throws(() => validateIntegrationEnvironment({
    ...base,
    GOOGLE_PLAY_SERVICE_ACCOUNT_JSON: JSON.stringify({
      type: "service_account", project_id: "joyo-test",
      client_email: "bad-email", private_key: "-----BEGIN PRIVATE KEY-----"
    })
  }), /missing valid service-account fields/);
});
