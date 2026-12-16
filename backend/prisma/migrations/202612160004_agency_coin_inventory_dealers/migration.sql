CREATE TABLE "AgencyCoinInventory" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "balance" BIGINT NOT NULL DEFAULT 0,
  "updatedAt" TIMESTAMP(3) NOT NULL, CONSTRAINT "AgencyCoinInventory_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "AgencyCoinInventory_agencyId_key" ON "AgencyCoinInventory"("agencyId");
ALTER TABLE "AgencyCoinInventory" ADD CONSTRAINT "AgencyCoinInventory_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE CASCADE ON UPDATE CASCADE;
CREATE TABLE "AgencyCoinStockRequest" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "requestedByUserId" UUID NOT NULL, "evidenceAssetId" UUID,
  "coinAmount" BIGINT NOT NULL, "priceMinor" BIGINT NOT NULL, "currency" VARCHAR(3) NOT NULL DEFAULT 'TRY',
  "status" VARCHAR(20) NOT NULL DEFAULT 'PROOF_SUBMITTED', "reviewedByUserId" UUID, "reviewedAt" TIMESTAMP(3),
  "reviewNote" VARCHAR(500), "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP, "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "AgencyCoinStockRequest_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "AgencyCoinStockRequest_evidenceAssetId_key" ON "AgencyCoinStockRequest"("evidenceAssetId");
CREATE INDEX "AgencyCoinStockRequest_agencyId_status_createdAt_idx" ON "AgencyCoinStockRequest"("agencyId","status","createdAt");
ALTER TABLE "AgencyCoinStockRequest" ADD CONSTRAINT "AgencyCoinStockRequest_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyCoinStockRequest" ADD CONSTRAINT "AgencyCoinStockRequest_requestedByUserId_fkey" FOREIGN KEY ("requestedByUserId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyCoinStockRequest" ADD CONSTRAINT "AgencyCoinStockRequest_reviewedByUserId_fkey" FOREIGN KEY ("reviewedByUserId") REFERENCES "User"("id") ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE "AgencyCoinStockRequest" ADD CONSTRAINT "AgencyCoinStockRequest_evidenceAssetId_fkey" FOREIGN KEY ("evidenceAssetId") REFERENCES "MediaAsset"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
CREATE TABLE "AgencyDealerAccount" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "dealerUserId" UUID NOT NULL, "createdByUserId" UUID NOT NULL,
  "status" VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', "dailyLimit" BIGINT NOT NULL DEFAULT 1000000,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP, "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "AgencyDealerAccount_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "AgencyDealerAccount_agencyId_dealerUserId_key" ON "AgencyDealerAccount"("agencyId","dealerUserId");
CREATE INDEX "AgencyDealerAccount_dealerUserId_status_idx" ON "AgencyDealerAccount"("dealerUserId","status");
ALTER TABLE "AgencyDealerAccount" ADD CONSTRAINT "AgencyDealerAccount_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "AgencyDealerAccount" ADD CONSTRAINT "AgencyDealerAccount_dealerUserId_fkey" FOREIGN KEY ("dealerUserId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyDealerAccount" ADD CONSTRAINT "AgencyDealerAccount_createdByUserId_fkey" FOREIGN KEY ("createdByUserId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
CREATE TABLE "AgencyDealerCoinTransfer" (
  "id" UUID NOT NULL, "agencyId" UUID NOT NULL, "dealerAccountId" UUID NOT NULL, "dealerUserId" UUID NOT NULL,
  "customerUserId" UUID NOT NULL, "coinAmount" BIGINT NOT NULL, "idempotencyKey" VARCHAR(128) NOT NULL,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP, CONSTRAINT "AgencyDealerCoinTransfer_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "AgencyDealerCoinTransfer_idempotencyKey_key" ON "AgencyDealerCoinTransfer"("idempotencyKey");
CREATE INDEX "AgencyDealerCoinTransfer_agencyId_createdAt_idx" ON "AgencyDealerCoinTransfer"("agencyId","createdAt");
CREATE INDEX "AgencyDealerCoinTransfer_customerUserId_createdAt_idx" ON "AgencyDealerCoinTransfer"("customerUserId","createdAt");
ALTER TABLE "AgencyDealerCoinTransfer" ADD CONSTRAINT "AgencyDealerCoinTransfer_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyDealerCoinTransfer" ADD CONSTRAINT "AgencyDealerCoinTransfer_dealerAccountId_fkey" FOREIGN KEY ("dealerAccountId") REFERENCES "AgencyDealerAccount"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyDealerCoinTransfer" ADD CONSTRAINT "AgencyDealerCoinTransfer_dealerUserId_fkey" FOREIGN KEY ("dealerUserId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyDealerCoinTransfer" ADD CONSTRAINT "AgencyDealerCoinTransfer_customerUserId_fkey" FOREIGN KEY ("customerUserId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;