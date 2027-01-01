export type RoomMemberRole = "HOST" | "MODERATOR" | "SPEAKER" | "LISTENER";

export type RoomRosterRole = "HOST" | "MODERATOR" | "SPEAKER" | "LISTENER";
export type RoomTokenRole = "HOST" | "SPEAKER" | "LISTENER";

/** Persisted role and seat assignment jointly determine audio publishing. */
export function canPublishRoomAudio(role: string, seatIndex: number | null): boolean {
  return role === "HOST" || seatIndex !== null;
}

/** Moderator identity is preserved in the roster even while seated. */
export function toRoomRosterRole(role: string, seatIndex: number | null): RoomRosterRole {
  if (role === "HOST") return "HOST";
  if (role === "MODERATOR") return "MODERATOR";
  return seatIndex !== null ? "SPEAKER" : "LISTENER";
}

/** Token response exposes the effective audio role, not moderation privileges. */
export function toRoomTokenRole(role: string, seatIndex: number | null): RoomTokenRole {
  if (role === "HOST") return "HOST";
  return canPublishRoomAudio(role, seatIndex) ? "SPEAKER" : "LISTENER";
}

/** Seat transitions preserve the member's persisted authority role. */
export function roomSeatPromotionPatch(role: string, seatIndex: number) {
  return { role, seatIndex };
}

export function roomSeatDemotionPatch(role: string) {
  return { role, seatIndex: null };
}

/** Muted members never receive audio publishing permission, even while seated. */
export function canMemberPublishAudio(role: string, seatIndex: number | null, isMuted: boolean): boolean {
  return !isMuted && canPublishRoomAudio(role, seatIndex);
}

/** Room moderators cannot moderate the host, peers, or themselves. */
export function canModerateTarget(input: {
  actorId: string;
  actorRole: string | null;
  hostId: string;
  targetId: string;
  targetRole: string;
}): boolean {
  if (input.actorId === input.targetId || input.targetId === input.hostId || input.targetRole === "HOST") return false;
  if (input.actorId === input.hostId) return true;
  return input.actorRole === "MODERATOR" && input.targetRole !== "MODERATOR";
}

/** Moderator revocation preserves the current microphone-seat entitlement. */
export function roleAfterModeratorRevocation(seatIndex: number | null): "SPEAKER" | "LISTENER" {
  return seatIndex !== null ? "SPEAKER" : "LISTENER";
}


/** Both privacy switches must produce the same room-scoped opaque identity. */
export function shouldUseHiddenRoomIdentity(
  hiddenRoomIdentity: boolean | null | undefined,
  anonymousEverywhere: boolean | null | undefined
): boolean {
  return hiddenRoomIdentity === true || anonymousEverywhere === true;
}


/** Invisible room entry hides a member from ordinary peer rosters, never from self/host/moderators. */
export function canSeeRoomMember(input: {
  viewerId: string;
  viewerRole: string | null;
  hostId: string;
  memberId: string;
  invisibleRoomEntry: boolean | null | undefined;
}): boolean {
  if (input.viewerId === input.memberId) return true;
  if (input.viewerId === input.hostId || input.viewerRole === "MODERATOR") return true;
  return input.invisibleRoomEntry !== true;
}
