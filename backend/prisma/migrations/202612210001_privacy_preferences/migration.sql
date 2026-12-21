-- Persist JOYO privacy preferences. Existing accounts receive conservative defaults.
ALTER TABLE "Profile"
  ADD COLUMN "anonymousEverywhere" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "anonymousLeaderboard" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "invisibleRoomEntry" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "hideWinnerNotifications" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "protectProfile" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "hideAge" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "messageCloudSyncEnabled" BOOLEAN NOT NULL DEFAULT true,
  ADD COLUMN "hideCharmLevel" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "hidePublisherBadge" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "hideProfileViewHistory" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "disableGreeting" BOOLEAN NOT NULL DEFAULT false;
