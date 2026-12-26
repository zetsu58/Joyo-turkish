export type AgencyIncentivePolicy = {
  p2BaseRatePercent: number;
  p2BaseMinDiamonds: bigint;
  p2Tiers: Array<{ minDiamonds: bigint; ratePercent: number }>;
  p3Tiers: Array<{ minActivePublishers: number; ratePercent: number }>;
};

export const ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS = 10_000n;
export const AGENCY_INCENTIVE_POLICY_VERSION = "monthly-agency-incentives-v1-provisional";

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

export function calculateAgencyIncentives(input: {
  eligibleDiamonds: bigint;
  activePublishers: number;
  policy?: AgencyIncentivePolicy;
}) {
  const policy = input.policy ?? DEFAULT_AGENCY_INCENTIVE_POLICY;
  if (input.eligibleDiamonds < 0n || !Number.isSafeInteger(input.activePublishers) || input.activePublishers < 0) {
    throw new Error("INVALID_AGENCY_INCENTIVE_INPUT");
  }
  const p2 = input.eligibleDiamonds < policy.p2BaseMinDiamonds
    ? 0
    : policy.p2Tiers.find(tier => input.eligibleDiamonds >= tier.minDiamonds)?.ratePercent ?? policy.p2BaseRatePercent;
  const p3 = policy.p3Tiers.find(tier => input.activePublishers >= tier.minActivePublishers)?.ratePercent ?? 0;
  const totalRatePercent = p2 + p3;
  const estimatedRewardDiamonds = input.eligibleDiamonds * BigInt(totalRatePercent) / 100n;
  return {
    p2RatePercent: p2,
    p3RatePercent: p3,
    totalRatePercent,
    estimatedRewardDiamonds,
    p2NextTargetDiamonds: [...policy.p2Tiers].sort((a, b) => a.minDiamonds < b.minDiamonds ? -1 : 1)
      .find(tier => input.eligibleDiamonds < tier.minDiamonds) ?? null,
    p3NextTarget: [...policy.p3Tiers].sort((a, b) => a.minActivePublishers - b.minActivePublishers)
      .find(tier => input.activePublishers < tier.minActivePublishers) ?? null
  };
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
