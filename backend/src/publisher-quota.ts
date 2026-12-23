export type QuotaProgressInput = {
  diamonds: bigint;
  micSeconds: number;
  targetDiamonds: bigint;
  targetMicMinutes: number;
};

export function getUtcWeekWindow(now: Date) {
  if (!Number.isFinite(now.getTime())) throw new Error("INVALID_DATE");
  const startsAt = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  const weekday = startsAt.getUTCDay();
  startsAt.setUTCDate(startsAt.getUTCDate() - ((weekday + 6) % 7));
  const endsAt = new Date(startsAt.getTime() + 7 * 24 * 60 * 60 * 1000);
  return { startsAt, endsAt };
}

export function calculateQuotaProgress(input: QuotaProgressInput) {
  if (input.diamonds < 0n || !Number.isSafeInteger(input.micSeconds) || input.micSeconds < 0 ||
      input.targetDiamonds <= 0n || !Number.isSafeInteger(input.targetMicMinutes) || input.targetMicMinutes < 0) {
    throw new Error("INVALID_QUOTA_PROGRESS");
  }
  const targetMicSeconds = input.targetMicMinutes * 60;
  const diamondsMet = input.diamonds >= input.targetDiamonds;
  const micTimeMet = input.micSeconds >= targetMicSeconds;
  return {
    diamondsMet,
    micTimeMet,
    eligible: diamondsMet && micTimeMet,
    diamondsRemaining: input.diamonds >= input.targetDiamonds ? 0n : input.targetDiamonds - input.diamonds,
    micSecondsRemaining: Math.max(0, targetMicSeconds - input.micSeconds),
    micMinutes: Math.floor(input.micSeconds / 60)
  };
}
