ALTER TABLE "VoiceRoomMember"
ADD COLUMN "isMuted" BOOLEAN NOT NULL DEFAULT false;

CREATE TABLE "VoiceRoomModerationAction" (
  "id" UUID NOT NULL,
  "roomId" UUID NOT NULL,
  "actorUserId" UUID NOT NULL,
  "targetUserId" UUID NOT NULL,
  "action" VARCHAR(16) NOT NULL,
  "reason" VARCHAR(240) NOT NULL DEFAULT '',
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "expiresAt" TIMESTAMP(3),
  "revokedAt" TIMESTAMP(3),
  CONSTRAINT "VoiceRoomModerationAction_pkey" PRIMARY KEY ("id")
);

CREATE INDEX "VoiceRoomModerationAction_roomId_createdAt_idx"
ON "VoiceRoomModerationAction"("roomId", "createdAt");

CREATE INDEX "VoiceRoomModerationAction_roomId_targetUserId_action_revokedAt_expiresAt_idx"
ON "VoiceRoomModerationAction"("roomId", "targetUserId", "action", "revokedAt", "expiresAt");
