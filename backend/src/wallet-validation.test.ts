import assert from "node:assert/strict";
import test from "node:test";
import {
  isValidCanonicalUuid, isValidPayoutReference, isValidTurkishIban,
  isValidWalletIdempotencyKey, isValidWithdrawalAmount, normalizeTurkishIban
} from "./wallet-validation.js";

const validIban = "TR330006100519786457841326";
const validUuid = "123e4567-e89b-42d3-a456-426614174000";

test("accepts a checksum-valid Turkish IBAN", () => assert.equal(isValidTurkishIban(validIban), true));
test("rejects a Turkish IBAN with a changed checksum digit", () => assert.equal(isValidTurkishIban("TR340006100519786457841326"), false));
test("rejects an IBAN with a non-TR country code", () => assert.equal(isValidTurkishIban("DE89370400440532013000"), false));
test("rejects an IBAN that is too short", () => assert.equal(isValidTurkishIban("TR33000610051978645784132"), false));
test("rejects an IBAN that is too long", () => assert.equal(isValidTurkishIban(validIban + "0"), false));
test("rejects letters in the numeric BBAN", () => assert.equal(isValidTurkishIban("TR33000610051978645784132A"), false));
test("rejects whitespace in the validated canonical IBAN", () => assert.equal(isValidTurkishIban("TR33 0006100519786457841326"), false));
test("rejects a non-string IBAN", () => assert.equal(isValidTurkishIban(null), false));
test("normalizes lowercase IBAN and spaces", () => assert.equal(normalizeTurkishIban("tr33 0006 1005 1978 6457 8413 26"), validIban));
test("normalizes a non-string IBAN to empty input", () => assert.equal(normalizeTurkishIban(undefined), ""));
test("accepts canonical wallet idempotency UUID", () => assert.equal(isValidWalletIdempotencyKey(validUuid), true));
test("accepts bounded URL-safe idempotency key", () => assert.equal(isValidWalletIdempotencyKey("wallet_key-2026:abc.123"), true));
test("rejects short idempotency key", () => assert.equal(isValidWalletIdempotencyKey("short"), false));
test("rejects oversized idempotency key", () => assert.equal(isValidWalletIdempotencyKey("a".repeat(129)), false));
test("rejects whitespace in idempotency key", () => assert.equal(isValidWalletIdempotencyKey("wallet key 123"), false));
test("rejects control characters in idempotency key", () => assert.equal(isValidWalletIdempotencyKey("wallet\nkey123"), false));
test("accepts canonical RFC variant UUID", () => assert.equal(isValidCanonicalUuid(validUuid), true));
test("rejects UUID with invalid variant nibble", () => assert.equal(isValidCanonicalUuid("123e4567-e89b-42d3-7456-426614174000"), false));
test("accepts a bounded payout reference", () => assert.equal(isValidPayoutReference("BANK-REF 2026/001"), true));
test("rejects a too-short payout reference", () => assert.equal(isValidPayoutReference("abc"), false));
test("rejects payout reference with control characters", () => assert.equal(isValidPayoutReference("REF\n1234"), false));
test("rejects payout reference beyond 128 characters", () => assert.equal(isValidPayoutReference("A" + "b".repeat(128)), false));
test("accepts minimum safe withdrawal amount", () => assert.equal(isValidWithdrawalAmount(1000), true));
test("rejects withdrawal amount below minimum", () => assert.equal(isValidWithdrawalAmount(999), false));
test("rejects fractional withdrawal amount", () => assert.equal(isValidWithdrawalAmount(1000.5), false));
test("rejects unsafe integer withdrawal amount", () => assert.equal(isValidWithdrawalAmount(Number.MAX_SAFE_INTEGER + 1), false));
test("rejects numeric strings as withdrawal amounts", () => assert.equal(isValidWithdrawalAmount("1000"), false));
test("rejects negative withdrawal amounts", () => assert.equal(isValidWithdrawalAmount(-1000), false));
