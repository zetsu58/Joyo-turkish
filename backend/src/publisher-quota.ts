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
      input.targetDiamonds <= 0n || !Number.isSafeInteger(input.targetMicMinutes) || input.targetMicMinutes < 0 || input.targetMicMinutes > Math.floor(Number.MAX_SAFE_INTEGER / 60)) {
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

export function calculateMicSessionSeconds(startedAt: Date, endedAt: Date) {
  const start = startedAt.getTime();
  const end = endedAt.getTime();
  if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) {
    throw new Error("INVALID_MIC_SESSION");
  }
  const seconds = Math.floor((end - start) / 1000);
  if (!Number.isSafeInteger(seconds)) throw new Error("INVALID_MIC_SESSION");
  return seconds;
}

export function addMicSessionSeconds(currentSeconds: number, sessionSeconds: number) {
  if (!Number.isSafeInteger(currentSeconds) || currentSeconds < 0 ||
      !Number.isSafeInteger(sessionSeconds) || sessionSeconds < 0 ||
      !Number.isSafeInteger(currentSeconds + sessionSeconds)) {
    throw new Error("INVALID_MIC_TIME_TOTAL");
  }
  return currentSeconds + sessionSeconds;
}

export function splitMicSessionByUtcWeek(startedAt: Date, endedAt: Date) {
  const start = startedAt.getTime();
  const end = endedAt.getTime();
  if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) throw new Error("INVALID_MIC_SESSION");
  const segments: Array<{ weekStartsAt: Date; weekEndsAt: Date; seconds: number }> = [];
  let cursor = start;
  while (cursor < end) {
    const at = new Date(cursor);
    const weekStartsAt = new Date(Date.UTC(at.getUTCFullYear(), at.getUTCMonth(), at.getUTCDate()));
    weekStartsAt.setUTCDate(weekStartsAt.getUTCDate() - ((weekStartsAt.getUTCDay() + 6) % 7));
    const weekEndsAt = new Date(weekStartsAt.getTime() + 7 * 86400000);
    const segmentEnd = Math.min(end, weekEndsAt.getTime());
    const seconds = Math.floor((segmentEnd - start) / 1000) - Math.floor((cursor - start) / 1000);
    if (seconds > 0) segments.push({ weekStartsAt, weekEndsAt, seconds });
    cursor = segmentEnd;
  }
  return segments;
}

