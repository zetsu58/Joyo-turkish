import test from "node:test";
import assert from "node:assert/strict";
import { splitMicSessionByUtcWeek } from "./publisher-quota.js";

test("mic session wholly inside a UTC week creates one segment", () => {
  const result = splitMicSessionByUtcWeek(
    new Date("2026-12-22T10:00:00.000Z"),
    new Date("2026-12-22T10:02:00.000Z")
  );
  assert.equal(result.length, 1);
  assert.equal(result[0].seconds, 120);
  assert.equal(result[0].weekStartsAt.toISOString(), "2026-12-21T00:00:00.000Z");
});

test("mic session crossing Monday midnight is split into two weeks", () => {
  const result = splitMicSessionByUtcWeek(
    new Date("2026-12-27T23:59:30.000Z"),
    new Date("2026-12-28T00:00:45.000Z")
  );
  assert.equal(result.length, 2);
  assert.deepEqual(result.map(item => item.seconds), [30, 45]);
  assert.equal(result[0].weekStartsAt.toISOString(), "2026-12-21T00:00:00.000Z");
  assert.equal(result[1].weekStartsAt.toISOString(), "2026-12-28T00:00:00.000Z");
});

test("mic session rejects reversed and invalid dates", () => {
  assert.throws(() => splitMicSessionByUtcWeek(
    new Date("2026-12-22T10:00:00.000Z"),
    new Date("2026-12-22T09:00:00.000Z")
  ), /INVALID_MIC_SESSION/);
  assert.throws(() => splitMicSessionByUtcWeek(new Date("invalid"), new Date()), /INVALID_MIC_SESSION/);
});

test("zero duration mic session produces no quota increments", () => {
  const time = new Date("2026-12-22T10:00:00.000Z");
  assert.deepEqual(splitMicSessionByUtcWeek(time, time), []);
});

test("session spanning multiple UTC weeks preserves total whole seconds", () => {
  const start = new Date("2026-12-20T23:59:59.000Z");
  const end = new Date("2027-01-05T00:00:01.000Z");
  const result = splitMicSessionByUtcWeek(start, end);
  assert.equal(result.reduce((sum, segment) => sum + segment.seconds, 0),
    Math.floor((end.getTime() - start.getTime()) / 1000));
  assert.equal(result.length, 4);
});

test("fractional seconds at a UTC week boundary are not lost", () => {
  const result = splitMicSessionByUtcWeek(
    new Date("2026-12-27T23:59:59.500Z"),
    new Date("2026-12-28T00:00:00.500Z")
  );
  assert.deepEqual(result.map(item => item.seconds), [0, 1]);
  assert.equal(result.reduce((sum, item) => sum + item.seconds, 0), 1);
});
