import "dotenv/config";
import Fastify from "fastify";
import cors from "@fastify/cors";
import helmet from "@fastify/helmet";
import rateLimit from "@fastify/rate-limit";
import Redis from "ioredis";
import { SignJWT, jwtVerify } from "jose";
import { randomBytes, createHash } from "node:crypto";
import argon2 from "argon2";
import { OAuth2Client } from "google-auth-library";
import { z } from "zod";
import { Prisma } from "@prisma/client";
import { config } from "./config.js";
import { lockPushDevice } from "./push-device-lock.js";
import { prisma } from "./db.js";
import { sendVerificationEmail, sendPasswordResetEmail } from "./email.js";
import { registerVoiceRoutes } from "./voice.js";
import { registerSocialRoutes } from "./social.js";
import { registerDiscoveryRoutes } from "./discovery.js";
import { registerAgencyRoutes } from "./agency.js";
import { registerWalletRoutes } from "./wallet.js";
import { registerMediaRoutes } from "./media.js";
import { registerProgressionRoutes } from "./progression.js";
import { registerPrivacyRoutes } from "./privacy.js";
import { registerPublisherQuotaRoutes } from "./publisher-quota-routes.js";
import { registerLiveKitWebhookRoutes } from "./livekit-webhook.js";
import { getReadiness } from "./health.js";
import { isSixDigitCode, normalizeAuthEmail, canLinkGoogleIdentity, requiresGoogleLinkReverification, canChangeBirthDate } from "./auth-validation.js";

const app = Fastify({
  logger: { level: config.NODE_ENV === "production" ? "info" : "debug", redact: ["req.headers.authorization","req.body.password","req.body.idToken","req.body.refreshToken","req.body.token"] },
  bodyLimit: 1_048_576,
  trustProxy: config.TRUST_PROXY_HOPS > 0 ? config.TRUST_PROXY_HOPS : false
});
const accessKey = new TextEncoder().encode(config.JWT_ACCESS_SECRET);
let purgeTimer: NodeJS.Timeout | undefined;
const redisClient = config.REDIS_URL
  ? new Redis(config.REDIS_URL, {
      connectTimeout: 10_000,
      maxRetriesPerRequest: 1,
      enableOfflineQueue: false
    })
  : undefined;
const hash = (v: string) => createHash("sha256").update(v).digest("hex");
const deviceFingerprint = (deviceId: string) => hash(config.JWT_ACCESS_SECRET + ":joyo-device:" + deviceId);
async function isDeviceBanned(deviceId: string) {
  const record = await prisma.deviceBan.findUnique({ where: { deviceIdHash: deviceFingerprint(deviceId) } });
  return Boolean(record && (!record.expiresAt || record.expiresAt > new Date()));
}
async function recordBannedDevice(deviceId: string, reason: string) {
  await prisma.deviceBan.upsert({
    where: { deviceIdHash: deviceFingerprint(deviceId) },
    create: { deviceIdHash: deviceFingerprint(deviceId), reason: reason.slice(0, 300) },
    update: { reason: reason.slice(0, 300), expiresAt: null }
  });
}
const code = () => String(randomBytes(4).readUInt32BE(0) % 1_000_000).padStart(6,"0");
const adult = (date: Date) => { const d = new Date(); d.setFullYear(d.getFullYear()-18); return date <= d; };
async function accessToken(userId: string, sessionId: string) {
  return new SignJWT({ typ:"access", sid:sessionId }).setProtectedHeader({alg:"HS256"}).setSubject(userId).setIssuedAt().setExpirationTime(`${config.ACCESS_TOKEN_TTL_SECONDS}s`).sign(accessKey);
}
async function session(userId: string, deviceId: string) {
  await prisma.refreshSession.updateMany({ where: { userId, revokedAt: null }, data: { revokedAt: new Date() } });
  const token = randomBytes(48).toString("base64url");
  const refreshSession = await prisma.refreshSession.create({data:{userId,deviceId,tokenHash:hash(token),expiresAt:new Date(Date.now()+config.REFRESH_TOKEN_TTL_DAYS*86_400_000)}});
  return {userId,accessToken:await accessToken(userId,refreshSession.id),refreshToken:token,accessExpiresAtMillis:Date.now()+config.ACCESS_TOKEN_TTL_SECONDS*1000};
}
async function complete(userId: string) {
  const p=await prisma.profile.findUnique({where:{userId}});
  return Boolean(p?.username && p.country && p.city);
}
const register=z.object({email:z.string().trim().email().max(320),password:z.string().min(10).max(128),birthDateIso:z.string().date(),kvkkAccepted:z.literal(true),deviceId:z.string().min(8).max(128)});
const login=z.object({email:z.string().trim().email().max(320),password:z.string().min(1).max(128),deviceId:z.string().min(8).max(128)});
const device=z.string().min(8).max(128);

await app.register(helmet,{contentSecurityPolicy:false});
await app.register(cors,{origin:config.origins.length?config.origins:config.NODE_ENV!=="production",credentials:true});
if (redisClient) {
  // Do not silently fall back to per-process counters when Redis is configured.
  await redisClient.ping();
} else if (config.NODE_ENV === "production") {
  app.log.warn("REDIS_URL is not configured; rate limiting is process-local and this API must not be horizontally scaled.");
}
await app.register(rateLimit, {
  max: 120,
  timeWindow: "1 minute",
  ...(redisClient ? { redis: redisClient, nameSpace: "joyo-rate-limit:" } : {})
});
if (redisClient) {
  app.addHook("onClose", async () => {
    await redisClient.quit();
  });
}
await registerVoiceRoutes(app);
await registerSocialRoutes(app);
await registerDiscoveryRoutes(app);
await registerAgencyRoutes(app);
await registerWalletRoutes(app, authenticatedUser);
await registerMediaRoutes(app, authenticatedUser);
await registerProgressionRoutes(app, authenticatedUser);
await registerPrivacyRoutes(app, authenticatedUser);
await registerPublisherQuotaRoutes(app, authenticatedUser);
await registerLiveKitWebhookRoutes(app);

const readinessHandler = async (_req: unknown, reply: any) => {
  const result = await getReadiness({
    database: () => prisma.$queryRaw`SELECT 1`,
    ...(redisClient ? { redis: () => redisClient.ping() } : {})
  });
  reply.header("Cache-Control", "no-store");
  return reply.code(result.ready ? 200 : 503).send({
    status: result.ready ? "ok" : "degraded",
    checks: result.checks,
    timestamp: new Date().toISOString()
  });
};
app.get("/health/live", { config: { rateLimit: false } }, async (_req, reply) => {
  reply.header("Cache-Control", "no-store");
  return { status: "ok" };
});
app.get("/health/ready", { config: { rateLimit: false } }, readinessHandler);
app.get("/health", { config: { rateLimit: false } }, readinessHandler);

app.post("/api/v1/auth/register", { config: { rateLimit: { max: 5, timeWindow: "15 minutes" } } }, async(req,reply)=>{
  const parsed=register.safeParse(req.body);
  if(!parsed.success) return reply.code(400).send({error:"INVALID_INPUT",details:parsed.error.flatten()});
  const b=parsed.data, birth=new Date(`${b.birthDateIso}T00:00:00.000Z`), email=normalizeAuthEmail(b.email);
  if (await isDeviceBanned(b.deviceId)) return reply.code(403).send({ error: "DEVICE_BANNED" });
  if(!adult(birth)) return reply.code(403).send({error:"AGE_RESTRICTED",message:"Joyo yalnızca 18 yaş ve üzeri kullanıcılar içindir."});
  try {
    const user=await prisma.user.create({data:{email,passwordHash:await argon2.hash(b.password,{type:argon2.argon2id}),birthDate:birth,kvkkAcceptedAt:new Date(),profile:{create:{country:"TR"}}}});
    const verifyCode=code();
    await prisma.verificationCode.create({data:{userId:user.id,purpose:"EMAIL_VERIFY",codeHash:hash(verifyCode),expiresAt:new Date(Date.now()+600_000)}});
    try { await sendVerificationEmail(email,verifyCode); }
    catch(e) { await prisma.user.delete({where:{id:user.id}}); req.log.error(e); return reply.code(502).send({error:"EMAIL_DELIVERY_FAILED"}); }
    return reply.code(201).send({...await session(user.id,b.deviceId),emailVerified:false,profileComplete:false});
  } catch(e) {
    if(e instanceof Prisma.PrismaClientKnownRequestError && e.code==="P2002") return reply.code(409).send({error:"EMAIL_IN_USE"});
    throw e;
  }
});

app.post("/api/v1/auth/login", { config: { rateLimit: { max: 10, timeWindow: "15 minutes" } } }, async(req,reply)=>{
  const p=login.safeParse(req.body); if(!p.success) return reply.code(400).send({error:"INVALID_INPUT"});
  const b=p.data;
  if (await isDeviceBanned(b.deviceId)) return reply.code(403).send({ error: "DEVICE_BANNED" });
  let u=await prisma.user.findUnique({where:{email:normalizeAuthEmail(p.data.email)}});
  if(!u?.passwordHash || !(await argon2.verify(u.passwordHash,b.password))) return reply.code(401).send({error:"INVALID_CREDENTIALS"});
  if(u.status==="BANNED") {
    await recordBannedDevice(b.deviceId, "Cihazla ilişkili hesap kalıcı olarak yasaklandı");
    return reply.code(403).send({error:"ACCOUNT_UNAVAILABLE"});
  }
  const deletionExpired = u.status==="PENDING_DELETION" && (!u.deletionRequestedAt || u.deletionRequestedAt.getTime() <= Date.now() - 30*24*60*60*1000);
  if(deletionExpired) return reply.code(403).send({error:"ACCOUNT_UNAVAILABLE"});
  if(u.status==="FROZEN" || u.status==="PENDING_DELETION") u=await prisma.user.update({where:{id:u.id},data:{status:"ACTIVE",deletionRequestedAt:null,lastSeenAt:new Date()}});
  else await prisma.user.update({where:{id:u.id},data:{lastSeenAt:new Date()}});
  return {...await session(u.id,b.deviceId),emailVerified:Boolean(u.emailVerifiedAt),profileComplete:await complete(u.id)};
});

app.post("/api/v1/auth/google", { config: { rateLimit: { max: 10, timeWindow: "15 minutes" } } }, async(req,reply)=>{
  const p=z.object({idToken:z.string().min(20).max(8192),birthDateIso:z.string().date().optional(),kvkkAccepted:z.boolean().default(false),deviceId:device}).safeParse(req.body);
  if(!p.success) return reply.code(400).send({error:"INVALID_INPUT"});
  if (await isDeviceBanned(p.data.deviceId)) return reply.code(403).send({ error: "DEVICE_BANNED" });
  if(!config.GOOGLE_WEB_CLIENT_ID) return reply.code(503).send({error:"GOOGLE_SIGN_IN_NOT_CONFIGURED"});
  let claims;
  try { const ticket=await new OAuth2Client(config.GOOGLE_WEB_CLIENT_ID).verifyIdToken({idToken:p.data.idToken,audience:config.GOOGLE_WEB_CLIENT_ID}); claims=ticket.getPayload(); }
  catch { return reply.code(401).send({error:"INVALID_GOOGLE_TOKEN"}); }
  if(typeof claims?.sub !== "string" || !/^[A-Za-z0-9_-]{1,255}$/.test(claims.sub) || typeof claims.email !== "string" || claims.email.length > 320 || claims.email_verified !== true) return reply.code(401).send({error:"UNVERIFIED_GOOGLE_ACCOUNT"});
  const normalizedGoogleEmail = normalizeAuthEmail(claims.email);
  const [userBySubject, userByEmail] = await Promise.all([
    prisma.user.findUnique({ where: { googleSubject: claims.sub } }),
    prisma.user.findUnique({ where: { email: normalizedGoogleEmail } })
  ]);
  if (userBySubject && userByEmail && userBySubject.id !== userByEmail.id) {
    return reply.code(409).send({ error: "GOOGLE_ACCOUNT_LINK_CONFLICT" });
  }
  if (userByEmail && !canLinkGoogleIdentity(userByEmail.googleSubject, claims.sub)) {
    return reply.code(409).send({ error: "GOOGLE_ACCOUNT_LINK_CONFLICT" });
  }
  let user = userBySubject ?? userByEmail;
  if(!user) {
    if(!p.data.birthDateIso || !p.data.kvkkAccepted) return reply.code(428).send({error:"GOOGLE_REGISTRATION_DETAILS_REQUIRED"});
    const birth=new Date(`${p.data.birthDateIso}T00:00:00.000Z`);
    if(!adult(birth)) return reply.code(403).send({error:"AGE_RESTRICTED"});
    user=await prisma.user.create({data:{email:normalizeAuthEmail(claims.email),googleSubject:claims.sub,birthDate:birth,kvkkAcceptedAt:new Date(),emailVerifiedAt:new Date(),profile:{create:{country:"TR"}}}});
  } else if(!user.googleSubject) {
    const mustReconfirm = requiresGoogleLinkReverification(user.emailVerifiedAt);
    if (mustReconfirm && (!p.data.birthDateIso || !p.data.kvkkAccepted)) {
      return reply.code(428).send({ error: "GOOGLE_LINK_REGISTRATION_DETAILS_REQUIRED" });
    }
    const birth = mustReconfirm ? new Date(p.data.birthDateIso + "T00:00:00.000Z") : user.birthDate;
    if (!adult(birth)) return reply.code(403).send({ error: "AGE_RESTRICTED" });
    user = await prisma.$transaction(async tx => {
      const linked = await tx.user.update({
        where: { id: user!.id, googleSubject: null },
        data: {
          googleSubject: claims!.sub,
          emailVerifiedAt: user!.emailVerifiedAt ?? new Date(),
          ...(mustReconfirm ? { passwordHash: null, birthDate: birth, kvkkAcceptedAt: new Date() } : {})
        }
      });
      if (mustReconfirm) {
        await tx.refreshSession.updateMany({
          where: { userId: linked.id, revokedAt: null },
          data: { revokedAt: new Date() }
        });
      }
      return linked;
    });
  }
  if(user.status==="BANNED") {
    await recordBannedDevice(p.data.deviceId, "Cihazla ilişkili hesap kalıcı olarak yasaklandı");
    return reply.code(403).send({error:"ACCOUNT_UNAVAILABLE"});
  }
  const deletionExpired = user.status==="PENDING_DELETION" && (!user.deletionRequestedAt || user.deletionRequestedAt.getTime() <= Date.now() - 30*24*60*60*1000);
  if(deletionExpired) return reply.code(403).send({error:"ACCOUNT_UNAVAILABLE"});
  if(user.status==="FROZEN" || user.status==="PENDING_DELETION") user=await prisma.user.update({where:{id:user.id},data:{status:"ACTIVE",deletionRequestedAt:null,lastSeenAt:new Date()}});
  return {...await session(user.id,p.data.deviceId),emailVerified:Boolean(user.emailVerifiedAt),profileComplete:await complete(user.id)};
});

app.post("/api/v1/auth/refresh", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async(req,reply)=>{
  const p=z.object({refreshToken:z.string().min(40),deviceId:device}).safeParse(req.body);
  if(!p.success) return reply.code(400).send({error:"INVALID_INPUT"});
  if (await isDeviceBanned(p.data.deviceId)) return reply.code(403).send({ error: "DEVICE_BANNED" });
  const old=await prisma.refreshSession.findUnique({where:{tokenHash:hash(p.data.refreshToken)}});
  if(!old || old.deviceId!==p.data.deviceId || old.revokedAt || old.expiresAt<=new Date()) return reply.code(401).send({error:"INVALID_REFRESH_TOKEN"});
  const user=await prisma.user.findUnique({where:{id:old.userId}});
  if(!user || user.status!=="ACTIVE") return reply.code(403).send({error:"ACCOUNT_UNAVAILABLE"});
  const revoked=await prisma.refreshSession.updateMany({where:{id:old.id,revokedAt:null,expiresAt:{gt:new Date()}},data:{revokedAt:new Date()}});
  if(revoked.count!==1) return reply.code(401).send({error:"REFRESH_TOKEN_ALREADY_USED"});
  return {...await session(user.id,p.data.deviceId),emailVerified:Boolean(user.emailVerifiedAt),profileComplete:await complete(user.id)};
});

app.post("/api/v1/auth/verify-email", { config: { rateLimit: { max: 8, timeWindow: "15 minutes" } } }, async(req,reply)=>{
  const p=z.object({email:z.string().trim().email().max(320),code:z.string().regex(/^[0-9]{6}$/)}).safeParse(req.body);
  if(!p.success) return reply.code(400).send({error:"INVALID_INPUT"});
  const u=await prisma.user.findUnique({where:{email:normalizeAuthEmail(p.data.email)}});
  if(!u || !isSixDigitCode(p.data.code)) return reply.code(400).send({error:"INVALID_OR_EXPIRED_CODE"});
  const now=new Date();
  const record=await prisma.verificationCode.findFirst({where:{userId:u.id,purpose:"EMAIL_VERIFY",consumedAt:null,expiresAt:{gt:now},attempts:{lt:5}},orderBy:{createdAt:"desc"}});
  if(!record || record.codeHash!==hash(p.data.code)){
    if(record) await prisma.verificationCode.updateMany({where:{id:record.id,consumedAt:null,expiresAt:{gt:now},attempts:{lt:5}},data:{attempts:{increment:1}}});
    return reply.code(400).send({error:"INVALID_OR_EXPIRED_CODE"});
  }
  const claimed=await prisma.$transaction(async tx=>{
    const result=await tx.verificationCode.updateMany({where:{id:record.id,purpose:"EMAIL_VERIFY",codeHash:hash(p.data.code),consumedAt:null,expiresAt:{gt:now},attempts:{lt:5}},data:{consumedAt:now}});
    if(result.count!==1) return false;
    await tx.user.update({where:{id:u.id},data:{emailVerifiedAt:now}});
    return true;
  });
  if(!claimed) return reply.code(400).send({error:"INVALID_OR_EXPIRED_CODE"});
  return {verified:true};
});

app.post("/api/v1/auth/password-reset/request", { config: { rateLimit: { max: 5, timeWindow: "15 minutes" } } }, async (req, reply) => {
  const p = z.object({ email: z.string().trim().email().max(320) }).safeParse(req.body);
  if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
  const user = await prisma.user.findUnique({ where: { email: normalizeAuthEmail(p.data.email) } });
  if (user && user.status === "ACTIVE") {
    const resetCode = code();
    const now = new Date();
    await prisma.$transaction(async tx => {
      await tx.verificationCode.updateMany({ where: { userId: user.id, purpose: "PASSWORD_RESET", consumedAt: null }, data: { consumedAt: now } });
      await tx.verificationCode.create({ data: { userId: user.id, purpose: "PASSWORD_RESET", codeHash: hash(resetCode), expiresAt: new Date(now.getTime() + 600_000) } });
    });
    try { await sendPasswordResetEmail(user.email, resetCode); }
    catch (error) { req.log.error(error, "password reset email failed"); }
  }
  return { accepted: true };
});

app.post("/api/v1/auth/password-reset/confirm", { config: { rateLimit: { max: 8, timeWindow: "15 minutes" } } }, async (req, reply) => {
  const p = z.object({ email: z.string().trim().email().max(320), code: z.string().regex(/^[0-9]{6}$/), newPassword: z.string().min(10).max(128) }).safeParse(req.body);
  if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
  const user = await prisma.user.findUnique({ where: { email: normalizeAuthEmail(p.data.email) } });
  if (!user || user.status !== "ACTIVE" || !isSixDigitCode(p.data.code)) return reply.code(400).send({ error: "INVALID_OR_EXPIRED_CODE" });
  const now = new Date();
  const record = await prisma.verificationCode.findFirst({ where: { userId: user.id, purpose: "PASSWORD_RESET", consumedAt: null, expiresAt: { gt: now }, attempts: { lt: 5 } }, orderBy: { createdAt: "desc" } });
  if (!record || record.codeHash !== hash(p.data.code)) {
    if (record) await prisma.verificationCode.updateMany({ where: { id: record.id, consumedAt: null, expiresAt: { gt: now }, attempts: { lt: 5 } }, data: { attempts: { increment: 1 } } });
    return reply.code(400).send({ error: "INVALID_OR_EXPIRED_CODE" });
  }
  const passwordHash = await argon2.hash(p.data.newPassword, { type: argon2.argon2id });
  const reset = await prisma.$transaction(async tx => {
    const claimed = await tx.verificationCode.updateMany({ where: { id: record.id, purpose: "PASSWORD_RESET", codeHash: hash(p.data.code), consumedAt: null, expiresAt: { gt: now }, attempts: { lt: 5 } }, data: { consumedAt: now } });
    if (claimed.count !== 1) return false;
    await tx.user.update({ where: { id: user.id }, data: { passwordHash } });
    await tx.refreshSession.updateMany({ where: { userId: user.id, revokedAt: null }, data: { revokedAt: now } });
    return true;
  });
  if (!reset) return reply.code(400).send({ error: "INVALID_OR_EXPIRED_CODE" });
  return { reset: true };
});

async function authenticatedUser(req: any, reply: any, allowUnverified = false): Promise<string | null> {
  const header=req.headers.authorization;
  if(typeof header!=="string" || !header.startsWith("Bearer ")) {
    reply.code(401).send({error:"UNAUTHORIZED"}); return null;
  }
  try {
    const verified=await jwtVerify(header.slice(7),accessKey);
    if(verified.payload.typ!=="access" || typeof verified.payload.sub!=="string" || typeof verified.payload.sid!=="string") throw new Error("bad token");
    const [user,activeSession]=await Promise.all([
      prisma.user.findUnique({where:{id:verified.payload.sub},select:{status:true,emailVerifiedAt:true}}),
      prisma.refreshSession.findFirst({where:{id:verified.payload.sid,userId:verified.payload.sub,revokedAt:null,expiresAt:{gt:new Date()}}})
    ]);
    if(!user || !activeSession || user.status!=="ACTIVE") {
      reply.code(403).send({error:"ACCOUNT_UNAVAILABLE"});
      return null;
    }
    if (await isDeviceBanned(activeSession.deviceId)) {
      reply.code(403).send({ error: "DEVICE_BANNED" });
      return null;
    }
    if (!allowUnverified && !user.emailVerifiedAt) {
      reply.code(403).send({error:"EMAIL_NOT_VERIFIED"});
      return null;
    }
    return verified.payload.sub;
  } catch {
    reply.code(401).send({error:"INVALID_ACCESS_TOKEN"}); return null;
  }
}



app.post("/api/v1/auth/resend-verification", { config: { rateLimit: { max: 3, timeWindow: "15 minutes" } } }, async (req, reply) => {
  const userId = await authenticatedUser(req, reply, true); if (!userId) return;
  const user = await prisma.user.findUnique({ where: { id: userId } });
  if (!user) return reply.code(404).send({ error: "USER_NOT_FOUND" });
  if (user.emailVerifiedAt) return { sent: true };
  const verifyCode = code();
  const now = new Date();
  await prisma.$transaction(async tx => {
    await tx.verificationCode.updateMany({ where: { userId, purpose: "EMAIL_VERIFY", consumedAt: null }, data: { consumedAt: now } });
    await tx.verificationCode.create({ data: { userId, purpose: "EMAIL_VERIFY", codeHash: hash(verifyCode), expiresAt: new Date(now.getTime() + 600_000) } });
  });
  try { await sendVerificationEmail(user.email, verifyCode); }
  catch (error) { req.log.error(error, "verification email failed"); return reply.code(502).send({ error: "EMAIL_DELIVERY_FAILED" }); }
  return { sent: true };
});

app.post("/api/v1/auth/logout", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
  const p = z.object({ refreshToken: z.string().min(40), deviceId: device }).safeParse(req.body);
  if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
  await prisma.$transaction(async tx => {
    const session = await tx.refreshSession.findFirst({
      where: { tokenHash: hash(p.data.refreshToken), deviceId: p.data.deviceId, revokedAt: null },
      select: { userId: true }
    });
    if (!session) return;
    // Match the registration lock so a late token refresh cannot recreate a logged-out device.
    await lockPushDevice(tx, session.userId, p.data.deviceId);
    const currentSession = await tx.refreshSession.findFirst({
      where: { tokenHash: hash(p.data.refreshToken), userId: session.userId, deviceId: p.data.deviceId, revokedAt: null },
      select: { id: true }
    });
    if (!currentSession) return;
    await tx.refreshSession.update({ where: { id: currentSession.id }, data: { revokedAt: new Date() } });
    await tx.pushDeviceToken.deleteMany({ where: { userId: session.userId, deviceId: p.data.deviceId } });
  });
  return reply.code(204).send();
});


app.get("/api/v1/profiles/:userId", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (req, reply) => {
  // Profile data is account-scoped and must never be cached by browsers, proxies or CDNs.
  reply.header("Cache-Control", "private, no-store, max-age=0");
  reply.header("Pragma", "no-cache");
  reply.header("Expires", "0");
  reply.header("Vary", "Authorization");

  const viewerId = await authenticatedUser(req, reply);
  if (!viewerId) return;
  const params = z.object({ userId: z.string().uuid() }).safeParse(req.params);
  if (!params.success) return reply.code(400).send({ error: "INVALID_PROFILE_ID" });

  const target = await prisma.user.findUnique({
    where: { id: params.data.userId, status: "ACTIVE" },
    select: {
      id: true,
      birthDate: true,
      profile: {
        select: {
          username: true, city: true, country: true, bio: true,
          avatarAssetId: true, anonymousEverywhere: true, protectProfile: true,
          hideAge: true, hideCharmLevel: true, hidePublisherBadge: true
        }
      }
    }
  });
  if (!target?.profile) return reply.code(404).send({ error: "PROFILE_NOT_FOUND" });
  if (target.id !== viewerId) {
    const blocked = await prisma.userBlock.findFirst({
      where: { OR: [{ blockerId: viewerId, blockedId: target.id }, { blockerId: target.id, blockedId: viewerId }] },
      select: { id: true }
    });
    if (blocked) return reply.code(404).send({ error: "PROFILE_NOT_FOUND" });
  }
  if (target.id !== viewerId && target.profile.protectProfile) {
    return reply.code(403).send({ error: "PROFILE_PROTECTED" });
  }

  const profile = target.profile;
  let age: number | null = null;
  if (!profile.hideAge) {
    const today = new Date();
    age = today.getUTCFullYear() - target.birthDate.getUTCFullYear();
    const beforeBirthday = today.getUTCMonth() < target.birthDate.getUTCMonth()
      || (today.getUTCMonth() === target.birthDate.getUTCMonth() && today.getUTCDate() < target.birthDate.getUTCDate());
    if (beforeBirthday) age -= 1;
    if (age < 18) age = null;
  }

  // Intentionally excludes target account ID, email, birth date and raw privacy flags.
  return {
    displayName: profile.anonymousEverywhere ? "Gizli Kişi" : (profile.username ?? "JOYO üyesi"),
    city: profile.city,
    country: profile.country,
    bio: profile.bio,
    avatarAssetId: profile.avatarAssetId,
    age,
    charmLevelVisible: !profile.hideCharmLevel,
    publisherBadgeVisible: !profile.hidePublisherBadge
  };
});
app.get("/api/v1/users/me",async(req,reply)=>{
  const userId=await authenticatedUser(req,reply,true); if(!userId) return;
  const user=await prisma.user.findUnique({where:{id:userId},include:{profile:true}});
  if(!user) return reply.code(404).send({error:"USER_NOT_FOUND"});
  const profile=user.profile;
  return {
    id:user.id,email:user.email,username:profile?.username??null,
    birthDateIso:user.birthDate.toISOString().slice(0,10),
    gender:profile?.gender??"UNSPECIFIED",country:profile?.country??"TR",
    city:profile?.city??"",bio:profile?.bio??"",avatarUrl:profile?.avatarUrl??null,
    avatarAssetId:profile?.avatarAssetId??null,
    emailVerified:Boolean(user.emailVerifiedAt),phoneVerified:Boolean(profile?.phoneVerified),
    status:user.status,interests:profile?.interests??[]
  };
});

app.put("/api/v1/users/me/profile",async(req,reply)=>{
  const userId=await authenticatedUser(req,reply); if(!userId) return;
  const p=z.object({
    username:z.string().trim().min(3).max(32).regex(/^[a-zA-Z0-9_.]+$/),
    birthDateIso:z.string().date(),
    gender:z.string().min(1).max(24),
    country:z.string().length(2),
    city:z.string().max(80),
    bio:z.string().max(300),
    avatarUrl:z.string().url().nullable(),
    avatarAssetId:z.string().uuid().nullable().optional(),
    interests:z.array(z.string().max(40)).max(30)
  }).safeParse(req.body);
  if(!p.success) return reply.code(400).send({error:"INVALID_INPUT",details:p.error.flatten()});
  const b=p.data, birth=new Date(`${b.birthDateIso}T00:00:00.000Z`);
  const existingUser = await prisma.user.findUnique({ where: { id: userId }, select: { birthDate: true } });
  if (!existingUser) return reply.code(404).send({ error: "USER_NOT_FOUND" });
  if (!canChangeBirthDate(existingUser.birthDate, birth)) return reply.code(409).send({ error: "BIRTH_DATE_IMMUTABLE" });
  if(!adult(birth)) return reply.code(403).send({error:"AGE_RESTRICTED"});
  if (b.avatarAssetId) {
    const asset = await prisma.mediaAsset.findFirst({
      where: { id: b.avatarAssetId, userId, status: "READY", mimeType: { in: ["image/jpeg", "image/png", "image/webp"] } },
      select: { id: true }
    });
    if (!asset) return reply.code(404).send({ error: "MEDIA_NOT_FOUND" });
  }
  try {
    const [user,profile]=await prisma.$transaction([
      prisma.user.update({where:{id:userId},data:{birthDate:birth}}),
      prisma.profile.upsert({where:{userId},create:{userId,username:b.username,gender:b.gender,country:b.country.toUpperCase(),city:b.city,bio:b.bio,avatarUrl:b.avatarUrl,avatarAssetId:b.avatarAssetId??null,interests:b.interests},update:{username:b.username,gender:b.gender,country:b.country.toUpperCase(),city:b.city,bio:b.bio,avatarUrl:b.avatarUrl,avatarAssetId:b.avatarAssetId??null,interests:b.interests}})
    ]);
    return {id:user.id,email:user.email,username:profile.username,birthDateIso:user.birthDate.toISOString().slice(0,10),gender:profile.gender,country:profile.country,city:profile.city,bio:profile.bio,avatarUrl:profile.avatarUrl,avatarAssetId:profile.avatarAssetId,emailVerified:Boolean(user.emailVerifiedAt),phoneVerified:profile.phoneVerified,status:user.status,interests:profile.interests};
  } catch(e) {
    if(e instanceof Prisma.PrismaClientKnownRequestError && e.code==="P2002") return reply.code(409).send({error:"USERNAME_IN_USE"});
    throw e;
  }
});

app.put("/api/v1/users/me/avatar",async(req,reply)=>{
  const userId=await authenticatedUser(req,reply); if(!userId) return;
  const parsed=z.object({assetId:z.string().uuid()}).safeParse(req.body);
  if(!parsed.success) return reply.code(400).send({error:"INVALID_MEDIA_ID"});
  const asset=await prisma.mediaAsset.findFirst({
    where:{id:parsed.data.assetId,userId,status:"READY",mimeType:{in:["image/jpeg","image/png","image/webp"]}},
    select:{id:true}
  });
  if(!asset) return reply.code(404).send({error:"MEDIA_NOT_FOUND"});
  await prisma.profile.upsert({
    where:{userId},
    create:{userId,avatarAssetId:asset.id,avatarUrl:null},
    update:{avatarAssetId:asset.id,avatarUrl:null}
  });
  return {avatarAssetId:asset.id};
});

app.post("/api/v1/users/me/freeze",async(req,reply)=>{
  const userId=await authenticatedUser(req,reply); if(!userId) return;
  const frozenAt = new Date();
  // Freeze and revoke sessions atomically so a partial failure cannot leave
  // an account frozen while its existing access sessions remain usable.
  await prisma.$transaction(async tx => {
    await tx.user.update({where:{id:userId},data:{status:"FROZEN"}});
    await tx.refreshSession.updateMany({where:{userId,revokedAt:null},data:{revokedAt:frozenAt}});
  });
  return reply.code(204).send();
});

app.delete("/api/v1/users/me", async (req, reply) => {
  const userId = await authenticatedUser(req, reply);
  if (!userId) return;

  // Account state and session revocation must commit atomically.
  const requestedAt = new Date();
  await prisma.$transaction(async tx => {
    await tx.user.update({
      where: { id: userId },
      data: { status: "PENDING_DELETION", deletionRequestedAt: requestedAt }
    });
    await tx.refreshSession.updateMany({
      where: { userId, revokedAt: null },
      data: { revokedAt: requestedAt }
    });
  });

  return reply.code(204).send();
});



async function purgeExpiredAccounts() {
  const cutoff = new Date(Date.now() - 30 * 24 * 60 * 60 * 1000);
  try {
    const count = await prisma.$transaction(async tx => {
      const locks = await tx.$queryRaw<Array<{ locked: boolean }>>`SELECT pg_try_advisory_xact_lock(1246644047::bigint) AS locked`;
      if (!locks[0]?.locked) return 0;
      const result = await tx.user.deleteMany({
        where: { status: "PENDING_DELETION", deletionRequestedAt: { lte: cutoff } }
      });
      return result.count;
    });
    if (count > 0) app.log.info({ count }, "expired accounts purged");
  } catch (error) {
    app.log.error({ err: error }, "account purge failed");
  }
}

app.setErrorHandler((error,req,reply)=>{
  req.log.error({err:error},"request failed");
  const status=error.statusCode && error.statusCode>=400?error.statusCode:500;
  return reply.code(status).send({error:status>=500?"INTERNAL_SERVER_ERROR":"REQUEST_FAILED",requestId:req.id});
});
app.addHook("onClose", async () => {
  if (purgeTimer) clearInterval(purgeTimer);
});
app.addHook("onClose", async () => { await prisma.$disconnect(); });
try {
  await app.listen({ host: config.HOST, port: config.PORT });
  // Run retention cleanup only after the HTTP server is accepting traffic.
  void purgeExpiredAccounts();
  purgeTimer = setInterval(() => { void purgeExpiredAccounts(); }, 24 * 60 * 60 * 1000);
  purgeTimer.unref();
} catch (error) {
  app.log.error(error);
  await app.close();
  process.exitCode = 1;
}
let shutdownPromise: Promise<void> | undefined;
const shutdown = (signal: "SIGTERM" | "SIGINT"): Promise<void> => {
  if (shutdownPromise) return shutdownPromise;
  shutdownPromise = (async () => {
    if (purgeTimer) { clearInterval(purgeTimer); purgeTimer = undefined; }
    app.log.info({ signal }, "graceful shutdown started");
    try { await app.close(); }
    catch (error) { app.log.error({ err: error, signal }, "graceful shutdown failed"); process.exitCode = 1; }
  })();
  return shutdownPromise;
};
process.once("SIGTERM", () => { void shutdown("SIGTERM"); });
process.once("SIGINT", () => { void shutdown("SIGINT"); });
