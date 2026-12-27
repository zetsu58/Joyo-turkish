export type VerificationState = {
  attempts: number;
  expiresAt: Date;
  consumedAt: Date | null;
};
export function normalizeAuthEmail(value: string): string {
  return value.trim().toLowerCase();
}
export function isSixDigitCode(value: unknown): value is string {
  return typeof value === "string" && /^[0-9]{6}$/.test(value);
}
export function canAttemptVerification(state: VerificationState, now: Date): boolean {
  return Number.isInteger(state.attempts)
    && state.attempts >= 0
    && state.attempts < 5
    && state.consumedAt === null
    && state.expiresAt instanceof Date
    && Number.isFinite(state.expiresAt.getTime())
    && state.expiresAt.getTime() > now.getTime();
}
export function verificationClaimFilter(id: string, now: Date) {
  return { id, consumedAt: null, attempts: { lt: 5 }, expiresAt: { gt: now } };
}
export function shouldIncrementVerificationAttempt(state: VerificationState, now: Date): boolean {
  return state.consumedAt === null
    && state.attempts >= 0
    && state.attempts < 5
    && state.expiresAt.getTime() > now.getTime();
}

export function canLinkGoogleIdentity(existingSubject: unknown, incomingSubject: unknown): boolean {
  if (typeof incomingSubject !== "string" || incomingSubject.length < 1 || incomingSubject.length > 255) return false;
  return existingSubject === null || existingSubject === undefined || existingSubject === "" || existingSubject === incomingSubject;
}


/** Unverified email accounts must re-confirm registration details before Google linking. */
export function requiresGoogleLinkReverification(emailVerifiedAt: Date | null): boolean {
  return emailVerifiedAt === null;
}


/** Birth date is an immutable age-gate attribute after initial registration. */
export function canChangeBirthDate(current: Date, next: Date): boolean {
  return current.getTime() === next.getTime();
}
