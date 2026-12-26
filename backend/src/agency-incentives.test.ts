import { describe, expect, it } from "vitest";
import {
  ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS,
  AGENCY_INCENTIVE_POLICY_VERSION,
  calculateAgencyIncentives,
  DEFAULT_AGENCY_INCENTIVE_POLICY,
  getIstanbulMonthWindow
} from "./agency-incentives.js";

describe("monthly agency incentives", () => {
  it("exposes a versioned provisional policy and active-publisher threshold", () => {
    expect(ACTIVE_PUBLISHER_MIN_MONTHLY_DIAMONDS).toBe(10_000n);
    expect(AGENCY_INCENTIVE_POLICY_VERSION).toContain("provisional");
  });

  it("keeps P2 and P3 rates independent and adds them", () => {
    const result = calculateAgencyIncentives({ eligibleDiamonds: 10_070_000n, activePublishers: 38 });
    expect(result.p2RatePercent).toBe(4);
    expect(result.p3RatePercent).toBe(2);
    expect(result.totalRatePercent).toBe(6);
    expect(result.estimatedRewardDiamonds).toBe(604_200n);
  });

  it("applies the P2 three-percent threshold inclusively", () => {
    expect(calculateAgencyIncentives({ eligibleDiamonds: 9_850_000n, activePublishers: 0 }).p2RatePercent).toBe(3);
  });

  it("does not award P3 below 37 active publishers", () => {
    expect(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 36 }).p3RatePercent).toBe(0);
  });

  it("awards P3 one percent at 37 and two percent at 38", () => {
    expect(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 37 }).p3RatePercent).toBe(1);
    expect(calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 38 }).p3RatePercent).toBe(2);
  });

  it("returns the next P2 and P3 targets without skipping tiers", () => {
    const result = calculateAgencyIncentives({ eligibleDiamonds: 9_850_000n, activePublishers: 37 });
    expect(result.p2NextTargetDiamonds?.minDiamonds).toBe(10_070_000n);
    expect(result.p2NextTargetDiamonds?.ratePercent).toBe(4);
    expect(result.p3NextTarget?.minActivePublishers).toBe(38);
  });

  it("does not overflow bigint payout calculation for large diamond volumes", () => {
    const total = 9_000_000_000_000_000_000n;
    const result = calculateAgencyIncentives({ eligibleDiamonds: total, activePublishers: 38 });
    expect(result.estimatedRewardDiamonds).toBe(total * 6n / 100n);
  });

  it("uses bigint arithmetic and rounds fractional diamonds down", () => {
    expect(calculateAgencyIncentives({ eligibleDiamonds: 101n, activePublishers: 37 }).estimatedRewardDiamonds).toBe(3n);
  });

  it("keeps the provisional two-percent base below the first published tier", () => {
    expect(calculateAgencyIncentives({ eligibleDiamonds: 9_849_999n, activePublishers: 0 }).p2RatePercent).toBe(2);
  });

  it("returns no P3 tier when publisher count is below the first threshold", () => {
    const result = calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: 0 });
    expect(result.p3RatePercent).toBe(0);
    expect(result.p3NextTarget?.minActivePublishers).toBe(37);
  });

  it("supports an explicitly configured P2 base threshold", () => {
    const policy = { ...DEFAULT_AGENCY_INCENTIVE_POLICY, p2BaseMinDiamonds: 1_000n };
    expect(calculateAgencyIncentives({ eligibleDiamonds: 999n, activePublishers: 0, policy }).p2RatePercent).toBe(0);
    expect(calculateAgencyIncentives({ eligibleDiamonds: 1_000n, activePublishers: 0, policy }).p2RatePercent).toBe(2);
  });

  it("rejects negative and unsafe inputs", () => {
    expect(() => calculateAgencyIncentives({ eligibleDiamonds: -1n, activePublishers: 0 })).toThrow("INVALID_AGENCY_INCENTIVE_INPUT");
    expect(() => calculateAgencyIncentives({ eligibleDiamonds: 0n, activePublishers: Number.MAX_SAFE_INTEGER + 1 })).toThrow("INVALID_AGENCY_INCENTIVE_INPUT");
  });

  it("uses Istanbul local calendar boundaries", () => {
    const window = getIstanbulMonthWindow(new Date("2026-12-26T12:00:00.000Z"));
    expect(window.startsAt.toISOString()).toBe("2026-11-30T21:00:00.000Z");
    expect(window.endsAt.toISOString()).toBe("2026-12-31T21:00:00.000Z");
  });

  it("rejects invalid dates", () => {
    expect(() => getIstanbulMonthWindow(new Date("invalid"))).toThrow("INVALID_DATE");
  });
});
