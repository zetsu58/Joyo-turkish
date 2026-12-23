import { createCipheriv, createDecipheriv, createHash, randomBytes } from "node:crypto";
import { config } from "./config.js";

const actorKey = createHash("sha256")
  .update("joyo-social-actor-ref:v1:")
  .update(config.JWT_ACCESS_SECRET)
  .digest();
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const ACTOR_REF_TTL_SECONDS = 12 * 60 * 60;

type ActorRefPayload = {
  v: 1;
  purpose: "social-actor";
  viewerId: string;
  targetId: string;
  exp: number;
};

/**
 * Viewer-bound, authenticated encryption for social actor references.
 * The token is intentionally short-lived and cannot be reused by another account.
 */
export function createSocialActorRef(targetId: string, viewerId: string, nowSeconds = Math.floor(Date.now() / 1000)): string {
  if (!UUID_PATTERN.test(targetId) || !UUID_PATTERN.test(viewerId)) {
    throw new Error("Invalid social actor reference subject");
  }
  const payload: ActorRefPayload = {
    v: 1,
    purpose: "social-actor",
    viewerId,
    targetId,
    exp: nowSeconds + ACTOR_REF_TTL_SECONDS
  };
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", actorKey, iv);
  cipher.setAAD(Buffer.from("joyo-social-actor-ref:v1"));
  const ciphertext = Buffer.concat([
    cipher.update(JSON.stringify(payload), "utf8"),
    cipher.final()
  ]);
  const tag = cipher.getAuthTag();
  return ["v1", iv.toString("base64url"), tag.toString("base64url"), ciphertext.toString("base64url")].join(".");
}

export function readSocialActorRef(
  token: string,
  viewerId: string,
  nowSeconds = Math.floor(Date.now() / 1000)
): string | null {
  if (!token || token.length > 2048 || !UUID_PATTERN.test(viewerId)) return null;
  try {
    const parts = token.split(".");
    if (parts.length !== 4 || parts[0] !== "v1") return null;
    const iv = Buffer.from(parts[1]!, "base64url");
    const tag = Buffer.from(parts[2]!, "base64url");
    const ciphertext = Buffer.from(parts[3]!, "base64url");
    if (iv.length !== 12 || tag.length !== 16 || ciphertext.length < 2 || ciphertext.length > 1024) return null;
    const decipher = createDecipheriv("aes-256-gcm", actorKey, iv);
    decipher.setAAD(Buffer.from("joyo-social-actor-ref:v1"));
    decipher.setAuthTag(tag);
    const plaintext = Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString("utf8");
    const value = JSON.parse(plaintext) as Partial<ActorRefPayload>;
    if (
      value.v !== 1 ||
      value.purpose !== "social-actor" ||
      value.viewerId !== viewerId ||
      typeof value.targetId !== "string" ||
      !UUID_PATTERN.test(value.targetId) ||
      typeof value.exp !== "number" ||
      !Number.isSafeInteger(value.exp) ||
      value.exp <= nowSeconds
    ) return null;
    return value.targetId;
  } catch {
    return null;
  }
}
