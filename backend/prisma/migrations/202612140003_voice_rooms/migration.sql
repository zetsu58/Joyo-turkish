CREATE TABLE "VoiceRoom" (
  "id" UUID NOT NULL,
  "title" VARCHAR(80) NOT NULL,
  "topic" VARCHAR(240) NOT NULL DEFAULT '',
  "category" VARCHAR(24) NOT NULL DEFAULT 'GENERAL',
  "hostId" UUID NOT NULL,
  "capacity" INTEGER NOT NULL,
  "pinHash" TEXT,
  "isActive" BOOLEAN NOT NULL DEFAULT TRUE,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "VoiceRoom_pkey" PRIMARY KEY ("id")
);
CREATE TABLE "VoiceRoomMember" (
  "id" UUID NOT NULL,
  "roomId" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "role" VARCHAR(16) NOT NULL DEFAULT 'LISTENER',
  "seatIndex" INTEGER,
  "joinedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "VoiceRoomMember_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "VoiceRoomMember_roomId_userId_key" ON "VoiceRoomMember"("roomId", "userId");
CREATE UNIQUE INDEX "VoiceRoomMember_roomId_seatIndex_key" ON "VoiceRoomMember"("roomId", "seatIndex");
CREATE INDEX "VoiceRoom_isActive_createdAt_idx" ON "VoiceRoom"("isActive", "createdAt");
CREATE INDEX "VoiceRoom_hostId_isActive_idx" ON "VoiceRoom"("hostId", "isActive");
CREATE INDEX "VoiceRoomMember_userId_joinedAt_idx" ON "VoiceRoomMember"("userId", "joinedAt");
ALTER TABLE "VoiceRoom" ADD CONSTRAINT "VoiceRoom_hostId_fkey"
  FOREIGN KEY ("hostId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "VoiceRoomMember" ADD CONSTRAINT "VoiceRoomMember_roomId_fkey"
  FOREIGN KEY ("roomId") REFERENCES "VoiceRoom"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "VoiceRoomMember" ADD CONSTRAINT "VoiceRoomMember_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
