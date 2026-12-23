import { createCipheriv, createDecipheriv, createHash, randomBytes } from "node:crypto";
import { GoogleAuth } from "google-auth-library";
import { config } from "./config.js";
import { prisma } from "./db.js";

const messagingScope = "https://www.googleapis.com/auth/firebase.messaging";
let googleAuth: GoogleAuth | null = null;

function encryptionKey(): Buffer {
  const raw = config.FCM_TOKEN_ENCRYPTION_KEY;
  if (!raw) throw new Error("FCM_TOKEN_ENCRYPTION_NOT_CONFIGURED");
  const key = Buffer.from(raw, "base64");
  if (key.length !== 32) throw new Error("FCM_TOKEN_ENCRYPTION_KEY_MUST_BE_32_BYTES_BASE64");
  return key;
}

export function hashPushToken(token: string): string {
  return createHash("sha256").update(token).digest("hex");
}

export function encryptPushToken(token: string): string {
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", encryptionKey(), iv);
  const encrypted = Buffer.concat([cipher.update(token, "utf8"), cipher.final()]);
  return [iv.toString("base64"), cipher.getAuthTag().toString("base64"), encrypted.toString("base64")].join(".");
}

function decryptPushToken(value: string): string {
  const [iv, tag, ciphertext] = value.split(".");
  if (!iv || !tag || !ciphertext) throw new Error("INVALID_ENCRYPTED_FCM_TOKEN");
  const decipher = createDecipheriv("aes-256-gcm", encryptionKey(), Buffer.from(iv, "base64"));
  decipher.setAuthTag(Buffer.from(tag, "base64"));
  return Buffer.concat([decipher.update(Buffer.from(ciphertext, "base64")), decipher.final()]).toString("utf8");
}

function authClient(): GoogleAuth {
  if (!config.FIREBASE_SERVICE_ACCOUNT_JSON) throw new Error("FCM_SENDER_NOT_CONFIGURED");
  if (!googleAuth) {
    const credentials = JSON.parse(config.FIREBASE_SERVICE_ACCOUNT_JSON);
    googleAuth = new GoogleAuth({ credentials, scopes: [messagingScope] });
  }
  return googleAuth;
}

export async function sendCallInvitePush(userId: string, inviteId: string): Promise<void> {
  if (!config.FIREBASE_PROJECT_ID || !config.FIREBASE_SERVICE_ACCOUNT_JSON) {
    throw new Error("FCM_SENDER_NOT_CONFIGURED");
  }
  const devices = await prisma.pushDeviceToken.findMany({
    where: { userId, platform: "ANDROID" },
    select: { id: true, encryptedToken: true }
  });
  if (!devices.length) return;
  const client = await authClient().getClient();
  const access = await client.getAccessToken();
  const accessToken = typeof access === "string" ? access : access.token;
  if (!accessToken) throw new Error("FCM_ACCESS_TOKEN_UNAVAILABLE");

  await Promise.all(devices.map(async device => {
    const token = decryptPushToken(device.encryptedToken);
    const response = await fetch(
      `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(config.FIREBASE_PROJECT_ID!)}/messages:send`,
      {
        method: "POST",
        headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          message: {
            token,
            notification: { title: "Joyo", body: "Gelen sesli arama" },
            data: { type: "DIRECT_CALL_INVITE", inviteId },
            android: { priority: "HIGH", ttl: "45s", notification: { channel_id: "joyo_call_invites", visibility: "PRIVATE" } }
          }
        })
      }
    );
    if (response.ok) return;
    const body = await response.text();
    if (response.status === 404 || body.includes("UNREGISTERED")) {
      await prisma.pushDeviceToken.deleteMany({ where: { id: device.id } });
      return;
    }
    throw new Error(`FCM_SEND_FAILED_${response.status}`);
  }));
}
