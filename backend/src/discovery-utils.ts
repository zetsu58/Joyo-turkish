export type SwipeAction = "LIKE" | "PASS";

export function canonicalMatchPair(userAId: string, userBId: string): [string, string] {
  return userAId < userBId ? [userAId, userBId] : [userBId, userAId];
}

export function calculateAge(birthDate: Date, now = new Date()): number {
  let age = now.getUTCFullYear() - birthDate.getUTCFullYear();
  const monthDelta = now.getUTCMonth() - birthDate.getUTCMonth();
  if (monthDelta < 0 || (monthDelta === 0 && now.getUTCDate() < birthDate.getUTCDate())) age--;
  return age;
}

export function ageBirthDateBounds(minAge: number | undefined, maxAge: number | undefined, now = new Date()) {
  const cutoff = (years: number) => new Date(Date.UTC(now.getUTCFullYear() - years, now.getUTCMonth(), now.getUTCDate()));
  return {
    ...(minAge === undefined ? {} : { lte: cutoff(minAge) }),
    ...(maxAge === undefined ? {} : { gte: cutoff(maxAge + 1) })
  };
}
