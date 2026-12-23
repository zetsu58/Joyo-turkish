import test from "node:test";
import assert from "node:assert/strict";
import { canAttemptVerification, isSixDigitCode, normalizeAuthEmail, shouldIncrementVerificationAttempt, verificationClaimFilter } from "./auth-validation.js";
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
