import test from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { SignJWT } from "jose";
import { verifyLiveKitWebhookSignature } from "./livekit-webhook-utils.js";

const key = "test-livekit-api-secret-which-is-long-enough";
const apiKey = "joyo-test-key";

async function signedToken(body: Buffer, secret = key, issuer = apiKey, digestOverride?: string) {
  const sha256 = digestOverride ?? createHash("sha256").update(body).digest("hex");
  return new SignJWT({ sha256 })
    .setProtectedHeader({ alg: "HS256" })
    .setIssuer(issuer)
    .setIssuedAt()
    .setExpirationTime("60s")
    .sign(new TextEncoder().encode(secret));
}

test("accepts a valid LiveKit webhook signature and exact raw-body digest", async () => {
  const body = Buffer.from('{"event":"track_published"}');
  const token = await signedToken(body);
  const payload = await verifyLiveKitWebhookSignature(token, body, apiKey, key);
  assert.equal(payload.iss, apiKey);
});

test("rejects a body altered after signature creation", async () => {
  const token = await signedToken(Buffer.from('{"event":"track_published"}'));
  await assert.rejects(
    verifyLiveKitWebhookSignature(token, Buffer.from('{"event":"participant_disconnected"}'), apiKey, key),
    /WEBHOOK_BODY_DIGEST_MISMATCH/
  );
});

test("rejects wrong API secret", async () => {
  const body = Buffer.from("{}");
  const token = await signedToken(body);
  await assert.rejects(verifyLiveKitWebhookSignature(token, body, apiKey, "wrong-secret"));
});

test("rejects wrong issuer", async () => {
  const body = Buffer.from("{}");
  const token = await signedToken(body, key, "another-key");
  await assert.rejects(verifyLiveKitWebhookSignature(token, body, apiKey, key));
});

test("rejects malformed SHA-256 claims", async () => {
  const body = Buffer.from("{}");
  const token = await signedToken(body, key, apiKey, "not-a-digest");
  await assert.rejects(
    verifyLiveKitWebhookSignature(token, body, apiKey, key),
    /INVALID_WEBHOOK_BODY_DIGEST/
  );
});
