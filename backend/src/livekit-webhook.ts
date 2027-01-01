import { createHash, createHmac } from "node:crypto";
import { SignJWT } from "jose";
import type { FastifyInstance } from "fastify";
import { isLiveKitEventBeforeJoin, isStaleLiveKitEvent, verifyLiveKitWebhookSignature } from "./livekit-webhook-utils.js";
import { z } from "zod";
import { config } from "./config.js";
import { prisma } from "./db.js";
import { splitMicSessionByUtcWeek } from "./publisher-quota.js";

const eventSchema = z.object({
  event: z.string().min(1).max(64),
  createdAt: z.union([z.number().int().positive(), z.string().regex(/^[0-9]{1,16}$/)]).optional(),
  room: z.object({ name: z.string().min(1).max(128) }).passthrough(),
  participant: z.object({ identity: z.string().min(1).max(256) }).passthrough().optional(),
  track: z.object({
    sid: z.string().min(1).max(128).optional(),
    source: z.union([z.string(), z.number()]).optional(),
    type: z.union([z.string(), z.number()]).optional()
  }).passthrough().optional()
}).passthrough();

function identityFor(roomId: string, userId: string, hidden: boolean) {
  if (!hidden) return userId;
  return "hidden_" + createHmac("sha256", config.JWT_ACCESS_SECRET)
    .update(roomId + ":" + userId).digest("hex").slice(0, 40);
}

function isMicrophoneTrack(track: z.infer<typeof eventSchema>["track"]) {
  if (!track) return false;
  return track.source === "MICROPHONE" || track.source === 2;
}

function eventTime(seconds: number | string | undefined) {
  const now = Date.now();
  const parsedSeconds = seconds === undefined ? undefined : Number(seconds);
  const value = parsedSeconds === undefined ? now : parsedSeconds * 1000;
  if (!Number.isFinite(value) || value > now + 300_000 || value < now - 30 * 86400000) {
    throw new Error("INVALID_LIVEKIT_EVENT_TIME");
  }
  return new Date(value);
}

async function resolveMember(roomId: string, identity: string) {
  const members = await prisma.voiceRoomMember.findMany({
    where: { roomId },
    select: { userId: true, joinedAt: true }
  });
  const ids = members.map(member => member.userId);
  if (!ids.length) return null;
  const profiles = await prisma.profile.findMany({
    where: { userId: { in: ids } },
    select: { userId: true, hiddenRoomIdentity: true, anonymousEverywhere: true }
  });
  const hidden = new Map(profiles.map(profile => [profile.userId, Boolean(profile.hiddenRoomIdentity || profile.anonymousEverywhere)]));
  for (const member of members) {
    if (identityFor(roomId, member.userId, false) === identity ||
        identityFor(roomId, member.userId, Boolean(hidden.get(member.userId))) === identity) {
      return member;
    }
  }
  return null;
}

export async function registerLiveKitWebhookRoutes(app: FastifyInstance) {
  if (!app.hasContentTypeParser("application/webhook+json")) {
    app.addContentTypeParser("application/webhook+json", { parseAs: "buffer" }, (_request, body, done) => {
      done(null, body);
    });
  }

  app.post("/api/v1/webhooks/livekit", {
    config: { rateLimit: false },
    bodyLimit: 256 * 1024
  }, async (request, reply) => {
    if (!config.LIVEKIT_API_KEY || !config.LIVEKIT_API_SECRET) {
      return reply.code(503).send({ error: "LIVEKIT_NOT_CONFIGURED" });
    }
    const raw = request.body;
    if (!Buffer.isBuffer(raw) || raw.length === 0) return reply.code(400).send({ error: "INVALID_WEBHOOK_BODY" });
    const authorization = request.headers.authorization;
    if (typeof authorization !== "string" || authorization.length < 20 || authorization.startsWith("Bearer ")) {
      return reply.code(401).send({ error: "WEBHOOK_SIGNATURE_REQUIRED" });
    }

    try {
      await verifyLiveKitWebhookSignature(
        authorization, raw, config.LIVEKIT_API_KEY, config.LIVEKIT_API_SECRET
      );
    } catch {
      return reply.code(401).send({ error: "INVALID_WEBHOOK_SIGNATURE" });
    }

    let parsed: z.infer<typeof eventSchema>;
    try {
      parsed = eventSchema.parse(JSON.parse(raw.toString("utf8")));
    } catch {
      return reply.code(400).send({ error: "INVALID_WEBHOOK_EVENT" });
    }
    if (!["track_published", "track_unpublished", "track_muted", "track_unmuted", "participant_disconnected", "participant_joined", "room_finished"].includes(parsed.event)) {
      return reply.code(200).send({ received: true, ignored: true });
    }
    const roomMatch = /^joyo_([0-9a-f-]{36})$/i.exec(parsed.room.name);
    if (!roomMatch) return reply.code(400).send({ error: "INVALID_ROOM" });
    const roomId = roomMatch[1];

    if (parsed.event === "room_finished") {
      let finishedAt: Date;
      try { finishedAt = eventTime(parsed.createdAt); }
      catch { return reply.code(400).send({ error: "INVALID_LIVEKIT_EVENT_TIME" }); }
      const payloadHash = createHash("sha256").update(raw).digest("hex");
      try {
        await prisma.$transaction(async tx => {
          await tx.liveKitWebhookReceipt.create({
            data: { payloadHash, eventName: parsed.event, roomId }
          });
          const members = await tx.voiceRoomMember.findMany({
            where: { roomId },
            select: { userId: true, micSince: true }
          });
          for (const member of members) {
            if (member.micSince) await accrueSession(tx, member.userId, member.micSince, finishedAt);
          }
          await tx.voiceRoom.updateMany({ where: { id: roomId, isActive: true }, data: { isActive: false } });
          await tx.voiceRoomMember.deleteMany({ where: { roomId } });
          await tx.liveKitWebhookReceipt.update({ where: { payloadHash }, data: { processedAt: new Date() } });
        }, { isolationLevel: "Serializable" });
        return { received: true, roomClosed: true };
      } catch (error) {
        if (error && typeof error === "object" && "code" in error && error.code === "P2002") {
          return reply.code(200).send({ received: true, duplicate: true });
        }
        request.log.error({ err: error, roomId }, "LiveKit room-finished cleanup failed");
        return reply.code(503).send({ error: "ROOM_FINISH_PROCESSING_FAILED" });
      }
    }

    if (!parsed.participant?.identity) return reply.code(400).send({ error: "INVALID_ROOM_PARTICIPANT" });
    if (!["participant_disconnected", "participant_joined"].includes(parsed.event) && !isMicrophoneTrack(parsed.track)) {
      return reply.code(200).send({ received: true, ignored: true });
    }
    if (parsed.event === "participant_joined") {
      const member = await resolveMember(roomId, parsed.participant.identity);
      const activeModeration = member ? await prisma.voiceRoomModerationAction.findFirst({
        where: {
          roomId,
          targetUserId: member.userId,
          action: { in: ["BAN", "KICK"] },
          revokedAt: null,
          OR: [{ expiresAt: null }, { expiresAt: { gt: new Date() } }]
        },
        select: { id: true }
      }) : null;
      if (member && !activeModeration) {
        return reply.code(200).send({ received: true, removed: false });
      }
      const adminToken = await new SignJWT({ video: { room: parsed.room.name, roomAdmin: true } })
        .setProtectedHeader({ alg: "HS256", typ: "JWT" })
        .setIssuer(config.LIVEKIT_API_KEY)
        .setSubject("joyo-webhook-enforcer")
        .setIssuedAt()
        .setExpirationTime("60s")
        .sign(new TextEncoder().encode(config.LIVEKIT_API_SECRET));
      const baseUrl = config.LIVEKIT_URL!.replace(/^wss:/, "https:").replace(/^ws:/, "http:").replace(/\/$/, "");
      const removal = await fetch(baseUrl + "/twirp/livekit.RoomService/RemoveParticipant", {
        method: "POST",
        headers: { Authorization: "Bearer " + adminToken, "Content-Type": "application/json" },
        body: JSON.stringify({ room: parsed.room.name, identity: parsed.participant.identity })
      });
      if (!removal.ok && removal.status !== 404) {
        request.log.error({ roomId, status: removal.status }, "LiveKit unauthorized participant removal failed");
        return reply.code(503).send({ error: "UNAUTHORIZED_PARTICIPANT_REMOVAL_FAILED" });
      }
      return reply.code(200).send({ received: true, removed: true });
    }
    let eventAt: Date;
    try { eventAt = eventTime(parsed.createdAt); }
    catch { return reply.code(400).send({ error: "INVALID_LIVEKIT_EVENT_TIME" }); }
    const payloadHash = createHash("sha256").update(raw).digest("hex");
    try {
      const member = await resolveMember(roomId, parsed.participant.identity);
      if (!member) return reply.code(200).send({ received: true, ignored: true });
      const result = await prisma.$transaction(async tx => {
        await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${roomId + ":" + member.userId}, 0))`;
        await tx.liveKitWebhookReceipt.create({
          data: { payloadHash, eventName: parsed.event, roomId }
        });
        const current = await tx.voiceRoomMember.findUnique({
          where: { roomId_userId: { roomId, userId: member.userId } },
          select: { joinedAt: true, micSince: true, micTrackSid: true, micLastEventAt: true }
        });
        if (!current || isLiveKitEventBeforeJoin(eventAt, current.joinedAt) ||
            isStaleLiveKitEvent(eventAt, current.micLastEventAt)) {
          await tx.liveKitWebhookReceipt.update({ where: { payloadHash }, data: { processedAt: new Date() } });
          return { applied: false, reason: "STALE_OR_LEFT" };
        }

        let start = current.micSince;
        let trackSid = current.micTrackSid;
        if (parsed.event === "track_published" || parsed.event === "track_unmuted") {
          if (!start) {
            start = eventAt;
            trackSid = parsed.track?.sid ?? null;
          }
        } else if (parsed.event === "track_unpublished" || parsed.event === "track_muted") {
          if (!start || (current.micTrackSid && parsed.track?.sid && current.micTrackSid !== parsed.track.sid)) {
            await tx.voiceRoomMember.update({
              where: { roomId_userId: { roomId, userId: member.userId } },
              data: { micLastEventAt: eventAt }
            });
            await tx.liveKitWebhookReceipt.update({ where: { payloadHash }, data: { processedAt: new Date() } });
            return { applied: false, reason: "NO_MATCHING_MIC_SESSION" };
          }
          await accrueSession(tx, member.userId, start, eventAt);
          start = null;
          trackSid = null;
        } else if (parsed.event === "participant_disconnected") {
          if (start) await accrueSession(tx, member.userId, start, eventAt);
          start = null;
          trackSid = null;
        }

        await tx.voiceRoomMember.update({
          where: { roomId_userId: { roomId, userId: member.userId } },
          data: { micSince: start, micTrackSid: trackSid, micLastEventAt: eventAt }
        });
        await tx.liveKitWebhookReceipt.update({ where: { payloadHash }, data: { processedAt: new Date() } });
        return { applied: true };
      }, { isolationLevel: "Serializable" });
      return { received: true, ...result };
    } catch (error) {
      if (error && typeof error === "object" && "code" in error && error.code === "P2002") {
        return reply.code(200).send({ received: true, duplicate: true });
      }
      request.log.error({ err: error, roomId, event: parsed.event }, "LiveKit webhook processing failed");
      return reply.code(503).send({ error: "WEBHOOK_PROCESSING_FAILED" });
    }
  });
}

async function accrueSession(tx: any, userId: string, start: Date, end: Date) {
  for (const segment of splitMicSessionByUtcWeek(start, end)) {
    await tx.publisherMicTime.upsert({
      where: {
        userId_weekStartsAt_weekEndsAt: {
          userId, weekStartsAt: segment.weekStartsAt, weekEndsAt: segment.weekEndsAt
        }
      },
      create: {
        userId, weekStartsAt: segment.weekStartsAt, weekEndsAt: segment.weekEndsAt,
        seconds: segment.seconds
      },
      update: { seconds: { increment: segment.seconds } }
    });
  }
}
