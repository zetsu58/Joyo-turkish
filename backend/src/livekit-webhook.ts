import { createHash, createHmac, timingSafeEqual } from "node:crypto";
import type { FastifyInstance } from "fastify";
import { jwtVerify } from "jose";
import { z } from "zod";
import { config } from "./config.js";
import { prisma } from "./db.js";

const eventSchema = z.object({
  event: z.string().min(1).max(64),
  createdAt: z.number().int().positive().optional(),
  room: z.object({ name: z.string().min(1).max(128) }).passthrough(),
  participant: z.object({ identity: z.string().min(1).max(256) }).passthrough().optional(),
  track: z.object({
    sid: z.string().min(1).max(128).optional(),
    source: z.union([z.string(), z.number()]).optional(),
    type: z.union([z.string(), z.number()]).optional()
  }).passthrough().optional()
}).passthrough();

export function splitMicSessionByUtcWeek(startedAt: Date, endedAt: Date) {
  const start = startedAt.getTime();
  const end = endedAt.getTime();
  if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) throw new Error("INVALID_MIC_SESSION");
  const segments: Array<{ weekStartsAt: Date; weekEndsAt: Date; seconds: number }> = [];
  let cursor = start;
  while (cursor < end) {
    const at = new Date(cursor);
    const weekStartsAt = new Date(Date.UTC(at.getUTCFullYear(), at.getUTCMonth(), at.getUTCDate()));
    weekStartsAt.setUTCDate(weekStartsAt.getUTCDate() - ((weekStartsAt.getUTCDay() + 6) % 7));
    const weekEndsAt = new Date(weekStartsAt.getTime() + 7 * 86400000);
    const segmentEnd = Math.min(end, weekEndsAt.getTime());
    const seconds = Math.floor((segmentEnd - cursor) / 1000);
    if (seconds > 0) segments.push({ weekStartsAt, weekEndsAt, seconds });
    cursor = segmentEnd;
  }
  return segments;
}

function identityFor(roomId: string, userId: string, hidden: boolean) {
  if (!hidden) return userId;
  return "hidden_" + createHmac("sha256", config.JWT_ACCESS_SECRET)
    .update(roomId + ":" + userId).digest("hex").slice(0, 40);
}

function isMicrophoneTrack(track: z.infer<typeof eventSchema>["track"]) {
  if (!track) return false;
  return track.source === "MICROPHONE" || track.source === 2;
}

function eventTime(seconds: number | undefined) {
  const now = Date.now();
  const value = seconds === undefined ? now : seconds * 1000;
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
    select: { userId: true, hiddenRoomIdentity: true }
  });
  const hidden = new Map(profiles.map(profile => [profile.userId, profile.hiddenRoomIdentity]));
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
    if (typeof authorization !== "string" || !authorization.startsWith("Bearer ")) {
      return reply.code(401).send({ error: "WEBHOOK_SIGNATURE_REQUIRED" });
    }

    try {
      const token = authorization.slice(7);
      const verified = await jwtVerify(token, new TextEncoder().encode(config.LIVEKIT_API_SECRET), {
        issuer: config.LIVEKIT_API_KEY,
        algorithms: ["HS256"]
      });
      const digest = createHash("sha256").update(raw).digest("hex");
      const signedDigest = verified.payload.sha256;
      if (typeof signedDigest !== "string") throw new Error("MISSING_BODY_DIGEST");
      const expected = Buffer.from(digest, "hex");
      const supplied = Buffer.from(signedDigest, "hex");
      if (expected.length !== supplied.length || !timingSafeEqual(expected, supplied)) {
        throw new Error("WEBHOOK_BODY_DIGEST_MISMATCH");
      }
    } catch {
      return reply.code(401).send({ error: "INVALID_WEBHOOK_SIGNATURE" });
    }

    let parsed: z.infer<typeof eventSchema>;
    try {
      parsed = eventSchema.parse(JSON.parse(raw.toString("utf8")));
    } catch {
      return reply.code(400).send({ error: "INVALID_WEBHOOK_EVENT" });
    }
    if (!["track_published", "track_unpublished", "participant_disconnected"].includes(parsed.event)) {
      return reply.code(200).send({ received: true, ignored: true });
    }
    const roomMatch = /^joyo_([0-9a-f-]{36})$/i.exec(parsed.room.name);
    if (!roomMatch || !parsed.participant?.identity) {
      return reply.code(400).send({ error: "INVALID_ROOM_OR_PARTICIPANT" });
    }
    if (parsed.event !== "participant_disconnected" && !isMicrophoneTrack(parsed.track)) {
      return reply.code(200).send({ received: true, ignored: true });
    }

    const roomId = roomMatch[1];
    const eventAt = eventTime(parsed.createdAt);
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
        if (!current || eventAt < current.joinedAt ||
            (current.micLastEventAt && eventAt <= current.micLastEventAt)) {
          await tx.liveKitWebhookReceipt.update({ where: { payloadHash }, data: { processedAt: new Date() } });
          return { applied: false, reason: "STALE_OR_LEFT" };
        }

        let start = current.micSince;
        let trackSid = current.micTrackSid;
        if (parsed.event === "track_published") {
          if (!start) {
            start = eventAt;
            trackSid = parsed.track?.sid ?? null;
          }
        } else if (parsed.event === "track_unpublished") {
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
