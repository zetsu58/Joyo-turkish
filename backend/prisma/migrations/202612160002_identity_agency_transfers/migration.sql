CREATE TABLE "IdentityVerification" (
  "id" UUID NOT NULL,
  "userId" UUID,
  "provider" VARCHAR(40) NOT NULL,
  "providerSubjectHash" VARCHAR(128) NOT NULL,
  "status" VARCHAR(16) NOT NULL DEFAULT 'VERIFIED',
  "verifiedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "revokedAt" TIMESTAMP(3),
  "retentionUntil" TIMESTAMP(3),
  CONSTRAINT "IdentityVerification_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "IdentityVerification_providerSubjectHash_key" ON "IdentityVerification"("providerSubjectHash");
CREATE INDEX "IdentityVerification_userId_status_revokedAt_idx" ON "IdentityVerification"("userId", "status", "revokedAt");
ALTER TABLE "IdentityVerification" ADD CONSTRAINT "IdentityVerification_userId_fkey" FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE SET NULL ON UPDATE CASCADE;
CREATE INDEX "IdentityVerification_retentionUntil_idx" ON "IdentityVerification"("retentionUntil");

CREATE TABLE "AgencyTransfer" (
  "id" UUID NOT NULL,
  "publisherId" UUID NOT NULL,
  "fromAgencyId" UUID NOT NULL,
  "toAgencyId" UUID NOT NULL,
  "status" VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
  "metricsWindowStartsAt" TIMESTAMP(3) NOT NULL,
  "metricsWindowEndsAt" TIMESTAMP(3) NOT NULL,
  "grossGiftDiamonds90d" BIGINT NOT NULL DEFAULT 0,
  "averageGrossMonthlyDiamonds" BIGINT NOT NULL DEFAULT 0,
  "proposedFeeMinor" BIGINT,
  "currency" VARCHAR(3) NOT NULL DEFAULT 'TRY',
  "feePolicyVersion" VARCHAR(32) NOT NULL DEFAULT 'UNSET',
  "publisherConsentAt" TIMESTAMP(3),
  "oldAgencyConfirmedAt" TIMESTAMP(3),
  "newAgencyPaymentSubmittedAt" TIMESTAMP(3),
  "reviewedByUserId" UUID,
  "reviewedAt" TIMESTAMP(3),
  "reviewNote" VARCHAR(500),
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "AgencyTransfer_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "AgencyTransfer_publisherId_status_createdAt_idx" ON "AgencyTransfer"("publisherId", "status", "createdAt");
CREATE INDEX "AgencyTransfer_fromAgencyId_status_createdAt_idx" ON "AgencyTransfer"("fromAgencyId", "status", "createdAt");
CREATE INDEX "AgencyTransfer_toAgencyId_status_createdAt_idx" ON "AgencyTransfer"("toAgencyId", "status", "createdAt");
ALTER TABLE "AgencyTransfer" ADD CONSTRAINT "AgencyTransfer_publisherId_fkey" FOREIGN KEY ("publisherId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyTransfer" ADD CONSTRAINT "AgencyTransfer_fromAgencyId_fkey" FOREIGN KEY ("fromAgencyId") REFERENCES "Agency"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyTransfer" ADD CONSTRAINT "AgencyTransfer_toAgencyId_fkey" FOREIGN KEY ("toAgencyId") REFERENCES "Agency"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

CREATE TABLE "AgencyTransferEvidence" (
  "id" UUID NOT NULL,
  "transferId" UUID NOT NULL,
  "submittedByUserId" UUID NOT NULL,
  "mediaAssetId" UUID NOT NULL,
  "evidenceType" VARCHAR(32) NOT NULL,
  "note" VARCHAR(500) NOT NULL DEFAULT '',
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "AgencyTransferEvidence_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "AgencyTransferEvidence_mediaAssetId_key" ON "AgencyTransferEvidence"("mediaAssetId");
CREATE INDEX "AgencyTransferEvidence_transferId_evidenceType_createdAt_idx" ON "AgencyTransferEvidence"("transferId", "evidenceType", "createdAt");
ALTER TABLE "AgencyTransferEvidence" ADD CONSTRAINT "AgencyTransferEvidence_transferId_fkey" FOREIGN KEY ("transferId") REFERENCES "AgencyTransfer"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "AgencyTransferEvidence" ADD CONSTRAINT "AgencyTransferEvidence_submittedByUserId_fkey" FOREIGN KEY ("submittedByUserId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyTransferEvidence" ADD CONSTRAINT "AgencyTransferEvidence_mediaAssetId_fkey" FOREIGN KEY ("mediaAssetId") REFERENCES "MediaAsset"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
