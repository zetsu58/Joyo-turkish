import { createHash, timingSafeEqual } from "node:crypto";
import { jwtVerify } from "jose";

export async function verifyLiveKitWebhookSignature(
  token: string, rawBody: Buffer, apiKey: string, apiSecret: string
) {
  const verified = await jwtVerify(token, new TextEncoder().encode(apiSecret), {
    issuer: apiKey,
    algorithms: ["HS256"]
  });
  const signedDigest = verified.payload.sha256;
  if (typeof signedDigest !== "string" || !/^[a-f0-9]{64}$/i.test(signedDigest)) {
    throw new Error("INVALID_WEBHOOK_BODY_DIGEST");
  }
  const digest = createHash("sha256").update(rawBody).digest("hex");
  const expected = Buffer.from(digest, "hex");
  const supplied = Buffer.from(signedDigest, "hex");
  if (expected.length !== supplied.length || !timingSafeEqual(expected, supplied)) {
    throw new Error("WEBHOOK_BODY_DIGEST_MISMATCH");
  }
  return verified.payload;
}

/**
 * LiveKit createdAt timestamps have second-level precision. Exact-equal timestamps
 * are therefore processed in arrival order; only strictly older events are stale.
 * Payload-hash deduplication still rejects exact webhook replays.
 */
export function isStaleLiveKitEvent(eventAt: Date, previousEventAt: Date | null): boolean {
  const eventTime = eventAt.getTime();
  if (!Number.isFinite(eventTime)) return true;
  if (previousEventAt === null) return false;
  const previousTime = previousEventAt.getTime();
  if (!Number.isFinite(previousTime)) return true;
  return eventTime < previousTime;
}

/**
 * LiveKit event createdAt is second precision while database joinedAt includes
 * milliseconds. Compare at second precision so a legitimate event in the join
 * second is not rejected because its timestamp was truncated.
 */
export function isLiveKitEventBeforeJoin(eventAt: Date, joinedAt: Date): boolean {
  const eventTime = eventAt.getTime();
  const joinTime = joinedAt.getTime();
  if (!Number.isFinite(eventTime) || !Number.isFinite(joinTime)) return true;
  return eventTime < Math.floor(joinTime / 1000) * 1000;
}
