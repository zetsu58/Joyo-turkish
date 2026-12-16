ALTER TABLE "Agency" ADD COLUMN "starLevel" VARCHAR(8) NOT NULL DEFAULT 'N';
CREATE TABLE "AgencyMessage" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "authorId" UUID NOT NULL,
  "body" VARCHAR(1000) NOT NULL, "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "AgencyMessage_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "AgencyMessage_agencyId_createdAt_idx" ON "AgencyMessage"("agencyId", "createdAt");
ALTER TABLE "AgencyMessage" ADD CONSTRAINT "AgencyMessage_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "AgencyMessage" ADD CONSTRAINT "AgencyMessage_authorId_fkey" FOREIGN KEY ("authorId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
CREATE TABLE "AgencyCoinBankPackage" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "requiredStarLevel" VARCHAR(8) NOT NULL DEFAULT 'A',
  "coinAmount" BIGINT NOT NULL, "priceMinor" BIGINT NOT NULL, "currency" VARCHAR(3) NOT NULL DEFAULT 'TRY',
  "isActive" BOOLEAN NOT NULL DEFAULT TRUE, "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL, CONSTRAINT "AgencyCoinBankPackage_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "AgencyCoinBankPackage_agencyId_coinAmount_key" ON "AgencyCoinBankPackage"("agencyId", "coinAmount");
CREATE INDEX "AgencyCoinBankPackage_agencyId_isActive_requiredStarLevel_idx" ON "AgencyCoinBankPackage"("agencyId", "isActive", "requiredStarLevel");
ALTER TABLE "AgencyCoinBankPackage" ADD CONSTRAINT "AgencyCoinBankPackage_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE CASCADE ON UPDATE CASCADE;
CREATE TABLE "CoinBankOrder" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "packageId" UUID NOT NULL, "buyerId" UUID NOT NULL,
  "evidenceAssetId" UUID, "status" VARCHAR(20) NOT NULL DEFAULT 'CREATED', "coinAmount" BIGINT NOT NULL,
  "priceMinor" BIGINT NOT NULL, "currency" VARCHAR(3) NOT NULL DEFAULT 'TRY', "reviewedByUserId" UUID,
  "reviewedAt" TIMESTAMP(3), "reviewNote" VARCHAR(500), "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL, CONSTRAINT "CoinBankOrder_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "CoinBankOrder_evidenceAssetId_key" ON "CoinBankOrder"("evidenceAssetId");
CREATE INDEX "CoinBankOrder_agencyId_status_createdAt_idx" ON "CoinBankOrder"("agencyId", "status", "createdAt");
CREATE INDEX "CoinBankOrder_buyerId_status_createdAt_idx" ON "CoinBankOrder"("buyerId", "status", "createdAt");
ALTER TABLE "CoinBankOrder" ADD CONSTRAINT "CoinBankOrder_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "CoinBankOrder" ADD CONSTRAINT "CoinBankOrder_packageId_fkey" FOREIGN KEY ("packageId") REFERENCES "AgencyCoinBankPackage"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "CoinBankOrder" ADD CONSTRAINT "CoinBankOrder_buyerId_fkey" FOREIGN KEY ("buyerId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "CoinBankOrder" ADD CONSTRAINT "CoinBankOrder_evidenceAssetId_fkey" FOREIGN KEY ("evidenceAssetId") REFERENCES "MediaAsset"("id") ON DELETE RESTRICT ON UPDATE CASCADE;