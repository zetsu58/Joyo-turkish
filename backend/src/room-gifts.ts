import { z } from "zod";

export const roomGiftCatalog = Object.freeze({
  COFFEE: { coinCost: 15n, diamondReward: 12n, minVip: false },
  MICROPHONE: { coinCost: 40n, diamondReward: 32n, minVip: false },
  SPARK: { coinCost: 60n, diamondReward: 48n, minVip: false },
  CROWN: { coinCost: 150n, diamondReward: 120n, minVip: false },
  GALAXY_JET: { coinCost: 350n, diamondReward: 280n, minVip: true },
  DIAMOND_HEART: { coinCost: 500n, diamondReward: 400n, minVip: false }
});

export const roomGiftRequestSchema = z.object({
  recipientId: z.string().uuid(),
  giftType: z.string().min(1).max(40)
}).strict();

export const roomIdSchema = z.string().uuid();

export function getRoomGiftDefinition(giftType: unknown) {
  if (typeof giftType !== "string" || !Object.hasOwn(roomGiftCatalog, giftType)) return null;
  return roomGiftCatalog[giftType as keyof typeof roomGiftCatalog];
}

export function isValidGiftIdempotencyKey(value: unknown): value is string {
  return typeof value === "string" &&
    /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);
}
