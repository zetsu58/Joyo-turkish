import { jwtVerify } from "jose";
import { z } from "zod";
import type { FastifyInstance } from "fastify";
import { config } from "./config.js";
import { prisma } from "./db.js";
import { createSocialActorRef, readSocialActorRef } from "./social-actor-ref.js";
import { ageBirthDateBounds, calculateAge, canonicalMatchPair } from "./discovery-utils.js";

const accessKey = new TextEncoder().encode(config.JWT_ACCESS_SECRET);
async function authenticatedUser(req: any, reply: any): Promise<string | null> {
  reply.header("Cache-Control", "private, no-store, max-age=0");
  reply.header("Pragma", "no-cache");
  reply.header("Expires", "0");
  reply.header("Vary", "Authorization");
  const header = req.headers.authorization;
  if (typeof header !== "string" || !header.startsWith("Bearer ")) { reply.code(401).send({ error: "UNAUTHORIZED" }); return null; }
  try {
    const verified = await jwtVerify(header.slice(7), accessKey);
    const userId = verified.payload.sub, sessionId = verified.payload.sid;
    if (verified.payload.typ !== "access" || typeof userId !== "string" || typeof sessionId !== "string") throw new Error("Invalid access token");
    const [user, session] = await Promise.all([
      prisma.user.findUnique({ where: { id: userId }, select: { status: true, emailVerifiedAt: true } }),
      prisma.refreshSession.findFirst({ where: { id: sessionId, userId, revokedAt: null, expiresAt: { gt: new Date() } }, select: { id: true } })
    ]);
    if (!user || user.status !== "ACTIVE" || !session) { reply.code(403).send({ error: "ACCOUNT_UNAVAILABLE" }); return null; }
    if (!user.emailVerifiedAt) { reply.code(403).send({ error: "EMAIL_NOT_VERIFIED" }); return null; }
    return userId;
  } catch { reply.code(401).send({ error: "INVALID_ACCESS_TOKEN" }); return null; }
}

export async function registerDiscoveryRoutes(app: FastifyInstance) {
  app.get("/api/v1/discover", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const viewerId = await authenticatedUser(req, reply); if (!viewerId) return;
    const query = z.object({
      limit: z.coerce.number().int().min(1).max(30).default(20),
      page: z.coerce.number().int().min(1).max(50).default(1),
      gender: z.string().trim().min(1).max(24).optional(),
      country: z.string().trim().length(2).transform(v => v.toUpperCase()).optional(),
      city: z.string().trim().min(1).max(80).optional(),
      interest: z.string().trim().min(1).max(32).optional(),
      minAge: z.coerce.number().int().min(18).max(99).optional(),
      maxAge: z.coerce.number().int().min(18).max(99).optional()
    }).refine(v => v.minAge === undefined || v.maxAge === undefined || v.minAge <= v.maxAge, { message: "INVALID_AGE_RANGE" }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_DISCOVERY_FILTERS" });
    const q = query.data;
    const [blocks, swipes, matches] = await Promise.all([
      prisma.userBlock.findMany({ where: { OR: [{ blockerId: viewerId }, { blockedId: viewerId }] }, select: { blockerId: true, blockedId: true } }),
      prisma.userSwipe.findMany({ where: { actorId: viewerId }, select: { targetId: true } }),
      prisma.userMatch.findMany({ where: { OR: [{ userAId: viewerId }, { userBId: viewerId }] }, select: { userAId: true, userBId: true } })
    ]);
    const excluded = new Set<string>([viewerId]);
    for (const b of blocks) excluded.add(b.blockerId === viewerId ? b.blockedId : b.blockerId);
    for (const s of swipes) excluded.add(s.targetId);
    for (const m of matches) excluded.add(m.userAId === viewerId ? m.userBId : m.userAId);
    const today = new Date();
    const profiles = await prisma.user.findMany({
      where: {
        id: { notIn: [...excluded] }, status: "ACTIVE", emailVerifiedAt: { not: null },
        birthDate: ageBirthDateBounds(Math.max(18, q.minAge ?? 18), q.maxAge, today),
        profile: { is: {
          protectProfile: false,
          ...(q.gender ? { gender: q.gender } : {}),
          ...(q.country ? { country: q.country } : {}),
          ...(q.city ? { city: { contains: q.city, mode: "insensitive" as const } } : {}),
          ...(q.interest ? { interests: { has: q.interest } } : {})
        } }
      },
      include: { profile: true }, orderBy: [{ lastSeenAt: "desc" }, { createdAt: "desc" }],
      skip: (q.page - 1) * q.limit, take: q.limit
    });
    return { users: profiles.map(user => ({
      actorRef: createSocialActorRef(user.id, viewerId),
      username: user.profile?.anonymousEverywhere ? "Gizli Kişi" : (user.profile?.username ?? null),
      bio: user.profile?.bio ?? "", gender: user.profile?.gender ?? "UNSPECIFIED",
      city: user.profile?.city ?? "", country: user.profile?.country ?? "TR",
      interests: user.profile?.interests ?? [],
      age: user.profile?.hideAge ? null : calculateAge(user.birthDate, today),
      avatarAssetId: user.profile?.avatarAssetId ?? null
    })), page: q.page, limit: q.limit };
  });

  app.post("/api/v1/discover/swipes", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (req, reply) => {
    const viewerId = await authenticatedUser(req, reply); if (!viewerId) return;
    const body = z.object({ actorRef: z.string().min(20).max(2048), action: z.enum(["LIKE", "PASS"]) }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_SWIPE" });
    const targetId = readSocialActorRef(body.data.actorRef, viewerId);
    if (!targetId || targetId === viewerId) return reply.code(400).send({ error: "INVALID_ACTOR_REFERENCE" });
    const target = await prisma.user.findFirst({ where: { id: targetId, status: "ACTIVE", emailVerifiedAt: { not: null }, birthDate: { lte: ageBirthDateBounds(18, undefined).lte }, profile: { is: { protectProfile: false } } }, select: { id: true } });
    if (!target) return reply.code(404).send({ error: "DISCOVERY_USER_NOT_FOUND" });
    const block = await prisma.userBlock.findFirst({ where: { OR: [{ blockerId: viewerId, blockedId: targetId }, { blockerId: targetId, blockedId: viewerId }] }, select: { id: true } });
    if (block) return reply.code(403).send({ error: "USER_BLOCKED" });
    const [userAId, userBId] = canonicalMatchPair(viewerId, targetId);
    const lockKey = "joyo-match:" + userAId + ":" + userBId;
    const result = await prisma.$transaction(async tx => {
      await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${lockKey}, 0))`;
      await tx.userSwipe.upsert({
        where: { actorId_targetId: { actorId: viewerId, targetId } },
        create: { actorId: viewerId, targetId, action: body.data.action },
        update: { action: body.data.action }
      });
      if (body.data.action !== "LIKE") return { matched: false };
      const reciprocal = await tx.userSwipe.findUnique({ where: { actorId_targetId: { actorId: targetId, targetId: viewerId } }, select: { action: true } });
      if (reciprocal?.action !== "LIKE") return { matched: false };
      const match = await tx.userMatch.upsert({
        where: { userAId_userBId: { userAId, userBId } },
        create: { userAId, userBId }, update: {}, select: { matchedAt: true }
      });
      return { matched: true, matchedAt: match.matchedAt.toISOString() };
    });
    return { action: body.data.action, ...result, ...(result.matched ? { actorRef: createSocialActorRef(targetId, viewerId) } : {}) };
  });

  app.get("/api/v1/discover/matches", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const viewerId = await authenticatedUser(req, reply); if (!viewerId) return;
    const rows = await prisma.userMatch.findMany({
      where: { OR: [{ userAId: viewerId }, { userBId: viewerId }] },
      include: { userA: { include: { profile: true } }, userB: { include: { profile: true } } },
      orderBy: { matchedAt: "desc" }, take: 100
    });
    const peers = rows.map(row => row.userAId === viewerId ? row.userB : row.userA);
    const peerIds = peers.map(peer => peer.id);
    const blocks = peerIds.length ? await prisma.userBlock.findMany({ where: { OR: [{ blockerId: viewerId, blockedId: { in: peerIds } }, { blockerId: { in: peerIds }, blockedId: viewerId }] }, select: { blockerId: true, blockedId: true } }) : [];
    const blocked = new Set(blocks.map(b => b.blockerId === viewerId ? b.blockedId : b.blockerId));
    return { matches: rows.filter(row => { const peer = row.userAId === viewerId ? row.userB : row.userA; return !blocked.has(peer.id) && peer.status === "ACTIVE" && Boolean(peer.emailVerifiedAt) && peer.profile !== null && !peer.profile.protectProfile && calculateAge(peer.birthDate) >= 18; }).map(row => {
      const peer = row.userAId === viewerId ? row.userB : row.userA;
      return { actorRef: createSocialActorRef(peer.id, viewerId), username: peer.profile?.anonymousEverywhere ? "Gizli Kişi" : (peer.profile?.username ?? null), age: peer.profile?.hideAge ? null : calculateAge(peer.birthDate), city: peer.profile?.city ?? "", country: peer.profile?.country ?? "TR", avatarAssetId: peer.profile?.avatarAssetId ?? null, matchedAt: row.matchedAt.toISOString() };
    }) };
  });
}
