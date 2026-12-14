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
}
