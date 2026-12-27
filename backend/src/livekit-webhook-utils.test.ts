import test from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { SignJWT } from "jose";
import { verifyLiveKitWebhookSignature } from "./livekit-webhook-utils.js";

const key = "test-livekit-api-secret-which-is-long-enough";
const apiKey = "joyo-test-key";

async function signedToken(body: Buffer, secret = key, issuer = apiKey, digestOverride?: string) {
  const sha256 = digestOverride ?? createHash("sha256").update(body).digest("base64");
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

import { isStaleLiveKitEvent } from "./livekit-webhook-utils.js";

test("LiveKit event ordering rejects older timestamps", () => {
  assert.equal(isStaleLiveKitEvent(new Date("2026-12-23T10:00:00.000Z"), new Date("2026-12-23T10:00:01.000Z")), true);
});

test("LiveKit event ordering accepts equal second-precision timestamps in arrival order", () => {
  const timestamp = new Date("2026-12-23T10:00:00.000Z");
  assert.equal(isStaleLiveKitEvent(timestamp, timestamp), false);
});

test("LiveKit event ordering accepts newer timestamps and initial events", () => {
  assert.equal(isStaleLiveKitEvent(new Date("2026-12-23T10:00:02.000Z"), new Date("2026-12-23T10:00:01.000Z")), false);
  assert.equal(isStaleLiveKitEvent(new Date("2026-12-23T10:00:02.000Z"), null), false);
});

test("LiveKit event ordering rejects invalid timestamps", () => {
  assert.equal(isStaleLiveKitEvent(new Date(Number.NaN), null), true);
  assert.equal(isStaleLiveKitEvent(new Date(), new Date(Number.NaN)), true);
});

import { isLiveKitEventBeforeJoin } from "./livekit-webhook-utils.js";

test("LiveKit event in the same second as join is not rejected by millisecond precision", () => {
  assert.equal(
    isLiveKitEventBeforeJoin(new Date("2026-12-23T10:00:00.000Z"), new Date("2026-12-23T10:00:00.750Z")),
    false
  );
});

test("LiveKit event from the preceding second is rejected as pre-join", () => {
  assert.equal(
    isLiveKitEventBeforeJoin(new Date("2026-12-23T09:59:59.000Z"), new Date("2026-12-23T10:00:00.750Z")),
    true
  );
});

test("LiveKit event after join is accepted", () => {
  assert.equal(
    isLiveKitEventBeforeJoin(new Date("2026-12-23T10:00:01.000Z"), new Date("2026-12-23T10:00:00.750Z")),
    false
  );
});
