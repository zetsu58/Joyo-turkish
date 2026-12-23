# Android FCM setup and release gate

This guide configures the existing JOYO Android push scaffold. It does not enable production delivery by itself.

## Firebase Console: Android app

1. Open the Firebase project intended for JOYO; do not create a second project if the production project already exists.
2. Register an Android app with the exact Gradle application ID: `com.aistudio.karsima.mxtqzp`.
3. Do not use the Kotlin namespace `com.example` as the Firebase package name; Firebase must match `applicationId`.
4. Download the generated `google-services.json`.
5. Place that file at `app/google-services.json` in the Android project. Keep it out of public commits if the project policy treats Firebase app config as private; never put service-account credentials in this file.
6. In Firebase project settings, add the SHA-1/SHA-256 fingerprints for the actual debug and release signing certificates if other Firebase products in the app require them. FCM registration itself does not use an OAuth web client ID.
7. Confirm Firebase Cloud Messaging is enabled for the project and that the Android app is listed under the same Firebase project ID used by the backend.

## Backend secrets

8. Set `FIREBASE_PROJECT_ID` to the Firebase project ID (not the display name).
9. Create a dedicated service account with the minimum Firebase Cloud Messaging send permission, and store its full JSON privately as `FIREBASE_SERVICE_ACCOUNT_JSON`. Never commit it, paste it into a source file, or expose it to Android.
10. Generate a cryptographically random 32-byte key, base64-encode it, and set it as `FCM_TOKEN_ENCRYPTION_KEY`. The decoded value must be exactly 32 bytes; changing it later requires a planned token re-encryption or token re-registration process.
11. Keep all three values in the backend hosting secret manager. Do not add them to `.env.example`, Android Gradle properties, or GitHub source.

## Database and code preparation

12. Regenerate the Prisma client from the current `backend/prisma/schema.prisma` using the backend's pinned Prisma version.
13. Inspect the repository's migration history and live database schema before creating the additive `PushDeviceToken` migration. Do not run `prisma db push` or `migrate deploy` against production until the migration has been reviewed and a backup/rollback plan exists.
14. Verify the backend dependency installation includes `google-auth-library`; install from the backend package manifest with the repository's chosen package manager and commit the resulting lockfile if one is introduced/maintained.
15. Build/typecheck the backend and Android app. Confirm the Firebase app initializes when `google-services.json` exists and that the app still starts safely when Firebase is not configured.
16. Test registration on two physical Android devices: each token must be associated with its own `X-Device-Id`; logging out one device must not remove the other device's token.
17. Test foreground, background and terminated-app delivery; notification permission denial; token refresh; stale-token cleanup; notification tap; expired/cancelled invitations; and explicit accept/decline through the authenticated inbox.
18. Confirm the push payload remains generic and never contains caller name, account ID, phone, message content or LiveKit credentials.

## Android notification permission UX

- Android 13+ requires the runtime `POST_NOTIFICATIONS` grant; declaring it in the manifest is not sufficient.
- The onboarding permissions screen now presents a separate optional action for call notifications. It does not couple notification consent to microphone access or block onboarding when declined.
- Android 12 and lower do not show the runtime notification prompt because the OS does not require this permission.
- If the user declines, foreground authenticated inbox polling remains available. The app should provide a later route to Android app notification settings before production release.

## Current source-level state

- Gradle application ID is `com.aistudio.karsima.mxtqzp`; Google Services plugin is configured with missing-config strategy `WARN`.
- Firebase Messaging dependency, messaging service, authenticated token registration and startup synchronization are present in source.
- The OkHttp interceptor supplies the session's `X-Device-Id`; logout sends the same stored device ID in its request body.
- The push notification tap opens MainActivity. The authenticated incoming-call inbox remains authoritative and no call is auto-accepted.
- Firebase project configuration, service-account secrets, Prisma client generation, database migration, builds and real-device delivery are not verified. Until those gates pass, treat FCM as a source scaffold and retain foreground inbox polling as the supported fallback.

## Direct-call notification delivery behavior

The backend sends a data-only FCM message with high Android priority and a 45-second TTL. No shared collapse key is set, so simultaneous invitations are not silently merged into one pending notification. The Android `JoyoFirebaseMessagingService` validates the invitation UUID, creates the private notification itself, and assigns a unique `joyo://call-invite/{inviteId}` PendingIntent data URI. This avoids the Firebase system-rendered background notification path, which can bypass the app custom tap intent. The tap only opens JOYO; the authenticated inbox still verifies and presents the invitation, and no call is auto-accepted. Firebase token-refresh registration uses `goAsync()`, always finishes its pending result in a `finally` block and is bounded to eight seconds; authenticated startup sync retries on the next app launch if this best-effort refresh fails. Android may delay delivery under force-stop, OEM battery restrictions or network loss; the foreground inbox remains the fallback.

## FCM provider failure handling

- Device tokens are removed only for a structured FCM `NOT_FOUND` response whose FcmError detail is `UNREGISTERED`; generic 404, malformed bodies, 429 and 5xx do not trigger deletion.
- Device sends settle independently. One failed device does not stop sends to other devices; aggregate failure is reported after all sends settle.
- Each FCM HTTP request is bounded to eight seconds. Provider response bodies are not copied into logs/errors.
- Invitation creation remains independent from push success; authenticated foreground inbox polling remains authoritative.


## Token rotation and logout consistency

- A newly registered token replaces the previous token for the same authenticated user/device in a transaction, avoiding duplicate sends to a device after token rotation.
- Logout revokes the matching refresh session and deletes that user's push tokens for the same device in one transaction. Other devices remain registered.
- Database rollback, concurrent refresh and two-device isolation still require integration tests.

## Backend sender limits and secret validation

- FCM fan-out is processed in batches of at most ten concurrent device requests. This bounds per-invitation provider pressure without silently truncating the device list.
- When enabling FCM, configure all three backend secrets together: Firebase project ID, service-account JSON and a base64-encoded 32-byte token-encryption key.
- The service-account JSON project ID must match the configured Firebase project. Credentials remain server-side only.
- Backend container startup does not run Prisma schema synchronization. Apply reviewed database migrations as an explicit release step.
