import test from "node:test";
import assert from "node:assert/strict";
import { calculateQuotaProgress, getUtcWeekWindow } from "./publisher-quota.js";

test("UTC week starts Monday and ends the following Monday", () => {
  const result = getUtcWeekWindow(new Date("2026-12-23T18:45:00.000Z"));
  assert.equal(result.startsAt.toISOString(), "2026-12-21T00:00:00.000Z");
  assert.equal(result.endsAt.toISOString(), "2026-12-28T00:00:00.000Z");
});

test("Sunday belongs to the week that began on Monday", () => {
  const result = getUtcWeekWindow(new Date("2026-12-27T23:59:59.000Z"));
  assert.equal(result.startsAt.toISOString(), "2026-12-21T00:00:00.000Z");
});

test("quota requires both diamond and microphone thresholds", () => {
  const result = calculateQuotaProgress({
    diamonds: 500n, micSeconds: 7199, targetDiamonds: 500n, targetMicMinutes: 120
  });
  assert.equal(result.diamondsMet, true);
  assert.equal(result.micTimeMet, false);
  assert.equal(result.eligible, false);
  assert.equal(result.micSecondsRemaining, 1);
});

test("quota eligibility is inclusive at exact thresholds", () => {
  const result = calculateQuotaProgress({
    diamonds: 500n, micSeconds: 7200, targetDiamonds: 500n, targetMicMinutes: 120
  });
  assert.equal(result.eligible, true);
  assert.equal(result.diamondsRemaining, 0n);
  assert.equal(result.micSecondsRemaining, 0);
});

test("zero-minute plans still require the diamond target", () => {
  const result = calculateQuotaProgress({
    diamonds: 499n, micSeconds: 0, targetDiamonds: 500n, targetMicMinutes: 0
  });
  assert.equal(result.micTimeMet, true);
  assert.equal(result.eligible, false);
});

test("invalid negative and unsafe values are rejected", () => {
  assert.throws(() => calculateQuotaProgress({
    diamonds: -1n, micSeconds: 0, targetDiamonds: 500n, targetMicMinutes: 0
  }), /INVALID_QUOTA_PROGRESS/);
  assert.throws(() => calculateQuotaProgress({
    diamonds: 1n, micSeconds: Number.MAX_SAFE_INTEGER + 1, targetDiamonds: 500n, targetMicMinutes: 0
  }), /INVALID_QUOTA_PROGRESS/);
  assert.throws(() => getUtcWeekWindow(new Date("invalid")), /INVALID_DATE/);
});
