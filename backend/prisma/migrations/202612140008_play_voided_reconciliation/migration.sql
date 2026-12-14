CREATE TABLE "PlayVoidedPurchase" (
    "id" UUID NOT NULL,
    "messageId" VARCHAR(256) NOT NULL,
    "purchaseTokenHash" VARCHAR(64),
    "orderId" VARCHAR(128),
    "productType" INTEGER,
    "refundType" INTEGER,
    "status" VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    "reversalLedgerEntryId" UUID,
    "reviewedByUserId" UUID,
    "reviewedAt" TIMESTAMP(3),
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT "PlayVoidedPurchase_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "PlayVoidedPurchase_messageId_key" ON "PlayVoidedPurchase"("messageId");
CREATE UNIQUE INDEX "PlayVoidedPurchase_reversalLedgerEntryId_key" ON "PlayVoidedPurchase"("reversalLedgerEntryId");
CREATE INDEX "PlayVoidedPurchase_status_createdAt_idx" ON "PlayVoidedPurchase"("status", "createdAt");
CREATE INDEX "PlayVoidedPurchase_purchaseTokenHash_idx" ON "PlayVoidedPurchase"("purchaseTokenHash");
CREATE INDEX "PlayVoidedPurchase_orderId_idx" ON "PlayVoidedPurchase"("orderId");
