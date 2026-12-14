CREATE TABLE "Agency" (
  "id" UUID NOT NULL,
  "name" VARCHAR(80) NOT NULL,
  "ownerId" UUID NOT NULL,
  "status" VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "Agency_pkey" PRIMARY KEY ("id")
);
CREATE TABLE "AgencyMember" (
  "id" UUID NOT NULL,
  "agencyId" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "role" VARCHAR(16) NOT NULL DEFAULT 'PUBLISHER',
  "status" VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  "joinedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "AgencyMember_pkey" PRIMARY KEY ("id")
);
CREATE TABLE "AgencyPeriod" (
  "id" UUID NOT NULL,
  "agencyId" UUID NOT NULL,
  "startsAt" TIMESTAMP(3) NOT NULL,
  "endsAt" TIMESTAMP(3) NOT NULL,
  "totalDiamonds" BIGINT NOT NULL DEFAULT 0,
  "tier" VARCHAR(1) NOT NULL DEFAULT 'N',
  "commissionRate" INTEGER NOT NULL DEFAULT 40,
  "commissionDiamonds" BIGINT NOT NULL DEFAULT 0,
  "status" VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "AgencyPeriod_pkey" PRIMARY KEY ("id")
);
CREATE TABLE "PublisherWeeklyBonus" (
  "id" UUID NOT NULL,
  "userId" UUID NOT NULL,
  "agencyId" UUID,
  "weekStartsAt" TIMESTAMP(3) NOT NULL,
  "weekEndsAt" TIMESTAMP(3) NOT NULL,
  "eligibleDiamonds" BIGINT NOT NULL DEFAULT 0,
  "bonusDiamonds" BIGINT NOT NULL DEFAULT 0,
  "isActivePublisher" BOOLEAN NOT NULL DEFAULT false,
  "status" VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updatedAt" TIMESTAMP(3) NOT NULL,
  CONSTRAINT "PublisherWeeklyBonus_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "Agency_ownerId_status_idx" ON "Agency"("ownerId", "status");
CREATE INDEX "Agency_status_createdAt_idx" ON "Agency"("status", "createdAt");
CREATE UNIQUE INDEX "AgencyMember_agencyId_userId_key" ON "AgencyMember"("agencyId", "userId");
CREATE INDEX "AgencyMember_userId_status_idx" ON "AgencyMember"("userId", "status");
CREATE INDEX "AgencyMember_agencyId_status_role_idx" ON "AgencyMember"("agencyId", "status", "role");
CREATE UNIQUE INDEX "AgencyPeriod_agencyId_startsAt_endsAt_key" ON "AgencyPeriod"("agencyId", "startsAt", "endsAt");
CREATE INDEX "AgencyPeriod_agencyId_startsAt_endsAt_idx" ON "AgencyPeriod"("agencyId", "startsAt", "endsAt");
CREATE INDEX "AgencyPeriod_status_endsAt_idx" ON "AgencyPeriod"("status", "endsAt");
CREATE UNIQUE INDEX "PublisherWeeklyBonus_userId_weekStartsAt_weekEndsAt_key" ON "PublisherWeeklyBonus"("userId", "weekStartsAt", "weekEndsAt");
CREATE INDEX "PublisherWeeklyBonus_agencyId_weekStartsAt_weekEndsAt_idx" ON "PublisherWeeklyBonus"("agencyId", "weekStartsAt", "weekEndsAt");
CREATE INDEX "PublisherWeeklyBonus_userId_weekStartsAt_idx" ON "PublisherWeeklyBonus"("userId", "weekStartsAt");
CREATE INDEX "PublisherWeeklyBonus_status_weekEndsAt_idx" ON "PublisherWeeklyBonus"("status", "weekEndsAt");
ALTER TABLE "Agency" ADD CONSTRAINT "Agency_ownerId_fkey" FOREIGN KEY ("ownerId") REFERENCES "User"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE "AgencyMember" ADD CONSTRAINT "AgencyMember_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "AgencyMember" ADD CONSTRAINT "AgencyMember_userId_fkey" FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "AgencyPeriod" ADD CONSTRAINT "AgencyPeriod_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "PublisherWeeklyBonus" ADD CONSTRAINT "PublisherWeeklyBonus_userId_fkey" FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "PublisherWeeklyBonus" ADD CONSTRAINT "PublisherWeeklyBonus_agencyId_fkey" FOREIGN KEY ("agencyId") REFERENCES "Agency"("id") ON DELETE SET NULL ON UPDATE CASCADE;
