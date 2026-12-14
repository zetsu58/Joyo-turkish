CREATE TABLE "PlayRtdnEvent" (
    "id" UUID NOT NULL,
    "messageId" VARCHAR(256) NOT NULL,
    "packageName" VARCHAR(255) NOT NULL,
    "notificationType" VARCHAR(64) NOT NULL,
    "purchaseTokenHash" VARCHAR(64),
    "payload" JSONB NOT NULL,
    "receivedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "processedAt" TIMESTAMP(3),
    "lastError" VARCHAR(500),
    CONSTRAINT "PlayRtdnEvent_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX "PlayRtdnEvent_messageId_key" ON "PlayRtdnEvent"("messageId");
CREATE INDEX "PlayRtdnEvent_processedAt_receivedAt_idx" ON "PlayRtdnEvent"("processedAt", "receivedAt");
CREATE INDEX "PlayRtdnEvent_purchaseTokenHash_idx" ON "PlayRtdnEvent"("purchaseTokenHash");
