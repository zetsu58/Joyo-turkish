import test from "node:test";
import assert from "node:assert/strict";
import { addMicSessionSeconds, calculateMicSessionSeconds, calculateQuotaProgress, getUtcWeekWindow } from "./publisher-quota.js";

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

test("UTC week remains correct across month and year boundaries", () => {
  const result = getUtcWeekWindow(new Date("2027-01-01T12:00:00.000Z"));
  assert.equal(result.startsAt.toISOString(), "2026-12-28T00:00:00.000Z");
  assert.equal(result.endsAt.toISOString(), "2027-01-04T00:00:00.000Z");
});

test("UTC week calculation is independent of the input time of day", () => {
  const early = getUtcWeekWindow(new Date("2026-12-22T00:00:01.000Z"));
  const late = getUtcWeekWindow(new Date("2026-12-22T23:59:59.999Z"));
  assert.equal(early.startsAt.getTime(), late.startsAt.getTime());
  assert.equal(early.endsAt.getTime(), late.endsAt.getTime());
});

test("mic session seconds are floored to completed seconds", () => {
  assert.equal(calculateMicSessionSeconds(
    new Date("2026-12-23T10:00:00.000Z"),
    new Date("2026-12-23T10:01:01.999Z")
  ), 61);
});

test("zero-length mic session contributes zero seconds", () => {
  const time = new Date("2026-12-23T10:00:00.000Z");
  assert.equal(calculateMicSessionSeconds(time, time), 0);
});

test("mic session rejects reversed and invalid timestamps", () => {
  assert.throws(() => calculateMicSessionSeconds(
    new Date("2026-12-23T10:01:00.000Z"),
    new Date("2026-12-23T10:00:00.000Z")
  ), /INVALID_MIC_SESSION/);
  assert.throws(() => calculateMicSessionSeconds(new Date("invalid"), new Date()), /INVALID_MIC_SESSION/);
});

test("mic time accumulation rejects negative and unsafe totals", () => {
  assert.equal(addMicSessionSeconds(60, 30), 90);
  assert.throws(() => addMicSessionSeconds(-1, 30), /INVALID_MIC_TIME_TOTAL/);
  assert.throws(() => addMicSessionSeconds(Number.MAX_SAFE_INTEGER, 1), /INVALID_MIC_TIME_TOTAL/);
});

test("quota rejects microphone minute thresholds that overflow seconds", () => {
  assert.throws(() => calculateQuotaProgress({
    diamonds: 500n, micSeconds: 0, targetDiamonds: 500n,
    targetMicMinutes: Number.MAX_SAFE_INTEGER
  }), /INVALID_QUOTA_PROGRESS/);
});
