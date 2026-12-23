import type { Prisma } from "@prisma/client";

/** Stable per-account installation lock shared by token registration and logout. */
export function pushDeviceLockKey(userId: string, deviceId: string): string {
  return `joyo-push-device:${userId}:${deviceId}`;
}

/** Serialize push-token writes against logout for the same account/device pair. */
export async function lockPushDevice(
  tx: Prisma.TransactionClient,
  userId: string,
  deviceId: string
): Promise<void> {
  await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${pushDeviceLockKey(userId, deviceId)}, 0))`;
}
