import assert from "node:assert/strict";
import test from "node:test";
import {
  decodeCanonicalPubSubData, getCoinProduct, getVipProduct, isValidPlayOrderId,
  isValidPlayPackageName, isValidPlayPurchaseToken, isValidPubSubMessageId,
  parseAllowedStatus, parseBoundedAdminLimit, getPlayObfuscatedAccountId, isPlayAccountBoundToUser, isPlaySubscriptionAutoRenewing
} from "./play-billing-validation.js";

test("resolves an allowlisted coin product", () => assert.equal(getCoinProduct("joyo_coins_100"), 100));
test("resolves an allowlisted VIP product", () => assert.equal(getVipProduct("joyo_vip_monthly"), "VIP"));
test("resolves the 300-coin Play product", () => assert.equal(getCoinProduct("joyo_coins_300"), 300));
test("resolves the 750-coin Play product", () => assert.equal(getCoinProduct("joyo_coins_750"), 750));
test("resolves the JOYO PLUS+ subscription product", () => assert.equal(getVipProduct("joyo_vip_plus_monthly"), "VIP_PLUS"));
test("accepts the current Android application ID as Play package", () => assert.equal(isValidPlayPackageName("com.aistudio.karsima.mxtqzp"), true));
test("rejects a Play package with uppercase characters", () => assert.equal(isValidPlayPackageName("com.JOYO.app"), false));

test("rejects unknown coin product", () => assert.equal(getCoinProduct("unknown"), null));
test("rejects unknown VIP product", () => assert.equal(getVipProduct("unknown"), null));
test("rejects constructor as coin product prototype key", () => assert.equal(getCoinProduct("constructor"), null));
test("rejects toString as coin product prototype key", () => assert.equal(getCoinProduct("toString"), null));
test("rejects __proto__ as coin product prototype key", () => assert.equal(getCoinProduct("__proto__"), null));
test("rejects constructor as VIP product prototype key", () => assert.equal(getVipProduct("constructor"), null));
test("rejects toString as VIP product prototype key", () => assert.equal(getVipProduct("toString"), null));
test("rejects non-string product identifiers", () => assert.equal(getCoinProduct({}), null));
test("accepts PubSub message ID", () => assert.equal(isValidPubSubMessageId("1234567890"), true));
test("accepts PubSub message ID with safe separators", () => assert.equal(isValidPubSubMessageId("message_abc-123"), true));
test("rejects empty PubSub message ID", () => assert.equal(isValidPubSubMessageId(""), false));
test("rejects whitespace in PubSub message ID", () => assert.equal(isValidPubSubMessageId("message id"), false));
test("rejects control characters in PubSub message ID", () => assert.equal(isValidPubSubMessageId("id\nnext"), false));
test("rejects overlong PubSub message ID", () => assert.equal(isValidPubSubMessageId("a".repeat(257)), false));
test("decodes canonical base64 payload", () => assert.equal(decodeCanonicalPubSubData(Buffer.from("{\"ok\":true}").toString("base64")), "{\"ok\":true}"));
test("rejects empty PubSub data", () => assert.equal(decodeCanonicalPubSubData(""), null));
test("rejects non-base64 PubSub data", () => assert.equal(decodeCanonicalPubSubData("!!!!"), null));
test("rejects non-canonical base64 padding", () => assert.equal(decodeCanonicalPubSubData("YQ="), null));
test("rejects oversized PubSub data", () => assert.equal(decodeCanonicalPubSubData("A".repeat(900004)), null));
test("accepts normal Play package name", () => assert.equal(isValidPlayPackageName("com.joyo.app"), true));
test("rejects package name without a dot", () => assert.equal(isValidPlayPackageName("joyo"), false));
test("rejects malformed package name", () => assert.equal(isValidPlayPackageName("com..joyo"), false));
test("accepts bounded purchase token", () => assert.equal(isValidPlayPurchaseToken("token-abc_123"), true));
test("rejects empty purchase token", () => assert.equal(isValidPlayPurchaseToken(""), false));
test("rejects purchase token with newline", () => assert.equal(isValidPlayPurchaseToken("token\nabc"), false));
test("rejects overlong purchase token", () => assert.equal(isValidPlayPurchaseToken("a".repeat(4097)), false));
test("accepts Google Play order ID", () => assert.equal(isValidPlayOrderId("GPA.1234-5678-9012"), true));
test("rejects order ID with spaces", () => assert.equal(isValidPlayOrderId("GPA 1234"), false));
test("rejects overlong order ID", () => assert.equal(isValidPlayOrderId("A".repeat(129)), false));
test("uses default admin list limit", () => assert.equal(parseBoundedAdminLimit(undefined), 50));
test("accepts admin list limit 1", () => assert.equal(parseBoundedAdminLimit("1"), 1));
test("accepts admin list limit 100", () => assert.equal(parseBoundedAdminLimit("100"), 100));
test("rejects admin list limit 0", () => assert.equal(parseBoundedAdminLimit("0"), null));
test("rejects admin list limit above 100", () => assert.equal(parseBoundedAdminLimit("101"), null));
test("rejects fractional admin list limit", () => assert.equal(parseBoundedAdminLimit("1.5"), null));
test("rejects signed admin list limit", () => assert.equal(parseBoundedAdminLimit("-1"), null));
test("rejects non-string admin list limit", () => assert.equal(parseBoundedAdminLimit(10), null));
test("uses fallback for missing status filter", () => assert.equal(parseAllowedStatus(undefined, ["PENDING", "PAID"] as const, "PENDING"), "PENDING"));
test("accepts an allowlisted status filter", () => assert.equal(parseAllowedStatus("PAID", ["PENDING", "PAID"] as const, "PENDING"), "PAID"));
test("rejects unknown status filter", () => assert.equal(parseAllowedStatus("FAILED", ["PENDING", "PAID"] as const, "PENDING"), null));
test("rejects non-string status filter", () => assert.equal(parseAllowedStatus(1, ["PENDING", "PAID"] as const, "PENDING"), null));

const playUserA = "123e4567-e89b-12d3-a456-426614174000";
const playUserB = "123e4567-e89b-12d3-a456-426614174001";

test("creates a stable obfuscated Play account reference", () => {
  assert.equal(getPlayObfuscatedAccountId(playUserA), getPlayObfuscatedAccountId(playUserA));
});
test("creates different Play account references for different users", () => {
  assert.notEqual(getPlayObfuscatedAccountId(playUserA), getPlayObfuscatedAccountId(playUserB));
});
test("matches the Android SHA-256 account binding test vector", () => {
  assert.equal(getPlayObfuscatedAccountId(playUserA), "274df669e841283de5892709c4522b6d244870af963bfc3fbcc104617816654b");
});
test("returns a 64-character SHA-256 hex account reference", () => {
  assert.match(getPlayObfuscatedAccountId(playUserA) ?? "", /^[0-9a-f]{64}$/);
});
test("normalizes UUID casing before Play account hashing", () => {
  assert.equal(getPlayObfuscatedAccountId(playUserA), getPlayObfuscatedAccountId(playUserA.toUpperCase()));
});
test("rejects malformed account identifiers for Play binding", () => {
  assert.equal(getPlayObfuscatedAccountId("not-a-uuid"), null);
});
test("rejects empty account identifiers for Play binding", () => {
  assert.equal(getPlayObfuscatedAccountId(""), null);
});
test("rejects null account identifiers for Play binding", () => {
  assert.equal(getPlayObfuscatedAccountId(null), null);
});
test("rejects non-string account identifiers for Play binding", () => {
  assert.equal(getPlayObfuscatedAccountId(123), null);
});

test("accepts a receipt bound to the authenticated JOYO account", () => {
  assert.equal(isPlayAccountBoundToUser(playUserA, getPlayObfuscatedAccountId(playUserA)), true);
});
test("rejects a receipt bound to a different JOYO account", () => {
  assert.equal(isPlayAccountBoundToUser(playUserA, getPlayObfuscatedAccountId(playUserB)), false);
});
test("rejects a receipt without an obfuscated account reference", () => {
  assert.equal(isPlayAccountBoundToUser(playUserA, undefined), false);
});
test("rejects a receipt with a malformed obfuscated account reference", () => {
  assert.equal(isPlayAccountBoundToUser(playUserA, "user-id"), false);
});
test("rejects account binding when the authenticated user ID is invalid", () => {
  assert.equal(isPlayAccountBoundToUser("not-a-uuid", getPlayObfuscatedAccountId(playUserA)), false);
});

test("reads enabled Play subscription auto-renewal", () => {
  assert.equal(isPlaySubscriptionAutoRenewing({ autoRenewingPlan: { autoRenewEnabled: true } }), true);
});
test("reads disabled Play subscription auto-renewal", () => {
  assert.equal(isPlaySubscriptionAutoRenewing({ autoRenewingPlan: { autoRenewEnabled: false } }), false);
});
test("defaults missing Play auto-renewal state to false", () => {
  assert.equal(isPlaySubscriptionAutoRenewing({}), false);
});
test("rejects malformed Play auto-renewal state", () => {
  assert.equal(isPlaySubscriptionAutoRenewing({ autoRenewingPlan: "true" }), false);
});
test("rejects array Play subscription line item", () => {
  assert.equal(isPlaySubscriptionAutoRenewing([]), false);
});
