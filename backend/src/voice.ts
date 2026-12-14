import argon2 from "argon2";
import { SignJWT, jwtVerify } from "jose";
import { z } from "zod";
import type { FastifyInstance } from "fastify";
import { config } from "./config.js";
import { prisma } from "./db.js";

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

function liveKitReady() {
  return Boolean(config.LIVEKIT_URL && config.LIVEKIT_API_KEY && config.LIVEKIT_API_SECRET);
}

async function createLiveKitToken(userId: string, roomId: string, displayName: string, canPublish: boolean) {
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
    .setSubject(userId)
    .setIssuedAt()
    .setExpirationTime("10m")
    .sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
  return {
    url: config.LIVEKIT_URL,
    roomName,
    token,
    expiresAtMillis: Date.now() + 10 * 60 * 1000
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

export async function registerVoiceRoutes(app: FastifyInstance) {
  app.get("/api/v1/rooms", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const rooms = await prisma.voiceRoom.findMany({
      where: { isActive: true },
      orderBy: { createdAt: "desc" },
      take: 50,
      include: { _count: { select: { members: true } } }
    });
    return { rooms: rooms.map(room => toRoomDto(room, room._count.members)) };
  });

  app.post("/api/v1/rooms", { config: { rateLimit: { max: 5, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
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
    if (room.pinHash && (!body.data.pin || !(await argon2.verify(room.pinHash, body.data.pin)))) {
      return reply.code(403).send({ error: "ROOM_PIN_INVALID" });
    }
    try {
      await prisma.$transaction(async tx => {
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
      return reply.code(409).send({ error: "ROOM_JOIN_CONFLICT" });
    }
    const [profile, member, memberCount] = await Promise.all([
      prisma.profile.findUnique({ where: { userId }, select: { username: true } }),
      prisma.voiceRoomMember.findUnique({
        where: { roomId_userId: { roomId: room.id, userId } },
        select: { role: true, seatIndex: true }
      }),
      prisma.voiceRoomMember.count({ where: { roomId: room.id } })
    ]);
    const canPublish = member?.role === "HOST" || member?.seatIndex !== null;
    const liveKit = await createLiveKitToken(
      userId, room.id, profile?.username ?? "Joyo user", canPublish
    );
    return { room: toRoomDto(room, memberCount), liveKit };
  });

  app.delete("/api/v1/rooms/:roomId", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    const room = await prisma.voiceRoom.findUnique({ where: { id: params.data.roomId } });
    if (!room) return reply.code(404).send({ error: "ROOM_NOT_FOUND" });
    if (room.hostId !== userId) return reply.code(403).send({ error: "HOST_ONLY" });
    await prisma.voiceRoom.update({ where: { id: room.id }, data: { isActive: false } });
    return reply.code(204).send();
  });

  app.post("/api/v1/rooms/:roomId/leave", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ roomId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_INPUT" });
    await prisma.voiceRoomMember.deleteMany({
      where: { roomId: params.data.roomId, userId }
    });
    return reply.code(204).send();
  });
}
