import test from "node:test";
import assert from "node:assert/strict";
import { canAttemptVerification, isSixDigitCode, normalizeAuthEmail, shouldIncrementVerificationAttempt, verificationClaimFilter, canLinkGoogleIdentity } from "./auth-validation.js";
const now = new Date("2026-12-23T12:00:00.000Z");
const state = (overrides: Partial<{attempts:number;expiresAt:Date;consumedAt:Date|null}> = {}) => ({ attempts:0, expiresAt:new Date(now.getTime()+1000), consumedAt:null, ...overrides });
test("normalizes email casing and surrounding whitespace", () => {
 assert.equal(normalizeAuthEmail("  User.Name+tag@Example.COM "), "user.name+tag@example.com");
 assert.equal(normalizeAuthEmail("A@B.COM"), "a@b.com");
});
test("accepts only six ASCII decimal digits", () => {
 for (const value of ["000000","123456","999999"]) assert.equal(isSixDigitCode(value), true);
 for (const value of ["","12345","1234567","12 456","１２３４５６","abcdef","12-456",123456,null,undefined]) assert.equal(isSixDigitCode(value), false);
});
test("verification is eligible only before expiry and before consumption", () => {
 assert.equal(canAttemptVerification(state(),now),true);
 assert.equal(canAttemptVerification(state({expiresAt:now}),now),false);
 assert.equal(canAttemptVerification(state({expiresAt:new Date(now.getTime()-1)}),now),false);
 assert.equal(canAttemptVerification(state({consumedAt:now}),now),false);
});
test("verification is capped at five attempts", () => {
 for(let attempts=0;attempts<5;attempts++) assert.equal(canAttemptVerification(state({attempts}),now),true);
 assert.equal(canAttemptVerification(state({attempts:5}),now),false);
 assert.equal(canAttemptVerification(state({attempts:6}),now),false);
});
test("invalid attempt increments stop after five or consumption", () => {
 assert.equal(shouldIncrementVerificationAttempt(state({attempts:4}),now),true);
 assert.equal(shouldIncrementVerificationAttempt(state({attempts:5}),now),false);
 assert.equal(shouldIncrementVerificationAttempt(state({consumedAt:now}),now),false);
 assert.equal(shouldIncrementVerificationAttempt(state({expiresAt:now}),now),false);
});
test("claim filter is conditional on id, unconsumed state, attempts and expiry", () => {
 assert.deepEqual(verificationClaimFilter("code-id",now),{id:"code-id",consumedAt:null,attempts:{lt:5},expiresAt:{gt:now}});
});
test("malformed verification states fail closed", () => {
 assert.equal(canAttemptVerification(state({attempts:-1}),now),false);
 assert.equal(canAttemptVerification(state({attempts:1.5}),now),false);
 assert.equal(canAttemptVerification(state({expiresAt:new Date(Number.NaN)}),now),false);
});

test("allows first Google subject link to a verified-email account", () => {
 assert.equal(canLinkGoogleIdentity(null, "google-subject-123"), true);
});
test("allows the same Google subject on repeat sign-in", () => {
 assert.equal(canLinkGoogleIdentity("google-subject-123", "google-subject-123"), true);
});
test("rejects linking an email account to a different Google subject", () => {
 assert.equal(canLinkGoogleIdentity("google-subject-old", "google-subject-new"), false);
});
test("rejects missing Google subject", () => {
 assert.equal(canLinkGoogleIdentity(null, ""), false);
});
test("rejects oversized Google subject", () => {
 assert.equal(canLinkGoogleIdentity(null, "a".repeat(256)), false);
});
test("rejects non-string Google subject", () => {
 assert.equal(canLinkGoogleIdentity(null, 123), false);
});


test("unverified email account requires registration re-confirmation before Google linking", async () => {
 const { requiresGoogleLinkReverification } = await import("./auth-validation.js");
 assert.equal(requiresGoogleLinkReverification(null), true);
 assert.equal(requiresGoogleLinkReverification(new Date("2026-01-01T00:00:00.000Z")), false);
});


test("birth date cannot be changed after initial registration", async () => {
 const { canChangeBirthDate } = await import("./auth-validation.js");
 const original = new Date("1999-01-01T00:00:00.000Z");
 assert.equal(canChangeBirthDate(original, new Date(original)), true);
 assert.equal(canChangeBirthDate(original, new Date("2005-01-01T00:00:00.000Z")), false);
});
