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

  // Publisher transfer quote: performance is a 90-day snapshot from server-settled gifts.
  // It is not a TRY fee; the monetary amount remains unset until a published fee policy exists.
  app.get("/api/v1/agency/transfers/quote", async (req, reply) => {
    const publisherId = await requireVerifiedUser(req, reply); if (!publisherId) return;
    const membership = await prisma.agencyMember.findFirst({
      where: { userId: publisherId, status: "ACTIVE", role: "PUBLISHER", agency: { status: "ACTIVE" } },
      select: { agencyId: true, joinedAt: true }
    });
    if (!membership) return reply.code(409).send({ error: "ACTIVE_PUBLISHER_MEMBERSHIP_REQUIRED" });
    const endsAt = new Date();
    const startsAt = new Date(endsAt.getTime() - 90 * 24 * 60 * 60 * 1000);
    const aggregate = await prisma.roomGift.aggregate({
      where: { recipientId: publisherId, createdAt: { gte: startsAt, lte: endsAt } },
      _sum: { diamondReward: true }, _count: { _all: true }
    });
    const diamonds90d = aggregate._sum.diamondReward ?? 0n;
    return {
      agencyId: membership.agencyId,
      windowStartsAt: startsAt.toISOString(), windowEndsAt: endsAt.toISOString(),
      grossGiftDiamonds90d: diamonds90d.toString(),
      averageGrossMonthlyDiamonds: (diamonds90d / 3n).toString(),
      giftCount: aggregate._count._all,
      feeAmountMinor: null, currency: "TRY", feePolicyVersion: "UNSET",
      note: "Bu performans özeti sunucu kayıtlı hediye elmaslarına dayanır. TRY transfer bedeli, tarafların göreceği yayımlanmış ücret politikası tanımlanmadan hesaplanmaz."
    };
  });

  // Publisher consent is mandatory. Membership is not changed until both agencies'
  // evidence is submitted and an allowlisted platform admin approves the transfer.
  app.post("/api/v1/agency/transfers", { config: { rateLimit: { max: 3, timeWindow: "1 hour" } } }, async (req, reply) => {
    const publisherId = await requireVerifiedUser(req, reply); if (!publisherId) return;
    const body = z.object({ targetAgencyId: z.string().uuid(), consent: z.literal(true) }).safeParse(req.body);
    if (!body.success) return reply.code(400).send({ error: "PUBLISHER_CONSENT_REQUIRED" });
    const current = await prisma.agencyMember.findFirst({
      where: { userId: publisherId, status: "ACTIVE", role: "PUBLISHER", agency: { status: "ACTIVE" } },
      select: { agencyId: true }
    });
    if (!current) return reply.code(409).send({ error: "ACTIVE_PUBLISHER_MEMBERSHIP_REQUIRED" });
    if (current.agencyId === body.data.targetAgencyId) return reply.code(400).send({ error: "SAME_AGENCY" });
    const target = await prisma.agency.findFirst({ where: { id: body.data.targetAgencyId, status: "ACTIVE" }, select: { id: true } });
    if (!target) return reply.code(404).send({ error: "TARGET_AGENCY_NOT_FOUND" });
    const pending = await prisma.agencyTransfer.findFirst({
      where: { publisherId, status: { in: ["REQUESTED", "OLD_AGENCY_CONFIRMED", "PROOF_SUBMITTED", "UNDER_REVIEW"] } }
    });
    if (pending) return reply.code(409).send({ error: "TRANSFER_ALREADY_PENDING", transferId: pending.id });
    const endsAt = new Date();
    const startsAt = new Date(endsAt.getTime() - 90 * 24 * 60 * 60 * 1000);
    const aggregate = await prisma.roomGift.aggregate({
      where: { recipientId: publisherId, createdAt: { gte: startsAt, lte: endsAt } },
      _sum: { diamondReward: true }
    });
    const diamonds90d = aggregate._sum.diamondReward ?? 0n;
    const transfer = await prisma.agencyTransfer.create({
      data: {
        publisherId, fromAgencyId: current.agencyId, toAgencyId: target.id,
        metricsWindowStartsAt: startsAt, metricsWindowEndsAt: endsAt,
        eligibleDiamonds90d: diamonds90d, averageMonthlyDiamonds: diamonds90d / 3n,
        publisherConsentAt: new Date(), status: "REQUESTED"
      }
    });
    return reply.code(201).send({
      transferId: transfer.id, status: transfer.status,
      eligibleDiamonds90d: transfer.eligibleDiamonds90d.toString(),
      averageMonthlyDiamonds: transfer.averageMonthlyDiamonds.toString(),
      feeAmountMinor: null, currency: transfer.currency, feePolicyVersion: transfer.feePolicyVersion
    });
  });

  const requireAgencyTransferManager = async (userId: string, agencyId: string) =>
    prisma.agencyMember.findFirst({
      where: { userId, agencyId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] }, agency: { status: "ACTIVE" } },
      select: { id: true }
    });

  app.post("/api/v1/agency/transfers/:transferId/old-agency-confirm", async (req, reply) => {
    const actorId = await requireVerifiedUser(req, reply); if (!actorId) return;
    const params = z.object({ transferId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ evidenceAssetId: z.string().uuid(), note: z.string().trim().max(500).default("") }).safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_TRANSFER_EVIDENCE" });
    const transfer = await prisma.agencyTransfer.findUnique({ where: { id: params.data.transferId } });
    if (!transfer || transfer.status !== "REQUESTED") return reply.code(404).send({ error: "TRANSFER_NOT_FOUND_OR_INVALID_STATE" });
    if (!await requireAgencyTransferManager(actorId, transfer.fromAgencyId)) return reply.code(403).send({ error: "AGENCY_PERMISSION_DENIED" });
    const asset = await prisma.mediaAsset.findFirst({
      where: { id: body.data.evidenceAssetId, userId: actorId, status: "READY", mimeType: { in: ["image/jpeg", "image/png", "image/webp"] } },
      select: { id: true }
    });
    if (!asset) return reply.code(400).send({ error: "OWNED_READY_IMAGE_EVIDENCE_REQUIRED" });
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
    if (!transfer || transfer.status !== "OLD_AGENCY_CONFIRMED") return reply.code(409).send({ error: "OLD_AGENCY_CONFIRMATION_REQUIRED" });
    if (!await requireAgencyTransferManager(actorId, transfer.toAgencyId)) return reply.code(403).send({ error: "AGENCY_PERMISSION_DENIED" });
    const asset = await prisma.mediaAsset.findFirst({
      where: { id: body.data.evidenceAssetId, userId: actorId, status: "READY", mimeType: { in: ["image/jpeg", "image/png", "image/webp"] } },
      select: { id: true }
    });
    if (!asset) return reply.code(400).send({ error: "OWNED_READY_IMAGE_EVIDENCE_REQUIRED" });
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
      where: { status: "PROOF_SUBMITTED" }, orderBy: { createdAt: "asc" }, take: 100,
      include: { evidence: { select: { id: true, evidenceType: true, note: true, mediaAssetId: true, createdAt: true } } }
    });
    return rows.map(row => ({
      id: row.id, publisherId: row.publisherId, fromAgencyId: row.fromAgencyId, toAgencyId: row.toAgencyId,
      status: row.status, eligibleDiamonds90d: row.eligibleDiamonds90d.toString(),
      averageMonthlyDiamonds: row.averageMonthlyDiamonds.toString(),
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
    if (!transfer || transfer.status !== "PROOF_SUBMITTED") return reply.code(409).send({ error: "TRANSFER_NOT_REVIEWABLE" });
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

}
