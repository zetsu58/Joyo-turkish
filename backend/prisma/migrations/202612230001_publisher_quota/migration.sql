ALTER TABLE "VoiceRoomMember" ADD COLUMN "micSince" TIMESTAMP(3);

CREATE TABLE "PublisherQuotaPlan" (
  "id" UUID NOT NULL,
  "name" VARCHAR(80) NOT NULL,
  "targetDiamonds" BIGINT NOT NULL,
  "targetMicMinutes" INTEGER NOT NULL,
  "rewardDiamonds" BIGINT NOT NULL,
  "isActive" BOOLEAN NOT NULL DEFAULT TRUE,
  "agencyId" UUID,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "PublisherQuotaPlan_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "PublisherQuotaPlan_targetDiamonds_check" CHECK ("targetDiamonds" > 0),
  CONSTRAINT "PublisherQuotaPlan_targetMicMinutes_check" CHECK ("targetMicMinutes" >= 0),
  CONSTRAINT "PublisherQuotaPlan_rewardDiamonds_check" CHECK ("rewardDiamonds" > 0)
);

CREATE TABLE "PublisherMicTime" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "weekStartsAt" TIMESTAMP(3) NOT NULL,
  "weekEndsAt" TIMESTAMP(3) NOT NULL,
  "seconds" INTEGER NOT NULL DEFAULT 0,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "PublisherMicTime_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "PublisherMicTime_seconds_check" CHECK ("seconds" >= 0),
  CONSTRAINT "PublisherMicTime_week_check" CHECK ("weekEndsAt" > "weekStartsAt")
);

CREATE TABLE "PublisherQuotaClaim" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "planId" UUID NOT NULL,
  "weekStartsAt" TIMESTAMP(3) NOT NULL,
  "weekEndsAt" TIMESTAMP(3) NOT NULL,
  "rewardDiamonds" BIGINT NOT NULL,
  "ledgerEntryId" UUID NOT NULL,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "PublisherQuotaClaim_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "PublisherQuotaClaim_rewardDiamonds_check" CHECK ("rewardDiamonds" > 0),
  CONSTRAINT "PublisherQuotaClaim_week_check" CHECK ("weekEndsAt" > "weekStartsAt")
);

CREATE UNIQUE INDEX "PublisherQuotaPlan_name_key" ON "PublisherQuotaPlan"("name");
CREATE INDEX "PublisherQuotaPlan_isActive_targetDiamonds_idx" ON "PublisherQuotaPlan"("isActive", "targetDiamonds");
CREATE UNIQUE INDEX "PublisherMicTime_userId_weekStartsAt_weekEndsAt_key" ON "PublisherMicTime"("userId", "weekStartsAt", "weekEndsAt");
CREATE INDEX "PublisherMicTime_weekStartsAt_weekEndsAt_seconds_idx" ON "PublisherMicTime"("weekStartsAt", "weekEndsAt", "seconds");
CREATE UNIQUE INDEX "PublisherQuotaClaim_ledgerEntryId_key" ON "PublisherQuotaClaim"("ledgerEntryId");
CREATE UNIQUE INDEX "PublisherQuotaClaim_userId_weekStartsAt_weekEndsAt_key" ON "PublisherQuotaClaim"("userId", "weekStartsAt", "weekEndsAt");
CREATE INDEX "PublisherQuotaClaim_planId_weekStartsAt_weekEndsAt_idx" ON "PublisherQuotaClaim"("planId", "weekStartsAt", "weekEndsAt");

ALTER TABLE "PublisherQuotaPlan" ADD CONSTRAINT "PublisherQuotaPlan_agencyId_fkey"
  FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE "PublisherMicTime" ADD CONSTRAINT "PublisherMicTime_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "PublisherQuotaClaim" ADD CONSTRAINT "PublisherQuotaClaim_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "PublisherQuotaClaim" ADD CONSTRAINT "PublisherQuotaClaim_planId_fkey"
  FOREIGN KEY ("planId") REFERENCES "PublisherQuotaPlan"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "PublisherQuotaClaim" ADD CONSTRAINT "PublisherQuotaClaim_ledgerEntryId_fkey"
  FOREIGN KEY ("ledgerEntryId") REFERENCES "WalletLedgerEntry"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

INSERT INTO "PublisherQuotaPlan" ("id", "name", "targetDiamonds", "targetMicMinutes", "rewardDiamonds", "isActive", "createdAt", "updatedAt")
VALUES ('8d3b9f9c-4f0a-4a7b-9e61-0baf6d5a0101', 'Başlangıç', 500, 120, 50, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT ("name") DO NOTHING;
