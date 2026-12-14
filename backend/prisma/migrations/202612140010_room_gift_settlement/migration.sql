-- Server-authoritative room gift history and idempotency.
CREATE TABLE "RoomGift" (
  "id" UUID NOT NULL,
  "roomId" UUID NOT NULL,
  "senderId" UUID NOT NULL,
  "recipientId" UUID NOT NULL,
  "giftType" VARCHAR(32) NOT NULL,
  "coinCost" BIGINT NOT NULL,
  "diamondReward" BIGINT NOT NULL,
  "idempotencyKey" VARCHAR(128) NOT NULL,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "RoomGift_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "RoomGift_idempotencyKey_key" ON "RoomGift"("idempotencyKey");
CREATE INDEX "RoomGift_roomId_createdAt_idx" ON "RoomGift"("roomId", "createdAt");
CREATE INDEX "RoomGift_recipientId_createdAt_idx" ON "RoomGift"("recipientId", "createdAt");
CREATE INDEX "RoomGift_senderId_createdAt_idx" ON "RoomGift"("senderId", "createdAt");
ALTER TABLE "RoomGift" ADD CONSTRAINT "RoomGift_roomId_fkey" FOREIGN KEY ("roomId") REFERENCES "VoiceRoom"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "RoomGift" ADD CONSTRAINT "RoomGift_senderId_fkey" FOREIGN KEY ("senderId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "RoomGift" ADD CONSTRAINT "RoomGift_recipientId_fkey" FOREIGN KEY ("recipientId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
