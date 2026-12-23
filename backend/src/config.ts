import { z } from "zod";
const schema = z.object({
  NODE_ENV: z.enum(["development","test","production"]).default("development"),
  PORT: z.coerce.number().int().positive().default(8080),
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
export const config = { ...result.data, origins: result.data.APP_ORIGINS.split(",").map(v => v.trim()).filter(Boolean) };
