import test from "node:test";
import assert from "node:assert/strict";
import {
  ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS,
  AGENCY_INCENTIVE_POLICY_VERSION,
  AGENCY_HIERARCHY_COMMISSION_POLICY_VERSION,
  calculateAgencyIncentives,
  calculateBasisPointCommission,
  DEFAULT_AGENCY_INCENTIVE_POLICY,
  getIstanbulMonthWindow,
  getIstanbulWeekWindow,
  getIstanbulMonthWindowForPeriod,
  isIstanbulPeriodClosed,
  summarizeAgencyPublisherDiamonds,
  validateAgencyIncentivePolicy
} from "./agency-incentives.js";

test("monthly agency incentives", async (t) => {
  await t.test("exposes versioned provisional policy metadata", () => {
    assert.equal(ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS, 10_000n);
    assert.match(AGENCY_INCENTIVE_POLICY_VERSION, /provisional/);
    assert.equal(AGENCY_HIERARCHY_COMMISSION_POLICY_VERSION, "hierarchy-commission-v1");
  });
  await t.test("keeps P2 and P3 independent and adds them", () => {
    const result = calculateAgencyIncentives({ eligibleDiamonds: 10_070_000n, activePublishers: 38 });
    assert.equal(result.p2RatePercent, 4);
    assert.equal(result.p3RatePercent, 2);
    assert.equal(result.totalRatePercent, 6);
    assert.equal(result.estimatedRewardDiamonds, 604_200n);
  });
  await t.test("applies the configured provisional P2 base rate at its minimum", () => {
    const result = calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 0 });
    assert.equal(result.p2RatePercent, DEFAULT_AGENCY_INCENTIVE_POLICY.p2BaseRatePercent);
    assert.equal(result.estimatedRewardDiamonds, 0n);
  });
  await t.test("applies P2 tier thresholds inclusively", () => {
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 9_850_000n, activePublishers: 0 }).p2RatePercent, 3);
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 10_070_000n, activePublishers: 0 }).p2RatePercent, 4);
  });
  await t.test("keeps provisional two-percent base below first tier", () => {
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 9_849_999n, activePublishers: 0 }).p2RatePercent, 2);
  });
  await t.test("requires 37 active publishers for first P3 tier", () => {
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 36 }).p3RatePercent, 0);
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 37 }).p3RatePercent, 1);
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 38 }).p3RatePercent, 2);
  });
  await t.test("returns the next target for each incentive", () => {
    const result = calculateAgencyIncentives({ eligibleDiamonds: 9_850_000n, activePublishers: 37 });
    assert.equal(result.p2NextTargetDiamonds?.minDiamonds, 10_070_000n);
    assert.equal(result.p2NextTargetDiamonds?.ratePercent, 4);
    assert.equal(result.p3NextTarget?.minActivePublishers, 38);
  });
  await t.test("rejects non-finite publisher counts", () => {
    assert.throws(() => calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: Number.POSITIVE_INFINITY }), /INVALID_AGENCY_INCENTIVE_INPUT/);
    assert.throws(() => calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: Number.NaN }), /INVALID_AGENCY_INCENTIVE_INPUT/);
  });
  await t.test("uses bigint arithmetic and rounds fractional diamonds down", () => {
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 101n, activePublishers: 37 }).estimatedRewardDiamonds, 3n);
  });
  await t.test("does not overflow at large diamond volumes", () => {
    const total = 9_000_000_000_000_000_000n;
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: total, activePublishers: 38 }).estimatedRewardDiamonds, total * 6n / 100n);
  });
  await t.test("supports configured P2 base threshold", () => {
    const policy = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2BaseMinDiamonds: 1_000n };
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 999n, activePublishers: 0, policy }).p2RatePercent, 0);
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 1_000n, activePublishers: 0, policy }).p2RatePercent, 2);
  });
  await t.test("rejects negative and unsafe inputs", () => {
    assert.throws(() => calculateAgencyIncentives({ eligibleDiamonds: -1n, activePublishers: 0 }), /INVALID_AGENCY_INCENTIVE_INPUT/);
    assert.throws(() => calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: Number.MAX_SAFE_INTEGER + 1 }), /INVALID_AGENCY_INCENTIVE_INPUT/);
  });
  await t.test("accepts tiers regardless of declaration order", () => {
    const policy = {
      ...DEFAULT_AGENCY_INCENTIVE_POLICY,
      p2Tiers: [
        { minDiamonds: 9_850_000n, ratePercent: 3 },
        { minDiamonds: 10_070_000n, ratePercent: 4 }
      ]
    };
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 10_070_000n, activePublishers: 0, policy }).p2RatePercent, 4);
  });
  await t.test("rejects duplicate thresholds and invalid rates", () => {
    const duplicate = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2Tiers: [
      { minDiamonds: 100n, ratePercent: 2 }, { minDiamonds: 100n, ratePercent: 3 }
    ] };
    assert.throws(() => validateAgencyIncentivePolicy(duplicate), /INVALID_AGENCY_INCENTIVE_POLICY/);
    const invalidRate = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p3Tiers: [{ minActivePublishers: 2, ratePercent: 101 }] };
    assert.throws(() => validateAgencyIncentivePolicy(invalidRate), /INVALID_AGENCY_INCENTIVE_POLICY/);
  });
  await t.test("returns a zero-diamond summary for an empty publisher set", () => {
    const result = summarizeAgencyPublisherDiamonds([]);
    assert.equal(result.eligibleDiamonds, 0n);
    assert.equal(result.activePublishers, 0);
    assert.equal(result.estimatedRewardDiamonds, 0n);
    assert.equal(result.p3RatePercent, 0);
  });
  await t.test("sums unique publisher totals and counts active publishers once", () => {
    const result = summarizeAgencyPublisherDiamonds([
      { recipientId: "publisher-a", diamondReward: 10_000n },
      { recipientId: "publisher-b", diamondReward: 9_999n },
      { recipientId: "publisher-c", diamondReward: 10_001n }
    ]);
    assert.equal(result.eligibleDiamonds, 30_000n);
    assert.equal(result.activePublishers, 2);
    assert.equal(result.p3RatePercent, 0);
  });
  await t.test("rejects blank publisher ids and non-bigint totals", () => {
    assert.throws(() => summarizeAgencyPublisherDiamonds([
      { recipientId: "   ", diamondReward: 10n }
    ]), /INVALID_AGENCY_PUBLISHER_TOTALS/);
    assert.throws(() => summarizeAgencyPublisherDiamonds([
      { recipientId: "publisher-a", diamondReward: 10 as never }
    ]), /INVALID_AGENCY_PUBLISHER_TOTALS/);
  });
  await t.test("applies the active-publisher diamond threshold inclusively", () => {
    const below = summarizeAgencyPublisherDiamonds([{ recipientId: "publisher-below", diamondReward: 9_999n }]);
    const at = summarizeAgencyPublisherDiamonds([{ recipientId: "publisher-at", diamondReward: 10_000n }]);
    assert.equal(below.activePublishers, 0);
    assert.equal(at.activePublishers, 1);
  });
  await t.test("rejects duplicate publisher rows and negative totals", () => {
    assert.throws(() => summarizeAgencyPublisherDiamonds([
      { recipientId: "publisher-a", diamondReward: 1n },
      { recipientId: "publisher-a", diamondReward: 2n }
    ]), /INVALID_AGENCY_PUBLISHER_TOTALS/);
    assert.throws(() => summarizeAgencyPublisherDiamonds([
      { recipientId: "publisher-a", diamondReward: -1n }
    ]), /INVALID_AGENCY_PUBLISHER_TOTALS/);
  });
  await t.test("evaluates P3 tiers by highest qualifying threshold, not declaration order", () => {
    const policy = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p3Tiers: [
      { minActivePublishers: 37, ratePercent: 1 },
      { minActivePublishers: 38, ratePercent: 2 }
    ] };
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 38, policy }).p3RatePercent, 2);
  });
  await t.test("rejects a P2 tier below the configured base rate", () => {
    const policy = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2BaseRatePercent: 3,
      p2Tiers: [{ minDiamonds: 100n, ratePercent: 2 }] };
    assert.throws(() => validateAgencyIncentivePolicy(policy), /INVALID_AGENCY_INCENTIVE_POLICY/);
  });
  await t.test("accepts P3 tiers in any declaration order and chooses the highest", () => {
    const policy = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p3Tiers: [
      { minActivePublishers: 38, ratePercent: 2 },
      { minActivePublishers: 37, ratePercent: 1 }
    ] };
    assert.equal(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 38, policy }).p3RatePercent, 2);
  });
  await t.test("rejects decreasing rates and combined rates above one hundred", () => {
    const decreasing = {
      ...DEFAULT_AGENCY_INCENTIVE_POLICY,
      p2Tiers: [
        { minDiamonds: 9_850_000n, ratePercent: 4 },
        { minDiamonds: 10_070_000n, ratePercent: 3 }
      ]
    };
    assert.throws(() => validateAgencyIncentivePolicy(decreasing), /INVALID_AGENCY_INCENTIVE_POLICY/);
    const overCap = {
      ...DEFAULT_AGENCY_INCENTIVE_POLICY,
      p2BaseRatePercent: 90,
      p3Tiers: [{ minActivePublishers: 1, ratePercent: 20 }]
    };
    assert.throws(() => validateAgencyIncentivePolicy(overCap), /INVALID_AGENCY_INCENTIVE_POLICY/);
  });
  await t.test("rejects fractional or negative incentive rates", () => {
    const fractional = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2BaseRatePercent: 2.5 };
    const negative = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p3Tiers: [{ minActivePublishers: 1, ratePercent: -1 }] };
    assert.throws(() => validateAgencyIncentivePolicy(fractional), /INVALID_AGENCY_INCENTIVE_POLICY/);
    assert.throws(() => validateAgencyIncentivePolicy(negative), /INVALID_AGENCY_INCENTIVE_POLICY/);
  });
  await t.test("rejects invalid P3 thresholds and negative P2 thresholds", () => {
    const badP3 = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p3Tiers: [{ minActivePublishers: 0, ratePercent: 1 }] };
    const badP2 = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2Tiers: [{ minDiamonds: -1n, ratePercent: 2 }] };
    assert.throws(() => validateAgencyIncentivePolicy(badP3), /INVALID_AGENCY_INCENTIVE_POLICY/);
    assert.throws(() => validateAgencyIncentivePolicy(badP2), /INVALID_AGENCY_INCENTIVE_POLICY/);
  });
  await t.test("rejects malformed policy objects and null tier entries", () => {
    assert.throws(() => validateAgencyIncentivePolicy({ ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2Tiers: [null as never] }), /INVALID_AGENCY_INCENTIVE_POLICY/);
    assert.throws(() => validateAgencyIncentivePolicy({ ...DEFAULT_AGENCY_INCENTIVE_POLICY, p3Tiers: [null as never] }), /INVALID_AGENCY_INCENTIVE_POLICY/);
    assert.throws(() => validateAgencyIncentivePolicy({ ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2BaseMinDiamonds: 1 as never }), /INVALID_AGENCY_INCENTIVE_POLICY/);
  });
  await t.test("returns exact P2 and P3 target boundaries", () => {
    const atP2Tier = calculateAgencyIncentives({ eligibleDiamonds: 10_070_000n, activePublishers: 38 });
    assert.equal(atP2Tier.p2RatePercent, 4);
    assert.equal(atP2Tier.p3RatePercent, 2);
    assert.equal(atP2Tier.totalRatePercent, 6);
    assert.equal(atP2Tier.p2NextTargetDiamonds, null);
    assert.equal(atP2Tier.p3NextTarget, null);
  });
  await t.test("handles February leap-year and year rollover boundaries", () => {
    const february = getIstanbulMonthWindow(new Date("2028-02-14T12:00:00.000Z"));
    assert.equal(february.startsAt.toISOString(), "2028-01-31T21:00:00.000Z");
    assert.equal(february.endsAt.toISOString(), "2028-02-29T21:00:00.000Z");
    const january = getIstanbulMonthWindow(new Date("2027-01-02T12:00:00.000Z"));
    assert.equal(january.startsAt.toISOString(), "2026-12-31T21:00:00.000Z");
    assert.equal(january.endsAt.toISOString(), "2027-01-31T21:00:00.000Z");
  });
  await t.test("resolves closed-period keys to Istanbul boundaries", () => {
    const window = getIstanbulMonthWindowForPeriod("2026-12");
    assert.equal(window.startsAt.toISOString(), "2026-11-30T21:00:00.000Z");
    assert.equal(window.endsAt.toISOString(), "2026-12-31T21:00:00.000Z");
  });
  await t.test("resolves leap-year February settlement boundaries", () => {
    const window = getIstanbulMonthWindowForPeriod("2028-02");
    assert.equal(window.startsAt.toISOString(), "2028-01-31T21:00:00.000Z");
    assert.equal(window.endsAt.toISOString(), "2028-02-29T21:00:00.000Z");
  });
  await t.test("resolves January settlement across the prior year", () => {
    const window = getIstanbulMonthWindowForPeriod("2027-01");
    assert.equal(window.startsAt.toISOString(), "2026-12-31T21:00:00.000Z");
    assert.equal(window.endsAt.toISOString(), "2027-01-31T21:00:00.000Z");
  });
  await t.test("rejects invalid hierarchy settlement period keys", () => {
    for (const key of ["2026-00", "2026-13", "2026-1", "1999-12", "2026-12-extra"]) {
      assert.throws(() => getIstanbulMonthWindowForPeriod(key), /INVALID_PERIOD_KEY/);
    }
  });
  await t.test("marks Istanbul period closed only after its local month end", () => {
    assert.equal(isIstanbulPeriodClosed("2026-11", new Date("2026-12-01T00:00:00.000Z")), true);
    assert.equal(isIstanbulPeriodClosed("2026-12", new Date("2026-12-31T20:59:59.999Z")), false);
    assert.equal(isIstanbulPeriodClosed("2026-12", new Date("2026-12-31T21:00:00.000Z")), true);
  });
  await t.test("rejects invalid date while checking period closure", () => {
    assert.throws(() => isIstanbulPeriodClosed("2026-11", new Date("invalid")), /INVALID_DATE/);
  });
  await t.test("calculates basis-point commissions with integer rounding", () => {
    assert.equal(calculateBasisPointCommission(1_000_001n, 600), 60_000n);
    assert.equal(calculateBasisPointCommission(999n, 199), 19n);
    assert.equal(calculateBasisPointCommission(500n, 0), 0n);
    assert.equal(calculateBasisPointCommission(500n, 10_000), 500n);
  });
  await t.test("rejects invalid basis-point commission inputs", () => {
    assert.throws(() => calculateBasisPointCommission(-1n, 600), /INVALID_HIERARCHY_COMMISSION_INPUT/);
    assert.throws(() => calculateBasisPointCommission(100n, 10_001), /INVALID_HIERARCHY_COMMISSION_INPUT/);
    assert.throws(() => calculateBasisPointCommission(100n, 6.5), /INVALID_HIERARCHY_COMMISSION_INPUT/);
    assert.throws(() => calculateBasisPointCommission(100n, Number.NaN), /INVALID_HIERARCHY_COMMISSION_INPUT/);
    assert.throws(() => calculateBasisPointCommission(100n, Number.POSITIVE_INFINITY), /INVALID_HIERARCHY_COMMISSION_INPUT/);
    assert.throws(() => calculateBasisPointCommission(100n, Number.MAX_SAFE_INTEGER + 1), /INVALID_HIERARCHY_COMMISSION_INPUT/);
    assert.throws(() => calculateBasisPointCommission(null as unknown as bigint, 600), /INVALID_HIERARCHY_COMMISSION_INPUT/);
  });
  await t.test("uses Istanbul calendar month boundaries", () => {
    const window = getIstanbulMonthWindow(new Date("2026-12-26T12:00:00.000Z"));
    assert.equal(window.startsAt.toISOString(), "2026-11-30T21:00:00.000Z");
    assert.equal(window.endsAt.toISOString(), "2026-12-31T21:00:00.000Z");
  });
  await t.test("rejects invalid dates", () => {
    assert.throws(() => getIstanbulMonthWindow(new Date("invalid")), /INVALID_DATE/);
  });

  await t.test("uses Monday-to-Monday Istanbul-local weekly boundaries", () => {
    const monday = getIstanbulWeekWindow(new Date("2027-01-04T00:30:00.000Z"));
    assert.equal(monday.startsAt.toISOString(), "2027-01-03T21:00:00.000Z");
    assert.equal(monday.endsAt.toISOString(), "2027-01-10T21:00:00.000Z");
    const sundayLate = getIstanbulWeekWindow(new Date("2027-01-10T20:59:59.999Z"));
    assert.equal(sundayLate.startsAt.toISOString(), "2027-01-03T21:00:00.000Z");
    assert.equal(sundayLate.endsAt.toISOString(), "2027-01-10T21:00:00.000Z");
    const nextWeek = getIstanbulWeekWindow(new Date("2027-01-10T21:00:00.000Z"));
    assert.equal(nextWeek.startsAt.toISOString(), "2027-01-10T21:00:00.000Z");
    assert.equal(nextWeek.endsAt.toISOString(), "2027-01-17T21:00:00.000Z");
  });
  await t.test("rejects invalid dates for Istanbul weekly windows", () => {
    assert.throws(() => getIstanbulWeekWindow(new Date("invalid")), /INVALID_DATE/);
  });

});