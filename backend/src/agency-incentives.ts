export type AgencyIncentivePolicy = {
  p2BaseRatePercent: number;
  p2BaseMinDiamonds: bigint;
  p2Tiers: Array<{ minDiamonds: bigint; ratePercent: number }>;
  p3Tiers: Array<{ minActivePublishers: number; ratePercent: number }>;
};

export const ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS = 10_000n;
export const AGENCY_INCENTIVE_POLICY_VERSION = "monthly-agency-incentives-v1-provisional";
export const AGENCY_HIERARCHY_COMMISSION_POLICY_VERSION = "hierarchy-commission-v1";

export const DEFAULT_AGENCY_INCENTIVE_POLICY: AgencyIncentivePolicy = {
  // The supplied reference image shows a 2% estimate but does not expose its
  // qualifying threshold. Keep that threshold explicitly configurable.
  p2BaseRatePercent: 2,
  p2BaseMinDiamonds: 0n,
  p2Tiers: [
    { minDiamonds: 10_070_000n, ratePercent: 4 },
    { minDiamonds: 9_850_000n, ratePercent: 3 }
  ],
  p3Tiers: [
    { minActivePublishers: 38, ratePercent: 2 },
    { minActivePublishers: 37, ratePercent: 1 }
  ]
};

export function validateAgencyIncentivePolicy(policy: AgencyIncentivePolicy): void {
  const validRate = (rate: number) => Number.isInteger(rate) && rate >= 0 && rate <= 100;
  if (!policy || !validRate(policy.p2BaseRatePercent) || typeof policy.p2BaseMinDiamonds !== "bigint" || policy.p2BaseMinDiamonds < 0n || !Array.isArray(policy.p2Tiers) || !Array.isArray(policy.p3Tiers)) {
    throw new Error("INVALID_AGENCY_INCENTIVE_POLICY");
  }
  const p2Thresholds = new Set<string>();
  for (const tier of policy.p2Tiers) {
    if (!tier || typeof tier.minDiamonds !== "bigint" || tier.minDiamonds < 0n || !validRate(tier.ratePercent) || p2Thresholds.has(tier.minDiamonds.toString())) {
      throw new Error("INVALID_AGENCY_INCENTIVE_POLICY");
    }
    p2Thresholds.add(tier.minDiamonds.toString());
  }
  const p3Thresholds = new Set<number>();
  for (const tier of policy.p3Tiers) {
    if (!tier || !Number.isSafeInteger(tier.minActivePublishers) || tier.minActivePublishers < 1 ||
        !validRate(tier.ratePercent) || p3Thresholds.has(tier.minActivePublishers)) {
      throw new Error("INVALID_AGENCY_INCENTIVE_POLICY");
    }
    p3Thresholds.add(tier.minActivePublishers);
  }
  const highestP2 = Math.max(policy.p2BaseRatePercent, ...policy.p2Tiers.map(tier => tier.ratePercent));
  const highestP3 = Math.max(0, ...policy.p3Tiers.map(tier => tier.ratePercent));
  if (highestP2 + highestP3 > 100) throw new Error("INVALID_AGENCY_INCENTIVE_POLICY");
  const p2Ascending = [...policy.p2Tiers].sort((a, b) => a.minDiamonds < b.minDiamonds ? -1 : a.minDiamonds > b.minDiamonds ? 1 : 0);
  if ((p2Ascending.length > 0 && p2Ascending[0]!.ratePercent < policy.p2BaseRatePercent) ||
      p2Ascending.some((tier, index) => index > 0 && tier.ratePercent < p2Ascending[index - 1]!.ratePercent)) {
    throw new Error("INVALID_AGENCY_INCENTIVE_POLICY");
  }
  const p3Ascending = [...policy.p3Tiers].sort((a, b) => a.minActivePublishers - b.minActivePublishers);
  if (p3Ascending.some((tier, index) => index > 0 && tier.ratePercent < p3Ascending[index - 1]!.ratePercent)) {
    throw new Error("INVALID_AGENCY_INCENTIVE_POLICY");
  }
}

export function calculateAgencyIncentives(input: {
  eligibleDiamonds: bigint;
  activePublishers: number;
  policy?: AgencyIncentivePolicy;
}) {
  const policy = input.policy ?? DEFAULT_AGENCY_INCENTIVE_POLICY;
  validateAgencyIncentivePolicy(policy);
  if (input.eligibleDiamonds < 0n || !Number.isSafeInteger(input.activePublishers) || input.activePublishers < 0) {
    throw new Error("INVALID_AGENCY_INCENTIVE_INPUT");
  }
  const p2 = input.eligibleDiamonds < policy.p2BaseMinDiamonds
    ? 0
    : [...policy.p2Tiers].sort((a, b) => a.minDiamonds > b.minDiamonds ? -1 : a.minDiamonds < b.minDiamonds ? 1 : 0).find(tier => input.eligibleDiamonds >= tier.minDiamonds)?.ratePercent ?? policy.p2BaseRatePercent;
  const p3 = [...policy.p3Tiers].sort((a, b) => b.minActivePublishers - a.minActivePublishers)
    .find(tier => input.activePublishers >= tier.minActivePublishers)?.ratePercent ?? 0;
  const totalRatePercent = p2 + p3;
  const estimatedRewardDiamonds = input.eligibleDiamonds * BigInt(totalRatePercent) / 100n;
  return {
    p2RatePercent: p2,
    p3RatePercent: p3,
    totalRatePercent,
    estimatedRewardDiamonds,
    p2NextTargetDiamonds: [...policy.p2Tiers].sort((a, b) => a.minDiamonds < b.minDiamonds ? -1 : a.minDiamonds > b.minDiamonds ? 1 : 0)
      .find(tier => input.eligibleDiamonds < tier.minDiamonds) ?? null,
    p3NextTarget: [...policy.p3Tiers].sort((a, b) => a.minActivePublishers - b.minActivePublishers)
      .find(tier => input.activePublishers < tier.minActivePublishers) ?? null
  };
}

export function calculateBasisPointCommission(eligibleDiamonds: bigint, rateBps: number): bigint {
  if (typeof eligibleDiamonds !== "bigint" || eligibleDiamonds < 0n ||
      !Number.isSafeInteger(rateBps) || rateBps < 0 || rateBps > 10_000) {
    throw new Error("INVALID_HIERARCHY_COMMISSION_INPUT");
  }
  return eligibleDiamonds * BigInt(rateBps) / 10_000n;
}

export function summarizeAgencyPublisherDiamonds(
  publisherDiamondTotals: Array<{ recipientId: string; diamondReward: bigint }>
) {
  const uniqueRecipients = new Set<string>();
  let eligibleDiamonds = 0n;
  let activePublishers = 0;
  for (const item of publisherDiamondTotals) {
    if (typeof item.recipientId !== "string" || !item.recipientId.trim() || uniqueRecipients.has(item.recipientId) || typeof item.diamondReward !== "bigint" || item.diamondReward < 0n) {
      throw new Error("INVALID_AGENCY_PUBLISHER_TOTALS");
    }
    uniqueRecipients.add(item.recipientId);
    eligibleDiamonds += item.diamondReward;
    if (item.diamondReward >= ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS) activePublishers += 1;
  }
  const calculation = calculateAgencyIncentives({ eligibleDiamonds, activePublishers });
  return { eligibleDiamonds, activePublishers, ...calculation };
}

export function getIstanbulMonthWindowForPeriod(periodKey: string) {
  if (!/^20\d{2}-(0[1-9]|1[0-2])$/.test(periodKey)) throw new Error("INVALID_PERIOD_KEY");
  const [year, month] = periodKey.split("-").map(Number);
  const anchor = new Date(Date.UTC(year, month - 1, 15, 12, 0, 0));
  return getIstanbulMonthWindow(anchor);
}

export function isIstanbulPeriodClosed(periodKey: string, now: Date): boolean {
  if (!Number.isFinite(now.getTime())) throw new Error("INVALID_DATE");
  return getIstanbulMonthWindowForPeriod(periodKey).endsAt.getTime() <= now.getTime();
}

export function getIstanbulMonthWindow(now: Date) {
  if (!Number.isFinite(now.getTime())) throw new Error("INVALID_DATE");
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Istanbul", year: "numeric", month: "2-digit"
  }).formatToParts(now);
  const year = Number(parts.find(part => part.type === "year")?.value);
  const month = Number(parts.find(part => part.type === "month")?.value);
  if (!year || !month) throw new Error("INVALID_DATE");
  // Türkiye is UTC+3; local month starts at 21:00 UTC on the previous day.
  const startsAt = new Date(Date.UTC(year, month - 1, 1) - 3 * 60 * 60 * 1000);
  const endsAt = new Date(Date.UTC(year, month, 1) - 3 * 60 * 60 * 1000);
  return { startsAt, endsAt };
}

export function getIstanbulWeekWindow(now: Date) {
  if (!Number.isFinite(now.getTime())) throw new Error("INVALID_DATE");
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Istanbul", year: "numeric", month: "2-digit", day: "2-digit"
  }).formatToParts(now);
  const year = Number(parts.find(part => part.type === "year")?.value);
  const month = Number(parts.find(part => part.type === "month")?.value);
  const day = Number(parts.find(part => part.type === "day")?.value);
  if (!year || !month || !day) throw new Error("INVALID_DATE");
  const localDate = new Date(Date.UTC(year, month - 1, day, 12));
  const daysSinceMonday = (localDate.getUTCDay() + 6) % 7;
  const mondayUtcDate = Date.UTC(year, month - 1, day - daysSinceMonday);
  // Türkiye is UTC+3; each local midnight starts at 21:00 UTC on the prior day.
  const startsAt = new Date(mondayUtcDate - 3 * 60 * 60 * 1000);
  const endsAt = new Date(startsAt.getTime() + 7 * 24 * 60 * 60 * 1000);
  return { startsAt, endsAt };
}
