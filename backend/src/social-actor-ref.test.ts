import { test } from "node:test";
import assert from "node:assert/strict";

process.env.NODE_ENV = "test";
process.env.DATABASE_URL ??= "postgresql://test:test@127.0.0.1:5432/joyo_test";
process.env.JWT_ACCESS_SECRET ??= "test-only-secret-that-is-at-least-32-characters-long";

const { createSocialActorRef, readSocialActorRef } = await import("./social-actor-ref.js");
const viewerA = "11111111-1111-4111-8111-111111111111";
const viewerB = "22222222-2222-4222-8222-222222222222";
const target = "33333333-3333-4333-8333-333333333333";

test("actor reference round-trips only for its issuing viewer", () => {
  const ref = createSocialActorRef(target, viewerA, 1_000);
  assert.equal(readSocialActorRef(ref, viewerA, 1_001), target);
  assert.equal(readSocialActorRef(ref, viewerB, 1_001), null);
});

test("tampered actor references are rejected", () => {
  const ref = createSocialActorRef(target, viewerA, 1_000);
  const segments = ref.split(".");
  const ciphertext = segments[3]!;
  segments[3] = (ciphertext[0] === "A" ? "B" : "A") + ciphertext.slice(1);
  const tampered = segments.join(".");
  assert.equal(readSocialActorRef(tampered, viewerA, 1_001), null);
});

test("expired actor references are rejected", () => {
  const issuedAt = 1_000;
  const ref = createSocialActorRef(target, viewerA, issuedAt);
  assert.equal(readSocialActorRef(ref, viewerA, issuedAt + 43_201), null);
});

test("malformed and oversized actor references are rejected", () => {
  assert.equal(readSocialActorRef("not-a-reference", viewerA), null);
  assert.equal(readSocialActorRef("x".repeat(2049), viewerA), null);
  assert.equal(readSocialActorRef("v1.a.b.c", "not-a-uuid"), null);
});
