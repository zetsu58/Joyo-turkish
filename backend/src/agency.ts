import { jwtVerify } from "jose";
import { z } from "zod";
import type { FastifyInstance } from "fastify";
import { config } from "./config.js";
import { prisma } from "./db.js";

const accessKey = new TextEncoder().encode(config.JWT_ACCESS_SECRET);

// Values transcribed from the supplied SoMatch commission table.
// Thresholds are inclusive; N is the 0–1M fallback band.
export const AGENCY_COMMISSION_TIERS = [
  { tier: "S", minDiamonds: 200_000_000n, rate: 60 },
  { tier: "A", minDiamonds: 100_000_000n, rate: 57 },
  { tier: "B", minDiamonds: 50_000_000n, rate: 54 },
  { tier: "C", minDiamonds: 30_000_000n, rate: 51 },
  { tier: "D", minDiamonds: 10_000_000n, rate: 48 },
  { tier: "E", minDiamonds: 5_000_000n, rate: 45 },
  { tier: "F", minDiamonds: 1_000_000n, rate: 42 },
  { tier: "N", minDiamonds: 0n, rate: 40 }
] as const;

// All 18 publisher thresholds from the supplied weekly bonus table.
// The bonus is 80% of eligible weekly diamonds, rounded down to a whole diamond.
export const PUBLISHER_WEEKLY_BONUS_THRESHOLDS = [
  5_000n, 15_000n, 25_000n, 50_000n, 150_000n, 350_000n,
  500_000n, 1_000_000n, 1_750_000n, 2_500_000n, 3_750_000n,
  5_000_000n, 7_500_000n, 15_000_000n, 22_500_000n,
  30_000_000n, 40_000_000n, 50_000_000n
] as const;

export function calculateAgencyCommission(totalDiamonds: bigint) {
  const safeTotal = totalDiamonds < 0n ? 0n : totalDiamonds;
  const tier = AGENCY_COMMISSION_TIERS.find(item => safeTotal >= item.minDiamonds)!;
  return {
    tier: tier.tier,
    commissionRate: tier.rate,
    commissionDiamonds: safeTotal * BigInt(tier.rate) / 100n
  };
}

export function calculatePublisherWeeklyBonus(weeklyDiamonds: bigint, isActivePublisher: boolean) {
  const safeTotal = weeklyDiamonds < 0n ? 0n : weeklyDiamonds;
  const threshold = [...PUBLISHER_WEEKLY_BONUS_THRESHOLDS].reverse().find(value => safeTotal >= value) ?? null;
  const bonusDiamonds = isActivePublisher && threshold !== null ? safeTotal * 80n / 100n : 0n;
  return {
    thresholdDiamonds: threshold,
    bonusRate: isActivePublisher && threshold !== null ? 80 : 0,
    bonusDiamonds
  };
}

async function requireVerifiedUser(req: any, reply: any): Promise<string | null> {
  const header = req.headers.authorization;
  if (typeof header !== "string" || !header.startsWith("Bearer ")) {
    reply.code(401).send({ error: "UNAUTHORIZED" }); return null;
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
    return userId;
  } catch {
    reply.code(401).send({ error: "INVALID_ACCESS_TOKEN" }); return null;
  }
}

const asString = (value: bigint) => value.toString();

export async function registerAgencyRoutes(app: FastifyInstance) {
  // Android-compatible policy endpoint. BigInt values are serialized as decimal strings.
  app.get("/api/v1/agencies/tier-policy", async () => AGENCY_COMMISSION_TIERS.map(item => ({
    grade: item.tier,
    commissionPercent: item.rate,
    minWeeklyDiamonds: Number(item.minDiamonds)
  })));

  // Read-only weekly state. Claim/credit remains disabled until a server-side
  // wallet ledger and idempotent payout transaction are implemented.
  app.get("/api/v1/agencies/weekly-bonus", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const now = new Date();
    const weekStartsAt = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
    const weekday = weekStartsAt.getUTCDay();
    weekStartsAt.setUTCDate(weekStartsAt.getUTCDate() - ((weekday + 6) % 7));
    const weekEndsAt = new Date(weekStartsAt.getTime() + 7 * 24 * 60 * 60 * 1000);
    const bonus = await prisma.publisherWeeklyBonus.findUnique({
      where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt, weekEndsAt } }
    });
    const currentWeekDiamondsBigInt = bonus?.eligibleDiamonds ?? 0n;
    const currentWeekDiamonds = Number(currentWeekDiamondsBigInt);
    const claimableBonusDiamonds = bonus?.status === "APPROVED" ? Number(bonus.bonusDiamonds) : 0;
    return {
      periodId: weekStartsAt.toISOString().slice(0, 10),
      periodLabel: `${weekStartsAt.toISOString().slice(0, 10)} – ${weekEndsAt.toISOString().slice(0, 10)}`,
      currentWeekDiamonds,
      maxBonusPercent: 80,
      claimableBonusDiamonds,
      thresholds: PUBLISHER_WEEKLY_BONUS_THRESHOLDS.map((threshold, index) => ({
        stepIndex: index + 1,
        requiredDiamonds: Number(threshold),
        rewardLabel: `%80 bonus — ${threshold.toString()} elmas eşiği`,
        isReached: currentWeekDiamondsBigInt >= threshold
      }))
    };
  });

  app.get("/api/v1/agency/policies", async () => ({
    agencyCommission: AGENCY_COMMISSION_TIERS.map(item => ({
      tier: item.tier, minDiamonds: asString(item.minDiamonds), commissionRate: item.rate
    })),
    publisherWeeklyBonus: {
      bonusRate: 80,
      minimumDiamonds: "5000",
      thresholds: PUBLISHER_WEEKLY_BONUS_THRESHOLDS.map(asString)
    }
  }));

  app.get("/api/v1/agency/me", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const membership = await prisma.agencyMember.findFirst({
      where: { userId, status: "ACTIVE", agency: { status: "ACTIVE" } },
      include: { agency: { select: { id: true, name: true, status: true, ownerId: true } } }
    });
    const [periods, bonuses] = await Promise.all([
      membership ? prisma.agencyPeriod.findMany({
        where: { agencyId: membership.agencyId }, orderBy: { startsAt: "desc" }, take: 12
      }) : Promise.resolve([]),
      prisma.publisherWeeklyBonus.findMany({
        where: { userId }, orderBy: { weekStartsAt: "desc" }, take: 12
      })
    ]);
    return {
      membership: membership ? {
        agencyId: membership.agency.id, agencyName: membership.agency.name,
        role: membership.role, joinedAt: membership.joinedAt.toISOString()
      } : null,
      agencyPeriods: periods.map(period => ({
        id: period.id, startsAt: period.startsAt.toISOString(), endsAt: period.endsAt.toISOString(),
        totalDiamonds: asString(period.totalDiamonds), tier: period.tier,
        commissionRate: period.commissionRate, commissionDiamonds: asString(period.commissionDiamonds),
        status: period.status
      })),
      publisherWeeklyBonuses: bonuses.map(bonus => ({
        id: bonus.id, weekStartsAt: bonus.weekStartsAt.toISOString(), weekEndsAt: bonus.weekEndsAt.toISOString(),
        eligibleDiamonds: asString(bonus.eligibleDiamonds), bonusDiamonds: asString(bonus.bonusDiamonds),
        isActivePublisher: bonus.isActivePublisher, status: bonus.status
      }))
    };
  });

  app.post("/api/v1/agency", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const parsed = z.object({ name: z.string().trim().min(2).max(80) }).safeParse(req.body);
    if (!parsed.success) return reply.code(400).send({ error: "INVALID_AGENCY_NAME" });
    const existing = await prisma.agencyMember.findFirst({
      where: { userId, status: "ACTIVE", role: "OWNER", agency: { status: "ACTIVE" } }
    });
    if (existing) return reply.code(409).send({ error: "AGENCY_ALREADY_OWNED" });
    const agency = await prisma.agency.create({
      data: {
        name: parsed.data.name,
        ownerId: userId,
        members: { create: { userId, role: "OWNER", status: "ACTIVE" } }
      },
      select: { id: true, name: true, members: { where: { userId }, select: { role: true, joinedAt: true }, take: 1 } }
    });
    const membership = agency.members[0]!;
    return reply.code(201).send({
      agencyId: agency.id, agencyName: agency.name, role: membership.role,
      joinedAt: membership.joinedAt.toISOString()
    });
  });

  app.post("/api/v1/agency/:agencyId/members", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const params = z.object({ agencyId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ userId: z.string().uuid(), role: z.enum(["PUBLISHER", "ADMIN"]).default("PUBLISHER") }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_MEMBER_REQUEST" });
    if (body.data.userId === userId) return reply.code(400).send({ error: "CANNOT_ADD_SELF" });
    const actor = await prisma.agencyMember.findFirst({
      where: { agencyId: params.data.agencyId, userId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] }, agency: { status: "ACTIVE" } }
    });
    if (!actor) return reply.code(403).send({ error: "AGENCY_PERMISSION_DENIED" });
    const target = await prisma.user.findUnique({ where: { id: body.data.userId }, select: { id: true, status: true, emailVerifiedAt: true } });
    if (!target || target.status !== "ACTIVE" || !target.emailVerifiedAt) return reply.code(404).send({ error: "ELIGIBLE_USER_NOT_FOUND" });
    const current = await prisma.agencyMember.findFirst({
      where: { userId: target.id, status: "ACTIVE", agency: { status: "ACTIVE" } }
    });
    if (current) return reply.code(409).send({ error: "USER_ALREADY_IN_AGENCY" });
    await prisma.agencyMember.create({
      data: { agencyId: params.data.agencyId, userId: target.id, role: body.data.role, status: "ACTIVE" }
    });
    return reply.code(201).send({ accepted: true });
  });


  // Claim only a pre-approved server-calculated weekly bonus. The client never
  // supplies an amount; the unique idempotency key prevents duplicate credits.
  app.post("/api/v1/agencies/weekly-bonus/claim", { config: { rateLimit: { max: 5, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const idempotencyKey = req.headers["x-idempotency-key"];
    if (typeof idempotencyKey !== "string" || idempotencyKey.length < 8 || idempotencyKey.length > 128) {
      return reply.code(400).send({ error: "INVALID_IDEMPOTENCY_KEY" });
    }
    try {
      const result = await prisma.$transaction(async (tx) => {
        const prior = await tx.walletLedgerEntry.findFirst({
          where: { userId, type: "PUBLISHER_WEEKLY_BONUS", referenceCode: idempotencyKey }
        });
        if (prior) return { duplicate: true, entry: prior };

        const now = new Date();
        const weekStartsAt = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
        const weekday = weekStartsAt.getUTCDay();
        weekStartsAt.setUTCDate(weekStartsAt.getUTCDate() - ((weekday + 6) % 7));
        const weekEndsAt = new Date(weekStartsAt.getTime() + 7 * 24 * 60 * 60 * 1000);
        const bonus = await tx.publisherWeeklyBonus.findUnique({
          where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt, weekEndsAt } }
        });
        if (!bonus || bonus.status !== "APPROVED" || bonus.bonusDiamonds <= 0n) {
          throw new Error("BONUS_NOT_CLAIMABLE");
        }

        const claimed = await tx.publisherWeeklyBonus.updateMany({
          where: { id: bonus.id, userId, status: "APPROVED" },
          data: { status: "CLAIMED" }
        });
        if (claimed.count !== 1) throw new Error("BONUS_ALREADY_CLAIMED");

        const wallet = await tx.walletAccount.upsert({
          where: { userId }, create: { userId }, update: {}
        });
        const updated = await tx.walletAccount.update({
          where: { userId }, data: { diamondBalance: { increment: bonus.bonusDiamonds } }
        });
        const entry = await tx.walletLedgerEntry.create({ data: {
          userId, type: "PUBLISHER_WEEKLY_BONUS", category: "BONUS", status: "COMPLETED",
          amountCoins: 0n, amountDiamonds: bonus.bonusDiamonds,
          coinBalanceAfter: updated.coinBalance, diamondBalanceAfter: updated.diamondBalance,
          description: "Onaylı haftalık yayıncı bonusu",
          referenceCode: idempotencyKey
        }});
        return { duplicate: false, entry };
      }, { isolationLevel: "Serializable" });

      const entry = result.entry;
      return {
        duplicate: result.duplicate,
        id: entry.id, type: entry.type, category: entry.category, status: entry.status,
        amount: Number(entry.amountDiamonds), description: entry.description,
        referenceCode: entry.referenceCode, createdAtMillis: entry.createdAt.getTime()
      };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "BONUS_NOT_CLAIMABLE" || message === "BONUS_ALREADY_CLAIMED") {
        return reply.code(409).send({ error: message });
      }
      req.log.error({ err: error, userId }, "weekly publisher bonus claim failed");
      return reply.code(409).send({ error: "BONUS_CLAIM_CONFLICT" });
    }
  });

}
