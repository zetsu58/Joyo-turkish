import { z } from "zod";
import { validateIntegrationEnvironment } from "./integration-config-validation.js";
const schema = z.object({
  NODE_ENV: z.enum(["development","test","production"]).default("development"),
  PORT: z.coerce.number().int().positive().default(8080),
  TRUST_PROXY_HOPS: z.coerce.number().int().min(0).max(10).default(0),
  HOST: z.string().default("0.0.0.0"),
  DATABASE_URL: z.string().min(1),
  JWT_ACCESS_SECRET: z.string().min(32),
  ACCESS_TOKEN_TTL_SECONDS: z.coerce.number().int().positive().default(900),
  REFRESH_TOKEN_TTL_DAYS: z.coerce.number().int().positive().default(30),
  APP_ORIGINS: z.string().default(""),
  GOOGLE_WEB_CLIENT_ID: z.string().optional(),
  RESEND_API_KEY: z.string().optional(),
  EMAIL_FROM: z.string().default("Joyo <no-reply@example.com>"),
  REDIS_URL: z.preprocess(value => value === "" ? undefined : value, z.string().url().optional()),
  LIVEKIT_URL: z.preprocess(value => value === "" ? undefined : value, z.string().url().optional()),
  LIVEKIT_API_KEY: z.preprocess(value => value === "" ? undefined : value, z.string().min(1).optional()),
  LIVEKIT_API_SECRET: z.preprocess(value => value === "" ? undefined : value, z.string().min(32).optional()),
  FIREBASE_PROJECT_ID: z.preprocess(value => value === "" ? undefined : value, z.string().min(1).optional()),
  FIREBASE_SERVICE_ACCOUNT_JSON: z.preprocess(value => value === "" ? undefined : value, z.string().min(2).optional()),
  FCM_TOKEN_ENCRYPTION_KEY: z.preprocess(value => value === "" ? undefined : value, z.string().optional())
});
const result = schema.safeParse(process.env);
if (!result.success) throw new Error("Invalid environment configuration: " + result.error.issues.map(i => i.path.join(".")).join(", "));
if ([result.data.LIVEKIT_URL, result.data.LIVEKIT_API_KEY, result.data.LIVEKIT_API_SECRET].some(Boolean) && ![result.data.LIVEKIT_URL, result.data.LIVEKIT_API_KEY, result.data.LIVEKIT_API_SECRET].every(Boolean)) {
  throw new Error("LIVEKIT_URL, LIVEKIT_API_KEY and LIVEKIT_API_SECRET must be configured together");
}
export type FcmEnvironment = {
  FIREBASE_PROJECT_ID?: string;
  FIREBASE_SERVICE_ACCOUNT_JSON?: string;
  FCM_TOKEN_ENCRYPTION_KEY?: string;
};

export function validateFcmEnvironment(settings: FcmEnvironment): void {
  const values = [settings.FIREBASE_PROJECT_ID, settings.FIREBASE_SERVICE_ACCOUNT_JSON, settings.FCM_TOKEN_ENCRYPTION_KEY];
  if (values.some(Boolean) && !values.every(Boolean)) {
    throw new Error("FIREBASE_PROJECT_ID, FIREBASE_SERVICE_ACCOUNT_JSON and FCM_TOKEN_ENCRYPTION_KEY must be configured together");
  }
  if (settings.FCM_TOKEN_ENCRYPTION_KEY) {
    const key = Buffer.from(settings.FCM_TOKEN_ENCRYPTION_KEY, "base64");
    if (key.length !== 32 || key.toString("base64").replace(/=+$/, "") !== settings.FCM_TOKEN_ENCRYPTION_KEY.replace(/=+$/, "")) {
      throw new Error("FCM_TOKEN_ENCRYPTION_KEY must be a valid base64-encoded 32-byte key");
    }
  }
  if (settings.FIREBASE_SERVICE_ACCOUNT_JSON) {
    let credentials: unknown;
    try { credentials = JSON.parse(settings.FIREBASE_SERVICE_ACCOUNT_JSON); }
    catch { throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON must contain valid JSON"); }
    if (!credentials || typeof credentials !== "object" || Array.isArray(credentials)) {
      throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON must contain a service-account object");
    }
    const account = credentials as { type?: unknown; project_id?: unknown; client_email?: unknown; private_key?: unknown };
    if (account.type !== "service_account" || typeof account.client_email !== "string" ||
        !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(account.client_email) ||
        typeof account.private_key !== "string" || !account.private_key.includes("BEGIN PRIVATE KEY") ||
        account.project_id !== settings.FIREBASE_PROJECT_ID) {
      throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON must be a matching service account with client_email and private_key");
    }
  }
}

validateFcmEnvironment(result.data);
validateIntegrationEnvironment(process.env);
export const config = { ...result.data, origins: result.data.APP_ORIGINS.split(",").map(v => v.trim()).filter(Boolean) };
