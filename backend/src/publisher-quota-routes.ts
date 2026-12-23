import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { Prisma } from "@prisma/client";
import { prisma } from "./db.js";
import { calculateQuotaProgress, getUtcWeekWindow } from "./publisher-quota.js";

type AuthUser = (req: FastifyRequest, reply: FastifyReply, allowUnverified?: boolean) => Promise<string | null>;

export async function registerPublisherQuotaRoutes(app: FastifyInstance, authenticate: AuthUser) {
  app.get("/api/v1/publisher/quota", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    reply.header("Cache-Control", "private, no-store, max-age=0");
    reply.header("Vary", "Authorization");
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const { startsAt, endsAt } = getUtcWeekWindow(new Date());
    const membership = await prisma.agencyMember.findFirst({
      where: { userId, status: "ACTIVE", role: "PUBLISHER", agency: { status: "ACTIVE" } },
      select: { agencyId: true }
    });
    const [plans, gifts, micTime, claims] = await Promise.all([
      prisma.publisherQuotaPlan.findMany({
        where: { isActive: true, OR: [{ agencyId: null }, ...(membership ? [{ agencyId: membership.agencyId }] : [])] },
        orderBy: [{ targetDiamonds: "asc" }, { targetMicMinutes: "asc" }]
      }),
      prisma.roomGift.aggregate({
        where: { recipientId: userId, createdAt: { gte: startsAt, lt: endsAt } },
        _sum: { diamondReward: true }
      }),
      prisma.publisherMicTime.findUnique({
        where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt: startsAt, weekEndsAt: endsAt } }
      }),
      prisma.publisherQuotaClaim.findMany({
        where: { userId, weekStartsAt: startsAt, weekEndsAt: endsAt },
        select: { planId: true, rewardDiamonds: true, createdAt: true }
      })
    ]);
    const diamonds = gifts._sum.diamondReward ?? 0n;
    const micSeconds = micTime?.seconds ?? 0;
    const claimed = new Map(claims.map(item => [item.planId, item]));
    return {
      weekStartsAt: startsAt.toISOString(),
      weekEndsAt: endsAt.toISOString(),
      isActivePublisher: Boolean(membership),
      diamonds: diamonds.toString(),
      micSeconds,
      micMinutes: Math.floor(micSeconds / 60),
      plans: plans.map(plan => {
        const progress = calculateQuotaProgress({
          diamonds, micSeconds, targetDiamonds: plan.targetDiamonds, targetMicMinutes: plan.targetMicMinutes
        });
        const claim = claimed.get(plan.id);
        return {
          id: plan.id, name: plan.name, targetDiamonds: plan.targetDiamonds.toString(),
          targetMicMinutes: plan.targetMicMinutes, rewardDiamonds: plan.rewardDiamonds.toString(),
          ...progress, claimed: Boolean(claim),
          claimedAt: claim?.createdAt.toISOString() ?? null
        };
      })
    };
  });

  app.post("/api/v1/publisher/quota/:planId/claim", { config: { rateLimit: { max: 5, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const params = req.params as { planId?: string };
    if (typeof params.planId !== "string" || !/^[0-9a-f-]{36}$/i.test(params.planId)) {
      return reply.code(400).send({ error: "INVALID_QUOTA_PLAN_ID" });
    }
    const { startsAt, endsAt } = getUtcWeekWindow(new Date());
    try {
      const result = await prisma.$transaction(async tx => {
        await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${userId + ":" + startsAt.toISOString()}, 0))`;
        const existing = await tx.publisherQuotaClaim.findUnique({
          where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt: startsAt, weekEndsAt: endsAt } }
        });
        if (existing) return { duplicate: true, rewardDiamonds: existing.rewardDiamonds.toString() };
        const membership = await tx.agencyMember.findFirst({
          where: { userId, status: "ACTIVE", role: "PUBLISHER", agency: { status: "ACTIVE" } },
          select: { agencyId: true }
        });
        if (!membership) throw new Error("ACTIVE_PUBLISHER_REQUIRED");
        const plan = await tx.publisherQuotaPlan.findFirst({
          where: {
            id: params.planId, isActive: true,
            OR: [{ agencyId: null }, { agencyId: membership.agencyId }]
          }
        });
        if (!plan) throw new Error("QUOTA_PLAN_NOT_FOUND");
        const [giftTotal, micTime] = await Promise.all([
          tx.roomGift.aggregate({
            where: { recipientId: userId, createdAt: { gte: startsAt, lt: endsAt } },
            _sum: { diamondReward: true }
          }),
          tx.publisherMicTime.findUnique({
            where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt: startsAt, weekEndsAt: endsAt } }
          })
        ]);
        const progress = calculateQuotaProgress({
          diamonds: giftTotal._sum.diamondReward ?? 0n,
          micSeconds: micTime?.seconds ?? 0,
          targetDiamonds: plan.targetDiamonds,
          targetMicMinutes: plan.targetMicMinutes
        });
        if (!progress.eligible) throw new Error("QUOTA_NOT_REACHED");
        const wallet = await tx.walletAccount.upsert({ where: { userId }, create: { userId }, update: {} });
        const updatedWallet = await tx.walletAccount.update({
          where: { userId }, data: { diamondBalance: { increment: plan.rewardDiamonds } }
        });
        const ledger = await tx.walletLedgerEntry.create({ data: {
          userId, type: "PUBLISHER_QUOTA_REWARD", category: "BONUS", status: "COMPLETED",
          amountCoins: 0n, amountDiamonds: plan.rewardDiamonds,
          coinBalanceAfter: updatedWallet.coinBalance, diamondBalanceAfter: updatedWallet.diamondBalance,
          description: "Haftalık yayıncı kota ödülü: " + plan.name,
          referenceCode: "publisher-quota:" + plan.id + ":" + startsAt.toISOString()
        }});
        await tx.publisherQuotaClaim.create({ data: {
          userId, planId: plan.id, weekStartsAt: startsAt, weekEndsAt: endsAt,
          rewardDiamonds: plan.rewardDiamonds, ledgerEntryId: ledger.id
        }});
        return { duplicate: false, rewardDiamonds: plan.rewardDiamonds.toString(), newDiamondBalance: updatedWallet.diamondBalance.toString() };
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      return { claimed: true, ...result };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "ACTIVE_PUBLISHER_REQUIRED") return reply.code(403).send({ error: message });
      if (message === "QUOTA_PLAN_NOT_FOUND") return reply.code(404).send({ error: message });
      if (message === "QUOTA_NOT_REACHED") return reply.code(409).send({ error: message });
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === "P2002") {
        const claim = await prisma.publisherQuotaClaim.findUnique({
          where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt: startsAt, weekEndsAt: endsAt } }
        });
        if (claim) return { claimed: true, duplicate: true, rewardDiamonds: claim.rewardDiamonds.toString() };
      }
      req.log.error({ err: error, userId, planId: params.planId }, "publisher quota claim failed");
      return reply.code(409).send({ error: "QUOTA_CLAIM_CONFLICT" });
    }
  });
}
