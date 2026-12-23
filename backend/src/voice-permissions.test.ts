import test from "node:test";
import assert from "node:assert/strict";
import { canPublishRoomAudio, toRoomRosterRole, toRoomTokenRole } from "./voice-permissions.js";

test("host can publish without a numbered seat", () => {
  assert.equal(canPublishRoomAudio("HOST", 0), true);
  assert.equal(toRoomTokenRole("HOST", 0), "HOST");
  assert.equal(toRoomRosterRole("HOST", 0), "HOST");
});

test("listener cannot publish without a seat", () => {
  assert.equal(canPublishRoomAudio("LISTENER", null), false);
  assert.equal(toRoomTokenRole("LISTENER", null), "LISTENER");
  assert.equal(toRoomRosterRole("LISTENER", null), "LISTENER");
});

test("listener promoted to a seat can publish as speaker", () => {
  assert.equal(canPublishRoomAudio("LISTENER", 2), true);
  assert.equal(toRoomTokenRole("LISTENER", 2), "SPEAKER");
  assert.equal(toRoomRosterRole("LISTENER", 2), "SPEAKER");
});

test("moderator without a seat retains moderation identity but cannot publish", () => {
  assert.equal(canPublishRoomAudio("MODERATOR", null), false);
  assert.equal(toRoomTokenRole("MODERATOR", null), "LISTENER");
  assert.equal(toRoomRosterRole("MODERATOR", null), "MODERATOR");
});

test("moderator with a seat can publish and remains moderator in roster", () => {
  assert.equal(canPublishRoomAudio("MODERATOR", 3), true);
  assert.equal(toRoomTokenRole("MODERATOR", 3), "SPEAKER");
  assert.equal(toRoomRosterRole("MODERATOR", 3), "MODERATOR");
});

test("speaker with seat is allowed to publish", () => {
  assert.equal(canPublishRoomAudio("SPEAKER", 4), true);
  assert.equal(toRoomTokenRole("SPEAKER", 4), "SPEAKER");
});

test("speaker without seat cannot publish", () => {
  assert.equal(canPublishRoomAudio("SPEAKER", null), false);
  assert.equal(toRoomTokenRole("SPEAKER", null), "LISTENER");
});

test("seat index zero is non-null and therefore publish-capable", () => {
  assert.equal(canPublishRoomAudio("LISTENER", 0), true);
});

import { roomSeatDemotionPatch, roomSeatPromotionPatch } from "./voice-permissions.js";

test("promoting a moderator adds a seat without removing moderator role", () => {
  assert.deepEqual(roomSeatPromotionPatch("MODERATOR", 5), {
    role: "MODERATOR",
    seatIndex: 5
  });
});

test("demoting a moderator removes only the seat", () => {
  assert.deepEqual(roomSeatDemotionPatch("MODERATOR"), {
    role: "MODERATOR",
    seatIndex: null
  });
});

test("promoting a listener preserves listener role and assigns seat", () => {
  assert.deepEqual(roomSeatPromotionPatch("LISTENER", 2), {
    role: "LISTENER",
    seatIndex: 2
  });
});

test("demoting a speaker preserves speaker role in the stored record", () => {
  assert.deepEqual(roomSeatDemotionPatch("SPEAKER"), {
    role: "SPEAKER",
    seatIndex: null
  });
});
