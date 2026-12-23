import test from "node:test";
import assert from "node:assert/strict";
import { ageBirthDateBounds, calculateAge, canonicalMatchPair } from "./discovery-utils.js";

test("match pair is canonical regardless of swipe direction", () => {
  assert.deepEqual(canonicalMatchPair("b", "a"), ["a", "b"]);
  assert.deepEqual(canonicalMatchPair("a", "b"), ["a", "b"]);
});

test("age calculation respects UTC birthday boundary", () => {
  assert.equal(calculateAge(new Date("2000-12-24T00:00:00.000Z"), new Date("2026-12-23T12:00:00.000Z")), 25);
  assert.equal(calculateAge(new Date("2000-12-23T00:00:00.000Z"), new Date("2026-12-23T00:00:00.000Z")), 26);
});

test("age bounds include exact birthdays for minimum and maximum age", () => {
  const bounds = ageBirthDateBounds(21, 30, new Date("2026-12-23T00:00:00.000Z"));
  assert.equal(bounds.lte?.toISOString(), "2005-12-23T00:00:00.000Z");
  assert.equal(bounds.gt?.toISOString(), "1995-12-23T00:00:00.000Z");
});

test("maximum age cutoff is strict on the birthday that increments age", () => {
  const bounds = ageBirthDateBounds(undefined, 30, new Date("2026-12-23T00:00:00.000Z"));
  assert.equal(bounds.gt?.toISOString(), "1995-12-23T00:00:00.000Z");
});

test("18-year-old minimum is represented by the exact UTC birthday cutoff", () => {
  assert.equal(ageBirthDateBounds(18, undefined, new Date("2026-12-23T00:00:00.000Z")).lte?.toISOString(), "2008-12-23T00:00:00.000Z");
});

test("age bounds support either side independently", () => {
  assert.deepEqual(ageBirthDateBounds(18, undefined, new Date("2026-12-23T00:00:00.000Z")), { lte: new Date("2008-12-23T00:00:00.000Z") });
  assert.deepEqual(ageBirthDateBounds(undefined, 35, new Date("2026-12-23T00:00:00.000Z")), { gt: new Date("1990-12-23T00:00:00.000Z") });
});
