import argon2 from "argon2";
import { createHmac, timingSafeEqual } from "node:crypto";
import { SignJWT, jwtVerify } from "jose";
import { z } from "zod";
import type { FastifyInstance } from "fastify";
import { config } from "./config.js";
import { prisma } from "./db.js";
import { splitMicSessionByUtcWeek } from "./publisher-quota.js";
import { canMemberPublishAudio, canModerateTarget, canSeeRoomMember, roleAfterModeratorRevocation, roomSeatDemotionPatch, roomSeatPromotionPatch, shouldUseHiddenRoomIdentity, toRoomRosterRole, toRoomTokenRole } from "./voice-permissions.js";

const accessKey = new TextEncoder().encode(config.JWT_ACCESS_SECRET);
const roomCapacities = [8, 10, 12, 14, 16, 17, 20, 24, 30, 48] as const;

async function requireVerifiedUser(req: any, reply: any): Promise<string | null> {
  const header = req.headers.authorization;
  if (typeof header !== "string" || !header.startsWith("Bearer ")) {
    reply.code(401).send({ error: "UNAUTHORIZED" });
    return null;
  }
  try {
    const verified = await jwtVerify(header.slice(7), accessKey);
    const userId = verified.payload.sub;
    const sessionId = verified.payload.sid;
    if (verified.payload.typ !== "access" || typeof userId !== "string" || typeof sessionId !== "string") {
      throw new Error("Invalid access claims");
    }
    const [user, session] = await Promise.all([
      prisma.user.findUnique({ where: { id: userId }, select: { status: true, emailVerifiedAt: true } }),
      prisma.refreshSession.findFirst({
        where: { id: sessionId, userId, revokedAt: null, expiresAt: { gt: new Date() } }
      })
    ]);
    if (!user || user.status !== "ACTIVE" || !session) {
      reply.code(403).send({ error: "ACCOUNT_UNAVAILABLE" });
      return null;
    }
    if (!user.emailVerifiedAt) {
      reply.code(403).send({ error: "EMAIL_NOT_VERIFIED" });
      return null;
    }
    return userId;
  } catch {
    reply.code(401).send({ error: "INVALID_ACCESS_TOKEN" });
    return null;
  }
}

async function hasBlockedRoomPeer(userId: string, roomId: string): Promise<boolean> {
  const members = await prisma.voiceRoomMember.findMany({
    where: { roomId, userId: { not: userId } },
    select: { userId: true }
  });
  const peerIds = members.map(member => member.userId);
  if (peerIds.length === 0) return false;
  const block = await prisma.userBlock.findFirst({
    where: {
      OR: [
        { blockerId: userId, blockedId: { in: peerIds } },
        { blockerId: { in: peerIds }, blockedId: userId }
      ]
    },
    select: { id: true }
  });
  return block !== null;
}


function roomParticipantKey(roomId: string, userId: string) {
  return createHmac("sha256", config.JWT_ACCESS_SECRET)
    .update(roomId + ":roster:" + userId)
    .digest("hex")
    .slice(0, 40);
}

async function resolveRoomParticipant(roomId: string, participantKey: string): Promise<string | null> {
  if (!/^[a-f0-9]{40}$/i.test(participantKey)) return null;
  const supplied = Buffer.from(participantKey, "hex");
  const members = await prisma.voiceRoomMember.findMany({
    where: { roomId },
    select: { userId: true }
  });
  for (const member of members) {
    const expected = Buffer.from(roomParticipantKey(roomId, member.userId), "hex");
    if (supplied.length === expected.length && timingSafeEqual(supplied, expected)) return member.userId;
  }
  return null;
}

async function canManageRoom(roomId: string, userId: string, hostId: string): Promise<boolean> {
  if (hostId === userId) return true;
  const membership = await prisma.voiceRoomMember.findUnique({
    where: { roomId_userId: { roomId, userId } },
    select: { role: true }
  });
  return membership?.role === "MODERATOR";
}

function liveKitIdentity(roomId: string, userId: string, hidden: boolean) {
  if (!hidden) return userId;
  // A room-scoped opaque identity prevents hosts/moderators and other
  // participants from recovering the account ID from LiveKit participant.identity.
  return "hidden_" + createHmac("sha256", config.JWT_ACCESS_SECRET)
    .update(roomId + ":" + userId)
    .digest("hex")
    .slice(0, 40);
}

function liveKitReady() {
  return Boolean(config.LIVEKIT_URL && config.LIVEKIT_API_KEY && config.LIVEKIT_API_SECRET);
}

function liveKitHttpUrl() {
  if (!config.LIVEKIT_URL) throw new Error("LIVEKIT_NOT_CONFIGURED");
  return config.LIVEKIT_URL.replace(/^wss:/, "https:").replace(/^ws:/, "http:").replace(/\/$/, "");
}

async function liveKitAdminToken(roomName: string) {
  if (!config.LIVEKIT_API_KEY || !config.LIVEKIT_API_SECRET) throw new Error("LIVEKIT_NOT_CONFIGURED");
  return new SignJWT({
    video: { room: roomName, roomAdmin: true }
  })
    .setProtectedHeader({ alg: "HS256", typ: "JWT" })
    .setIssuer(config.LIVEKIT_API_KEY)
    .setSubject("joyo-api")
    .setIssuedAt()
    .setExpirationTime("60s")
    .sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
}

// Persisted membership is authoritative for new tokens. This helper also
// updates an already-connected participant so a demoted listener cannot keep
// publishing with an older token.
async function syncLiveKitPublishPermission(roomId: string, userId: string, canPublish: boolean) {
  if (!liveKitReady()) throw new Error("LIVEKIT_NOT_CONFIGURED");
  const profile = await prisma.profile.findUnique({ where: { userId }, select: { hiddenRoomIdentity: true, anonymousEverywhere: true } });
  const identities = new Set([
    userId,
    liveKitIdentity(roomId, userId, false),
    liveKitIdentity(roomId, userId, true),
    liveKitIdentity(roomId, userId, shouldUseHiddenRoomIdentity(profile?.hiddenRoomIdentity, profile?.anonymousEverywhere))
  ]);
  const roomName = `joyo_${roomId}`;
  const token = await liveKitAdminToken(roomName);
  const base = liveKitHttpUrl();
  const headers = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };
  const listResponse = await fetch(`${base}/twirp/livekit.RoomService/ListParticipants`, {
    method: "POST", headers, body: JSON.stringify({ room: roomName })
  });
  if (!listResponse.ok) throw new Error(`LIVEKIT_LIST_PARTICIPANTS_${listResponse.status}`);
  const list = await listResponse.json() as { participants?: Array<{ identity?: string }> };
  const connectedIdentities = (list.participants ?? [])
    .map(item => item.identity)
    .filter((identity): identity is string => Boolean(identity && identities.has(identity)));
  for (const identity of connectedIdentities) {
    const updateResponse = await fetch(`${base}/twirp/livekit.RoomService/UpdateParticipant`, {
      method: "POST", headers,
      body: JSON.stringify({
        room: roomName,
        identity,
        permission: { canSubscribe: true, canPublish, canPublishData: true }
      })
    });
    if (!updateResponse.ok) throw new Error(`LIVEKIT_UPDATE_PARTICIPANT_${updateResponse.status}`);
  }
  return { connected: connectedIdentities.length > 0 };
}

async function removeLiveKitParticipant(roomId: string, userId: string) {
  if (!liveKitReady()) return;
  const profile = await prisma.profile.findUnique({
    where: { userId },
    select: { hiddenRoomIdentity: true, anonymousEverywhere: true }
  });
  // Token creation treats either privacy setting as hidden identity. Removal
  // must resolve the same identity or a kicked anonymous participant can stay
  // connected in LiveKit after their database membership is deleted.
  const hiddenIdentity = Boolean(profile?.hiddenRoomIdentity || profile?.anonymousEverywhere);
  const identities = new Set([
    userId,
    liveKitIdentity(roomId, userId, false),
    liveKitIdentity(roomId, userId, true),
    liveKitIdentity(roomId, userId, hiddenIdentity)
  ]);
  const roomName = `joyo_${roomId}`;
  const token = await liveKitAdminToken(roomName);
  const headers = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };
  const listResponse = await fetch(`${liveKitHttpUrl()}/twirp/livekit.RoomService/ListParticipants`, {
    method: "POST",
    headers,
    body: JSON.stringify({ room: roomName })
  });
  if (!listResponse.ok && listResponse.status !== 404) {
    throw new Error(`LIVEKIT_LIST_PARTICIPANTS_${listResponse.status}`);
  }
  const list = listResponse.ok
    ? await listResponse.json() as { participants?: Array<{ identity?: string }> }
    : { participants: [] };
  const connected = (list.participants ?? [])
    .map(participant => participant.identity)
    .filter((identity): identity is string => Boolean(identity && identities.has(identity)));
  for (const identity of connected) {
    const response = await fetch(`${liveKitHttpUrl()}/twirp/livekit.RoomService/RemoveParticipant`, {
      method: "POST",
      headers,
      body: JSON.stringify({ room: roomName, identity })
    });
    if (!response.ok && response.status !== 404) {
      throw new Error(`LIVEKIT_REMOVE_PARTICIPANT_${response.status}`);
    }
  }
}

async function deleteLiveKitRoom(roomId: string) {
  if (!liveKitReady()) return;
  const roomName = `joyo_${roomId}`;
  const token = await liveKitAdminToken(roomName);
  const response = await fetch(`${liveKitHttpUrl()}/twirp/livekit.RoomService/DeleteRoom`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ room: roomName })
  });
  if (!response.ok && response.status !== 404) {
    throw new Error(`LIVEKIT_DELETE_ROOM_${response.status}`);
  }
}

async function createLiveKitToken(userId: string, roomId: string, displayName: string, canPublish: boolean, hiddenIdentity = false) {
  if (!config.LIVEKIT_API_KEY || !config.LIVEKIT_API_SECRET || !config.LIVEKIT_URL) {
    throw new Error("LIVEKIT_NOT_CONFIGURED");
  }
  const roomName = `joyo_${roomId}`;
  const token = await new SignJWT({
    name: displayName,
    video: {
      roomJoin: true,
      room: roomName,
      canPublish,
      canSubscribe: true,
      canPublishData: true
    }
  })
    .setProtectedHeader({ alg: "HS256", typ: "JWT" })
    .setIssuer(config.LIVEKIT_API_KEY)
    .setSubject(liveKitIdentity(roomId, userId, hiddenIdentity))
    .setIssuedAt()
    .setExpirationTime("1m")
    .sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
  return {
    url: config.LIVEKIT_URL,
    roomName,
    token,
    expiresAtMillis: Date.now() + 60 * 1000
  };
}

function toRoomDto(room: any, memberCount: number) {
  return {
    id: room.id,
    title: room.title,
    topic: room.topic,
    category: room.category,
    hostId: room.hostId,
    capacity: room.capacity,
    memberCount,
    isLocked: Boolean(room.pinHash),
    createdAt: room.createdAt.toISOString()
  };
}


async function flushRoomMicSessions(roomId: string, userIds?: string[]) {
  const members = await prisma.voiceRoomMember.findMany({
    where: { roomId, ...(userIds ? { userId: { in: userIds } } : {}) },
    select: { userId: true }
  });
  const endedAt = new Date();
  for (const member of members) {
    await prisma.$transaction(async tx => {
      await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${roomId + ":" + member.userId}, 0))`;
      const current = await tx.voiceRoomMember.findUnique({
        where: { roomId_userId: { roomId, userId: member.userId } },
        select: { micSince: true, micLastEventAt: true }
      });
      if (!current?.micSince) return;
      const sessionEnd = endedAt;
      const lastEventAt = current.micLastEventAt && current.micLastEventAt > endedAt
        ? current.micLastEventAt : endedAt;
      if (sessionEnd > current.micSince) {
        for (const segment of splitMicSessionByUtcWeek(current.micSince, sessionEnd)) {
          await tx.publisherMicTime.upsert({
            where: { userId_weekStartsAt_weekEndsAt: {
              userId: member.userId, weekStartsAt: segment.weekStartsAt, weekEndsAt: segment.weekEndsAt
            }},
            create: {
              userId: member.userId, weekStartsAt: segment.weekStartsAt,
              weekEndsAt: segment.weekEndsAt, seconds: segment.seconds
            },
            update: { seconds: { increment: segment.seconds } }
          });
        }
      }
      await tx.voiceRoomMember.update({
        where: { roomId_userId: { roomId, userId: member.userId } },
        data: { micSince: null, micTrackSid: null, micLastEventAt: lastEventAt }
      });
    }, { isolationLevel: "Serializable" });
  }
}

export async function registerVoiceRoutes(app: FastifyInstance) {
  app.get("/api/v1/rooms", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const rooms = await prisma.voiceRoom.findMany({
      where: { isActive: true },
      orderBy: { createdAt: "desc" },
      take: 50,
      include: {
        _count: { select: { members: true } },
        members: { select: { userId: true } }
      }
    });
    const blockRows = await prisma.userBlock.findMany({
      where: { OR: [{ blockerId: userId }, { blockedId: userId }] },
      select: { blockerId: true, blockedId: true }
    });
    const blockedPeerIds = new Set(blockRows.map(row => row.blockerId === userId ? row.blockedId : row.blockerId));
    const visibleRooms = rooms.filter(room => !room.members.some(member => blockedPeerIds.has(member.userId)));
    return { rooms: visibleRooms.map(room => toRoomDto(room, room._count.members)) };
  });

  app.post("/api/v1/rooms", { config: { rateLimit: { max: 5, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    if (!liveKitReady()) return reply.code(503).send({ error: "VOICE_MEDIA_NOT_CONFIGURED" });
    const parsed = z.object({
      title: z.string().trim().min(3).max(80),
      topic: z.string().trim().max(240).default(""),
      category: z.enum(["GENERAL", "TANISMA", "MUZIK", "GURBET", "GAMING", "EVENT"]).default("GENERAL"),
      capacity: z.number().int().refine(value => roomCapacities.includes(value as typeof roomCapacities[number])),
      pin: z.string().regex(/^\d{4,8}$/).optional()
    }).safeParse(req.body);
    if (!parsed.success) return reply.code(400).send({ error: "INVALID_INPUT", details: parsed.error.flatten() });
    const input = parsed.data;
    const room = await prisma.voiceRoom.create({
      data: {
        title: input.title,
        topic: input.topic,
        category: input.category,
        capacity: input.capacity,
        pinHash: input.pin ? await argon2.hash(input.pin) : null,
        hostId: userId,
        members: { create: { userId, role: "HOST", seatIndex: 0 } }
      },
      include: { _count: { select: { members: true } } }
    });
    return reply.code(201).send(toRoomDto(room, room._count.members));
  });

  app.post("/api/v1/rooms/:roomId/join", { config: { rateLimit: { max: 20, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    if (!liveKitReady()) return reply.code(503).send({ error: "VOICE_MEDIA_NOT_CONFIGURED" });
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ pin: z.string().max(8).optional() }).safeParse(req.body ?? {});
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const activeBan = await prisma.voiceRoomModerationAction.findFirst({
      where: {
        roomId: room.id,
        targetUserId: userId,
        action: "BAN",
        revokedAt: null,
        OR: [{ expiresAt: null }, { expiresAt: { gt: new Date() } }]
      },
      select: { id: true, expiresAt: true }
    });
    if (activeBan) return reply.code(403).send({ error: "ROOM_BANNED", expiresAt: activeBan.expiresAt?.toISOString() ?? null });
    if (userId !== room.hostId && await hasBlockedRoomPeer(userId, room.id)) {
      return reply.code(403).send({ error: "BLOCKED_ROOM_MEMBER" });
    }
    if (room.pinHash && (!body.data.pin || !(await argon2.verify(room.pinHash, body.data.pin)))) {
      return reply.code(403).send({ error: "ROOM_PIN_INVALID" });
    }
    try {
      await prisma.$transaction(async tx => {
        const transactionBan = await tx.voiceRoomModerationAction.findFirst({
          where: {
            roomId: room.id,
            targetUserId: userId,
            action: "BAN",
            revokedAt: null,
            OR: [{ expiresAt: null }, { expiresAt: { gt: new Date() } }]
          },
          select: { id: true, expiresAt: true }
        });
        if (transactionBan) throw new Error("ROOM_BANNED");
        const existing = await tx.voiceRoomMember.findUnique({
          where: { roomId_userId: { roomId: room.id, userId } }
        });
        if (existing) return;
        const count = await tx.voiceRoomMember.count({ where: { roomId: room.id } });
        if (count >= room.capacity) throw new Error("ROOM_FULL");
        await tx.voiceRoomMember.create({
          data: { roomId: room.id, userId, role: "LISTENER" }
        });
      }, { isolationLevel: "Serializable" });
    } catch (error) {
      if (error instanceof Error && error.message === "ROOM_FULL") {
        return reply.code(409).send({ error: "ROOM_FULL" });
      }
      if (error instanceof Error && error.message === "ROOM_BANNED") {
        return reply.code(403).send({ error: "ROOM_BANNED" });
      }
      return reply.code(409).send({ error: "ROOM_JOIN_CONFLICT" });
    }
    const [profile, member, memberCount] = await Promise.all([
      prisma.profile.findUnique({ where: { userId }, select: { username: true, hiddenRoomIdentity: true, anonymousEverywhere: true } }),
      prisma.voiceRoomMember.findUnique({
        where: { roomId_userId: { roomId: room.id, userId } },
        select: { role: true, seatIndex: true, isMuted: true }
      }),
      prisma.voiceRoomMember.count({ where: { roomId: room.id } })
    ]);
    const canPublishAudio = Boolean(member && canMemberPublishAudio(member.role, member.seatIndex, member.isMuted));
    const grantedRole = toRoomTokenRole(member?.role ?? "LISTENER", member?.seatIndex ?? null);
    const liveKit = await createLiveKitToken(
      userId,
      room.id,
      shouldUseHiddenRoomIdentity(profile?.hiddenRoomIdentity, profile?.anonymousEverywhere) ? "Gizli Kişi" : profile?.username ?? "Joyo user",
      canPublishAudio,
      Boolean(profile?.hiddenRoomIdentity || profile?.anonymousEverywhere)
    );
    return {
      room: toRoomDto(room, memberCount),
      liveKit,
      grantedRole,
      canPublishAudio,
      seatIndex: member?.seatIndex ?? null
    };
  });

  app.delete("/api/v1/rooms/:roomId", { config: { rateLimit: { max: 5, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    if (room.hostId !== userId) return reply.code(403).send({ error: "HOST_ONLY" });
    try {
      await deleteLiveKitRoom(room.id);
    } catch (error) {
      req.log.error({ err: error, roomId: room.id }, "LiveKit room deletion failed");
      return reply.code(503).send({ error: "VOICE_ROOM_CLOSE_FAILED" });
    }
    await flushRoomMicSessions(room.id);
    await prisma.$transaction([
      prisma.voiceRoom.update({ where: { id: room.id }, data: { isActive: false } }),
      prisma.voiceRoomMember.deleteMany({ where: { roomId: room.id } })
    ]);
    return reply.code(204).send();
  });

  app.post("/api/v1/rooms/:roomId/leave", { config: { rateLimit: { max: 12, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({
      where: { id: params.data.roomId },
      select: { id: true, hostId: true, isActive: true }
    });
    if (!room) return reply.code(204).send();

    // A host leaving ends the room; a listener leaving is removed from LiveKit
    // before persisted membership is deleted, so an old connection cannot linger.
    try {
      if (room.hostId === userId) {
        await deleteLiveKitRoom(room.id);
        await flushRoomMicSessions(room.id);
        await prisma.$transaction([
          prisma.voiceRoom.update({ where: { id: room.id }, data: { isActive: false } }),
          prisma.voiceRoomMember.deleteMany({ where: { roomId: room.id } })
        ]);
      } else {
        await removeLiveKitParticipant(room.id, userId);
        await flushRoomMicSessions(room.id, [userId]);
        await prisma.voiceRoomMember.deleteMany({
          where: { roomId: room.id, userId }
        });
      }
    } catch (error) {
      req.log.error({ err: error, roomId: room.id, userId }, "LiveKit room leave cleanup failed");
      return reply.code(503).send({ error: "VOICE_ROOM_LEAVE_FAILED" });
    }
    return reply.code(204).send();
  });

  // Room roster deliberately exposes only room-scoped opaque participant keys.
  // Real account IDs are never returned, including for hidden identities.
  app.get("/api/v1/rooms/:roomId/participants", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({
      where: { id: params.data.roomId },
      select: { id: true, hostId: true, isActive: true }
    });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const membership = await prisma.voiceRoomMember.findUnique({
      where: { roomId_userId: { roomId: room.id, userId } },
      select: { id: true, role: true }
    });
    if (!membership) return reply.code(403).send({ error: "ROOM_MEMBERSHIP_REQUIRED" });
    const members = await prisma.voiceRoomMember.findMany({
      where: { roomId: room.id },
      orderBy: [{ seatIndex: "asc" }, { joinedAt: "asc" }],
      select: { userId: true, role: true, seatIndex: true, isMuted: true, joinedAt: true }
    });
    const peerIds = members.map(member => member.userId).filter(id => id !== userId);
    const blocks = peerIds.length ? await prisma.userBlock.findMany({
      where: { OR: [{ blockerId: userId, blockedId: { in: peerIds } }, { blockerId: { in: peerIds }, blockedId: userId }] },
      select: { blockerId: true, blockedId: true }
    }) : [];
    const blockedIds = new Set(blocks.map(block => block.blockerId === userId ? block.blockedId : block.blockerId));
    const profiles = await prisma.profile.findMany({
      where: { userId: { in: members.map(member => member.userId) } },
      select: { userId: true, username: true, hiddenRoomIdentity: true, anonymousEverywhere: true, invisibleRoomEntry: true }
    });
    const profileByUser = new Map(profiles.map(profile => [profile.userId, profile]));
    const visibleMembers = members.filter(member =>
      !blockedIds.has(member.userId) &&
      canSeeRoomMember({
        viewerId: userId,
        viewerRole: membership.role,
        hostId: room.hostId,
        memberId: member.userId,
        invisibleRoomEntry: profileByUser.get(member.userId)?.invisibleRoomEntry
      })
    );
    return {
      roomId: room.id,
      participants: visibleMembers.map(member => {
        const profile = profileByUser.get(member.userId);
        const hidden = shouldUseHiddenRoomIdentity(profile?.hiddenRoomIdentity, profile?.anonymousEverywhere);
        return {
          participantKey: roomParticipantKey(room.id, member.userId),
          displayName: hidden ? "Gizli Kişi" : profile?.username ?? "Joyo üyesi",
          role: toRoomRosterRole(member.role, member.seatIndex),
          seatIndex: member.seatIndex,
          isMuted: member.isMuted,
          joinedAt: member.joinedAt.toISOString()
        };
      })
    };
  });

  // Token endpoint used by the Android client. Role is derived from persisted
  // membership; a client-supplied requestedRole is never trusted for privileges.
  app.post("/api/v1/rooms/:roomId/token", { config: { rateLimit: { max: 20, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    if (!liveKitReady()) return reply.code(503).send({ error: "VOICE_MEDIA_NOT_CONFIGURED" });
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      roomId: z.string().uuid(),
      requestedRole: z.string().max(24).optional()
    }).safeParse(req.body);
    if (!params.success || !body.success || body.data.roomId !== params.data.roomId) {
      return reply.code(400).send({ error: "INVALID_INPUT" });
    }
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const member = await prisma.voiceRoomMember.findUnique({
      where: { roomId_userId: { roomId: room.id, userId } }
    });
    if (!member) return reply.code(403).send({ error: "ROOM_MEMBERSHIP_REQUIRED" });
    if (userId !== room.hostId && await hasBlockedRoomPeer(userId, room.id)) {
      return reply.code(403).send({ error: "BLOCKED_ROOM_MEMBER" });
    }
    const profile = await prisma.profile.findUnique({ where: { userId }, select: { username: true, hiddenRoomIdentity: true, anonymousEverywhere: true } });
    const canPublishAudio = canMemberPublishAudio(member.role, member.seatIndex, member.isMuted);
    const hiddenIdentity = Boolean(profile?.hiddenRoomIdentity || profile?.anonymousEverywhere);
    const displayName = hiddenIdentity ? "Gizli Kişi" : profile?.username ?? "Joyo user";
    const token = await createLiveKitToken(userId, room.id, displayName, canPublishAudio, hiddenIdentity);
    return {
      roomId: room.id,
      serverUrl: token.url,
      participantToken: token.token,
      grantedRole: toRoomTokenRole(member.role, member.seatIndex),
      canPublishAudio,
      expiresAtMillis: token.expiresAtMillis,
      seatIndex: member.seatIndex
    };
  });

  // A room moderator can resolve a locally known account ID to a room-scoped opaque key.
  // The account ID is accepted only as lookup input and is never returned.
  app.post("/api/v1/rooms/:roomId/participants/key", { config: { rateLimit: { max: 20, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ targetUserId: z.string().uuid() }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({
      where: { id: params.data.roomId },
      select: { id: true, hostId: true, isActive: true }
    });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    if (!(await canManageRoom(room.id, userId, room.hostId))) {
      return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    }
    const target = await prisma.voiceRoomMember.findUnique({
      where: { roomId_userId: { roomId: room.id, userId: body.data.targetUserId } },
      select: { userId: true }
    });
    if (!target) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const targetProfile = await prisma.profile.findUnique({
      where: { userId: target.userId },
      select: { hiddenRoomIdentity: true, anonymousEverywhere: true }
    });
    if (shouldUseHiddenRoomIdentity(targetProfile?.hiddenRoomIdentity, targetProfile?.anonymousEverywhere)) {
      return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    }
    return { participantKey: roomParticipantKey(room.id, target.userId) };
  });

  // Room owner and assigned moderators can grant or revoke microphone seats.
  app.post("/api/v1/rooms/:roomId/seats/promote", { config: { rateLimit: { max: 12, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      targetUserId: z.string().uuid().optional(),
      participantKey: z.string().regex(/^[a-f0-9]{40}$/i).optional(),
      seatIndex: z.number().int().min(1).max(47).nullable().optional(),
      reason: z.string().max(240).optional()
    }).refine(value => Boolean(value.targetUserId) !== Boolean(value.participantKey)).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    if (!(await canManageRoom(room.id, userId, room.hostId))) return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const resolvedTargetUserId = body.data.participantKey
      ? await resolveRoomParticipant(room.id, body.data.participantKey)
      : body.data.targetUserId ?? null;
    if (!resolvedTargetUserId) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const target = await prisma.voiceRoomMember.findUnique({
      where: { roomId_userId: { roomId: room.id, userId: resolvedTargetUserId } }
    });
    if (!target) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    if (target.role === "HOST") return reply.code(409).send({ error: "HOST_SEAT_CANNOT_BE_CHANGED" });
    if (target.seatIndex !== null) return reply.code(409).send({ error: "MEMBER_ALREADY_HAS_SEAT" });
    let seatIndex = body.data.seatIndex ?? null;
    if (seatIndex === null) {
      const occupied = new Set((await prisma.voiceRoomMember.findMany({
        where: { roomId: room.id, seatIndex: { not: null } },
        select: { seatIndex: true }
      })).map(item => item.seatIndex));
      for (let index = 1; index < room.capacity; index++) {
        if (!occupied.has(index)) { seatIndex = index; break; }
      }
    }
    if (seatIndex === null || seatIndex >= room.capacity) {
      return reply.code(409).send({ error: "NO_AVAILABLE_SEAT" });
    }
    try {
      const promotion = await prisma.voiceRoomMember.updateMany({
        where: { id: target.id, seatIndex: null, role: target.role },
        data: roomSeatPromotionPatch(target.role, seatIndex)
      });
      if (promotion.count !== 1) return reply.code(409).send({ error: "ROOM_MEMBER_STATE_CHANGED" });
    } catch {
      return reply.code(409).send({ error: "SEAT_UNAVAILABLE" });
    }
    try {
      await syncLiveKitPublishPermission(room.id, target.userId, true);
    } catch (error) {
      await prisma.voiceRoomMember.updateMany({
        where: { id: target.id, seatIndex, role: target.role },
        data: roomSeatDemotionPatch(target.role)
      });
      await syncLiveKitPublishPermission(room.id, target.userId, target.role === "HOST" || target.seatIndex !== null).catch(rollbackError => {
        req.log.error({ err: rollbackError, roomId: room.id, targetUserId: target.userId }, "LiveKit promotion compensation failed");
      });
      req.log.error({ err: error, roomId: room.id, targetUserId: target.userId }, "LiveKit speaker promotion sync failed");
      return reply.code(503).send({ error: "VOICE_PERMISSION_SYNC_FAILED" });
    }
    return reply.code(200).send({ accepted: true, participantKey: roomParticipantKey(room.id, target.userId), seatIndex });
  });

  app.post("/api/v1/rooms/:roomId/seats/demote", { config: { rateLimit: { max: 12, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      targetUserId: z.string().uuid().optional(),
      participantKey: z.string().regex(/^[a-f0-9]{40}$/i).optional(),
      seatIndex: z.number().int().min(0).max(47).nullable().optional(),
      reason: z.string().max(240).optional()
    }).refine(value => Boolean(value.targetUserId) !== Boolean(value.participantKey)).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    if (!(await canManageRoom(room.id, userId, room.hostId))) return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const resolvedTargetUserId = body.data.participantKey
      ? await resolveRoomParticipant(room.id, body.data.participantKey)
      : body.data.targetUserId ?? null;
    if (!resolvedTargetUserId) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const target = await prisma.voiceRoomMember.findUnique({
      where: { roomId_userId: { roomId: room.id, userId: resolvedTargetUserId } }
    });
    if (!target) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    if (target.role === "HOST") return reply.code(409).send({ error: "HOST_SEAT_CANNOT_BE_CHANGED" });
    if (target.seatIndex === null) return reply.code(409).send({ error: "MEMBER_NOT_ON_SEAT" });
    const demotion = await prisma.voiceRoomMember.updateMany({
      where: { id: target.id, seatIndex: target.seatIndex, role: target.role },
      data: roomSeatDemotionPatch(target.role)
    });
    if (demotion.count !== 1) return reply.code(409).send({ error: "ROOM_MEMBER_STATE_CHANGED" });
    try {
      await syncLiveKitPublishPermission(room.id, target.userId, false);
    } catch (error) {
      await prisma.voiceRoomMember.updateMany({
        where: { id: target.id, seatIndex: null, role: target.role },
        data: roomSeatPromotionPatch(target.role, target.seatIndex)
      });
      await syncLiveKitPublishPermission(room.id, target.userId, target.role === "HOST" || target.seatIndex !== null).catch(rollbackError => {
        req.log.error({ err: rollbackError, roomId: room.id, targetUserId: target.userId }, "LiveKit demotion compensation failed");
      });
      req.log.error({ err: error, roomId: room.id, targetUserId: target.userId }, "LiveKit speaker demotion sync failed");
      return reply.code(503).send({ error: "VOICE_PERMISSION_SYNC_FAILED" });
    }
    return reply.code(200).send({ accepted: true, participantKey: roomParticipantKey(room.id, target.userId) });
  });


  // Mute is persisted and synchronized to an already connected LiveKit participant.
  app.post("/api/v1/rooms/:roomId/moderation/mute", { config: { rateLimit: { max: 20, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply);
    if (!actorId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      participantKey: z.string().regex(/^[a-f0-9]{40}$/i),
      muted: z.boolean(),
      reason: z.string().trim().max(240).default("")
    }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const actor = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: actorId } }, select: { role: true } });
    if (room.hostId !== actorId && actor?.role !== "MODERATOR") return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const targetId = await resolveRoomParticipant(room.id, body.data.participantKey);
    if (!targetId) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const target = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: targetId } } });
    if (!target) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    if (!canModerateTarget({ actorId, actorRole: actor?.role ?? null, hostId: room.hostId, targetId: target.userId, targetRole: target.role })) {
      return reply.code(403).send({ error: "MODERATION_TARGET_PROTECTED" });
    }
    const changed = await prisma.voiceRoomMember.updateMany({
      where: { id: target.id, role: target.role, isMuted: !body.data.muted },
      data: { isMuted: body.data.muted }
    });
    if (changed.count !== 1) return reply.code(409).send({ error: "ROOM_MEMBER_STATE_CHANGED" });
    try {
      await syncLiveKitPublishPermission(room.id, target.userId, canMemberPublishAudio(target.role, target.seatIndex, body.data.muted));
      await prisma.voiceRoomModerationAction.create({
        data: { roomId: room.id, actorUserId: actorId, targetUserId: target.userId, action: body.data.muted ? "MUTE" : "UNMUTE", reason: body.data.reason }
      });
    } catch (error) {
      await prisma.voiceRoomMember.updateMany({
        where: { id: target.id, isMuted: body.data.muted },
        data: { isMuted: target.isMuted }
      });
      await syncLiveKitPublishPermission(room.id, target.userId, canMemberPublishAudio(target.role, target.seatIndex, target.isMuted)).catch(rollbackError => {
        req.log.error({ err: rollbackError, roomId: room.id, targetUserId: target.userId }, "LiveKit mute compensation failed");
      });
      req.log.error({ err: error, roomId: room.id, targetUserId: target.userId }, "Room mute state or audit write failed");
      return reply.code(503).send({ error: "VOICE_PERMISSION_SYNC_FAILED" });
    }
    return { accepted: true, muted: body.data.muted, participantKey: roomParticipantKey(room.id, target.userId) };
  });

  // Kick removes the active media participant before deleting room membership.
  app.post("/api/v1/rooms/:roomId/moderation/kick", { config: { rateLimit: { max: 10, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply);
    if (!actorId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      participantKey: z.string().regex(/^[a-f0-9]{40}$/i),
      reason: z.string().trim().max(240).default("")
    }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const actor = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: actorId } }, select: { role: true } });
    if (room.hostId !== actorId && actor?.role !== "MODERATOR") return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const targetId = await resolveRoomParticipant(room.id, body.data.participantKey);
    if (!targetId) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const target = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: targetId } } });
    if (!target) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    if (!canModerateTarget({ actorId, actorRole: actor?.role ?? null, hostId: room.hostId, targetId: target.userId, targetRole: target.role })) return reply.code(403).send({ error: "MODERATION_TARGET_PROTECTED" });
    try {
      await removeLiveKitParticipant(room.id, target.userId);
      await flushRoomMicSessions(room.id, [target.userId]);
      await prisma.$transaction([
        prisma.voiceRoomModerationAction.create({ data: { roomId: room.id, actorUserId: actorId, targetUserId: target.userId, action: "KICK", reason: body.data.reason } }),
        prisma.voiceRoomMember.deleteMany({ where: { id: target.id, userId: target.userId } })
      ]);
    } catch (error) {
      req.log.error({ err: error, roomId: room.id, targetUserId: target.userId }, "Room kick failed");
      return reply.code(503).send({ error: "ROOM_KICK_FAILED" });
    }
    return { accepted: true };
  });

  // Ban persists independently of membership and is checked before every room join.
  app.post("/api/v1/rooms/:roomId/moderation/ban", { config: { rateLimit: { max: 8, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply);
    if (!actorId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      participantKey: z.string().regex(/^[a-f0-9]{40}$/i),
      reason: z.string().trim().max(240).default(""),
      durationHours: z.number().int().min(1).max(24 * 365).nullable().default(null)
    }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const actor = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: actorId } }, select: { role: true } });
    if (room.hostId !== actorId && actor?.role !== "MODERATOR") return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const targetId = await resolveRoomParticipant(room.id, body.data.participantKey);
    if (!targetId) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const target = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: targetId } } });
    if (!target) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    if (!canModerateTarget({ actorId, actorRole: actor?.role ?? null, hostId: room.hostId, targetId: target.userId, targetRole: target.role })) return reply.code(403).send({ error: "MODERATION_TARGET_PROTECTED" });
    const expiresAt = body.data.durationHours === null ? null : new Date(Date.now() + body.data.durationHours * 60 * 60 * 1000);
    try {
      await removeLiveKitParticipant(room.id, target.userId);
      await flushRoomMicSessions(room.id, [target.userId]);
      const banAction = await prisma.$transaction(async tx => {
        const action = await tx.voiceRoomModerationAction.create({
          data: { roomId: room.id, actorUserId: actorId, targetUserId: target.userId, action: "BAN", reason: body.data.reason, expiresAt }
        });
        await tx.voiceRoomMember.deleteMany({ where: { id: target.id, userId: target.userId } });
        return action;
      }, { isolationLevel: "Serializable" });
      return reply.code(200).send({ accepted: true, actionId: banAction.id, expiresAt: expiresAt?.toISOString() ?? null });
    } catch (error) {
      req.log.error({ err: error, roomId: room.id, targetUserId: target.userId }, "Room ban failed");
      return reply.code(503).send({ error: "ROOM_BAN_FAILED" });
    }
  });

  app.post("/api/v1/rooms/:roomId/moderation/unban", { config: { rateLimit: { max: 10, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply);
    if (!actorId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ actionId: z.string().uuid() }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    const actor = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: actorId } }, select: { role: true } });
    if (room.hostId !== actorId && actor?.role !== "MODERATOR") return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const now = new Date();
    const changed = await prisma.voiceRoomModerationAction.updateMany({
      where: {
        id: body.data.actionId,
        roomId: room.id,
        action: "BAN",
        revokedAt: null,
        OR: [{ expiresAt: null }, { expiresAt: { gt: now } }]
      },
      data: { revokedAt: now }
    });
    if (changed.count !== 1) return reply.code(404).send({ error: "ACTIVE_ROOM_BAN_NOT_FOUND" });
    return { accepted: true };
  });

  app.get("/api/v1/rooms/:roomId/moderation/actions", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply);
    if (!actorId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const query = z.object({ limit: z.coerce.number().int().min(1).max(100).default(30), before: z.coerce.date().optional() }).safeParse(req.query);
    if (!params.success || !query.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !(await canManageRoom(room.id, actorId, room.hostId))) return reply.code(403).send({ error: "ROOM_MODERATION_REQUIRED" });
    const actions = await prisma.voiceRoomModerationAction.findMany({
      where: { roomId: room.id, ...(query.data.before ? { createdAt: { lt: query.data.before } } : {}) },
      orderBy: { createdAt: "desc" },
      take: query.data.limit,
      select: { id: true, targetUserId: true, action: true, reason: true, createdAt: true, expiresAt: true, revokedAt: true }
    });
    return { actions: actions.map(action => ({ id: action.id, participantKey: roomParticipantKey(room.id, action.targetUserId), action: action.action, reason: action.reason, createdAt: action.createdAt.toISOString(), expiresAt: action.expiresAt?.toISOString() ?? null, revokedAt: action.revokedAt?.toISOString() ?? null })) };
  });



  // Only the room owner can grant or revoke moderator authority.
  app.post("/api/v1/rooms/:roomId/moderation/moderator", { config: { rateLimit: { max: 8, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply);
    if (!actorId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      participantKey: z.string().regex(/^[a-f0-9]{40}$/i),
      moderator: z.boolean(),
      reason: z.string().trim().max(240).default("")
    }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room || !room.isActive) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    if (room.hostId !== actorId) return reply.code(403).send({ error: "HOST_ONLY" });
    const targetId = await resolveRoomParticipant(room.id, body.data.participantKey);
    if (!targetId) return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    if (targetId === actorId) return reply.code(409).send({ error: "HOST_ROLE_CANNOT_BE_CHANGED" });
    const target = await prisma.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId: room.id, userId: targetId } } });
    if (!target || target.role === "HOST") return reply.code(404).send({ error: "ROOM_MEMBER_NOT_FOUND" });
    const nextRole = body.data.moderator ? "MODERATOR" : roleAfterModeratorRevocation(target.seatIndex);
    if (target.role === nextRole) return reply.code(409).send({ error: "ROOM_MEMBER_ROLE_UNCHANGED" });
    const changed = await prisma.voiceRoomMember.updateMany({
      where: { id: target.id, role: target.role, seatIndex: target.seatIndex },
      data: { role: nextRole }
    });
    if (changed.count !== 1) return reply.code(409).send({ error: "ROOM_MEMBER_STATE_CHANGED" });
    try {
      await syncLiveKitPublishPermission(room.id, target.userId, canMemberPublishAudio(nextRole, target.seatIndex, target.isMuted));
      await prisma.voiceRoomModerationAction.create({
        data: { roomId: room.id, actorUserId: actorId, targetUserId: target.userId, action: body.data.moderator ? "PROMOTE_MOD" : "REVOKE_MOD", reason: body.data.reason }
      });
    } catch (error) {
      await prisma.voiceRoomMember.updateMany({
        where: { id: target.id, role: nextRole, seatIndex: target.seatIndex },
        data: { role: target.role }
      });
      await syncLiveKitPublishPermission(room.id, target.userId, canMemberPublishAudio(target.role, target.seatIndex, target.isMuted)).catch(rollbackError => {
        req.log.error({ err: rollbackError, roomId: room.id, targetUserId: target.userId }, "Moderator role compensation failed");
      });
      req.log.error({ err: error, roomId: room.id, targetUserId: target.userId }, "Moderator role update failed");
      return reply.code(503).send({ error: "MODERATOR_ROLE_UPDATE_FAILED" });
    }
    return { accepted: true, moderator: body.data.moderator, participantKey: roomParticipantKey(room.id, target.userId) };
  });


}
