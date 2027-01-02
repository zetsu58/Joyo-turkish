import { SignJWT, jwtVerify } from "jose";
import { createHmac } from "node:crypto";
import { z } from "zod";
import type { FastifyInstance } from "fastify";
import { config } from "./config.js";
import { prisma } from "./db.js";
import { createSocialActorRef, readSocialActorRef } from "./social-actor-ref.js";
import { encryptPushToken, hashPushToken, sendCallInvitePush } from "./push.js";
import { lockPushDevice } from "./push-device-lock.js";

const accessKey = new TextEncoder().encode(config.JWT_ACCESS_SECRET);
async function requireVerifiedUser(req: any, reply: any): Promise<string | null> {
  // Social endpoints return account-scoped data; prevent shared/proxy caches from crossing sessions.
  reply.header("Cache-Control", "private, no-store, max-age=0");
  reply.header("Pragma", "no-cache");
  reply.header("Expires", "0");
  reply.header("Vary", "Authorization");
  const header = req.headers.authorization;
  if (typeof header !== "string" || !header.startsWith("Bearer ")) {
    reply.code(401).send({ error: "UNAUTHORIZED" });
    return null;
  }
  try {
    const verified = await jwtVerify(header.slice(7), accessKey);
    const userId = verified.payload.sub, sessionId = verified.payload.sid;
    if (verified.payload.typ !== "access" || typeof userId !== "string" || typeof sessionId !== "string") throw new Error("Invalid token");
    const [user, session] = await Promise.all([
      prisma.user.findUnique({ where: { id: userId }, select: { status: true, emailVerifiedAt: true } }),
      prisma.refreshSession.findFirst({ where: { id: sessionId, userId, revokedAt: null, expiresAt: { gt: new Date() } } })
    ]);
    if (!user || user.status !== "ACTIVE" || !session) {
      reply.code(403).send({ error: "ACCOUNT_UNAVAILABLE" }); return null;
    }
    if (!user.emailVerifiedAt) {
      reply.code(403).send({ error: "EMAIL_NOT_VERIFIED" }); return null;
    }
    (req as any).authSessionId = sessionId;
    return userId;
  } catch {
    reply.code(401).send({ error: "INVALID_ACCESS_TOKEN" }); return null;
  }
}
const cleanText = (value: string) => value.replace(/<[^>]*>/g, "").replace(/[\x00-\x08\x0B\x0C\x0E-\x1F]/g, "").trim();

async function getBlockedPeerIds(userId: string): Promise<string[]> {
  const rows = await prisma.userBlock.findMany({
    where: { OR: [{ blockerId: userId }, { blockedId: userId }] },
    select: { blockerId: true, blockedId: true }
  });
  return rows.map(row => row.blockerId === userId ? row.blockedId : row.blockerId);
}

async function hasBlockBetween(userA: string, userB: string): Promise<boolean> {
  return (await prisma.userBlock.count({
    where: { OR: [{ blockerId: userA, blockedId: userB }, { blockerId: userB, blockedId: userA }] }
  })) > 0;
}

export async function registerSocialRoutes(app: FastifyInstance) {
  app.post("/api/v1/push/devices", { config: { rateLimit: { max: 20, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const body = z.object({
      token: z.string().min(40).max(4096),
      platform: z.enum(["ANDROID"]).default("ANDROID")
    }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_PUSH_DEVICE" });
    const deviceIdHeader = req.headers["x-device-id"];
    const deviceId = typeof deviceIdHeader === "string" && deviceIdHeader.length >= 8 && deviceIdHeader.length <= 128 ? deviceIdHeader : null;
    if (!deviceId) return reply.code(400).send({ error: "DEVICE_ID_REQUIRED" });
    let encryptedToken: string;
    try { encryptedToken = encryptPushToken(body.data.token); }
    catch { return reply.code(503).send({ error: "PUSH_TOKEN_STORAGE_NOT_CONFIGURED" }); }
    const tokenHash = hashPushToken(body.data.token);
    const sessionId = (req as any).authSessionId;
    const registered = await prisma.$transaction(async tx => {
      // This lock is shared with logout: either registration commits before logout deletes,
      // or logout revokes first and this registration is rejected after the lock is acquired.
      await lockPushDevice(tx, userId, deviceId);
      const activeSession = await tx.refreshSession.findFirst({
        where: { id: sessionId, userId, deviceId, revokedAt: null, expiresAt: { gt: new Date() } },
        select: { id: true }
      });
      if (!activeSession) return false;
      // A rotated FCM token replaces the previous token for this user/device.
      await tx.pushDeviceToken.deleteMany({
        where: { userId, deviceId, tokenHash: { not: tokenHash } }
      });
      await tx.pushDeviceToken.upsert({
        where: { tokenHash },
        create: { userId, deviceId, tokenHash, encryptedToken, platform: body.data.platform },
        update: { userId, deviceId, encryptedToken, platform: body.data.platform }
      });
      return true;
    });
    if (!registered) return reply.code(401).send({ error: "SESSION_REVOKED" });
    return reply.code(204).send();
  });

  app.delete("/api/v1/push/devices", { config: { rateLimit: { max: 20, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const body = z.object({ token: z.string().min(40).max(4096) }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_PUSH_DEVICE" });
    await prisma.pushDeviceToken.deleteMany({
      where: { userId, tokenHash: hashPushToken(body.data.token) }
    });
    return reply.code(204).send();
  });
  app.get("/api/v1/blocks", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const rows = await prisma.userBlock.findMany({
      where: { blockerId: userId }, orderBy: { createdAt: "desc" },
      include: { blocked: { include: { profile: true } } }
    });
    return { blocks: rows.map(row => ({
      userId: row.blockedId,
      actorRef: createSocialActorRef(row.blockedId, userId),
      username: row.blocked.profile?.anonymousEverywhere ? "Gizli Kişi" : (row.blocked.profile?.username ?? null),
      city: row.blocked.profile?.city ?? "",
      country: row.blocked.profile?.country ?? "Türkiye",
      createdAt: row.createdAt.toISOString()
    })) };
  });

  app.post("/api/v1/blocks/:targetUserId", { config: { rateLimit: { max: 30, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ targetUserId: z.string().uuid() }).safeParse(req.params);
    if (!p.success || p.data.targetUserId === userId) return reply.code(400).send({ error: "INVALID_TARGET" });
    const target = await prisma.user.findUnique({ where: { id: p.data.targetUserId }, select: { id: true, status: true } });
    if (!target || target.status !== "ACTIVE") return reply.code(404).send({ error: "USER_NOT_FOUND" });
    await prisma.userBlock.upsert({
      where: { blockerId_blockedId: { blockerId: userId, blockedId: target.id } },
      create: { blockerId: userId, blockedId: target.id },
      update: {}
    });
    await prisma.$transaction(async tx => {
      await tx.friendship.deleteMany({
        where: { OR: [
          { requesterId: userId, recipientId: target.id },
          { requesterId: target.id, recipientId: userId }
        ] }
      });
      await tx.directCallInvite.updateMany({
        where: {
          status: { in: ["RINGING", "ACCEPTED"] },
          OR: [
            { callerId: userId, calleeId: target.id },
            { callerId: target.id, calleeId: userId }
          ]
        },
        data: { status: "CANCELLED", respondedAt: new Date() }
      });
    });
    if (config.LIVEKIT_URL && config.LIVEKIT_API_KEY && config.LIVEKIT_API_SECRET) {
      const activeCalls = await prisma.directCallInvite.findMany({
        where: {
          status: "CANCELLED",
          respondedAt: { gte: new Date(Date.now() - 5_000) },
          OR: [
            { callerId: userId, calleeId: target.id },
            { callerId: target.id, calleeId: userId }
          ]
        },
        select: { id: true }
      });
      for (const call of activeCalls) {
        try {
          const roomName = "joyo_call_" + call.id.replace(/-/g, "");
          const adminToken = await new SignJWT({ video: { room: roomName, roomAdmin: true } })
            .setProtectedHeader({ alg: "HS256" })
            .setIssuer(config.LIVEKIT_API_KEY)
            .setSubject("joyo-api")
            .setIssuedAt()
            .setExpirationTime("60s")
            .sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
          const base = config.LIVEKIT_URL.replace(/^wss:/, "https:").replace(/^ws:/, "http:").replace(/\/$/, "");
          const response = await fetch(base + "/twirp/livekit.RoomService/DeleteRoom", {
            method: "POST",
            headers: { Authorization: "Bearer " + adminToken, "Content-Type": "application/json" },
            body: JSON.stringify({ room: roomName }),
            signal: AbortSignal.timeout(5_000)
          });
          if (!response.ok && response.status !== 404) req.log.warn({ status: response.status, inviteId: call.id }, "Blocked direct-call room cleanup failed");
        } catch (error) {
          req.log.warn({ err: error, inviteId: call.id }, "Blocked direct-call room cleanup failed");
        }
      }
    }
    return { blocked: true, userId: target.id };
  });

  app.delete("/api/v1/blocks/:targetUserId", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ targetUserId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_TARGET" });
    await prisma.userBlock.deleteMany({ where: { blockerId: userId, blockedId: p.data.targetUserId } });
    return { blocked: false, userId: p.data.targetUserId };
  });

  app.get("/api/v1/moments", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const blockedPeerIds = await getBlockedPeerIds(userId);
    const posts = await prisma.momentPost.findMany({
      where: { authorId: { notIn: blockedPeerIds } },
      orderBy: { createdAt: "desc" }, take: 50,
      include: {
        author: { include: { profile: true } },
        likes: { where: { userId }, select: { id: true } },
        _count: { select: { likes: true, comments: true } }
      }
    });
    return { moments: posts.map(post => ({
      id: post.id, authorId: post.author.profile?.anonymousEverywhere ? null : post.authorId, actorRef: createSocialActorRef(post.authorId, userId), authorUsername: post.author.profile?.anonymousEverywhere ? "Gizli Kişi" : (post.author.profile?.username ?? null),
      authorCity: post.author.profile?.city ?? "",
      body: post.body, mediaAssetId: post.mediaAssetId, activeRoomId: post.activeRoomId,
      isLikedByMe: post.likes.length > 0,
      likesCount: post._count.likes, commentsCount: post._count.comments,
      createdAt: post.createdAt.toISOString()
    })) };
  });

  app.post("/api/v1/moments", { config: { rateLimit: { max: 10, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const parsed = z.object({
      body: z.string().max(500).default(""),
      mediaAssetId: z.string().uuid().optional().nullable(),
      activeRoomId: z.string().uuid().optional().nullable()
    }).safeParse(req.body);
    if (!parsed.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const body = cleanText(parsed.data.body).slice(0, 500);
    if (!body && !parsed.data.mediaAssetId) return reply.code(400).send({ error: "EMPTY_CONTENT" });
    if (parsed.data.mediaAssetId) {
      const asset = await prisma.mediaAsset.findFirst({
        where: {
          id: parsed.data.mediaAssetId, userId, status: "READY",
          mimeType: { in: ["image/jpeg", "image/png", "image/webp"] }
        },
        select: { id: true }
      });
      if (!asset) return reply.code(404).send({ error: "MEDIA_NOT_FOUND" });
      const existingPost = await prisma.momentPost.findFirst({ where: { mediaAssetId: asset.id }, select: { id: true } });
      if (existingPost) return reply.code(409).send({ error: "MEDIA_ALREADY_ATTACHED" });
    }
    const post = await prisma.momentPost.create({
      data: { authorId: userId, body, mediaAssetId: parsed.data.mediaAssetId ?? null, activeRoomId: parsed.data.activeRoomId ?? null }
    });
    const profile = await prisma.profile.findUnique({ where: { userId }, select: { username: true, city: true, anonymousEverywhere: true } });
    return reply.code(201).send({
      id: post.id, authorId: profile?.anonymousEverywhere ? null : post.authorId, actorRef: createSocialActorRef(post.authorId, userId), authorUsername: profile?.anonymousEverywhere ? "Gizli Kişi" : (profile?.username ?? null),
      authorCity: profile?.city ?? "", body: post.body, mediaAssetId: post.mediaAssetId,
      activeRoomId: post.activeRoomId, isLikedByMe: false,
      likesCount: 0, commentsCount: 0, createdAt: post.createdAt.toISOString()
    });
  });

  app.post("/api/v1/moments/:postId/like", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ postId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const post = await prisma.momentPost.findUnique({ where: { id: p.data.postId }, select: { id: true, authorId: true } });
    if (!post) return reply.code(404).send({ error: "POST_NOT_FOUND" });
    if (await hasBlockBetween(userId, post.authorId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    await prisma.momentLike.upsert({
      where: { postId_userId: { postId: post.id, userId } },
      create: { postId: post.id, userId }, update: {}
    });
    const likesCount = await prisma.momentLike.count({ where: { postId: post.id } });
    return { liked: true, likesCount };
  });

  app.delete("/api/v1/moments/:postId/like", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ postId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const post = await prisma.momentPost.findUnique({ where: { id: p.data.postId }, select: { authorId: true } });
    if (!post) return reply.code(404).send({ error: "POST_NOT_FOUND" });
    if (await hasBlockBetween(userId, post.authorId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    await prisma.momentLike.deleteMany({ where: { postId: p.data.postId, userId } });
    const likesCount = await prisma.momentLike.count({ where: { postId: p.data.postId } });
    return { liked: false, likesCount };
  });

  app.delete("/api/v1/moments/:postId", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ postId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const post = await prisma.momentPost.findUnique({
      where: { id: p.data.postId }, select: { id: true, authorId: true }
    });
    if (!post) return reply.code(404).send({ error: "POST_NOT_FOUND" });
    if (post.authorId !== userId) return reply.code(403).send({ error: "NOT_POST_OWNER" });
    await prisma.momentPost.delete({ where: { id: post.id } });
    return { deleted: true, postId: post.id };
  });

  app.post("/api/v1/moments/:postId/report", { config: { rateLimit: { max: 10, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ postId: z.string().uuid() }).safeParse(req.params);
    const b = z.object({
      reason: z.enum(["HARASSMENT", "INAPPROPRIATE_CONTENT", "SPAM", "UNDERAGE_SUSPICION", "OTHER"]),
      details: z.string().max(500).default("")
    }).safeParse(req.body);
    if (!p.success || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const post = await prisma.momentPost.findUnique({
      where: { id: p.data.postId }, select: { id: true, authorId: true }
    });
    if (!post) return reply.code(404).send({ error: "POST_NOT_FOUND" });
    if (post.authorId === userId) return reply.code(400).send({ error: "CANNOT_REPORT_OWN_POST" });
    const evidence = `Moment ID: ${post.id}\n${cleanText(b.data.details).slice(0, 450)}`.slice(0, 500);
    await prisma.report.create({
      data: { reporterId: userId, targetUserId: post.authorId, reason: b.data.reason, details: evidence }
    });
    await prisma.userBlock.upsert({
      where: { blockerId_blockedId: { blockerId: userId, blockedId: post.authorId } },
      create: { blockerId: userId, blockedId: post.authorId },
      update: {}
    });
    return reply.code(202).send({ accepted: true });
  });

  app.get("/api/v1/messages/:peerId", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ peerId: z.string().uuid() }).safeParse(req.params);
    if (!p.success || p.data.peerId === userId) return reply.code(400).send({ error: "INVALID_PEER" });
    if (await hasBlockBetween(userId, p.data.peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const messages = await prisma.directMessage.findMany({
      where: { OR: [{ senderId: userId, recipientId: p.data.peerId }, { senderId: p.data.peerId, recipientId: userId }] },
      orderBy: { createdAt: "desc" }, take: 100
    });
    await prisma.directMessage.updateMany({
      where: { senderId: p.data.peerId, recipientId: userId, readAt: null }, data: { readAt: new Date() }
    });
    return { messages: messages.reverse().map(m => ({
      id: m.id, senderId: m.senderId, recipientId: m.recipientId, body: m.body,
      createdAt: m.createdAt.toISOString(), readAt: m.readAt?.toISOString() ?? null
    })) };
  });

  app.post("/api/v1/messages/:peerId", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ peerId: z.string().uuid() }).safeParse(req.params);
    const b = z.object({ body: z.string().min(1).max(500) }).safeParse(req.body);
    if (!p.success || p.data.peerId === userId || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    if (await hasBlockBetween(userId, p.data.peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const recipient = await prisma.user.findUnique({ where: { id: p.data.peerId }, select: { status: true } });
    if (!recipient || recipient.status !== "ACTIVE") return reply.code(404).send({ error: "RECIPIENT_NOT_FOUND" });
    const body = cleanText(b.data.body).slice(0, 500);
    if (!body) return reply.code(400).send({ error: "EMPTY_CONTENT" });
    const message = await prisma.directMessage.create({ data: { senderId: userId, recipientId: p.data.peerId, body } });
    return reply.code(201).send({
      id: message.id, senderId: message.senderId, recipientId: message.recipientId,
      body: message.body, createdAt: message.createdAt.toISOString(), readAt: null
    });
  });

  app.get("/api/v1/friends", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const rows = await prisma.friendship.findMany({
      where: { status: "ACCEPTED", OR: [{ requesterId: userId }, { recipientId: userId }] },
      include: { requester: { include: { profile: true } }, recipient: { include: { profile: true } } },
      orderBy: { updatedAt: "desc" }, take: 500
    });
    return { friends: rows.map(row => {
      const peer = row.requesterId === userId ? row.recipient : row.requester;
      return { actorRef: createSocialActorRef(peer.id, userId), username: peer.profile?.anonymousEverywhere ? "Gizli Kişi" : (peer.profile?.username ?? null), city: peer.profile?.protectProfile ? "" : (peer.profile?.city ?? ""), country: peer.profile?.protectProfile ? "" : (peer.profile?.country ?? "TR"), status: row.status };
    }) };
  });

  app.post("/api/v1/friends/:peerId/request", { config: { rateLimit: { max: 20, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ peerId: z.string().uuid() }).safeParse(req.params);
    if (!p.success || p.data.peerId === userId) return reply.code(400).send({ error: "INVALID_PEER" });
    if (await hasBlockBetween(userId, p.data.peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const peer = await prisma.user.findUnique({ where: { id: p.data.peerId }, select: { id: true, status: true } });
    if (!peer || peer.status !== "ACTIVE") return reply.code(404).send({ error: "USER_NOT_FOUND" });
    const existing = await prisma.friendship.findUnique({
      where: { requesterId_recipientId: { requesterId: userId, recipientId: peer.id } }
    });
    if (existing?.status === "ACCEPTED") return { accepted: true };
    if (existing?.status === "PENDING") return { sent: true };
    const reverse = await prisma.friendship.findUnique({
      where: { requesterId_recipientId: { requesterId: peer.id, recipientId: userId } }
    });
    if (reverse?.status === "PENDING") {
      await prisma.friendship.update({ where: { id: reverse.id }, data: { status: "ACCEPTED" } });
      return { accepted: true };
    }
    if (reverse?.status === "ACCEPTED") return { accepted: true };
    await prisma.friendship.create({ data: { requesterId: userId, recipientId: peer.id } });
    return { sent: true };
  });

  app.get("/api/v1/friends/requests", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const requests = await prisma.friendship.findMany({
      where: { recipientId: userId, status: "PENDING" },
      include: { requester: { include: { profile: true } } },
      orderBy: { createdAt: "desc" }, take: 100
    });
    return { requests: requests.map(row => ({
      actorRef: createSocialActorRef(row.requesterId, userId), username: row.requester.profile?.anonymousEverywhere ? "Gizli Kişi" : (row.requester.profile?.username ?? null), city: row.requester.profile?.protectProfile ? "" : (row.requester.profile?.city ?? ""), country: row.requester.profile?.protectProfile ? "" : (row.requester.profile?.country ?? "TR"),
      createdAt: row.createdAt.toISOString()
    })) };
  });

  app.post("/api/v1/moments/:postId/comments", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ postId: z.string().uuid() }).safeParse(req.params);
    const b = z.object({ body: z.string().min(1).max(300) }).safeParse(req.body);
    if (!p.success || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const body = cleanText(b.data.body).slice(0, 300);
    if (!body) return reply.code(400).send({ error: "EMPTY_CONTENT" });
    const post = await prisma.momentPost.findUnique({ where: { id: p.data.postId }, select: { id: true, authorId: true } });
    if (!post) return reply.code(404).send({ error: "POST_NOT_FOUND" });
    if (await hasBlockBetween(userId, post.authorId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const comment = await prisma.momentComment.create({ data: { postId: post.id, userId, body } });
    const profile = await prisma.profile.findUnique({ where: { userId }, select: { username: true, anonymousEverywhere: true } });
    return reply.code(201).send({
      id: comment.id, postId: comment.postId, userId, actorRef: createSocialActorRef(userId, userId), username: profile?.anonymousEverywhere ? "Gizli Kişi" : (profile?.username ?? null),
      body: comment.body, createdAt: comment.createdAt.toISOString()
    });
  });

  app.get("/api/v1/moments/:postId/comments", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ postId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const post = await prisma.momentPost.findUnique({ where: { id: p.data.postId }, select: { authorId: true } });
    if (!post) return reply.code(404).send({ error: "POST_NOT_FOUND" });
    if (await hasBlockBetween(userId, post.authorId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const blockedPeerIds = await getBlockedPeerIds(userId);
    const comments = await prisma.momentComment.findMany({
      where: { postId: p.data.postId, userId: { notIn: blockedPeerIds } },
      include: { user: { include: { profile: true } } },
      orderBy: { createdAt: "asc" }, take: 100
    });
    return { comments: comments.map(comment => ({
      id: comment.id, postId: comment.postId, userId: comment.user.profile?.anonymousEverywhere ? null : comment.userId,
      actorRef: createSocialActorRef(comment.userId, userId),
      username: comment.user.profile?.anonymousEverywhere ? "Gizli Kişi" : (comment.user.profile?.username ?? null), body: comment.body,
      createdAt: comment.createdAt.toISOString()
    })) };
  });

  app.post("/api/v1/friends/:peerId/accept", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ peerId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_PEER" });
    if (await hasBlockBetween(userId, p.data.peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const result = await prisma.friendship.updateMany({
      where: { requesterId: p.data.peerId, recipientId: userId, status: "PENDING" },
      data: { status: "ACCEPTED" }
    });
    if (!result.count) return reply.code(404).send({ error: "REQUEST_NOT_FOUND" });
    return { accepted: true };
  });

  app.post("/api/v1/reports/:targetUserId", { config: { rateLimit: { max: 10, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ targetUserId: z.string().uuid() }).safeParse(req.params);
    const b = z.object({
      reason: z.enum(["HARASSMENT", "INAPPROPRIATE_CONTENT", "SPAM", "UNDERAGE_SUSPICION", "OTHER"]),
      details: z.string().max(500).default("")
    }).safeParse(req.body);
    if (!p.success || p.data.targetUserId === userId || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const target = await prisma.user.findUnique({ where: { id: p.data.targetUserId }, select: { id: true } });
    if (!target) return reply.code(404).send({ error: "USER_NOT_FOUND" });
    await prisma.report.create({
      data: { reporterId: userId, targetUserId: target.id, reason: b.data.reason, details: cleanText(b.data.details).slice(0, 500) }
    });
    return { accepted: true };
  });


  // Actor-reference actions: target UUIDs are resolved only inside the API.
  app.post("/api/v1/social/actors/:actorRef/friend-request", { config: { rateLimit: { max: 20, timeWindow: "1 hour" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    if (await hasBlockBetween(viewerId, peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const peer = await prisma.user.findUnique({ where: { id: peerId }, select: { id: true, status: true } });
    if (!peer || peer.status !== "ACTIVE") return reply.code(404).send({ error: "USER_NOT_FOUND" });
    const existing = await prisma.friendship.findUnique({ where: { requesterId_recipientId: { requesterId: viewerId, recipientId: peerId } } });
    if (existing?.status === "ACCEPTED") return { accepted: true };
    if (existing?.status === "PENDING") return { sent: true };
    if (existing?.status === "DECLINED") {
      await prisma.friendship.update({ where: { id: existing.id }, data: { status: "PENDING" } });
      return { sent: true };
    }
    const reverse = await prisma.friendship.findUnique({ where: { requesterId_recipientId: { requesterId: peerId, recipientId: viewerId } } });
    if (reverse?.status === "PENDING") {
      await prisma.friendship.update({ where: { id: reverse.id }, data: { status: "ACCEPTED" } });
      return { accepted: true };
    }
    if (reverse?.status === "ACCEPTED") return { accepted: true };
    await prisma.friendship.create({ data: { requesterId: viewerId, recipientId: peerId } });
    return { sent: true };
  });

  app.post("/api/v1/social/actors/:actorRef/friend-decline", { config: { rateLimit: { max: 20, timeWindow: "1 hour" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    const result = await prisma.friendship.updateMany({
      where: { requesterId: peerId, recipientId: viewerId, status: "PENDING" },
      data: { status: "DECLINED" }
    });
    if (!result.count) return reply.code(404).send({ error: "REQUEST_NOT_FOUND" });
    return { declined: true };
  });

  app.post("/api/v1/social/actors/:actorRef/friend-accept", { config: { rateLimit: { max: 20, timeWindow: "1 hour" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    if (await hasBlockBetween(viewerId, peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const result = await prisma.friendship.updateMany({
      where: { requesterId: peerId, recipientId: viewerId, status: "PENDING" },
      data: { status: "ACCEPTED" }
    });
    if (!result.count) return reply.code(404).send({ error: "REQUEST_NOT_FOUND" });
    return { accepted: true };
  });

  app.post("/api/v1/social/actors/:actorRef/block", { config: { rateLimit: { max: 30, timeWindow: "1 hour" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    const peer = await prisma.user.findUnique({ where: { id: peerId }, select: { id: true, status: true } });
    if (!peer || peer.status !== "ACTIVE") return reply.code(404).send({ error: "USER_NOT_FOUND" });
    await prisma.$transaction([
      prisma.userBlock.upsert({
        where: { blockerId_blockedId: { blockerId: viewerId, blockedId: peerId } },
        create: { blockerId: viewerId, blockedId: peerId }, update: {}
      }),
      prisma.friendship.deleteMany({ where: { OR: [
        { requesterId: viewerId, recipientId: peerId },
        { requesterId: peerId, recipientId: viewerId }
      ] } })
    ]);
    return { blocked: true };
  });

  app.delete("/api/v1/social/actors/:actorRef/block", { config: { rateLimit: { max: 30, timeWindow: "1 hour" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    await prisma.userBlock.deleteMany({ where: { blockerId: viewerId, blockedId: peerId } });
    return { blocked: false };
  });

  // Server-side moderation queue. Client-supplied roles are never trusted.
  const moderationAdminIds = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
  const requireModerationAdmin = async (req: any, reply: any): Promise<string | null> => {
    const adminId = await requireVerifiedUser(req, reply);
    if (!adminId) return null;
    if (!moderationAdminIds.has(adminId)) { reply.code(403).send({ error: "MODERATION_ADMIN_REQUIRED" }); return null; }
    return adminId;
  };

  app.get("/api/v1/admin/reports", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const adminId = await requireModerationAdmin(req, reply); if (!adminId) return;
    const query = z.object({ status: z.enum(["OPEN", "REVIEWED", "DISMISSED"]).default("OPEN"), page: z.coerce.number().int().min(1).max(10000).default(1), pageSize: z.coerce.number().int().min(1).max(100).default(30) }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_REPORT_QUERY" });
    const where = { status: query.data.status };
    const [total, reports] = await Promise.all([
      prisma.report.count({ where }),
      prisma.report.findMany({ where, orderBy: { createdAt: "asc" }, skip: (query.data.page - 1) * query.data.pageSize, take: query.data.pageSize, select: {
        id: true, reporterId: true, targetUserId: true, reason: true, details: true, status: true, createdAt: true,
        reporter: { select: { profile: { select: { username: true } } } },
        target: { select: { profile: { select: { username: true } } } }
      } })
    ]);
    return { page: query.data.page, pageSize: query.data.pageSize, total, reports: reports.map(report => ({
      id: report.id, reporterId: report.reporterId, reporterUsername: report.reporter.profile?.username ?? "Kullanıcı",
      targetUserId: report.targetUserId, targetUsername: report.target.profile?.username ?? "Kullanıcı",
      reason: report.reason, details: report.details, status: report.status, createdAt: report.createdAt.toISOString()
    })) };
  });

  app.patch("/api/v1/admin/reports/:reportId/review", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const adminId = await requireModerationAdmin(req, reply); if (!adminId) return;
    const params = z.object({ reportId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ status: z.enum(["REVIEWED", "DISMISSED"]) }).strict().safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_REPORT_REVIEW" });
    const updated = await prisma.report.updateMany({ where: { id: params.data.reportId, status: "OPEN" }, data: { status: body.data.status } });
    if (updated.count !== 1) return reply.code(409).send({ error: "REPORT_NOT_OPEN_OR_NOT_FOUND" });
    req.log.info({ adminId, reportId: params.data.reportId, status: body.data.status }, "moderation report reviewed");
    return { reviewed: true, reportId: params.data.reportId, status: body.data.status };
  });
  app.post("/api/v1/social/actors/:actorRef/report", { config: { rateLimit: { max: 10, timeWindow: "1 hour" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    const b = z.object({
      reason: z.enum(["HARASSMENT", "INAPPROPRIATE_CONTENT", "SPAM", "UNDERAGE_SUSPICION", "OTHER"]),
      details: z.string().max(500).default("")
    }).safeParse(req.body);
    if (!p.success || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    const peer = await prisma.user.findUnique({ where: { id: peerId }, select: { id: true, status: true } });
    if (!peer) return reply.code(404).send({ error: "USER_NOT_FOUND" });
    await prisma.$transaction([
      prisma.report.create({
        data: { reporterId: viewerId, targetUserId: peerId, reason: b.data.reason, details: cleanText(b.data.details).slice(0, 500) }
      }),
      prisma.userBlock.upsert({
        where: { blockerId_blockedId: { blockerId: viewerId, blockedId: peerId } },
        create: { blockerId: viewerId, blockedId: peerId }, update: {}
      }),
      prisma.friendship.deleteMany({ where: { OR: [
        { requesterId: viewerId, recipientId: peerId },
        { requesterId: peerId, recipientId: viewerId }
      ] } })
    ]);
    return { accepted: true, blocked: true };
  });

  // Opaque social actor routes. References are encrypted, viewer-bound and expire after 12 hours.
  app.get("/api/v1/social/actors/:actorRef/profile", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const targetId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!targetId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    if (await hasBlockBetween(viewerId, targetId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const target = await prisma.user.findUnique({
      where: { id: targetId, status: "ACTIVE" },
      select: {
        birthDate: true,
        profile: { select: {
          username: true, city: true, country: true, bio: true, avatarAssetId: true,
          anonymousEverywhere: true, protectProfile: true, hideAge: true,
          hideCharmLevel: true, hidePublisherBadge: true
        } }
      }
    });
    if (!target?.profile) return reply.code(404).send({ error: "PROFILE_NOT_FOUND" });
    if (target.profile.protectProfile && targetId !== viewerId) return reply.code(403).send({ error: "PROFILE_PROTECTED" });
    let age: number | null = null;
    if (!target.profile.hideAge) {
      const today = new Date();
      age = today.getUTCFullYear() - target.birthDate.getUTCFullYear();
      if (today.getUTCMonth() < target.birthDate.getUTCMonth()
        || (today.getUTCMonth() === target.birthDate.getUTCMonth() && today.getUTCDate() < target.birthDate.getUTCDate())) age -= 1;
      if (age < 18) age = null;
    }
    return {
      displayName: target.profile.anonymousEverywhere ? "Gizli Kişi" : (target.profile.username ?? "JOYO üyesi"),
      city: target.profile.city, country: target.profile.country, bio: target.profile.bio,
      avatarAssetId: target.profile.avatarAssetId, age,
      charmLevelVisible: !target.profile.hideCharmLevel,
      publisherBadgeVisible: !target.profile.hidePublisherBadge
    };
  });

  app.get("/api/v1/social/actors/:actorRef/messages", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_ACTOR_REF" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    if (await hasBlockBetween(viewerId, peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const peer = await prisma.user.findUnique({ where: { id: peerId }, select: { status: true } });
    if (!peer || peer.status !== "ACTIVE") return reply.code(404).send({ error: "RECIPIENT_NOT_FOUND" });
    const messages = await prisma.directMessage.findMany({
      where: { OR: [{ senderId: viewerId, recipientId: peerId }, { senderId: peerId, recipientId: viewerId }] },
      select: { id: true, senderId: true, body: true, createdAt: true, readAt: true },
      orderBy: { createdAt: "desc" }, take: 100
    });
    const readAt = new Date();
    await prisma.directMessage.updateMany({
      where: { senderId: peerId, recipientId: viewerId, readAt: null }, data: { readAt }
    });
    return { messages: messages.reverse().map(message => ({
      id: message.id, direction: message.senderId === viewerId ? "OUTGOING" : "INCOMING",
      body: message.body, createdAt: message.createdAt.toISOString(),
      readAt: message.senderId === viewerId
        ? message.readAt?.toISOString() ?? null
        : (message.readAt ?? readAt).toISOString()
    })) };
  });

  app.post("/api/v1/social/actors/:actorRef/messages", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const viewerId = await requireVerifiedUser(req, reply); if (!viewerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    const b = z.object({ body: z.string().min(1).max(500) }).safeParse(req.body);
    if (!p.success || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const peerId = readSocialActorRef(p.data.actorRef, viewerId);
    if (!peerId || peerId === viewerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    if (await hasBlockBetween(viewerId, peerId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const peer = await prisma.user.findUnique({ where: { id: peerId }, select: { status: true } });
    if (!peer || peer.status !== "ACTIVE") return reply.code(404).send({ error: "RECIPIENT_NOT_FOUND" });
    const body = cleanText(b.data.body).slice(0, 500);
    if (!body) return reply.code(400).send({ error: "EMPTY_CONTENT" });
    const message = await prisma.directMessage.create({
      data: { senderId: viewerId, recipientId: peerId, body },
      select: { id: true, body: true, createdAt: true, readAt: true }
    });
    return reply.code(201).send({
      id: message.id, direction: "OUTGOING", body: message.body,
      createdAt: message.createdAt.toISOString(), readAt: null
    });
  });

  // Signaling only: acceptance does not issue LiveKit media credentials.
  app.post("/api/v1/social/actors/:actorRef/call-invites", { config: { rateLimit: { max: 8, timeWindow: "1 minute" } } }, async (req, reply) => {
    const callerId = await requireVerifiedUser(req, reply); if (!callerId) return;
    const p = z.object({ actorRef: z.string().min(20).max(2048) }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const calleeId = readSocialActorRef(p.data.actorRef, callerId);
    if (!calleeId || calleeId === callerId) return reply.code(404).send({ error: "ACTOR_NOT_FOUND" });
    if (await hasBlockBetween(callerId, calleeId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const [callee, friendship] = await Promise.all([
      prisma.user.findUnique({ where: { id: calleeId }, select: { status: true } }),
      prisma.friendship.findFirst({ where: { status: "ACCEPTED", OR: [{ requesterId: callerId, recipientId: calleeId }, { requesterId: calleeId, recipientId: callerId }] }, select: { id: true } })
    ]);
    if (!callee || callee.status !== "ACTIVE" || !friendship) return reply.code(403).send({ error: "ACCEPTED_FRIENDSHIP_REQUIRED" });

    // Serialize both directions of a pair so simultaneous cross-invites cannot race past
    // the pending-invite lookup. The sorted pair key is stable regardless of caller direction.
    const pairLockKey = [callerId, calleeId].sort().join(":");
    const result = await prisma.$transaction(async tx => {
      await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtext(${pairLockKey}))`;
      const pending = await tx.directCallInvite.findFirst({
        where: {
          status: "RINGING",
          expiresAt: { gt: new Date() },
          OR: [{ callerId, calleeId }, { callerId: calleeId, calleeId: callerId }]
        },
        select: { id: true }
      });
      if (pending) return { conflict: true as const };
      const now = new Date();
      const invite = await tx.directCallInvite.create({
        data: { callerId, calleeId, mode: "AUDIO", status: "RINGING", expiresAt: new Date(now.getTime() + 45_000) },
        select: { id: true, mode: true, status: true, createdAt: true, expiresAt: true }
      });
      return { conflict: false as const, invite };
    });
    if (result.conflict) return reply.code(409).send({ error: "CALL_ALREADY_RINGING" });
    void sendCallInvitePush(calleeId, result.invite.id).catch(error => req.log.warn({ err: error }, "Direct-call push delivery failed; inbox polling remains available"));
    return reply.code(201).send({ ...result.invite, callerRef: createSocialActorRef(callerId, calleeId) });
  });

  app.get("/api/v1/social/call-invites/incoming", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const calleeId = await requireVerifiedUser(req, reply); if (!calleeId) return;
    const now = new Date();
    await prisma.directCallInvite.updateMany({ where: { calleeId, status: "RINGING", expiresAt: { lte: now } }, data: { status: "EXPIRED", respondedAt: now } });
    const blockedPeerIds = await getBlockedPeerIds(calleeId);
    const invites = await prisma.directCallInvite.findMany({ where: { calleeId, callerId: { notIn: blockedPeerIds }, status: "RINGING", expiresAt: { gt: now } }, orderBy: { createdAt: "desc" }, take: 10, select: { id: true, callerId: true, mode: true, createdAt: true, expiresAt: true } });
    const profiles = await prisma.profile.findMany({ where: { userId: { in: invites.map(x => x.callerId) } }, select: { userId: true, username: true, anonymousEverywhere: true } });
    const byId = new Map(profiles.map(x => [x.userId, x]));
    return { invites: invites.map(x => { const p = byId.get(x.callerId); return { id: x.id, callerRef: createSocialActorRef(x.callerId, calleeId), displayName: p?.anonymousEverywhere ? "Gizli Kişi" : p?.username ?? "JOYO üyesi", mode: x.mode, createdAt: x.createdAt.toISOString(), expiresAt: x.expiresAt.toISOString() }; }) };
  });

  app.post("/api/v1/social/call-invites/:inviteId/respond", { config: { rateLimit: { max: 20, timeWindow: "1 minute" } } }, async (req, reply) => {
    const calleeId = await requireVerifiedUser(req, reply); if (!calleeId) return;
    const p = z.object({ inviteId: z.string().uuid() }).safeParse(req.params);
    const b = z.object({ decision: z.enum(["ACCEPT", "DECLINE"]) }).safeParse(req.body);
    if (!p.success || !b.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const now = new Date();
    const invite = await prisma.directCallInvite.findFirst({ where: { id: p.data.inviteId, calleeId, status: "RINGING", expiresAt: { gt: now } }, select: { id: true, callerId: true } });
    if (!invite) return reply.code(404).send({ error: "CALL_INVITE_NOT_FOUND_OR_EXPIRED" });
    const status = b.data.decision === "ACCEPT" ? "ACCEPTED" : "DECLINED";
    const transition = await prisma.$transaction(async tx => {
      const block = await tx.userBlock.findFirst({ where: { OR: [
        { blockerId: invite.callerId, blockedId: calleeId },
        { blockerId: calleeId, blockedId: invite.callerId }
      ] }, select: { id: true } });
      if (block) {
        await tx.directCallInvite.updateMany({ where: { id: invite.id, calleeId, status: "RINGING" }, data: { status: "CANCELLED", respondedAt: now } });
        return "BLOCKED" as const;
      }
      if (b.data.decision === "ACCEPT") {
        const friendship = await tx.friendship.findFirst({ where: { status: "ACCEPTED", OR: [
          { requesterId: invite.callerId, recipientId: calleeId },
          { requesterId: calleeId, recipientId: invite.callerId }
        ] }, select: { id: true } });
        if (!friendship) return "FRIENDSHIP_REQUIRED" as const;
      }
      const changed = await tx.directCallInvite.updateMany({
        where: { id: invite.id, calleeId, status: "RINGING", expiresAt: { gt: now } },
        data: { status, respondedAt: now }
      });
      return changed.count === 1 ? "UPDATED" as const : "CONFLICT" as const;
    });
    if (transition === "BLOCKED") return reply.code(403).send({ error: "USER_BLOCKED" });
    if (transition === "FRIENDSHIP_REQUIRED") return reply.code(403).send({ error: "ACCEPTED_FRIENDSHIP_REQUIRED" });
    if (transition !== "UPDATED") return reply.code(409).send({ error: "CALL_INVITE_ALREADY_HANDLED" });
    return { inviteId: invite.id, status, callerRef: createSocialActorRef(invite.callerId, calleeId) };
  });

  app.post("/api/v1/social/call-invites/:inviteId/cancel", { config: { rateLimit: { max: 12, timeWindow: "1 minute" } } }, async (req, reply) => {
    const callerId = await requireVerifiedUser(req, reply); if (!callerId) return;
    const p = z.object({ inviteId: z.string().uuid() }).safeParse(req.params); if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const now = new Date();
    const changed = await prisma.directCallInvite.updateMany({
      where: { id: p.data.inviteId, callerId, status: "RINGING", expiresAt: { gt: now } },
      data: { status: "CANCELLED", respondedAt: now }
    });
    if (changed.count !== 1) {
      await prisma.directCallInvite.updateMany({
        where: { id: p.data.inviteId, callerId, status: "RINGING", expiresAt: { lte: now } },
        data: { status: "EXPIRED", respondedAt: now }
      });
      return reply.code(404).send({ error: "CALL_INVITE_NOT_FOUND_OR_EXPIRED" });
    }
    return { cancelled: true };
  });


  app.get("/api/v1/social/call-invites/:inviteId", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ inviteId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const invite = await prisma.directCallInvite.findFirst({ where: { id: p.data.inviteId, OR: [{ callerId: userId }, { calleeId: userId }] }, select: { id: true, status: true, mode: true, createdAt: true, expiresAt: true } });
    if (!invite) return reply.code(404).send({ error: "CALL_NOT_FOUND" });
    if (invite.status === "RINGING" && invite.expiresAt <= new Date()) {
      await prisma.directCallInvite.updateMany({ where: { id: invite.id, status: "RINGING", expiresAt: { lte: new Date() } }, data: { status: "EXPIRED", respondedAt: new Date() } });
      const current = await prisma.directCallInvite.findUnique({ where: { id: invite.id }, select: { status: true } });
      return { id: invite.id, status: current?.status ?? "EXPIRED", mode: invite.mode, createdAt: invite.createdAt.toISOString(), expiresAt: invite.expiresAt.toISOString() };
    }
    return { id: invite.id, status: invite.status, mode: invite.mode, createdAt: invite.createdAt.toISOString(), expiresAt: invite.expiresAt.toISOString() };
  });

  app.post("/api/v1/social/call-invites/:inviteId/media-token", { config: { rateLimit: { max: 10, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    if (!config.LIVEKIT_URL || !config.LIVEKIT_API_KEY || !config.LIVEKIT_API_SECRET) return reply.code(503).send({ error: "VOICE_MEDIA_NOT_CONFIGURED" });
    const p = z.object({ inviteId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const invite = await prisma.directCallInvite.findFirst({
      where: { id: p.data.inviteId, status: "ACCEPTED", OR: [{ callerId: userId }, { calleeId: userId }] },
      select: { id: true, callerId: true, calleeId: true, expiresAt: true }
    });
    if (!invite) return reply.code(404).send({ error: "ACCEPTED_CALL_NOT_FOUND" });
    if (await hasBlockBetween(invite.callerId, invite.calleeId)) return reply.code(403).send({ error: "USER_BLOCKED" });
    const friendship = await prisma.friendship.findFirst({ where: { status: "ACCEPTED", OR: [{ requesterId: invite.callerId, recipientId: invite.calleeId }, { requesterId: invite.calleeId, recipientId: invite.callerId }] }, select: { id: true } });
    if (!friendship) return reply.code(403).send({ error: "ACCEPTED_FRIENDSHIP_REQUIRED" });
    const [caller, callee] = await Promise.all([
      prisma.user.findUnique({ where: { id: invite.callerId }, select: { status: true, profile: { select: { username: true, anonymousEverywhere: true } } } }),
      prisma.user.findUnique({ where: { id: invite.calleeId }, select: { status: true, profile: { select: { username: true, anonymousEverywhere: true } } } })
    ]);
    if (!caller || !callee || caller.status !== "ACTIVE" || callee.status !== "ACTIVE") return reply.code(403).send({ error: "CALL_PARTICIPANT_UNAVAILABLE" });
    const roomName = "joyo_call_" + invite.id.replace(/-/g, "");
    const hidden = await prisma.profile.findUnique({ where: { userId }, select: { hiddenRoomIdentity: true } });
    const identity = "call_" + createHmac("sha256", config.JWT_ACCESS_SECRET).update(invite.id + ":" + userId).digest("hex").slice(0, 40);
    const displayProfile = userId === invite.callerId ? caller.profile : callee.profile;
    const displayName = displayProfile?.anonymousEverywhere ? "Gizli Kişi" : (displayProfile?.username ?? "JOYO üyesi");
    const token = await new SignJWT({
      name: displayName,
      video: { roomJoin: true, room: roomName, canPublish: true, canSubscribe: true, canPublishData: false, canPublishSources: ["MICROPHONE"] }
    }).setProtectedHeader({ alg: "HS256" }).setIssuer(config.LIVEKIT_API_KEY).setSubject(identity).setIssuedAt().setExpirationTime("5m").sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
    return { url: config.LIVEKIT_URL, roomName, token, expiresAtMillis: Date.now() + 5 * 60_000, audioOnly: true };
  });

  app.post("/api/v1/social/call-invites/:inviteId/end", { config: { rateLimit: { max: 10, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const p = z.object({ inviteId: z.string().uuid() }).safeParse(req.params);
    if (!p.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const invite = await prisma.directCallInvite.findFirst({ where: { id: p.data.inviteId, OR: [{ callerId: userId }, { calleeId: userId }] }, select: { id: true, status: true } });
    if (!invite) return reply.code(404).send({ error: "CALL_NOT_FOUND" });
    const changed = await prisma.directCallInvite.updateMany({ where: { id: invite.id, status: "ACCEPTED" }, data: { status: "ENDED", respondedAt: new Date() } });
    if (changed.count === 1 && config.LIVEKIT_URL && config.LIVEKIT_API_KEY && config.LIVEKIT_API_SECRET) {
      try {
        const roomName = "joyo_call_" + invite.id.replace(/-/g, "");
        const adminToken = await new SignJWT({ video: { room: roomName, roomAdmin: true } }).setProtectedHeader({ alg: "HS256" }).setIssuer(config.LIVEKIT_API_KEY).setSubject("joyo-api").setIssuedAt().setExpirationTime("60s").sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
        const base = config.LIVEKIT_URL.replace(/^wss:/, "https:").replace(/^ws:/, "http:").replace(/\/$/, "");
        const response = await fetch(base + "/twirp/livekit.RoomService/DeleteRoom", { method: "POST", headers: { Authorization: "Bearer " + adminToken, "Content-Type": "application/json" }, body: JSON.stringify({ room: roomName }) });
        if (!response.ok && response.status !== 404) req.log.warn({ status: response.status }, "LiveKit direct-call room cleanup failed");
      } catch (error) { req.log.warn({ err: error }, "LiveKit direct-call room cleanup failed"); }
    }
    return { ended: true };
  });

}
