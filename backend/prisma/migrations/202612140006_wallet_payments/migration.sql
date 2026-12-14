-- Server-authoritative wallet, append-only ledger, Play receipt idempotency and payout requests.
ALTER TABLE "User" ADD COLUMN "payoutVerifiedAt" TIMESTAMP(3);

CREATE TABLE "WalletAccount" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "coinBalance" BIGINT NOT NULL DEFAULT 0,
  "diamondBalance" BIGINT NOT NULL DEFAULT 0,
  "vipTier" VARCHAR(16) NOT NULL DEFAULT 'STANDARD',
  "vipExpiresAt" TIMESTAMP(3),
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "WalletAccount_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "WalletAccount_userId_key" ON "WalletAccount"("userId");
ALTER TABLE "WalletAccount" ADD CONSTRAINT "WalletAccount_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;

CREATE TABLE "WalletLedgerEntry" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "type" VARCHAR(32) NOT NULL,
  "category" VARCHAR(24) NOT NULL,
  "status" VARCHAR(16) NOT NULL DEFAULT 'COMPLETED',
  "amountCoins" BIGINT NOT NULL DEFAULT 0,
  "amountDiamonds" BIGINT NOT NULL DEFAULT 0,
  "coinBalanceAfter" BIGINT NOT NULL,
  "diamondBalanceAfter" BIGINT NOT NULL,
  "description" VARCHAR(240) NOT NULL,
  "referenceCode" VARCHAR(128),
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "WalletLedgerEntry_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "WalletLedgerEntry_userId_createdAt_idx" ON "WalletLedgerEntry"("userId","createdAt");
CREATE INDEX "WalletLedgerEntry_userId_category_createdAt_idx" ON "WalletLedgerEntry"("userId","category","createdAt");
ALTER TABLE "WalletLedgerEntry" ADD CONSTRAINT "WalletLedgerEntry_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;

CREATE TABLE "PlayPurchase" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "productId" VARCHAR(80) NOT NULL,
  "purchaseTokenHash" VARCHAR(64) NOT NULL,
  "orderId" VARCHAR(128),
  "idempotencyKey" VARCHAR(128) NOT NULL,
  "ledgerEntryId" UUID NOT NULL,
  "purchaseTime" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "PlayPurchase_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "PlayPurchase_purchaseTokenHash_key" ON "PlayPurchase"("purchaseTokenHash");
CREATE UNIQUE INDEX "PlayPurchase_orderId_key" ON "PlayPurchase"("orderId");
CREATE UNIQUE INDEX "PlayPurchase_idempotencyKey_key" ON "PlayPurchase"("idempotencyKey");
CREATE UNIQUE INDEX "PlayPurchase_ledgerEntryId_key" ON "PlayPurchase"("ledgerEntryId");
CREATE INDEX "PlayPurchase_userId_purchaseTime_idx" ON "PlayPurchase"("userId","purchaseTime");
ALTER TABLE "PlayPurchase" ADD CONSTRAINT "PlayPurchase_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "PlayPurchase" ADD CONSTRAINT "PlayPurchase_ledgerEntryId_fkey"
  FOREIGN KEY ("ledgerEntryId") REFERENCES "WalletLedgerEntry"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

CREATE TABLE "WithdrawalRequest" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "amountDiamonds" BIGINT NOT NULL,
  "encryptedIban" VARCHAR(512) NOT NULL,
  "status" VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  "idempotencyKey" VARCHAR(128) NOT NULL,
  "ledgerEntryId" UUID NOT NULL,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "reviewedAt" TIMESTAMP(3),
  CONSTRAINT "WithdrawalRequest_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "WithdrawalRequest_idempotencyKey_key" ON "WithdrawalRequest"("idempotencyKey");
CREATE UNIQUE INDEX "WithdrawalRequest_ledgerEntryId_key" ON "WithdrawalRequest"("ledgerEntryId");
CREATE INDEX "WithdrawalRequest_userId_createdAt_idx" ON "WithdrawalRequest"("userId","createdAt");
CREATE INDEX "WithdrawalRequest_status_createdAt_idx" ON "WithdrawalRequest"("status","createdAt");
ALTER TABLE "WithdrawalRequest" ADD CONSTRAINT "WithdrawalRequest_userId_fkey"
  FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "WithdrawalRequest" ADD CONSTRAINT "WithdrawalRequest_ledgerEntryId_fkey"
  FOREIGN KEY ("ledgerEntryId") REFERENCES "WalletLedgerEntry"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
