import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { prisma } from "./db.js";

type AuthUser = (req: FastifyRequest, reply: FastifyReply) => Promise<string | null>;
const HIDDEN_IDENTITY_WEALTH_XP = 40_000n;

async function getProgress(userId: string) {
  const [sent, received, profile] = await Promise.all([
    prisma.roomGift.aggregate({ where: { senderId: userId }, _sum: { coinCost: true } }),
    prisma.roomGift.aggregate({ where: { recipientId: userId }, _sum: { diamondReward: true } }),
    prisma.profile.findUnique({ where: { userId }, select: { hiddenRoomIdentity: true } })
  ]);
  const wealthXp = sent._sum.coinCost ?? 0n;
  const charmXp = received._sum.diamondReward ?? 0n;
  return {
    wealthXp: wealthXp.toString(),
    charmXp: charmXp.toString(),
    hiddenIdentityUnlocked: wealthXp >= HIDDEN_IDENTITY_WEALTH_XP,
    hiddenIdentityEnabled: profile?.hiddenRoomIdentity ?? false
  };
}

export async function registerProgressionRoutes(app: FastifyInstance, authenticate: AuthUser) {
  app.get("/api/v1/progression/me", async (req, reply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return;
    return getProgress(userId);
  });

  app.put("/api/v1/progression/me/hidden-identity", {
    config: { rateLimit: { max: 10, timeWindow: "1 minute" } }
  }, async (req, reply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const body = req.body as { enabled?: unknown } | undefined;
    if (typeof body?.enabled !== "boolean") {
      return reply.code(400).send({ error: "INVALID_INPUT" });
    }

    const progress = await getProgress(userId);
    if (body.enabled && BigInt(progress.wealthXp) < HIDDEN_IDENTITY_WEALTH_XP) {
      return reply.code(403).send({
        error: "HIDDEN_IDENTITY_TIER_REQUIRED",
        requiredWealthXp: HIDDEN_IDENTITY_WEALTH_XP.toString(),
        currentWealthXp: progress.wealthXp
      });
    }

    if (progress.hiddenIdentityEnabled !== body.enabled) {
      // A user may change the privacy preference without leaving the room,
      // but must first step down from every microphone seat. Room membership
      // remains intact; the new LiveKit identity is used on the next token
      // connection/reconnection.
      const activeMicSeats = await prisma.voiceRoomMember.count({
        where: { userId, seatIndex: { not: null }, role: { not: "HOST" } }
      });
      if (activeMicSeats > 0) {
        return reply.code(409).send({ error: "STEP_DOWN_FROM_MIC_BEFORE_CHANGING_HIDDEN_IDENTITY" });
      }
    }

    await prisma.profile.upsert({
      where: { userId },
      create: { userId, hiddenRoomIdentity: body.enabled },
      update: { hiddenRoomIdentity: body.enabled }
    });
    return getProgress(userId);
  });
}
