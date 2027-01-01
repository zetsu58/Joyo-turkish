import test from "node:test";
import assert from "node:assert/strict";
import { canPublishRoomAudio, shouldUseHiddenRoomIdentity, toRoomRosterRole, toRoomTokenRole } from "./voice-permissions.js";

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

import { canMemberPublishAudio, canModerateTarget } from "./voice-permissions.js";

test("muted seated speaker cannot publish", () => {
  assert.equal(canMemberPublishAudio("SPEAKER", 2, true), false);
});

test("unmuted seated moderator can publish", () => {
  assert.equal(canMemberPublishAudio("MODERATOR", 3, false), true);
});

test("unmuted listener without seat cannot publish", () => {
  assert.equal(canMemberPublishAudio("LISTENER", null, false), false);
});

test("moderator cannot moderate host, another moderator or self", () => {
  const base = { actorId: "moderator-1", actorRole: "MODERATOR", hostId: "host", targetId: "user", targetRole: "LISTENER" };
  assert.equal(canModerateTarget({ ...base, targetId: "host", targetRole: "HOST" }), false);
  assert.equal(canModerateTarget({ ...base, targetId: "moderator-2", targetRole: "MODERATOR" }), false);
  assert.equal(canModerateTarget({ ...base, targetId: "moderator-1" }), false);
});

test("host can moderate members but cannot target self", () => {
  const base = { actorId: "host", actorRole: "HOST", hostId: "host", targetId: "member", targetRole: "MODERATOR" };
  assert.equal(canModerateTarget(base), true);
  assert.equal(canModerateTarget({ ...base, targetId: "host", targetRole: "HOST" }), false);
});

import { roleAfterModeratorRevocation } from "./voice-permissions.js";

test("revoking moderator role preserves an occupied microphone seat", () => {
  assert.equal(roleAfterModeratorRevocation(4), "SPEAKER");
});

test("revoking moderator role without a seat returns listener role", () => {
  assert.equal(roleAfterModeratorRevocation(null), "LISTENER");
});


// Authorization matrix: room moderators may act on ordinary members but
// cannot target themselves, the host, or another moderator.
const moderationCases = [
  ["moderator -> listener", "mod", "MODERATOR", "host", "listener", "LISTENER", true],
  ["moderator -> speaker", "mod", "MODERATOR", "host", "speaker", "SPEAKER", true],
  ["moderator -> host", "mod", "MODERATOR", "host", "host", "HOST", false],
  ["moderator -> moderator", "mod", "MODERATOR", "host", "mod-2", "MODERATOR", false],
  ["moderator -> self", "mod", "MODERATOR", "host", "mod", "MODERATOR", false],
  ["host -> listener", "host", "HOST", "host", "listener", "LISTENER", true],
  ["host -> speaker", "host", "HOST", "host", "speaker", "SPEAKER", true],
  ["host -> moderator", "host", "HOST", "host", "mod", "MODERATOR", true],
  ["host -> self", "host", "HOST", "host", "host", "HOST", false],
  ["listener -> listener", "listener", "LISTENER", "host", "other", "LISTENER", false],
  ["speaker -> listener", "speaker", "SPEAKER", "host", "other", "LISTENER", false],
  ["null role -> listener", "guest", null, "host", "other", "LISTENER", false],
  ["unknown role -> listener", "guest", "UNKNOWN", "host", "other", "LISTENER", false],
  ["moderator -> unknown role", "mod", "MODERATOR", "host", "other", "UNKNOWN", true],
  ["moderator -> host-role target", "mod", "MODERATOR", "host", "other", "HOST", false],
  ["non-host moderator cannot target host ID", "mod", "MODERATOR", "host", "host", "LISTENER", false],
  ["host can target former moderator", "host", "HOST", "host", "former-mod", "LISTENER", true],
  ["different moderator cannot target actor alias", "mod", "MODERATOR", "host", "mod", "LISTENER", false],
  ["moderator cannot target host despite listener target role", "mod", "MODERATOR", "host", "host", "LISTENER", false],
  ["host cannot target account with HOST role", "host", "HOST", "host", "other", "HOST", false]
] as const;

for (const [label, actorId, actorRole, hostId, targetId, targetRole, expected] of moderationCases) {
  test("moderation policy: " + label, () => {
    assert.equal(canModerateTarget({ actorId, actorRole, hostId, targetId, targetRole }), expected);
  });
}


test("hidden room identity is enabled by the room-only privacy switch", () => {
  assert.equal(shouldUseHiddenRoomIdentity(true, false), true);
});

test("hidden room identity is enabled by account-wide anonymity", () => {
  assert.equal(shouldUseHiddenRoomIdentity(false, true), true);
});

test("either privacy switch disabled keeps the public identity", () => {
  assert.equal(shouldUseHiddenRoomIdentity(false, false), false);
});

test("missing legacy privacy values default to public identity", () => {
  assert.equal(shouldUseHiddenRoomIdentity(undefined, undefined), false);
});


import { canSeeRoomMember } from "./voice-permissions.js";

test("invisible room entry hides a member from ordinary peers", () => {
  assert.equal(canSeeRoomMember({ viewerId: "peer", viewerRole: "LISTENER", hostId: "host", memberId: "hidden", invisibleRoomEntry: true }), false);
});

test("invisible room entry does not hide a member from self, host, or moderator", () => {
  assert.equal(canSeeRoomMember({ viewerId: "hidden", viewerRole: "LISTENER", hostId: "host", memberId: "hidden", invisibleRoomEntry: true }), true);
  assert.equal(canSeeRoomMember({ viewerId: "host", viewerRole: "HOST", hostId: "host", memberId: "hidden", invisibleRoomEntry: true }), true);
  assert.equal(canSeeRoomMember({ viewerId: "mod", viewerRole: "MODERATOR", hostId: "host", memberId: "hidden", invisibleRoomEntry: true }), true);
});

test("visible entry remains visible to ordinary peers", () => {
  assert.equal(canSeeRoomMember({ viewerId: "peer", viewerRole: "LISTENER", hostId: "host", memberId: "public", invisibleRoomEntry: false }), true);
});
