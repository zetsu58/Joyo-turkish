ALTER TABLE "VoiceRoomMember"
  ADD COLUMN "micTrackSid" VARCHAR(128),
  ADD COLUMN "micLastEventAt" TIMESTAMP(3);

CREATE TABLE "LiveKitWebhookReceipt" (
  "id" UUID NOT NULL,
  "payloadHash" VARCHAR(64) NOT NULL,
  "eventName" VARCHAR(64) NOT NULL,
  "roomId" UUID,
  "receivedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "processedAt" TIMESTAMP(3),
  CONSTRAINT "LiveKitWebhookReceipt_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX "LiveKitWebhookReceipt_payloadHash_key"
  ON "LiveKitWebhookReceipt"("payloadHash");
CREATE INDEX "LiveKitWebhookReceipt_receivedAt_idx"
  ON "LiveKitWebhookReceipt"("receivedAt");
