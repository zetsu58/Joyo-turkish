ALTER TABLE "User" ADD COLUMN "deletionRequestedAt" TIMESTAMP(3);
CREATE INDEX "User_status_deletionRequestedAt_idx" ON "User"("status", "deletionRequestedAt");
