export const MEDIA_POLICIES = {
  "image/jpeg": { extension: "jpg", maxBytes: 10485760 },
  "image/png": { extension: "png", maxBytes: 10485760 },
  "image/webp": { extension: "webp", maxBytes: 10485760 },
  "application/pdf": { extension: "pdf", maxBytes: 10485760 },
  "video/mp4": { extension: "mp4", maxBytes: 52428800 }
} as const;
export type MediaMimeType = keyof typeof MEDIA_POLICIES;
export function isMediaMimeType(value: unknown): value is MediaMimeType { return typeof value === "string" && Object.hasOwn(MEDIA_POLICIES, value); }
export function validateMediaUpload(mimeType: unknown, sizeBytes: unknown) {
 if (!isMediaMimeType(mimeType)) return { ok: false as const, reason: "INVALID_MEDIA_TYPE" as const };
 if (typeof sizeBytes !== "number" || !Number.isSafeInteger(sizeBytes) || sizeBytes <= 0) return { ok: false as const, reason: "INVALID_MEDIA_SIZE" as const };
 if (sizeBytes > MEDIA_POLICIES[mimeType].maxBytes) return { ok: false as const, reason: "MEDIA_TOO_LARGE" as const };
 return { ok: true as const, policy: MEDIA_POLICIES[mimeType] };
}
export function mediaMetadataMatches(expected: { sizeBytes: number; mimeType: string }, actual: { contentLength?: number; contentType?: string }) { return actual.contentLength === expected.sizeBytes && actual.contentType === expected.mimeType; }
export function canCompleteMedia(status: string): boolean { return status === "PENDING"; }
