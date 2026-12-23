import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { Prisma } from "@prisma/client";
import { z } from "zod";
import { prisma } from "./db.js";
import { calculateQuotaProgress, getUtcWeekWindow } from "./publisher-quota.js";

type AuthUser = (req: FastifyRequest, reply: FastifyReply, allowUnverified?: boolean) => Promise<string | null>;

export async function registerPublisherQuotaRoutes(app: FastifyInstance, authenticate: AuthUser) {
  const quotaAdmins = new Set(
    (process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean)
  );
  const requireQuotaAdmin = async (req: FastifyRequest, reply: FastifyReply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return null;
    if (!quotaAdmins.has(userId)) {
      reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
      return null;
    }
    return userId;
  };

  app.get("/api/v1/admin/publisher/quota-plans", async (req, reply) => {
    const adminId = await requireQuotaAdmin(req, reply);
    if (!adminId) return;
    const plans = await prisma.publisherQuotaPlan.findMany({ orderBy: [{ isActive: "desc" }, { name: "asc" }] });
    return plans.map(plan => ({
      id: plan.id, name: plan.name, agencyId: plan.agencyId,
      targetDiamonds: plan.targetDiamonds.toString(), targetMicMinutes: plan.targetMicMinutes,
      rewardDiamonds: plan.rewardDiamonds.toString(), isActive: plan.isActive
    }));
  });

  app.post("/api/v1/admin/publisher/quota-plans", async (req, reply) => {
    const adminId = await requireQuotaAdmin(req, reply);
    if (!adminId) return;
    const body = z.object({
      name: z.string().trim().min(2).max(80),
      targetDiamonds: z.string().regex(/^[1-9][0-9]{0,17}$/),
      targetMicMinutes: z.number().int().min(0).max(100000),
      rewardDiamonds: z.string().regex(/^[1-9][0-9]{0,17}$/),
      agencyId: z.string().uuid().nullable().optional()
    }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_QUOTA_PLAN" });
    if (body.data.agencyId && !(await prisma.agency.findUnique({ where: { id: body.data.agencyId }, select: { id: true } }))) {
      return reply.code(404).send({ error: "AGENCY_NOT_FOUND" });
    }
    try {
      const plan = await prisma.publisherQuotaPlan.create({ data: {
        name: body.data.name, targetDiamonds: BigInt(body.data.targetDiamonds),
        targetMicMinutes: body.data.targetMicMinutes, rewardDiamonds: BigInt(body.data.rewardDiamonds),
        agencyId: body.data.agencyId ?? null
      }});
      return reply.code(201).send({ id: plan.id, name: plan.name, created: true });
    } catch (error) {
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === "P2002") {
        return reply.code(409).send({ error: "QUOTA_PLAN_NAME_IN_USE" });
      }
      throw error;
    }
  });

  app.patch("/api/v1/admin/publisher/quota-plans/:planId", async (req, reply) => {
    const adminId = await requireQuotaAdmin(req, reply);
    if (!adminId) return;
    const params = z.object({ planId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      name: z.string().trim().min(2).max(80).optional(),
      targetDiamonds: z.string().regex(/^[1-9][0-9]{0,17}$/).optional(),
      targetMicMinutes: z.number().int().min(0).max(100000).optional(),
      rewardDiamonds: z.string().regex(/^[1-9][0-9]{0,17}$/).optional(),
      isActive: z.boolean().optional()
    }).strict().refine(value => Object.keys(value).length > 0).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_QUOTA_PLAN_UPDATE" });
    try {
      const plan = await prisma.publisherQuotaPlan.update({
        where: { id: params.data.planId },
        data: {
          ...(body.data.name !== undefined ? { name: body.data.name } : {}),
          ...(body.data.targetDiamonds !== undefined ? { targetDiamonds: BigInt(body.data.targetDiamonds) } : {}),
          ...(body.data.targetMicMinutes !== undefined ? { targetMicMinutes: body.data.targetMicMinutes } : {}),
          ...(body.data.rewardDiamonds !== undefined ? { rewardDiamonds: BigInt(body.data.rewardDiamonds) } : {}),
          ...(body.data.isActive !== undefined ? { isActive: body.data.isActive } : {})
        }
      });
      return { updated: true, id: plan.id, isActive: plan.isActive };
    } catch (error) {
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === "P2025") {
        return reply.code(404).send({ error: "QUOTA_PLAN_NOT_FOUND" });
      }
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === "P2002") {
        return reply.code(409).send({ error: "QUOTA_PLAN_NAME_IN_USE" });
      }
      throw error;
    }
  });

  app.get("/api/v1/admin/publisher/quota-claims", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const adminId = await requireQuotaAdmin(req, reply);
    if (!adminId) return;
    const query = z.object({
      page: z.coerce.number().int().min(1).max(10000).default(1),
      pageSize: z.coerce.number().int().min(1).max(100).default(25)
    }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_QUOTA_CLAIM_QUERY" });
    const where = {};
    const [total, claims] = await Promise.all([
      prisma.publisherQuotaClaim.count({ where }),
      prisma.publisherQuotaClaim.findMany({
        where, orderBy: [{ createdAt: "desc" }, { id: "desc" }],
        skip: (query.data.page - 1) * query.data.pageSize, take: query.data.pageSize,
        select: {
          id: true, userId: true, planId: true, weekStartsAt: true, weekEndsAt: true,
          rewardDiamonds: true, createdAt: true, plan: { select: { name: true } }
        }
      })
    ]);
    return {
      page: query.data.page, pageSize: query.data.pageSize, total,
      claims: claims.map(claim => ({
        id: claim.id, userId: claim.userId, planId: claim.planId, planName: claim.plan.name,
        weekStartsAt: claim.weekStartsAt.toISOString(), weekEndsAt: claim.weekEndsAt.toISOString(),
        rewardDiamonds: claim.rewardDiamonds.toString(), createdAt: claim.createdAt.toISOString()
      }))
    };
  });

  app.get("/api/v1/publisher/quota/history", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    reply.header("Cache-Control", "private, no-store, max-age=0");
    reply.header("Vary", "Authorization");
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const query = z.object({
      page: z.coerce.number().int().min(1).max(10000).default(1),
      pageSize: z.coerce.number().int().min(1).max(50).default(20)
    }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_QUOTA_HISTORY_QUERY" });
    const where = { userId };
    const [total, claims] = await Promise.all([
      prisma.publisherQuotaClaim.count({ where }),
      prisma.publisherQuotaClaim.findMany({
        where, orderBy: [{ createdAt: "desc" }, { id: "desc" }],
        skip: (query.data.page - 1) * query.data.pageSize, take: query.data.pageSize,
        select: {
          id: true, planId: true, weekStartsAt: true, weekEndsAt: true,
          rewardDiamonds: true, createdAt: true, plan: { select: { name: true } }
        }
      })
    ]);
    return {
      page: query.data.page, pageSize: query.data.pageSize, total,
      claims: claims.map(claim => ({
        id: claim.id, planId: claim.planId, planName: claim.plan.name,
        weekStartsAt: claim.weekStartsAt.toISOString(), weekEndsAt: claim.weekEndsAt.toISOString(),
        rewardDiamonds: claim.rewardDiamonds.toString(), createdAt: claim.createdAt.toISOString()
      }))
    };
  });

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
            id: params.data.planId, isActive: true,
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
      req.log.error({ err: error, userId, planId: params.data.planId }, "publisher quota claim failed");
      return reply.code(409).send({ error: "QUOTA_CLAIM_CONFLICT" });
    }
  });
}
