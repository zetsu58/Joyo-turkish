CREATE TABLE "DeviceBan" (
  "id" UUID NOT NULL,
  "deviceIdHash" VARCHAR(128) NOT NULL,
  "reason" VARCHAR(300) NOT NULL,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "expiresAt" TIMESTAMP(3),
  CONSTRAINT "DeviceBan_pkey" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "DeviceBan_deviceIdHash_key" ON "DeviceBan"("deviceIdHash");
CREATE INDEX "DeviceBan_expiresAt_idx" ON "DeviceBan"("expiresAt");
