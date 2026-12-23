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
