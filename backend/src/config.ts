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
  EMAIL_FROM: z.string().default("Joyo <no-reply@example.com>")
});
const result = schema.safeParse(process.env);
if (!result.success) throw new Error("Invalid environment configuration: " + result.error.issues.map(i => i.path.join(".")).join(", "));
export const config = { ...result.data, origins: result.data.APP_ORIGINS.split(",").map(v => v.trim()).filter(Boolean) };
