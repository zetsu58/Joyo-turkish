import { jwtVerify } from "jose";
import { z } from "zod";
import type { FastifyInstance } from "fastify";
import { config } from "./config.js";
import { prisma } from "./db.js";
import { ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS, AGENCY_INCENTIVE_POLICY_VERSION, AGENCY_HIERARCHY_COMMISSION_POLICY_VERSION, calculateBasisPointCommission, getIstanbulMonthWindow, getIstanbulMonthWindowForPeriod, isIstanbulPeriodClosed, summarizeAgencyPublisherDiamonds } from "./agency-incentives.js";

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
    const [bonus, liveGiftAggregate] = await Promise.all([
      prisma.publisherWeeklyBonus.findUnique({
        where: { userId_weekStartsAt_weekEndsAt: { userId, weekStartsAt, weekEndsAt } }
      }),
      prisma.roomGift.aggregate({
        where: { recipientId: userId, createdAt: { gte: weekStartsAt, lt: weekEndsAt } },
        _sum: { diamondReward: true }
      })
    ]);
    // Show live settled gift income; an approved bonus remains separately claimable.
    const currentWeekDiamondsBigInt = liveGiftAggregate._sum.diamondReward ?? bonus?.eligibleDiamonds ?? 0n;
    const currentWeekDiamonds = Number(currentWeekDiamondsBigInt);
    const activePublisherMembership = await prisma.agencyMember.findFirst({
      where: { userId, status: "ACTIVE", role: "PUBLISHER", agency: { status: "ACTIVE" } },
      select: { id: true }
    });
    const isActivePublisher = Boolean(activePublisherMembership);
    const liveCalculation = calculatePublisherWeeklyBonus(currentWeekDiamondsBigInt, isActivePublisher);
    const claimableBonusDiamonds = bonus?.status === "APPROVED" ? Number(bonus.bonusDiamonds) : 0;
    return {
      periodId: weekStartsAt.toISOString().slice(0, 10),
      periodLabel: `${weekStartsAt.toISOString().slice(0, 10)} – ${weekEndsAt.toISOString().slice(0, 10)}`,
      currentWeekDiamonds,
      maxBonusPercent: isActivePublisher ? 80 : 0,
      isActivePublisher,
      claimableBonusDiamonds,
      estimatedBonusDiamonds: liveCalculation.bonusDiamonds.toString(),
      thresholds: PUBLISHER_WEEKLY_BONUS_THRESHOLDS.map((threshold, index) => ({
        stepIndex: index + 1,
        requiredDiamonds: Number(threshold),
        rewardDiamonds: (threshold * 80n / 100n).toString(),
        rewardLabel: `+${(threshold * 80n / 100n).toString()} elmas`,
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

  // Monthly P2/P3 agency incentive preview. Only the agency owner/admin may inspect it.
  // This endpoint is read-only; settlement and wallet credit are intentionally separate.
  app.get("/api/v1/agency/:agencyId/incentives/monthly", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    reply.header("Cache-Control", "private, no-store, max-age=0");
    reply.header("Vary", "Authorization");
    const userId = await requireVerifiedUser(req, reply);
    if (!userId) return;
    const params = z.object({ agencyId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_AGENCY_ID" });
    const manager = await prisma.agencyMember.findFirst({
      where: { agencyId: params.data.agencyId, userId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] }, agency: { status: "ACTIVE" } },
      select: { id: true }
    });
    if (!manager) return reply.code(403).send({ error: "AGENCY_PERMISSION_DENIED" });

    const now = new Date();
    const { startsAt, endsAt } = getIstanbulMonthWindow(now);
    // Count gifts only from the publisher's agency-join timestamp onward. A publisher
    // must not carry gifts earned before joining this agency into its monthly quota.
    const grouped = await prisma.$queryRaw<Array<{ recipientId: string; diamondReward: string }>>`
      SELECT rg."recipientId" AS "recipientId", SUM(rg."diamondReward")::text AS "diamondReward"
      FROM "RoomGift" rg
      INNER JOIN "AgencyMember" am
        ON am."userId" = rg."recipientId"
       AND am."agencyId" = ${params.data.agencyId}::uuid
       AND am."status" = 'ACTIVE'
       AND am."role" = 'PUBLISHER'
      INNER JOIN "User" u
        ON u."id" = rg."recipientId"
       AND u."status" = 'ACTIVE'
      WHERE rg."createdAt" >= GREATEST(${startsAt}, am."joinedAt")
        AND rg."createdAt" < ${endsAt}
      GROUP BY rg."recipientId"
    `;
    // RoomGift rows are created only after the gift transaction succeeds; aggregate each
    // distinct publisher once and keep all financial arithmetic in the pure policy module.
    const result = summarizeAgencyPublisherDiamonds(grouped.map(item => ({
      recipientId: item.recipientId,
      diamondReward: BigInt(item.diamondReward)
    })));
    const { eligibleDiamonds, activePublishers: activePublisherCount } = result;
    const nextP2 = result.p2NextTargetDiamonds;
    const nextP3 = result.p3NextTarget;
    return {
      periodStartsAt: startsAt.toISOString(),
      periodEndsAt: endsAt.toISOString(),
      calculatedAt: now.toISOString(),
      periodTimeZone: "Europe/Istanbul",
      eligibleDiamonds: eligibleDiamonds.toString(),
      activePublishers: activePublisherCount,
      p2RatePercent: result.p2RatePercent,
      p2NextTargetDiamonds: nextP2?.minDiamonds.toString() ?? null,
      p2NextRatePercent: nextP2?.ratePercent ?? null,
      p3RatePercent: result.p3RatePercent,
      totalRatePercent: result.totalRatePercent,
      p3NextPublisherTarget: nextP3?.minActivePublishers ?? null,
      p3NextRatePercent: nextP3?.ratePercent ?? null,
      estimatedRewardDiamonds: result.estimatedRewardDiamonds.toString(),
      estimatedRewardTry: null,
      usdTryRate: null,
      diamondsPerUsd: null,
      isFinalized: false,
      activePublisherMinDiamonds: ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS.toString(),
      policyVersion: AGENCY_INCENTIVE_POLICY_VERSION
    };
  });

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
    const existingInvite = await prisma.agencyMember.findUnique({
      where: { agencyId_userId: { agencyId: params.data.agencyId, userId: target.id } }
    });
    if (existingInvite?.status === "ACTIVE") return reply.code(409).send({ error: "USER_ALREADY_IN_AGENCY" });
    const invite = existingInvite
      ? await prisma.agencyMember.update({
          where: { id: existingInvite.id },
          data: { role: body.data.role, status: "PENDING", joinedAt: new Date() }
        })
      : await prisma.agencyMember.create({
          data: { agencyId: params.data.agencyId, userId: target.id, role: body.data.role, status: "PENDING" }
        });
    return reply.code(202).send({ invited: true, invitationId: invite.id, status: invite.status });
  });

  app.get("/api/v1/agency/invitations", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const invitations = await prisma.agencyMember.findMany({
      where: { userId, status: "PENDING", agency: { status: "ACTIVE" } },
      include: { agency: { select: { id: true, name: true } } },
      orderBy: { joinedAt: "desc" }, take: 50
    });
    return { invitations: invitations.map(row => ({
      invitationId: row.id, agencyId: row.agencyId, agencyName: row.agency.name,
      role: row.role, invitedAt: row.joinedAt.toISOString()
    })) };
  });

  app.post("/api/v1/agency/invitations/:agencyId/accept", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const params = z.object({ agencyId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_AGENCY_ID" });
    const invitation = await prisma.agencyMember.findUnique({
      where: { agencyId_userId: { agencyId: params.data.agencyId, userId } },
      include: { agency: { select: { status: true } } }
    });
    if (!invitation || invitation.status !== "PENDING" || invitation.agency.status !== "ACTIVE") {
      return reply.code(404).send({ error: "PENDING_AGENCY_INVITATION_NOT_FOUND" });
    }
    try {
      await prisma.$transaction(async tx => {
        const active = await tx.agencyMember.findFirst({
          where: { userId, status: "ACTIVE", agency: { status: "ACTIVE" } },
          select: { id: true }
        });
        if (active) throw new Error("USER_ALREADY_IN_AGENCY");
        const accepted = await tx.agencyMember.updateMany({
          where: { id: invitation.id, userId, status: "PENDING" },
          data: { status: "ACTIVE", joinedAt: new Date() }
        });
        if (accepted.count !== 1) throw new Error("INVITATION_ALREADY_REVIEWED");
      }, { isolationLevel: "Serializable" });
      return { accepted: true, agencyId: invitation.agencyId, role: invitation.role };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "USER_ALREADY_IN_AGENCY" || message === "INVITATION_ALREADY_REVIEWED") {
        return reply.code(409).send({ error: message });
      }
      req.log.warn({ err: error, userId, agencyId: invitation.agencyId }, "agency invitation acceptance conflict");
      return reply.code(409).send({ error: "AGENCY_INVITATION_CONFLICT" });
    }
  });

  app.post("/api/v1/agency/invitations/:agencyId/decline", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const params = z.object({ agencyId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_AGENCY_ID" });
    const declined = await prisma.agencyMember.deleteMany({
      where: { agencyId: params.data.agencyId, userId, status: "PENDING" }
    });
    if (!declined.count) return reply.code(404).send({ error: "PENDING_AGENCY_INVITATION_NOT_FOUND" });
    return { declined: true };
  });

  app.delete("/api/v1/agency/me/membership", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const membership = await prisma.agencyMember.findFirst({
      where: { userId, status: "ACTIVE", agency: { status: "ACTIVE" } }
    });
    if (!membership) return reply.code(404).send({ error: "ACTIVE_AGENCY_MEMBERSHIP_NOT_FOUND" });
    if (membership.role === "OWNER") return reply.code(409).send({ error: "OWNER_MUST_TRANSFER_AGENCY_FIRST" });
    await prisma.$transaction([
      prisma.agencyMember.update({ where: { id: membership.id }, data: { status: "LEFT" } }),
      prisma.agencyDealerAccount.updateMany({ where: { agencyId: membership.agencyId, dealerUserId: userId, status: "ACTIVE" }, data: { status: "SUSPENDED" } })
    ]);
    return { left: true, agencyId: membership.agencyId };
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

        await tx.walletAccount.upsert({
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


  // Transfers may be opened only by the current agency owner/admin on days 15, 30 or 31.
  // All date decisions use Europe/Istanbul, not the server's local timezone.
  const istanbulDay = () => {
    const parts = new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Istanbul", day: "2-digit" }).formatToParts(new Date());
    return Number(parts.find(part => part.type === "day")?.value ?? "0");
  };
  const transferWindowOpen = () => [15, 30, 31].includes(istanbulDay());

  app.post("/api/v1/agency/transfers", { config: { rateLimit: { max: 5, timeWindow: "1 hour" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    if (!transferWindowOpen()) return reply.code(403).send({ error: "TRANSFER_WINDOW_CLOSED", allowedDays: [15, 30, 31], timezone: "Europe/Istanbul" });
    const body = z.object({ publisherId: z.string().uuid(), targetAgencyId: z.string().uuid() }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_TRANSFER_REQUEST" });
    const current = await prisma.agencyMember.findFirst({
      where: { userId: body.data.publisherId, status: "ACTIVE", role: "PUBLISHER", agency: { status: "ACTIVE" } },
      select: { id: true, agencyId: true, joinedAt: true }
    });
    if (!current) return reply.code(409).send({ error: "ACTIVE_PUBLISHER_MEMBERSHIP_REQUIRED" });
    if (!await requireAgencyTransferManager(actorId, current.agencyId)) return reply.code(403).send({ error: "CURRENT_AGENCY_MANAGER_REQUIRED" });
    if (current.agencyId === body.data.targetAgencyId) return reply.code(400).send({ error: "SAME_AGENCY" });
    const target = await prisma.agency.findFirst({ where: { id: body.data.targetAgencyId, status: "ACTIVE" }, select: { id: true } });
    if (!target) return reply.code(404).send({ error: "TARGET_AGENCY_NOT_FOUND" });
    const pending = await prisma.agencyTransfer.findFirst({
      where: { publisherId: body.data.publisherId, status: { in: ["REQUESTED", "OLD_AGENCY_CONFIRMED", "PROOF_SUBMITTED", "UNDER_REVIEW"] } }
    });
    if (pending) return reply.code(409).send({ error: "TRANSFER_ALREADY_PENDING", transferId: pending.id });
    const endsAt = new Date();
    const rollingStart = new Date(endsAt.getTime() - 90 * 24 * 60 * 60 * 1000);
    const startsAt = current.joinedAt > rollingStart ? current.joinedAt : rollingStart;
    const aggregate = await prisma.roomGift.aggregate({
      where: { recipientId: body.data.publisherId, createdAt: { gte: startsAt, lte: endsAt } },
      _sum: { diamondReward: true }, _count: { _all: true }
    });
    const diamonds90d = aggregate._sum.diamondReward ?? 0n;
    const monthlyAverage = diamonds90d / 3n;
    // 1.5x is applied to the monthly average; amount is in diamonds until a
    // published diamond-to-TRY settlement rate exists. Never fabricate a TRY price.
    const transferMultiplierBps = 15000n;
    const calculatedTransferDiamonds = monthlyAverage * transferMultiplierBps / 10000n;
    const transfer = await prisma.agencyTransfer.create({
      data: {
        publisherId: body.data.publisherId, fromAgencyId: current.agencyId, toAgencyId: target.id,
        metricsWindowStartsAt: startsAt, metricsWindowEndsAt: endsAt,
        grossGiftDiamonds90d: diamonds90d, averageGrossMonthlyDiamonds: monthlyAverage,
        proposedFeeMinor: null, feePolicyVersion: "DIAMOND_AVG_1_5X_V1",
        publisherConsentAt: null, status: "REQUESTED"
      }
    });
    return reply.code(201).send({
      transferId: transfer.id, status: transfer.status,
      grossGiftDiamonds90d: diamonds90d.toString(),
      averageGrossMonthlyDiamonds: monthlyAverage.toString(),
      calculatedTransferDiamonds: calculatedTransferDiamonds.toString(),
      transferMultiplier: 1.5, feeAmountMinor: null, currency: "TRY",
      note: "Talebi mevcut ajans sahibi/yöneticisi açtı. 1,5 katsayısı aylık ortalama elmas kotasına uygulandı. TL bedeli, resmî net elmas/TRY kuru belirlenince hesaplanır."
    });
  });

  const requireAgencyTransferManager = async (userId: string, agencyId: string) =>
    prisma.agencyMember.findFirst({
      where: { userId, agencyId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] }, agency: { status: "ACTIVE" } },
      select: { id: true }
    });

  app.get("/api/v1/agency/transfers/me", async (req, reply) => {
    const publisherId = await requireVerifiedUser(req, reply); if (!publisherId) return;
    const rows = await prisma.agencyTransfer.findMany({
      where: { publisherId, status: { in: ["REQUESTED", "PROOF_SUBMITTED", "OLD_AGENCY_CONFIRMED", "UNDER_REVIEW"] } },
      include: { fromAgency: { select: { id: true, name: true } }, toAgency: { select: { id: true, name: true } } },
      orderBy: { createdAt: "desc" }, take: 20
    });
    return { transfers: rows.map(row => ({
      id: row.id, status: row.status, publisherConsentAt: row.publisherConsentAt?.toISOString() ?? null,
      fromAgency: row.fromAgency, toAgency: row.toAgency, createdAt: row.createdAt.toISOString()
    })) };
  });

  app.post("/api/v1/agency/transfers/:transferId/publisher-consent", async (req, reply) => {
    const publisherId = await requireVerifiedUser(req, reply); if (!publisherId) return;
    const params = z.object({ transferId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ accepted: z.boolean() }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_TRANSFER_CONSENT" });
    const transfer = await prisma.agencyTransfer.findUnique({ where: { id: params.data.transferId } });
    if (!transfer || transfer.publisherId !== publisherId || transfer.status !== "REQUESTED") return reply.code(404).send({ error: "PENDING_PUBLISHER_TRANSFER_NOT_FOUND" });
    if (!body.data.accepted) {
      const declined = await prisma.agencyTransfer.updateMany({
        where: { id: transfer.id, publisherId, status: "REQUESTED", publisherConsentAt: null },
        data: { status: "PUBLISHER_DECLINED", reviewedAt: new Date(), reviewNote: "Publisher declined transfer" }
      });
      if (declined.count !== 1) return reply.code(409).send({ error: "TRANSFER_STATE_CHANGED" });
      return { accepted: false, status: "PUBLISHER_DECLINED" };
    }
    const accepted = await prisma.agencyTransfer.updateMany({
      where: { id: transfer.id, publisherId, status: "REQUESTED", publisherConsentAt: null },
      data: { publisherConsentAt: new Date() }
    });
    if (accepted.count !== 1) return reply.code(409).send({ error: "TRANSFER_CONSENT_ALREADY_RECORDED" });
    return { accepted: true, status: "REQUESTED" };
  });

  app.post("/api/v1/agency/transfers/:transferId/cancel", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ transferId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_TRANSFER_ID" });
    const transfer = await prisma.agencyTransfer.findUnique({ where: { id: params.data.transferId } });
    if (!transfer || !["REQUESTED", "PROOF_SUBMITTED", "OLD_AGENCY_CONFIRMED"].includes(transfer.status)) return reply.code(409).send({ error: "TRANSFER_NOT_CANCELLABLE" });
    const isPublisher = transfer.publisherId === actorId;
    const isFromManager = Boolean(await requireAgencyTransferManager(actorId, transfer.fromAgencyId));
    const isToManager = Boolean(await requireAgencyTransferManager(actorId, transfer.toAgencyId));
    if (!isPublisher && !isFromManager && !isToManager) return reply.code(403).send({ error: "TRANSFER_CANCEL_PERMISSION_DENIED" });
    const canceled = await prisma.agencyTransfer.updateMany({
      where: { id: transfer.id, status: transfer.status },
      data: { status: "CANCELED", reviewedByUserId: actorId, reviewedAt: new Date(), reviewNote: "Canceled by authorized participant" }
    });
    if (canceled.count !== 1) return reply.code(409).send({ error: "TRANSFER_STATE_CHANGED" });
    return { canceled: true, status: "CANCELED" };
  });

  app.post("/api/v1/agency/transfers/:transferId/old-agency-confirm", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ transferId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ evidenceAssetId: z.string().uuid(), note: z.string().trim().max(500).default("") }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_TRANSFER_EVIDENCE" });
    const transfer = await prisma.agencyTransfer.findUnique({ where: { id: params.data.transferId } });
    if (!transfer || transfer.status !== "PROOF_SUBMITTED") return reply.code(404).send({ error: "TRANSFER_NOT_FOUND_OR_INVALID_STATE" });
    if (!await requireAgencyTransferManager(actorId, transfer.fromAgencyId)) return reply.code(403).send({ error: "AGENCY_PERMISSION_DENIED" });
    const asset = await prisma.mediaAsset.findFirst({
      where: { id: body.data.evidenceAssetId, userId: actorId, status: "READY", mimeType: { in: ["image/jpeg", "image/png", "image/webp", "application/pdf"] } },
      select: { id: true }
    });
    if (!asset) return reply.code(400).send({ error: "OWNED_READY_RECEIPT_REQUIRED" });
    await prisma.$transaction(async tx => {
      await tx.agencyTransferEvidence.create({
        data: { transferId: transfer.id, submittedByUserId: actorId, mediaAssetId: asset.id, evidenceType: "OLD_AGENCY_RECEIPT", note: body.data.note }
      });
      await tx.agencyTransfer.update({ where: { id: transfer.id }, data: { status: "OLD_AGENCY_CONFIRMED", oldAgencyConfirmedAt: new Date() } });
    });
    return { accepted: true, status: "OLD_AGENCY_CONFIRMED" };
  });

  app.post("/api/v1/agency/transfers/:transferId/new-agency-payment-proof", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ transferId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ evidenceAssetId: z.string().uuid(), note: z.string().trim().max(500).default("") }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_TRANSFER_EVIDENCE" });
    const transfer = await prisma.agencyTransfer.findUnique({ where: { id: params.data.transferId } });
    if (!transfer || transfer.status !== "REQUESTED") return reply.code(409).send({ error: "TRANSFER_NOT_AWAITING_NEW_AGENCY_PAYMENT" });
    if (!transfer.publisherConsentAt) return reply.code(409).send({ error: "PUBLISHER_CONSENT_REQUIRED" });
    if (!await requireAgencyTransferManager(actorId, transfer.toAgencyId)) return reply.code(403).send({ error: "AGENCY_PERMISSION_DENIED" });
    const asset = await prisma.mediaAsset.findFirst({
      where: { id: body.data.evidenceAssetId, userId: actorId, status: "READY", mimeType: { in: ["image/jpeg", "image/png", "image/webp", "application/pdf"] } },
      select: { id: true }
    });
    if (!asset) return reply.code(400).send({ error: "OWNED_READY_RECEIPT_REQUIRED" });
    await prisma.$transaction(async tx => {
      await tx.agencyTransferEvidence.create({
        data: { transferId: transfer.id, submittedByUserId: actorId, mediaAssetId: asset.id, evidenceType: "NEW_AGENCY_PAYMENT", note: body.data.note }
      });
      await tx.agencyTransfer.update({ where: { id: transfer.id }, data: { status: "PROOF_SUBMITTED", newAgencyPaymentSubmittedAt: new Date() } });
    });
    return { accepted: true, status: "PROOF_SUBMITTED", pendingPlatformReview: true };
  });

  const transferAdmins = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
  app.get("/api/v1/admin/agency/transfers", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!transferAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const rows = await prisma.agencyTransfer.findMany({
      where: { status: "OLD_AGENCY_CONFIRMED" }, orderBy: { createdAt: "asc" }, take: 100,
      include: { evidence: { select: { id: true, evidenceType: true, note: true, mediaAssetId: true, createdAt: true } } }
    });
    return rows.map(row => ({
      id: row.id, publisherId: row.publisherId, fromAgencyId: row.fromAgencyId, toAgencyId: row.toAgencyId,
      status: row.status, grossGiftDiamonds90d: row.grossGiftDiamonds90d.toString(),
      averageGrossMonthlyDiamonds: row.averageGrossMonthlyDiamonds.toString(),
      calculatedTransferDiamonds: (row.averageGrossMonthlyDiamonds * 15000n / 10000n).toString(),
      feeAmountMinor: row.proposedFeeMinor?.toString() ?? null, currency: row.currency,
      evidence: row.evidence.map(item => ({ ...item, createdAt: item.createdAt.toISOString() })),
      createdAt: row.createdAt.toISOString()
    }));
  });

  app.post("/api/v1/admin/agency/transfers/:transferId/review", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!transferAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const params = z.object({ transferId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      action: z.enum(["APPROVE", "REJECT"]),
      feeAmountMinor: z.string().refine(value => /^[0-9]{1,14}$/.test(value)).optional(),
      note: z.string().trim().max(500).default("")
    }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_TRANSFER_REVIEW" });
    const transfer = await prisma.agencyTransfer.findUnique({ where: { id: params.data.transferId } });
    if (!transfer || transfer.status !== "OLD_AGENCY_CONFIRMED") return reply.code(409).send({ error: "TRANSFER_NOT_REVIEWABLE" });
    if (body.data.action === "APPROVE" && !body.data.feeAmountMinor) return reply.code(400).send({ error: "APPROVED_FEE_AMOUNT_REQUIRED" });
    try {
      await prisma.$transaction(async tx => {
        const evidence = await tx.agencyTransferEvidence.findMany({ where: { transferId: transfer.id }, select: { evidenceType: true } });
        if (body.data.action === "APPROVE" && (!evidence.some(e => e.evidenceType === "OLD_AGENCY_RECEIPT") || !evidence.some(e => e.evidenceType === "NEW_AGENCY_PAYMENT"))) {
          throw new Error("BOTH_AGENCY_PROOFS_REQUIRED");
        }
        if (body.data.action === "APPROVE") {
          const current = await tx.agencyMember.findFirst({ where: { userId: transfer.publisherId, agencyId: transfer.fromAgencyId, status: "ACTIVE", role: "PUBLISHER" } });
          const targetMembership = await tx.agencyMember.findFirst({ where: { userId: transfer.publisherId, status: "ACTIVE", agency: { status: "ACTIVE" } } });
          if (!current || targetMembership) throw new Error("PUBLISHER_MEMBERSHIP_CHANGED");
          await tx.agencyMember.update({ where: { id: current.id }, data: { status: "TRANSFERRED" } });
          await tx.agencyMember.upsert({
            where: { agencyId_userId: { agencyId: transfer.toAgencyId, userId: transfer.publisherId } },
            create: { agencyId: transfer.toAgencyId, userId: transfer.publisherId, role: "PUBLISHER", status: "ACTIVE" },
            update: { role: "PUBLISHER", status: "ACTIVE", joinedAt: new Date() }
          });
        }
        await tx.agencyTransfer.update({
          where: { id: transfer.id },
          data: {
            status: body.data.action === "APPROVE" ? "APPROVED" : "REJECTED",
            proposedFeeMinor: body.data.action === "APPROVE" ? BigInt(body.data.feeAmountMinor!) : null,
            feePolicyVersion: "ADMIN_REVIEW_V1", reviewedByUserId: adminId, reviewedAt: new Date(), reviewNote: body.data.note
          }
        });
      }, { isolationLevel: "Serializable" });
      return { accepted: true, status: body.data.action === "APPROVE" ? "APPROVED" : "REJECTED" };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (["BOTH_AGENCY_PROOFS_REQUIRED", "PUBLISHER_MEMBERSHIP_CHANGED"].includes(message)) return reply.code(409).send({ error: message });
      req.log.error({ err: error, transferId: params.data.transferId }, "agency transfer review failed");
      return reply.code(409).send({ error: "TRANSFER_REVIEW_CONFLICT" });
    }
  });


  // Agency family room: persistent REST chat visible only to active members of that agency.
  app.get("/api/v1/agency/family/messages", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const membership = await prisma.agencyMember.findFirst({
      where: { userId, status: "ACTIVE", agency: { status: "ACTIVE" } },
      select: { agencyId: true }
    });
    if (!membership) return reply.code(403).send({ error: "ACTIVE_AGENCY_MEMBERSHIP_REQUIRED" });
    const query = z.object({ before: z.string().datetime().optional(), limit: z.coerce.number().int().min(1).max(100).default(50) }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_CHAT_QUERY" });
    const rows = await prisma.agencyMessage.findMany({
      where: { agencyId: membership.agencyId, ...(query.data.before ? { createdAt: { lt: new Date(query.data.before) } } : {}) },
      orderBy: { createdAt: "desc" }, take: query.data.limit,
      include: { author: { select: { id: true, profile: { select: { username: true, avatarUrl: true } } } } }
    });
    return rows.reverse().map(row => ({ id: row.id, authorId: row.authorId, username: row.author.profile?.username ?? "Kullanıcı", avatarUrl: row.author.profile?.avatarUrl ?? null, body: row.body, createdAt: row.createdAt.toISOString() }));
  });

  app.post("/api/v1/agency/family/messages", { config: { rateLimit: { max: 20, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const body = z.object({ body: z.string().trim().min(1).max(1000) }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_MESSAGE" });
    const membership = await prisma.agencyMember.findFirst({ where: { userId, status: "ACTIVE", agency: { status: "ACTIVE" } }, select: { agencyId: true } });
    if (!membership) return reply.code(403).send({ error: "ACTIVE_AGENCY_MEMBERSHIP_REQUIRED" });
    const clean = body.data.body.replace(/[\u0000-\u001F\u007F<>]/g, " ").replace(/\s+/g, " ").trim();
    if (!clean) return reply.code(400).send({ error: "EMPTY_MESSAGE" });
    const row = await prisma.agencyMessage.create({ data: { agencyId: membership.agencyId, authorId: userId, body: clean } });
    return reply.code(201).send({ id: row.id, body: row.body, createdAt: row.createdAt.toISOString() });
  });

  // Coin Bank is available only to agencies explicitly assigned star level A.
  // Package price is in kuruş. Buyer submits proof; allowlisted platform admin
  // verifies payment before coins are credited to the server wallet.
  app.get("/api/v1/agency/coin-bank/packages", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const query = z.object({ agencyId: z.string().uuid() }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "AGENCY_ID_REQUIRED" });
    const agency = await prisma.agency.findFirst({ where: { id: query.data.agencyId, status: "ACTIVE", starLevel: { in: ["A", "S"] } }, select: { id: true, starLevel: true } });
    if (!agency) return reply.code(403).send({ error: "A_STAR_AGENCY_REQUIRED" });
    const membership = await prisma.agencyMember.findFirst({ where: { userId, agencyId: agency.id, status: "ACTIVE" }, select: { id: true } });
    if (!membership) return reply.code(403).send({ error: "ACTIVE_AGENCY_MEMBERSHIP_REQUIRED" });
    const rows = await prisma.agencyCoinBankPackage.findMany({ where: { agencyId: agency.id, isActive: true, requiredStarLevel: agency.starLevel }, orderBy: { coinAmount: "asc" } });
    return rows.map(row => ({ id: row.id, coinAmount: row.coinAmount.toString(), priceMinor: row.priceMinor.toString(), currency: row.currency }));
  });

  app.post("/api/v1/agency/coin-bank/orders", async (_req, reply) => {
    return reply.code(410).send({ error: "CUSTOMER_RECEIPTS_NOT_REQUIRED", use: "/api/v1/agency/coin-bank/stock-requests" });
  });

  const coinBankAdmins = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
  app.get("/api/v1/admin/agency/coin-bank/orders", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!coinBankAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const rows = await prisma.coinBankOrder.findMany({ where: { status: "PROOF_SUBMITTED" }, orderBy: { createdAt: "asc" }, take: 100 });
    return rows.map(row => ({ id: row.id, agencyId: row.agencyId, buyerId: row.buyerId, evidenceAssetId: row.evidenceAssetId, coinAmount: row.coinAmount.toString(), priceMinor: row.priceMinor.toString(), currency: row.currency, createdAt: row.createdAt.toISOString() }));
  });

  app.post("/api/v1/admin/agency/coin-bank/orders/:orderId/review", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!coinBankAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const params = z.object({ orderId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ action: z.enum(["APPROVE", "REJECT"]), note: z.string().trim().max(500).default("") }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_COIN_BANK_REVIEW" });
    try {
      await prisma.$transaction(async tx => {
        const order = await tx.coinBankOrder.findUnique({ where: { id: params.data.orderId } });
        if (!order || order.status !== "PROOF_SUBMITTED") throw new Error("ORDER_NOT_REVIEWABLE");
        if (body.data.action === "APPROVE") {
          await tx.walletAccount.upsert({ where: { userId: order.buyerId }, create: { userId: order.buyerId }, update: {} });
          const updated = await tx.walletAccount.update({ where: { userId: order.buyerId }, data: { coinBalance: { increment: order.coinAmount } } });
          await tx.walletLedgerEntry.create({ data: {
            userId: order.buyerId, type: "AGENCY_COIN_BANK_CREDIT", category: "PURCHASE", status: "COMPLETED",
            amountCoins: order.coinAmount, amountDiamonds: 0n, coinBalanceAfter: updated.coinBalance,
            diamondBalanceAfter: updated.diamondBalance, description: "Ajans Coin Bank satışı", referenceCode: order.id
          }});
        }
        await tx.coinBankOrder.update({ where: { id: order.id }, data: {
          status: body.data.action === "APPROVE" ? "APPROVED" : "REJECTED",
          reviewedByUserId: adminId, reviewedAt: new Date(), reviewNote: body.data.note
        }});
      }, { isolationLevel: "Serializable" });
      return { accepted: true, status: body.data.action === "APPROVE" ? "APPROVED" : "REJECTED" };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "ORDER_NOT_REVIEWABLE") return reply.code(409).send({ error: message });
      req.log.error({ err: error }, "coin bank review failed");
      return reply.code(409).send({ error: "COIN_BANK_REVIEW_CONFLICT" });
    }
  });


  app.post("/api/v1/admin/agency/:agencyId/star-level", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!coinBankAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const params = z.object({ agencyId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ starLevel: z.enum(["N", "S", "A", "B", "C", "D"]) }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_AGENCY_STAR_LEVEL" });
    const agency = await prisma.agency.update({ where: { id: params.data.agencyId }, data: { starLevel: body.data.starLevel }, select: { id: true, starLevel: true } }).catch(() => null);
    if (!agency) return reply.code(404).send({ error: "AGENCY_NOT_FOUND" });
    return agency;
  });

  app.post("/api/v1/admin/agency/:agencyId/coin-bank/packages", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!coinBankAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const params = z.object({ agencyId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ coinAmount: z.string().refine(value => /^[1-9][0-9]{0,14}$/.test(value)), priceMinor: z.string().refine(value => /^[1-9][0-9]{0,14}$/.test(value)), active: z.boolean().default(true) }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_COIN_BANK_PACKAGE" });
    const agency = await prisma.agency.findFirst({ where: { id: params.data.agencyId, status: "ACTIVE", starLevel: { in: ["A", "S"] } }, select: { id: true, starLevel: true } });
    if (!agency) return reply.code(403).send({ error: "A_STAR_AGENCY_REQUIRED" });
    const pack = await prisma.agencyCoinBankPackage.upsert({
      where: { agencyId_coinAmount: { agencyId: agency.id, coinAmount: BigInt(body.data.coinAmount) } },
      create: { agencyId: agency.id, requiredStarLevel: agency.starLevel, coinAmount: BigInt(body.data.coinAmount), priceMinor: BigInt(body.data.priceMinor), isActive: body.data.active },
      update: { priceMinor: BigInt(body.data.priceMinor), isActive: body.data.active }
    });
    return { id: pack.id, coinAmount: pack.coinAmount.toString(), priceMinor: pack.priceMinor.toString(), currency: pack.currency, isActive: pack.isActive };
  });


  // Agency wholesale coin stock: agency manager requests inventory and attaches
  // proof of payment. Customers do not upload receipts for dealer transfers.
  app.get("/api/v1/agency/coin-bank/inventory", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const query = z.object({ agencyId: z.string().uuid() }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "AGENCY_ID_REQUIRED" });
    const manager = await requireAgencyTransferManager(userId, query.data.agencyId);
    if (!manager) return reply.code(403).send({ error: "AGENCY_MANAGER_REQUIRED" });
    const inventory = await prisma.agencyCoinInventory.findUnique({ where: { agencyId: query.data.agencyId } });
    return { agencyId: query.data.agencyId, availableCoins: (inventory?.balance ?? 0n).toString() };
  });

  app.post("/api/v1/agency/coin-bank/stock-requests", async (req, reply) => {
    const userId = await requireVerifiedUser(req, reply); if (!userId) return;
    const body = z.object({
      agencyId: z.string().uuid(), coinAmount: z.string().regex(/^[1-9][0-9]{0,14}$/),
      priceMinor: z.string().regex(/^[1-9][0-9]{0,14}$/), evidenceAssetId: z.string().uuid()
    }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_STOCK_REQUEST" });
    if (!await requireAgencyTransferManager(userId, body.data.agencyId)) return reply.code(403).send({ error: "AGENCY_MANAGER_REQUIRED" });
    const agency = await prisma.agency.findFirst({ where: { id: body.data.agencyId, status: "ACTIVE", starLevel: { in: ["A", "S"] } }, select: { id: true } });
    if (!agency) return reply.code(403).send({ error: "A_OR_S_STAR_REQUIRED" });
    const asset = await prisma.mediaAsset.findFirst({ where: { id: body.data.evidenceAssetId, userId, status: "READY", mimeType: { in: ["image/jpeg", "image/png", "image/webp", "application/pdf"] } }, select: { id: true } });
    if (!asset) return reply.code(400).send({ error: "OWNED_READY_PAYMENT_PROOF_REQUIRED" });
    const request = await prisma.agencyCoinStockRequest.create({ data: {
      agencyId: agency.id, requestedByUserId: userId, evidenceAssetId: asset.id,
      coinAmount: BigInt(body.data.coinAmount), priceMinor: BigInt(body.data.priceMinor), status: "PROOF_SUBMITTED"
    }});
    return reply.code(201).send({ requestId: request.id, status: request.status, coinAmount: request.coinAmount.toString(), priceMinor: request.priceMinor.toString() });
  });

  app.post("/api/v1/agency/dealers", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const body = z.object({ agencyId: z.string().uuid(), dealerUserId: z.string().uuid(), dailyLimit: z.string().regex(/^[1-9][0-9]{0,14}$/).default("1000000") }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_DEALER_ACCOUNT" });
    if (!await requireAgencyTransferManager(actorId, body.data.agencyId)) return reply.code(403).send({ error: "AGENCY_MANAGER_REQUIRED" });
    const member = await prisma.agencyMember.findFirst({ where: { agencyId: body.data.agencyId, userId: body.data.dealerUserId, status: "ACTIVE" }, select: { id: true } });
    if (!member) return reply.code(400).send({ error: "DEALER_MUST_BE_ACTIVE_AGENCY_MEMBER" });
    const account = await prisma.agencyDealerAccount.upsert({
      where: { agencyId_dealerUserId: { agencyId: body.data.agencyId, dealerUserId: body.data.dealerUserId } },
      create: { agencyId: body.data.agencyId, dealerUserId: body.data.dealerUserId, createdByUserId: actorId, dailyLimit: BigInt(body.data.dailyLimit) },
      update: { status: "ACTIVE", dailyLimit: BigInt(body.data.dailyLimit) }
    });
    return { dealerAccountId: account.id, dealerUserId: account.dealerUserId, status: account.status, dailyLimit: account.dailyLimit.toString() };
  });

  app.get("/api/v1/agency/dealers", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const query = z.object({ agencyId: z.string().uuid() }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "AGENCY_ID_REQUIRED" });
    if (!await requireAgencyTransferManager(actorId, query.data.agencyId)) return reply.code(403).send({ error: "AGENCY_MANAGER_REQUIRED" });
    const rows = await prisma.agencyDealerAccount.findMany({
      where: { agencyId: query.data.agencyId }, orderBy: { createdAt: "desc" },
      include: { dealer: { select: { id: true, profile: { select: { username: true } } } } }
    });
    return rows.map(row => ({ id: row.id, dealerUserId: row.dealerUserId, joyoId: row.dealer.profile?.username ?? row.dealerUserId, status: row.status, dailyLimit: row.dailyLimit.toString() }));
  });

  app.post("/api/v1/agency/dealers/:dealerAccountId/status", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ dealerAccountId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ active: z.boolean() }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_DEALER_STATUS" });
    const account = await prisma.agencyDealerAccount.findUnique({ where: { id: params.data.dealerAccountId } });
    if (!account) return reply.code(404).send({ error: "DEALER_NOT_FOUND" });
    if (!await requireAgencyTransferManager(actorId, account.agencyId)) return reply.code(403).send({ error: "AGENCY_MANAGER_REQUIRED" });
    await prisma.agencyDealerAccount.update({ where: { id: account.id }, data: { status: body.data.active ? "ACTIVE" : "SUSPENDED" } });
    return { updated: true, active: body.data.active };
  });

  app.post("/api/v1/agency/dealers/:dealerAccountId/transfers", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const dealerUserId = await requireVerifiedUser(req, reply); if (!dealerUserId) return;
    const params = z.object({ dealerAccountId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({
      customerId: z.string().trim().min(3).max(64),
      coinAmount: z.string().regex(/^[1-9][0-9]{0,14}$/),
      idempotencyKey: z.string().min(8).max(128)
    }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_DEALER_TRANSFER" });
    const account = await prisma.agencyDealerAccount.findFirst({
      where: { id: params.data.dealerAccountId, dealerUserId, status: "ACTIVE", agency: { status: "ACTIVE", starLevel: { in: ["A", "S"] } } }
    });
    if (!account) return reply.code(403).send({ error: "ACTIVE_DEALER_ACCOUNT_REQUIRED" });
    const customer = await prisma.user.findFirst({
      where: { status: "ACTIVE", OR: [
        { id: body.data.customerId },
        { profile: { is: { username: body.data.customerId } } }
      ] }, select: { id: true }
    });
    if (!customer) return reply.code(404).send({ error: "CUSTOMER_JOYO_ID_NOT_FOUND" });
    if (customer.id === dealerUserId) return reply.code(400).send({ error: "SELF_TRANSFER_NOT_ALLOWED" });
    const amount = BigInt(body.data.coinAmount);
    try {
      const result = await prisma.$transaction(async tx => {
        const duplicate = await tx.agencyDealerCoinTransfer.findUnique({ where: { idempotencyKey: body.data.idempotencyKey } });
        if (duplicate) {
          if (duplicate.dealerUserId !== dealerUserId || duplicate.customerUserId !== customer.id || duplicate.coinAmount !== amount) throw new Error("IDEMPOTENCY_KEY_REUSED");
          return { duplicate: true, transferId: duplicate.id };
        }
        const dayStart = new Date(); dayStart.setHours(0,0,0,0);
        await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${account.id}, 0))`;
        const [dailyTransfers, dailyDeliveries] = await Promise.all([
          tx.agencyDealerCoinTransfer.aggregate({
            where: { dealerAccountId: account.id, createdAt: { gte: dayStart } }, _sum: { coinAmount: true }
          }),
          tx.agencyCoinBankDelivery.aggregate({
            where: { agencyId: account.agencyId, senderUserId: dealerUserId, createdAt: { gte: dayStart } }, _sum: { sourceCoins: true }
          })
        ]);
        const dailyTotal = (dailyTransfers._sum.coinAmount ?? 0n) + (dailyDeliveries._sum.sourceCoins ?? 0n);
        if (dailyTotal + amount > account.dailyLimit) throw new Error("DEALER_DAILY_LIMIT_EXCEEDED");
        const inventory = await tx.agencyCoinInventory.findUnique({ where: { agencyId: account.agencyId } });
        if (!inventory || inventory.balance < amount) throw new Error("INSUFFICIENT_AGENCY_COIN_STOCK");
        await tx.agencyCoinInventory.update({ where: { agencyId: account.agencyId }, data: { balance: { decrement: amount } } });
        const wallet = await tx.walletAccount.upsert({ where: { userId: customer.id }, create: { userId: customer.id }, update: {} });
        const updated = await tx.walletAccount.update({ where: { userId: customer.id }, data: { coinBalance: { increment: amount } } });
        const transfer = await tx.agencyDealerCoinTransfer.create({ data: {
          agencyId: account.agencyId, dealerAccountId: account.id, dealerUserId,
          customerUserId: customer.id, coinAmount: amount, idempotencyKey: body.data.idempotencyKey
        }});
        await tx.walletLedgerEntry.create({ data: {
          userId: customer.id, type: "AGENCY_DEALER_COIN_CREDIT", category: "PURCHASE", status: "COMPLETED",
          amountCoins: amount, amountDiamonds: 0n, coinBalanceAfter: updated.coinBalance,
          diamondBalanceAfter: updated.diamondBalance, description: "Yetkili ajans bayisinden coin transferi",
          referenceCode: transfer.id
        }});
        return { duplicate: false, transferId: transfer.id, coinBalance: updated.coinBalance.toString() };
      }, { isolationLevel: "Serializable" });
      return reply.code(200).send(result);
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "IDEMPOTENCY_KEY_REUSED" || message === "DEALER_DAILY_LIMIT_EXCEEDED" || message === "INSUFFICIENT_AGENCY_COIN_STOCK") return reply.code(409).send({ error: message });
      req.log.error({ err: error }, "agency dealer coin transfer failed");
      return reply.code(409).send({ error: "DEALER_TRANSFER_CONFLICT" });
    }
  });

  const stockAdmins = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
  app.get("/api/v1/admin/agency/coin-bank/stock-requests", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!stockAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const rows = await prisma.agencyCoinStockRequest.findMany({ where: { status: "PROOF_SUBMITTED" }, orderBy: { createdAt: "asc" }, take: 100 });
    return rows.map(row => ({ id: row.id, agencyId: row.agencyId, requestedByUserId: row.requestedByUserId, evidenceAssetId: row.evidenceAssetId, coinAmount: row.coinAmount.toString(), priceMinor: row.priceMinor.toString(), currency: row.currency, createdAt: row.createdAt.toISOString() }));
  });

  app.post("/api/v1/admin/agency/coin-bank/stock-requests/:requestId/review", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!stockAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const params = z.object({ requestId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ action: z.enum(["APPROVE", "REJECT"]), note: z.string().trim().max(500).default("") }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_STOCK_REVIEW" });
    try {
      await prisma.$transaction(async tx => {
        const request = await tx.agencyCoinStockRequest.findUnique({ where: { id: params.data.requestId } });
        if (!request || request.status !== "PROOF_SUBMITTED") throw new Error("STOCK_REQUEST_NOT_REVIEWABLE");
        if (body.data.action === "APPROVE") {
          await tx.agencyCoinInventory.upsert({
            where: { agencyId: request.agencyId },
            create: { agencyId: request.agencyId, balance: request.coinAmount },
            update: { balance: { increment: request.coinAmount } }
          });
        }
        await tx.agencyCoinStockRequest.update({ where: { id: request.id }, data: {
          status: body.data.action === "APPROVE" ? "APPROVED" : "REJECTED",
          reviewedByUserId: adminId, reviewedAt: new Date(), reviewNote: body.data.note
        }});
      }, { isolationLevel: "Serializable" });
      return { reviewed: true, status: body.data.action === "APPROVE" ? "APPROVED" : "REJECTED" };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "STOCK_REQUEST_NOT_REVIEWABLE") return reply.code(409).send({ error: message });
      req.log.error({ err: error }, "agency coin stock review failed");
      return reply.code(409).send({ error: "STOCK_REVIEW_CONFLICT" });
    }
  });



  app.get("/api/v1/agency/commissions", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const query = z.object({ agencyId: z.string().uuid(), periodKey: z.string().regex(/^20[0-9]{2}-(0[1-9]|1[0-2])$/).optional() }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_COMMISSION_QUERY" });
    const manager = await requireAgencyTransferManager(actorId, query.data.agencyId);
    const member = await prisma.agencyMember.findFirst({ where: { agencyId: query.data.agencyId, userId: actorId, status: "ACTIVE" }, select: { id: true } });
    if (!manager && !member) return reply.code(403).send({ error: "AGENCY_ACCESS_REQUIRED" });
    const where = { periodKey: query.data.periodKey, OR: [{ beneficiaryAgencyId: query.data.agencyId }, { sourceAgencyId: query.data.agencyId }] };
    const rows = await prisma.agencyNetworkCommission.findMany({ where, include: { sourceAgency: { select: { id: true, name: true, hierarchyRole: true } }, beneficiaryAgency: { select: { id: true, name: true, hierarchyRole: true } } }, orderBy: [{ periodKey: "desc" }, { createdAt: "desc" }], take: 100 });
    return { agencyId: query.data.agencyId, periodKey: query.data.periodKey ?? null, commissions: rows.map(row => ({ id: row.id, periodKey: row.periodKey, kind: row.commissionKind, sourceAgency: row.sourceAgency, beneficiaryAgency: row.beneficiaryAgency, eligibleDiamonds: row.eligibleDiamonds.toString(), rateBps: row.rateBps, commissionDiamonds: row.commissionDiamonds.toString(), status: row.status, createdAt: row.createdAt.toISOString() })) };
  });

  app.get("/api/v1/agency/coin-bank/balance", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const query = z.object({ agencyId: z.string().uuid() }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "AGENCY_ID_REQUIRED" });
    const manager = await requireAgencyTransferManager(actorId, query.data.agencyId);
    const dealer = manager ? null : await prisma.agencyDealerAccount.findFirst({ where: { agencyId: query.data.agencyId, dealerUserId: actorId, status: "ACTIVE" }, select: { id: true, dailyLimit: true } });
    const member = manager || dealer ? true : Boolean(await prisma.agencyMember.findFirst({ where: { agencyId: query.data.agencyId, userId: actorId, status: "ACTIVE" }, select: { id: true } }));
    if (!member) return reply.code(403).send({ error: "AGENCY_ACCESS_REQUIRED" });
    const inventory = await prisma.agencyCoinInventory.findUnique({ where: { agencyId: query.data.agencyId } });
    return { agencyId: query.data.agencyId, coinBalance: (inventory?.balance ?? 0n).toString(), diamondConversionBps: inventory?.diamondConversionBps ?? null, dealerDailyLimit: dealer?.dailyLimit.toString() ?? null };
  });

  // Read-only audit timeline for Coin Bank stock and deliveries.
  // Managers can inspect the agency ledger; dealers see only deliveries they initiated.
  app.get("/api/v1/agency/coin-bank/movements", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const query = z.object({
      agencyId: z.string().uuid(),
      limit: z.coerce.number().int().min(1).max(100).default(30)
    }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "INVALID_COIN_BANK_MOVEMENT_QUERY" });
    const manager = await requireAgencyTransferManager(actorId, query.data.agencyId);
    const dealer = manager ? null : await prisma.agencyDealerAccount.findFirst({
      where: { agencyId: query.data.agencyId, dealerUserId: actorId, status: "ACTIVE" },
      select: { id: true }
    });
    if (!manager && !dealer) return reply.code(403).send({ error: "AGENCY_MANAGER_OR_DEALER_REQUIRED" });
    const [stockRequests, deliveries, dealerTransfers, inventory] = await Promise.all([
      manager ? prisma.agencyCoinStockRequest.findMany({
        where: { agencyId: query.data.agencyId },
        orderBy: { createdAt: "desc" }, take: query.data.limit,
        select: { id: true, coinAmount: true, priceMinor: true, currency: true, status: true, requestedByUserId: true, reviewedByUserId: true, createdAt: true, reviewedAt: true }
      }) : Promise.resolve([]),
      prisma.agencyCoinBankDelivery.findMany({
        where: { agencyId: query.data.agencyId, ...(manager ? {} : { senderUserId: actorId }) },
        orderBy: { createdAt: "desc" }, take: query.data.limit,
        select: { id: true, senderUserId: true, recipientUserId: true, deliveryType: true, sourceCoins: true, creditedCoins: true, creditedDiamonds: true, conversionRateBps: true, createdAt: true }
      }),
      prisma.agencyDealerCoinTransfer.findMany({
        where: { agencyId: query.data.agencyId, ...(manager ? {} : { dealerUserId: actorId }) },
        orderBy: { createdAt: "desc" }, take: query.data.limit,
        select: { id: true, dealerUserId: true, customerUserId: true, coinAmount: true, createdAt: true }
      }),
      prisma.agencyCoinInventory.findUnique({ where: { agencyId: query.data.agencyId }, select: { balance: true, updatedAt: true } })
    ]);
    const movements = [
      ...stockRequests.map(row => ({
        id: row.id, type: "WHOLESALE_STOCK_REQUEST", direction: "IN", amountCoins: row.coinAmount.toString(),
        amountMinor: row.priceMinor.toString(), currency: row.currency, status: row.status,
        actorUserId: row.requestedByUserId, reviewedByUserId: row.reviewedByUserId,
        createdAt: row.createdAt.toISOString(), reviewedAt: row.reviewedAt?.toISOString() ?? null
      })),
      ...deliveries.map(row => ({
        id: row.id, type: row.deliveryType === "COIN" ? "COIN_BANK_DELIVERY" : "COIN_TO_DIAMOND_CONVERSION",
        direction: "OUT", amountCoins: row.sourceCoins.toString(), creditedCoins: row.creditedCoins.toString(),
        creditedDiamonds: row.creditedDiamonds.toString(), conversionRateBps: row.conversionRateBps,
        senderUserId: row.senderUserId, recipientUserId: row.recipientUserId, status: "COMPLETED",
        createdAt: row.createdAt.toISOString()
      })),
      ...dealerTransfers.map(row => ({
        id: row.id, type: "DEALER_CUSTOMER_DELIVERY", direction: "OUT", amountCoins: row.coinAmount.toString(),
        dealerUserId: row.dealerUserId, customerUserId: row.customerUserId, status: "COMPLETED",
        createdAt: row.createdAt.toISOString()
      }))
    ].sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    return {
      agencyId: query.data.agencyId,
      limit: query.data.limit,
      coinBalance: (inventory?.balance ?? 0n).toString(),
      inventoryUpdatedAt: inventory?.updatedAt.toISOString() ?? null,
      movements: movements.slice(0, query.data.limit)
    };
  });

  // Hierarchy: MANAGEMENT -> UPPER -> SUB. Rates are basis points; closed-month
  // commissions are calculated from settled RoomGift diamondReward totals.
  app.post("/api/v1/agency/hierarchy/attach", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const body = z.object({ parentAgencyId: z.string().uuid(), childAgencyId: z.string().uuid() }).safeParse(req.body);
    if (!body.success || body.data.parentAgencyId === body.data.childAgencyId) return reply.code(400).send({ error: "INVALID_HIERARCHY_LINK" });
    if (!await requireAgencyTransferManager(actorId, body.data.parentAgencyId)) return reply.code(403).send({ error: "PARENT_AGENCY_MANAGER_REQUIRED" });
    const [parent, child] = await Promise.all([
      prisma.agency.findFirst({ where: { id: body.data.parentAgencyId, status: "ACTIVE" } }),
      prisma.agency.findFirst({ where: { id: body.data.childAgencyId, status: "ACTIVE" } })
    ]);
    if (!parent || !child) return reply.code(404).send({ error: "AGENCY_NOT_FOUND" });
    if (parent.hierarchyRole !== "MANAGEMENT" && parent.hierarchyRole !== "UPPER") return reply.code(409).send({ error: "PARENT_MUST_BE_MANAGEMENT_OR_UPPER" });
    if (child.parentAgencyId || child.hierarchyRole !== "INDEPENDENT") return reply.code(409).send({ error: "CHILD_ALREADY_IN_NETWORK" });
    if (await prisma.agency.count({ where: { parentAgencyId: child.id, status: "ACTIVE" } })) return reply.code(409).send({ error: "CHILD_HAS_SUB_AGENCIES" });
    const requestedRole = parent.hierarchyRole === "MANAGEMENT" ? "UPPER" : "SUB";
    const pending = await prisma.agencyHierarchyRequest.findFirst({ where: { parentAgencyId: parent.id, childAgencyId: child.id, status: "PENDING" } });
    if (pending) return reply.code(409).send({ error: "HIERARCHY_REQUEST_ALREADY_PENDING", requestId: pending.id });
    const request = await prisma.agencyHierarchyRequest.create({ data: { parentAgencyId: parent.id, childAgencyId: child.id, requestedByUserId: actorId, requestedRole } });
    return reply.code(202).send({ requested: true, requestId: request.id, requestedRole, requiresChildAgencyApproval: true });
  });

  app.post("/api/v1/agency/hierarchy/requests/:requestId/accept", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ requestId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_REQUEST_ID" });
    const request = await prisma.agencyHierarchyRequest.findUnique({ where: { id: params.data.requestId }, include: { parentAgency: true, childAgency: true } });
    if (!request || request.status !== "PENDING") return reply.code(404).send({ error: "PENDING_HIERARCHY_REQUEST_NOT_FOUND" });
    if (!await requireAgencyTransferManager(actorId, request.childAgencyId)) return reply.code(403).send({ error: "CHILD_AGENCY_MANAGER_APPROVAL_REQUIRED" });
    if (request.childAgency.parentAgencyId || request.childAgency.hierarchyRole !== "INDEPENDENT" || request.parentAgency.status !== "ACTIVE" || request.childAgency.status !== "ACTIVE") return reply.code(409).send({ error: "HIERARCHY_STATE_CHANGED" });
    const currentParentRole = request.parentAgency.hierarchyRole;
    const expectedRole = currentParentRole === "MANAGEMENT" ? "UPPER" : currentParentRole === "UPPER" ? "SUB" : null;
    if (!expectedRole || expectedRole !== request.requestedRole) return reply.code(409).send({ error: "PARENT_HIERARCHY_CHANGED" });
    const result = await prisma.$transaction(async tx => {
      const fresh = await tx.agencyHierarchyRequest.findUnique({ where: { id: request.id } });
      if (!fresh || fresh.status !== "PENDING") throw new Error("REQUEST_ALREADY_REVIEWED");
      const updatedChild = await tx.agency.update({ where: { id: request.childAgencyId }, data: { parentAgencyId: request.parentAgencyId, hierarchyRole: expectedRole, hierarchyEffectiveAt: new Date() } });
      await tx.agencyHierarchyRequest.update({ where: { id: request.id }, data: { status: "ACCEPTED", reviewedByUserId: actorId, reviewedAt: new Date() } });
      return updatedChild;
    }, { isolationLevel: "Serializable" });
    return { accepted: true, childAgencyId: result.id, hierarchyRole: result.hierarchyRole, parentAgencyId: result.parentAgencyId };
  });

  app.post("/api/v1/agency/hierarchy/requests/:requestId/decline", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ requestId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_REQUEST_ID" });
    const request = await prisma.agencyHierarchyRequest.findUnique({ where: { id: params.data.requestId } });
    if (!request || request.status !== "PENDING") return reply.code(404).send({ error: "PENDING_HIERARCHY_REQUEST_NOT_FOUND" });
    if (!await requireAgencyTransferManager(actorId, request.childAgencyId)) return reply.code(403).send({ error: "CHILD_AGENCY_MANAGER_APPROVAL_REQUIRED" });
    await prisma.agencyHierarchyRequest.update({ where: { id: request.id }, data: { status: "DECLINED", reviewedByUserId: actorId, reviewedAt: new Date() } });
    return { declined: true };
  });
  app.get("/api/v1/agency/hierarchy", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const query = z.object({ agencyId: z.string().uuid() }).safeParse(req.query);
    if (!query.success) return reply.code(400).send({ error: "AGENCY_ID_REQUIRED" });
    const allowed = await requireAgencyTransferManager(actorId, query.data.agencyId);
    const membership = await prisma.agencyMember.findFirst({ where: { agencyId: query.data.agencyId, userId: actorId, status: "ACTIVE" }, select: { id: true } });
    if (!allowed && !membership) return reply.code(403).send({ error: "AGENCY_ACCESS_REQUIRED" });
    const root = await prisma.agency.findUnique({ where: { id: query.data.agencyId }, include: { parentAgency: true, childAgencies: { where: { status: "ACTIVE" }, orderBy: { name: "asc" } } } });
    if (!root) return reply.code(404).send({ error: "AGENCY_NOT_FOUND" });
    return {
      agency: { id: root.id, name: root.name, role: root.hierarchyRole, parentAgencyId: root.parentAgencyId },
      parent: root.parentAgency ? { id: root.parentAgency.id, name: root.parentAgency.name, role: root.parentAgency.hierarchyRole } : null,
      children: root.childAgencies.map(row => ({ id: row.id, name: row.name, role: row.hierarchyRole, starLevel: row.starLevel }))
    };
  });

  app.post("/api/v1/agency/coin-bank/deliver", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const body = z.object({
      agencyId: z.string().uuid(), deliveryType: z.enum(["COIN", "DIAMOND"]),
      recipientMode: z.enum(["SELF", "OTHER"]), recipientJoyoId: z.string().trim().min(3).max(64).optional(),
      sourceCoins: z.string().regex(/^[1-9][0-9]{0,14}$/), idempotencyKey: z.string().min(8).max(128)
    }).safeParse(req.body);
    if (!body.success || (body.data.recipientMode === "OTHER" && !body.data.recipientJoyoId) || (body.data.recipientMode === "SELF" && body.data.recipientJoyoId)) return reply.code(400).send({ error: "INVALID_COIN_BANK_DELIVERY" });
    const manager = await requireAgencyTransferManager(actorId, body.data.agencyId);
    const dealer = manager ? null : await prisma.agencyDealerAccount.findFirst({ where: { agencyId: body.data.agencyId, dealerUserId: actorId, status: "ACTIVE", agency: { status: "ACTIVE", starLevel: { in: ["A", "S"] } } } });
    if (!manager && !dealer) return reply.code(403).send({ error: "AGENCY_MANAGER_OR_ACTIVE_DEALER_REQUIRED" });
    if (body.data.recipientMode === "SELF" && !manager) {
      return reply.code(403).send({ error: "SELF_DELIVERY_MANAGER_ONLY" });
    }
    const recipient = body.data.recipientMode === "SELF"
      ? { id: actorId }
      : await prisma.user.findFirst({ where: { status: "ACTIVE", profile: { is: { username: body.data.recipientJoyoId } } }, select: { id: true } });
    if (!recipient) return reply.code(404).send({ error: "RECIPIENT_JOYO_ID_NOT_FOUND" });
    if (body.data.recipientMode === "OTHER") {
      const publisher = await prisma.agencyMember.findFirst({ where: { agencyId: body.data.agencyId, userId: recipient.id, role: "PUBLISHER", status: "ACTIVE" }, select: { id: true } });
      if (!publisher) return reply.code(403).send({ error: "RECIPIENT_MUST_BE_ACTIVE_AGENCY_PUBLISHER" });
    }
    const sourceCoins = BigInt(body.data.sourceCoins);
    try {
      const result = await prisma.$transaction(async tx => {
        const duplicate = await tx.agencyCoinBankDelivery.findUnique({ where: { idempotencyKey: body.data.idempotencyKey } });
        if (duplicate) {
          if (duplicate.agencyId !== body.data.agencyId || duplicate.senderUserId !== actorId || duplicate.recipientUserId !== recipient.id || duplicate.sourceCoins !== sourceCoins || duplicate.deliveryType !== body.data.deliveryType) throw new Error("IDEMPOTENCY_KEY_REUSED");
          return { duplicate: true, deliveryId: duplicate.id, creditedCoins: duplicate.creditedCoins.toString(), creditedDiamonds: duplicate.creditedDiamonds.toString() };
        }
        if (dealer) {
          const dayStart = new Date(); dayStart.setHours(0, 0, 0, 0);
          await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${dealer.id}, 0))`;
          const [dailyDeliveries, dailyTransfers] = await Promise.all([
            tx.agencyCoinBankDelivery.aggregate({
              where: { agencyId: body.data.agencyId, senderUserId: actorId, createdAt: { gte: dayStart } },
              _sum: { sourceCoins: true }
            }),
            tx.agencyDealerCoinTransfer.aggregate({
              where: { dealerAccountId: dealer.id, createdAt: { gte: dayStart } },
              _sum: { coinAmount: true }
            })
          ]);
          const dailyTotal = (dailyDeliveries._sum.sourceCoins ?? 0n) + (dailyTransfers._sum.coinAmount ?? 0n);
          if (dailyTotal + sourceCoins > dealer.dailyLimit) throw new Error("DEALER_DAILY_LIMIT_EXCEEDED");
        }
        const inventory = await tx.agencyCoinInventory.findUnique({ where: { agencyId: body.data.agencyId } });
        if (!inventory || inventory.balance < sourceCoins) throw new Error("INSUFFICIENT_AGENCY_COIN_STOCK");
        const creditedCoins = body.data.deliveryType === "COIN" ? sourceCoins : 0n;
        const conversionRateBps = body.data.deliveryType === "DIAMOND" ? inventory.diamondConversionBps : 0;
        const creditedDiamonds = body.data.deliveryType === "DIAMOND" ? sourceCoins * BigInt(conversionRateBps) / 10000n : 0n;
        if (body.data.deliveryType === "DIAMOND" && (conversionRateBps < 1 || conversionRateBps > 10000 || creditedDiamonds < 1n)) throw new Error("INVALID_DIAMOND_CONVERSION_POLICY");
        await tx.agencyCoinInventory.update({ where: { agencyId: body.data.agencyId }, data: { balance: { decrement: sourceCoins } } });
        const wallet = await tx.walletAccount.upsert({ where: { userId: recipient.id }, create: { userId: recipient.id }, update: {} });
        const updated = await tx.walletAccount.update({ where: { userId: recipient.id }, data: body.data.deliveryType === "COIN" ? { coinBalance: { increment: creditedCoins } } : { diamondBalance: { increment: creditedDiamonds } } });
        const delivery = await tx.agencyCoinBankDelivery.create({ data: {
          agencyId: body.data.agencyId, senderUserId: actorId, recipientUserId: recipient.id,
          deliveryType: body.data.deliveryType, sourceCoins, creditedCoins, creditedDiamonds, conversionRateBps,
          idempotencyKey: body.data.idempotencyKey
        }});
        await tx.walletLedgerEntry.create({ data: {
          userId: recipient.id, type: body.data.deliveryType === "COIN" ? "AGENCY_BANK_COIN" : "AGENCY_BANK_DIAMOND",
          category: "PURCHASE", status: "COMPLETED", amountCoins: creditedCoins, amountDiamonds: creditedDiamonds,
          coinBalanceAfter: updated.coinBalance, diamondBalanceAfter: updated.diamondBalance,
          description: body.data.deliveryType === "COIN" ? "Ajans Coin Bank coin gönderimi" : "Ajans Coin Bank elmas bozumu",
          referenceCode: delivery.id
        }});
        return { duplicate: false, deliveryId: delivery.id, recipientUserId: recipient.id, sourceCoins: sourceCoins.toString(), creditedCoins: creditedCoins.toString(), creditedDiamonds: creditedDiamonds.toString(), conversionRateBps };
      }, { isolationLevel: "Serializable" });
      return result;
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (["IDEMPOTENCY_KEY_REUSED","INSUFFICIENT_AGENCY_COIN_STOCK","INVALID_DIAMOND_CONVERSION_POLICY","DEALER_DAILY_LIMIT_EXCEEDED"].includes(message)) return reply.code(409).send({ error: message });
      req.log.error({ err: error }, "agency coin bank delivery failed");
      return reply.code(409).send({ error: "COIN_BANK_DELIVERY_CONFLICT" });
    }
  });

  const hierarchyAdmins = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
  app.post("/api/v1/admin/agency/hierarchy/policy", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!hierarchyAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const body = z.object({
      agencyId: z.string().uuid(), hierarchyRole: z.enum(["MANAGEMENT","UPPER","SUB","INDEPENDENT"]).optional(),
      managementCommissionBps: z.number().int().min(600).max(700),
      upperAgencyCommissionBps: z.number().int().min(100).max(200),
      promotionMonthlyDiamondQuota: z.string().regex(/^(0|[1-9][0-9]{0,14})$/),
      promotionMinActivePublishers: z.number().int().min(0).max(10000),
      diamondConversionBps: z.number().int().min(1).max(10000)
    }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_HIERARCHY_POLICY" });
    const agency = await prisma.agency.findUnique({ where: { id: body.data.agencyId } });
    if (!agency) return reply.code(404).send({ error: "AGENCY_NOT_FOUND" });
    if (body.data.hierarchyRole && body.data.hierarchyRole !== agency.hierarchyRole) return reply.code(409).send({ error: "HIERARCHY_ROLE_MUST_CHANGE_THROUGH_APPROVED_REQUEST" });
    const [updated] = await prisma.$transaction([
      prisma.agency.update({ where: { id: agency.id }, data: {
        managementCommissionBps: body.data.managementCommissionBps,
        upperAgencyCommissionBps: body.data.upperAgencyCommissionBps,
        promotionMonthlyDiamondQuota: BigInt(body.data.promotionMonthlyDiamondQuota),
        promotionMinActivePublishers: body.data.promotionMinActivePublishers
      }}),
      prisma.agencyCoinInventory.upsert({ where: { agencyId: agency.id }, create: { agencyId: agency.id, diamondConversionBps: body.data.diamondConversionBps }, update: { diamondConversionBps: body.data.diamondConversionBps } })
    ]);
    return { updated: true, agencyId: updated.id, hierarchyRole: updated.hierarchyRole, managementCommissionBps: updated.managementCommissionBps, upperAgencyCommissionBps: updated.upperAgencyCommissionBps, diamondConversionBps: body.data.diamondConversionBps };
  });

  app.post("/api/v1/admin/agency/hierarchy/settle-period", async (req, reply) => {
    const adminId = await requireVerifiedUser(req, reply); if (!adminId) return;
    if (!hierarchyAdmins.has(adminId)) return reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
    const body = z.object({ periodKey: z.string().regex(/^20[0-9]{2}-(0[1-9]|1[0-2])$/) }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "INVALID_PERIOD_KEY" });
    // The monthly incentive and hierarchy ledgers use Istanbul calendar months consistently.
    const { startsAt, endsAt } = getIstanbulMonthWindowForPeriod(body.data.periodKey);
    if (!isIstanbulPeriodClosed(body.data.periodKey, new Date())) return reply.code(400).send({ error: "PERIOD_NOT_CLOSED" });
    const agencies = await prisma.agency.findMany({ where: { status: "ACTIVE" }, include: { parentAgency: { include: { parentAgency: true } } } });
    const results: Array<{ sourceAgencyId: string; beneficiaryAgencyId: string; kind: string; policyVersion: string; diamonds: string; status: "ACCRUED" }> = [];
    for (const source of agencies) {
      // Only gifts earned while the publisher belonged to this agency and while
      // the account was active are eligible for the closed Istanbul month.
      const publisherTotals = await prisma.$queryRaw<Array<{ recipientId: string; diamondReward: string }>>`
        SELECT rg."recipientId" AS "recipientId", SUM(rg."diamondReward")::text AS "diamondReward"
        FROM "RoomGift" rg
        INNER JOIN "AgencyMember" am
          ON am."userId" = rg."recipientId"
         AND am."agencyId" = ${source.id}::uuid
         AND am."role" = 'PUBLISHER'
         AND am."status" = 'ACTIVE'
        INNER JOIN "User" u ON u."id" = rg."recipientId" AND u."status" = 'ACTIVE'
        WHERE rg."createdAt" >= GREATEST(${startsAt}, am."joinedAt")
          AND rg."createdAt" < ${endsAt}
        GROUP BY rg."recipientId"
      `;
      const eligible = publisherTotals.reduce((sum, item) => sum + BigInt(item.diamondReward), 0n);
      if (eligible <= 0n) continue;
      const upper = source.hierarchyRole === "SUB" ? source.parentAgency : null;
      const management = source.hierarchyRole === "SUB" ? source.parentAgency?.parentAgency : source.hierarchyRole === "UPPER" ? source.parentAgency : null;
      const payouts = [
        ...(upper ? [{ beneficiary: upper, kind: "UPPER", rate: upper.upperAgencyCommissionBps }] : []),
        ...(management ? [{ beneficiary: management, kind: "MANAGEMENT", rate: management.managementCommissionBps }] : [])
      ];
      for (const payout of payouts) {
        if (!payout.beneficiary || payout.beneficiary.status !== "ACTIVE" || payout.beneficiary.id === source.id) continue;
        const expectedRole = payout.kind === "UPPER" ? "UPPER" : "MANAGEMENT";
        if (payout.beneficiary.hierarchyRole !== expectedRole) throw new Error("INVALID_HIERARCHY_BENEFICIARY_ROLE");
        if (!Number.isSafeInteger(payout.rate) || payout.rate < 0 || payout.rate > 10_000) {
          throw new Error("INVALID_HIERARCHY_COMMISSION_RATE");
        }
        const commissionDiamonds = calculateBasisPointCommission(eligible, payout.rate);
        if (commissionDiamonds <= 0n) continue;
        let created = false;
        try {
          created = await prisma.$transaction(async tx => {
            const existing = await tx.agencyNetworkCommission.findUnique({ where: { periodKey_sourceAgencyId_beneficiaryAgencyId_commissionKind: { periodKey: body.data.periodKey, sourceAgencyId: source.id, beneficiaryAgencyId: payout.beneficiary.id, commissionKind: payout.kind } } });
            if (existing) return false;
            await tx.agencyNetworkCommission.create({ data: {
              periodKey: body.data.periodKey, sourceAgencyId: source.id, beneficiaryAgencyId: payout.beneficiary.id,
              commissionKind: payout.kind, policyVersion: AGENCY_HIERARCHY_COMMISSION_POLICY_VERSION, eligibleDiamonds: eligible, rateBps: payout.rate, commissionDiamonds, status: "ACCRUED"
            }});
            // Accrue the calculated commission only. Wallet credit is deliberately
            // withheld until the finance policy and audited approval flow are finalized.
            return true;
          }, { isolationLevel: "Serializable" });
        } catch (error) {
          // Concurrent admin retries can race on the period's unique commission key.
          // The losing transaction rolls back the duplicate accrual insert in full.
          if (typeof error === "object" && error !== null && "code" in error && error.code === "P2002") {
            created = false;
          } else {
            throw error;
          }
        }
        if (created) results.push({ sourceAgencyId: source.id, beneficiaryAgencyId: payout.beneficiary.id, kind: payout.kind, policyVersion: AGENCY_HIERARCHY_COMMISSION_POLICY_VERSION, diamonds: commissionDiamonds.toString(), status: "ACCRUED" });
      }
      if (source.hierarchyRole === "SUB" && source.parentAgency) {
        const publisherCount = await prisma.agencyMember.count({ where: { agencyId: source.id, role: "PUBLISHER", status: "ACTIVE", user: { status: "ACTIVE" } } });
        if (source.promotionMonthlyDiamondQuota > 0n && eligible >= source.promotionMonthlyDiamondQuota && publisherCount >= source.promotionMinActivePublishers) {
          await prisma.agency.update({ where: { id: source.id }, data: { parentAgencyId: source.parentAgency.parentAgency?.id ?? null, hierarchyRole: "UPPER", hierarchyEffectiveAt: endsAt } });
        }
      }
    }
    return { periodKey: body.data.periodKey, periodStart: startsAt.toISOString(), periodEnd: endsAt.toISOString(), processed: results.length, totalAccruedDiamonds: results.reduce((sum, item) => sum + BigInt(item.diamonds), 0n).toString(), commissions: results, note: "Komisyonlar Istanbul takvim ayındaki uygun aktif yayıncı hediyelerinden idempotent olarak tahakkuk ettirildi; cüzdana aktarım yapılmadı. Terfi, dönem komisyonları hesaplandıktan sonra uygulanır." };
  });

}
