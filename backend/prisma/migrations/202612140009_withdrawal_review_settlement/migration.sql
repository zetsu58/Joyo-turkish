ALTER TABLE "WithdrawalRequest"
  ADD COLUMN "reviewedByUserId" UUID,
  ADD COLUMN "paidAt" TIMESTAMP(3),
  ADD COLUMN "payoutReference" VARCHAR(128);
