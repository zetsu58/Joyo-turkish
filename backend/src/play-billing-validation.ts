import { createHash } from "node:crypto";
export const coinProductCatalog = Object.freeze({
  joyo_coins_100: 100,
  joyo_coins_300: 300,
  joyo_coins_750: 750
});
export const vipProductCatalog = Object.freeze({
  joyo_vip_monthly: "VIP",
  joyo_vip_plus_monthly: "VIP_PLUS"
});

export function getCoinProduct(productId: unknown): number | null {
  if (typeof productId !== "string" || !Object.hasOwn(coinProductCatalog, productId)) return null;
  return coinProductCatalog[productId as keyof typeof coinProductCatalog];
}
export function getVipProduct(productId: unknown): "VIP" | "VIP_PLUS" | null {
  if (typeof productId !== "string" || !Object.hasOwn(vipProductCatalog, productId)) return null;
  return vipProductCatalog[productId as keyof typeof vipProductCatalog];
}
export function isValidPubSubMessageId(value: unknown): value is string {
  return typeof value === "string" && /^[A-Za-z0-9_-]{1,256}$/.test(value);
}
export function decodeCanonicalPubSubData(value: unknown): string | null {
  if (typeof value !== "string" || value.length === 0 || value.length > 900_000 ||
      value.length % 4 !== 0 || !/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(value)) return null;
  try {
    const decoded = Buffer.from(value, "base64");
    return decoded.toString("base64") === value ? decoded.toString("utf8") : null;
  } catch {
    return null;
  }
}
export function isValidPlayPurchaseToken(value: unknown): value is string {
  return typeof value === "string" && value.length >= 1 && value.length <= 4096 &&
    !/[\u0000-\u001f\u007f]/.test(value);
}
export function isValidPlayPackageName(value: unknown): value is string {
  return typeof value === "string" && value.length <= 255 &&
    /^[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+$/.test(value);
}
export function parseBoundedAdminLimit(value: unknown, fallback = 50): number | null {
  if (value === undefined || value === null || value === "") return fallback;
  if (typeof value !== "string" || !/^[0-9]{1,3}$/.test(value)) return null;
  const parsed = Number(value);
  return Number.isSafeInteger(parsed) && parsed >= 1 && parsed <= 100 ? parsed : null;
}
export function isValidPlayOrderId(value: unknown): value is string {
  return typeof value === "string" && value.length >= 1 && value.length <= 128 &&
    /^[A-Za-z0-9._-]+$/.test(value);
}
export function parseAllowedStatus<T extends string>(
  value: unknown,
  allowed: readonly T[],
  fallback: T
): T | null {
  if (value === undefined || value === null || value === "") return fallback;
  return typeof value === "string" && allowed.includes(value as T) ? value as T : null;
}

export function getPlayObfuscatedAccountId(userId: unknown): string | null {
  if (typeof userId !== "string" || !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(userId)) return null;
  return createHash("sha256").update("joyo-play-account:" + userId.toLowerCase()).digest("hex");
}

export function isPlayAccountBoundToUser(userId: unknown, obfuscatedExternalAccountId: unknown): boolean {
  const expected = getPlayObfuscatedAccountId(userId);
  return expected !== null && typeof obfuscatedExternalAccountId === "string" && obfuscatedExternalAccountId === expected;
}

export function isPlaySubscriptionAutoRenewing(lineItem: unknown): boolean {
  if (!lineItem || typeof lineItem !== "object" || Array.isArray(lineItem)) return false;
  const plan = (lineItem as Record<string, unknown>).autoRenewingPlan;
  if (!plan || typeof plan !== "object" || Array.isArray(plan)) return false;
  return (plan as Record<string, unknown>).autoRenewEnabled === true;
}
