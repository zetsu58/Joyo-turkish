# Joyo API

Additive production API for the existing Kotlin/Jetpack Compose Android application. Stack: Node.js 22, Fastify, PostgreSQL, Prisma and Argon2id.

## Local development

1. Start isolated test dependencies with `docker compose -f docker-compose.test.yml up -d` (PostgreSQL binds only to `127.0.0.1:54329`; Redis binds only to `127.0.0.1:63799`).
2. Copy `.env.test.example` to `.env`; replace the placeholder `JWT_ACCESS_SECRET` with a unique local secret of at least 32 characters. This template points only to the loopback-bound test containers.
3. Run `npm install`, `npm run db:generate`, `npm run db:validate`, then `npm run db:push` only against this disposable local test database.
4. Run `npm run dev`. For a database created from reviewed migrations, use `npm run db:migrate:deploy` instead of `db:push`.
5. Stop local dependencies with `docker compose -f docker-compose.test.yml down`; add `-v` only when you intentionally want to delete the local test data.

## Validation commands

- `npm run db:migrations:check` checks migration naming, provider lock and non-empty SQL files without connecting to a database.
- `npm run test:migrations:checker` runs fixture-based regression cases for valid and invalid migration layouts.
- `npm run db:validate` checks the Prisma schema against the configured datasource without applying migrations.
- `npm run build` compiles the TypeScript API.
- `npm run test:unit` runs the backend pure/unit regression suite.
- `npm run preflight` runs schema validation, TypeScript build and unit tests in sequence. It requires a valid `DATABASE_URL`; it does not connect to or migrate a database.
- `npm run test:local` first checks that the isolated PostgreSQL and Redis test containers are healthy, then runs the full preflight. Copy `.env.test.example` to `.env` before running it.

## Startup environment validation

The API validates external integration settings before listening. LiveKit credentials must be a complete triplet and use a secure production URL. Google Play package/service-account settings, RTDN audience/service-account email, payout encryption key and S3 credentials are checked for completeness and format. Optional integrations may remain entirely unset for a basic API smoke test; partial configurations fail at startup. Run `npm run test:config` for the pure validation suite.

## Implemented API

- `GET /health` — API and database readiness.
- `POST /api/v1/auth/register` — 18+ validation, KVKK acceptance timestamp, Argon2id password hashing and verification email.
- `POST /api/v1/auth/login` and `POST /api/v1/auth/google` — server-side account authentication and Google ID-token verification.
- `POST /api/v1/auth/refresh` — one-time opaque refresh-token rotation bound to device ID; access JWTs are also bound to a revocable server-side session.
- `POST /api/v1/auth/verify-email` and authenticated `POST /api/v1/auth/resend-verification`.
- `POST /api/v1/billing/play/rtdn` — authenticated Google Pub/Sub push receiver for Play subscription lifecycle notifications. Configure `GOOGLE_PLAY_RTDN_PUSH_AUDIENCE` and `GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL`; the handler verifies the OIDC push token, persists message IDs idempotently, and re-reads subscriptionsv2 before refreshing VIP expiry. Voided-purchase notices are recorded for manual reconciliation and do not automatically debit balances.
- `POST /api/v1/auth/password-reset/request` and `POST /api/v1/auth/password-reset/confirm` — generic request response, expiring one-time codes, attempt limits and session revocation.
- Authenticated `POST /api/v1/auth/logout`, `GET /api/v1/users/me`, `PUT /api/v1/users/me/profile`, `POST /api/v1/users/me/freeze`, and `DELETE /api/v1/users/me`. Profile bootstrap is allowed before email verification; profile mutations require a verified email.
- `GET /api/v1/profiles/:userId` — verified-session public profile read with anonymous display-name masking, age/charm/publisher visibility flags, protected-profile denial, rate limiting and no-store response headers. It intentionally omits account ID, email, birth date and raw privacy flags. Protected profiles currently allow only their owner; friend exceptions are not implemented.
- Frozen accounts and deletion requests can be cancelled by authenticating again during the 30-day grace period. Expired deletion requests are purged by the API worker.

## Discovery and mutual matching (backend + Android client code added; runtime validation pending)

- GET /api/v1/discover — authenticated, paginated 18+ profile discovery with optional gender, country, city, interest and age filters. It excludes the current user, blocked users, already-swiped profiles, existing matches and protected profiles. Hidden age and anonymous display preferences are respected. Avatar data is returned as the existing avatarAssetId reference for authenticated media resolution, not as a storage URL.
- POST /api/v1/discover/swipes — accepts a viewer-bound actorRef and LIKE or PASS; reciprocal LIKE creates one canonical match under a PostgreSQL transaction advisory lock.
- GET /api/v1/discover/matches — returns active mutual matches using viewer-bound actor references.

The Prisma UserSwipe and UserMatch models and API routes are committed, but the Prisma client has not been regenerated and no migration has been created or applied. Android Retrofit DTOs, repository methods, ViewModel state/actions, a dedicated Compose Discover tab, mutual-match list and chat handoff are now committed. Compose acceptance tests are authored but not executed. Do not enable these endpoints in a deployed environment until a reviewed migration is applied and the backend is built and integration-tested.

## Android integration

When `KARSIMA_API_BASE_URL` is set as a Gradle property or environment variable, the Android app uses `RemoteAccountRepository` for account registration, login, Google login, profile reads/updates, email verification, password reset, token rotation, freeze, deletion and logout. Room remains a profile cache for the existing UI. A release build fails closed when the API URL is missing; the local repository is retained for debug builds only.

Phone verification is not presented as production-ready and still requires an SMS provider. The Android remote profile-save flow uploads local avatar files, attaches the READY media asset, and resolves a fresh signed URL for the profile cache. The Moments tab is connected to the authenticated remote feed, text/image creation, server-side likes, comment listing/creation, owner-only deletion and rate-limited reporting. Authenticated social endpoints now set private no-store cache headers and vary on Authorization before auth checks. `JoyoFeatureRepository.fetchPublicProfile` now wraps the authenticated public-profile Retrofit call and maps common HTTP failures; a privacy-aware `PublicProfileSummaryCard` UI component and Compose tests now exist; screen/navigation wiring is still pending. Its comment dialog displays server comments and reloads after submission. It resolves fresh signed image URLs on entry and refreshes the feed every four minutes while the screen is foregrounded. Storage credentials, controlled Prisma schema synchronization, moderation, orphan cleanup, and upload/read/device tests are required before enabling media in production. The remote account adapter refuses to simulate SMS verification.

## Required production configuration

Set `DATABASE_URL`, `JWT_ACCESS_SECRET`, `GOOGLE_WEB_CLIENT_ID`, `RESEND_API_KEY`, `EMAIL_FROM`, `APP_ORIGINS`, `LIVEKIT_URL`, `LIVEKIT_API_KEY` and `LIVEKIT_API_SECRET` in the hosting environment. Verify the Resend sender domain. The Google Web Client ID must match the Android Credential Manager server client ID. Set `KARSIMA_API_BASE_URL` during Android release builds.

## Remaining platform work

This API is the account foundation, not the entire Joyo social platform. The wallet ledger and Google Play purchase verification routes are implemented, and the Android app now has an integrated BillingClient purchase/receipt flow for coin packs and VIP subscriptions. Real-money release still requires configured Google Play service-account credentials and Play Console products, Android build/device license tests, ledger reconciliation, fraud controls and compliance review. Realtime social delivery, automated moderation review, agency/host settlement rules, payout-provider settlement, Android media integration and end-to-end device tests still require completion. Server-backed user block persistence and enforcement across Moments, direct messages and friend requests are implemented; cross-device blocked-user list presentation still needs validation. The backend media upload API is present but storage must be configured and tested.

## Safety

Never commit real secrets. Use reviewed Prisma migrations for production; do not run destructive schema changes against a live database.


## Live voice rooms (LiveKit)

The API now persists room metadata and memberships in PostgreSQL and issues short-lived LiveKit access tokens only to authenticated, email-verified users.

Configure all three values together in the backend environment:

- `LIVEKIT_URL`: your LiveKit server URL (for example, `wss://your-project.livekit.cloud`)
- `LIVEKIT_API_KEY`
- `LIVEKIT_API_SECRET`

If the values are absent, room discovery and room creation remain available but joining a room returns `503 VOICE_MEDIA_NOT_CONFIGURED`. The backend never fabricates a media token.

Endpoints:

- `GET /api/v1/rooms` — list active rooms and member counts.
- `POST /api/v1/rooms` — create a room; capacities are restricted to the supported Joyo tiers (8–48 seats); optional 4–8 digit PIN is stored as an Argon2 hash.
- `POST /api/v1/rooms/:roomId/join` — validates room access/capacity and returns a 10-minute LiveKit token.
- `POST /api/v1/rooms/:roomId/leave` — removes the current user's membership.

Apply the new migration with `npm run db:migrate:deploy`. The Android app now includes LiveKit Android SDK 2.32.0, requests microphone permission at runtime, fetches its room token from the Joyo API, connects the active room, publishes the host microphone, subscribes to remote audio, and disconnects on exit/ViewModel cleanup. The room lobby refreshes server rooms and remote rooms can be joined as listeners. Host microphone state follows the existing local seat/mute controls. Server-side active participant publish permission synchronization is now implemented for host promote/demote operations. Remote participant/seat event synchronization, realtime room chat and device-level audio/reconnect verification remain required before production.


## Social API foundation

The backend also includes PostgreSQL-backed social primitives:

- `GET/POST /api/v1/moments` — text-only feed and post creation.
- `POST/DELETE /api/v1/moments/:postId/like` — idempotent like/unlike.
- `GET/POST /api/v1/moments/:postId/comments` — comment list and creation.
- `GET /api/v1/messages/:peerId` and `POST /api/v1/messages/:peerId` — persisted direct messages with read timestamps.
- `GET /api/v1/friends`, `GET /api/v1/friends/requests`, `POST /api/v1/friends/:peerId/request`, `POST /api/v1/friends/:peerId/accept` — friend requests and accepted contacts.
- `POST /api/v1/reports/:targetUserId` — create a moderation report.

These endpoints require a valid active session and verified email. Text is length-limited and stripped of markup/control characters. Reports are persisted in PostgreSQL. The allowlisted moderation queue is exposed through `GET /api/v1/admin/reports?status=OPEN&page=1&pageSize=30` and `PATCH /api/v1/admin/reports/:reportId/review` with `{"status":"REVIEWED"}` or `{"status":"DISMISSED"}`. Both routes use the server-side `WALLET_RECONCILIATION_ADMIN_USER_IDS` UUID allowlist; client-supplied role flags are ignored. Review currently changes the report state only; it does not automatically warn, suspend or ban the reported account. Push delivery, typing/presence and automated moderation decisions are not connected. Authenticated `GET /api/v1/blocks`, `POST /api/v1/blocks/:targetUserId` and `DELETE /api/v1/blocks/:targetUserId` persist blocks; blocked users are filtered from Moments and cannot message, like/comment on Moments, or send/accept friend requests across the block. Android block/unblock actions call these endpoints before updating the local cache. The `UserBlock` schema change is covered by migration `202612150001_user_blocks`; it must be applied with `npm run db:migrate:deploy` to the intended database before these endpoints are enabled.


## Signed media upload API (S3-compatible)

Configure `S3_BUCKET`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`, and `S3_REGION`. Set `S3_ENDPOINT` for Cloudflare R2 or another S3-compatible provider; omit it for AWS S3. Never expose storage credentials in the Android app.

- `POST /api/v1/media/presign` — accepts `mimeType` and `sizeBytes`, creates an owner-scoped pending asset and returns a short-lived signed PUT URL. JPEG, PNG and WebP are limited to 10 MiB; MP4 is limited to 50 MiB.
- `POST /api/v1/media/:assetId/complete` — verifies the uploaded object's actual content type and byte size before marking the asset READY.
- `GET /api/v1/media/:assetId/url` — returns a five-minute signed GET URL to the owner, or to an authenticated user when the READY asset is attached to a profile avatar or a Moments post. Unattached assets remain owner-only.
- `PUT /api/v1/users/me/avatar` — attaches an already-uploaded READY image owned by the authenticated user; `GET /api/v1/users/me` returns its `avatarAssetId`.
- `POST /api/v1/moments` — accepts optional `mediaAssetId` alongside the caption; image-only Moments are allowed and the feed returns the media asset ID. Each image asset can be attached to one Moment only.

The Android remote profile-save flow uploads and attaches profile avatars. Moments now use the authenticated remote feed/create/like/comment endpoints; image posts upload a READY asset and attach it to the post. The Moments tab refreshes its feed and obtains fresh five-minute signed image URLs when opened; clients must not persist signed URLs as permanent identifiers. Malware/content moderation, orphan cleanup, retention policy, migration review, and production storage tests remain outstanding. The `MediaAsset` Prisma model and associations require Prisma client regeneration plus a reviewed migration (or the documented `db:push` flow on a controlled environment) before deployment.

## Agency commission and publisher weekly bonus

The agency policy API exposes the supplied SoMatch table as server-owned rules:

- Agency diamond bands: N 0–1M = 40%, F 1–5M = 42%, E 5–10M = 45%, D 10–30M = 48%, C 30–50M = 51%, B 50–100M = 54%, A 100–200M = 57%, S 200M+ = 60%.
- Active publisher weekly bonus: the 18 supplied thresholds from 5,000 through 50,000,000 eligible diamonds; the bonus is 80% of the eligible weekly diamonds once the minimum threshold is reached.

Endpoints:
- `GET /api/v1/agency/policies` — public commission and weekly bonus rules.
- `GET /api/v1/agency/me` — current membership, recorded agency periods and weekly bonus statements.
- `POST /api/v1/agency` — create an agency and owner membership.
- `POST /api/v1/agency/:agencyId/members` — owner/admin adds a publisher or admin.

The source images do not define a calendar period for agency targets, an operational definition of an “active publisher”, or the gift-to-diamond settlement rules. Therefore agency periods and publisher weekly bonus statements are persisted as auditable records but are not fabricated from client input. The 80% calculation applies only when the platform's trusted gift/ledger pipeline records an active publisher's eligible weekly diamond total. Gift settlement, bonus approval/payment, fraud controls and admin review must be connected before real balances or payouts are enabled.

## Google Play RTDN setup

Create a Pub/Sub topic and configure the Play Console Real-time developer notifications integration to publish to it. Create an authenticated push subscription targeting `/api/v1/billing/play/rtdn`, select a dedicated service account, and set its exact email plus the configured OIDC audience in the backend environment. Grant the Play publishing identity the minimum required topic permissions. Apply migration `202612140007_play_rtdn` before enabling delivery. Delivery is at-least-once; message IDs are stored uniquely and failed/unlinked subscription events return 503 so Pub/Sub can retry. Voided-purchase events are durably recorded but require a reviewed refund/chargeback reconciliation workflow before any balance adjustment.

## Google Play voided-purchase reconciliation

RTDN `voidedPurchaseNotification` messages are persisted as `PlayVoidedPurchase` records and do not change balances on webhook receipt. Configure `WALLET_RECONCILIATION_ADMIN_USER_IDS` as a comma-separated allowlist of trusted Joyo administrator UUIDs. Authorized admins can list pending notices at `GET /api/v1/admin/billing/play/voided-purchases` and reconcile an item with `POST /api/v1/admin/billing/play/voided-purchases/{id}/reconcile` using `{"action":"REVERSE"}`, `{"action":"REVIEW"}`, or `{"action":"IGNORE"}`. REVERSE is restricted to a matched, completed Google Play coin credit and writes a compensating ledger entry in the same serializable transaction as the wallet adjustment. If the refunded coins were already spent, the wallet may become negative to represent the outstanding balance rather than silently losing the debt. VIP and unmatched purchase notices require manual review. Protect the allowlist as a production secret and apply migration `202612140008_play_voided_reconciliation` before enabling these routes.

## Withdrawal review and manual payout confirmation

The same server-side `WALLET_RECONCILIATION_ADMIN_USER_IDS` allowlist protects:
- `GET /api/v1/admin/wallet/withdrawals?status=PENDING` — lists pending requests and decrypts IBAN only for allowlisted admins.
- `POST /api/v1/admin/wallet/withdrawals/{id}/review` with `{"action":"APPROVE"}` or `{"action":"REJECT"}`.
- `POST /api/v1/admin/wallet/withdrawals/{id}/mark-paid` with a real bank transfer reference after the transfer is completed externally.

Rejecting a request returns the reserved diamonds with a compensating ledger entry in one serializable transaction. Approval keeps the reservation in place; marking PAID is a separate explicit confirmation and does not initiate a bank transfer. Never mark a request paid before verifying the external transfer. Migration `202612140009_withdrawal_review_settlement` adds audit and settlement fields.


## Server-authoritative room gift settlement

`POST /api/v1/rooms/{roomId}/gifts` settles one gift using the authenticated sender, a recipient who is also a current room member, and a required `x-idempotency-key`. The backend owns the gift price/reward catalog; it ignores no client-provided amount because no amount fields are accepted. Sender coin debit, recipient diamond credit, both ledger rows and the gift record commit in one serializable transaction. Replays with the same key and identical gift details return the original settlement; reusing the key for different details is rejected. The Galaxy Jet is VIP-gated server-side. The existing catalog rates are retained: 15/12, 40/32, 60/48, 150/120, 350/280 and 500/400 (coin cost / diamond reward).

This implements direct host gift settlement only. Agency commissions and weekly publisher bonus accrual are deliberately not inferred from the commission table: the source policy does not define the commission period, eligible gross/net basis, or agency-vs-host split. Those must be explicit before money-like balances are credited. Android's room-gift repository now calls this endpoint and applies the returned server balances to its local cache; the app still requires a successful Android build and live API integration test before release. Apply migration `202612140010_room_gift_settlement` (or run the documented schema synchronization on a disposable environment) before deploying.


## Voice-room block enforcement

Room discovery hides rooms containing users blocked by the requester in either direction. Join and token-refresh requests are rejected when a blocked peer is already a room member. This is an API admission guard; it does not forcibly disconnect participants already connected to LiveKit when a new block is created. The token endpoint respects the profile's hidden-room-identity setting for the participant display name and assigns hidden participants a room-scoped opaque LiveKit identity; the REST roster likewise returns `Gizli Kişi` and opaque participant keys rather than account UUIDs. Room discovery is limited to 60 requests/minute and room closure to 5 requests/minute; join, leave, token, roster and moderation endpoints have their own route limits.


## Privacy-aware public profile

- `GET /api/v1/profiles/{userId}` returns a deliberately limited public profile projection for an authenticated, email-verified viewer.
- The response does not include the target account UUID, email address or birth date. When `anonymousEverywhere` is enabled, `displayName` is `Gizli Kişi`; when `hideAge` is enabled, `age` is null.
- `protectProfile` currently denies every non-owner with HTTP 403; friend exceptions are not implemented. `hideCharmLevel` and `hidePublisherBadge` are exposed as visibility booleans only; the endpoint does not return progression or agency values.
- Profile reads are rate-limited to 60/minute and responses use `Cache-Control: private, no-store`. Privacy preference GET/PATCH responses also disable caching and vary on Authorization.
- Android has the Retrofit response contract, but the profile UI is not yet wired to this endpoint. See `docs/PRIVACY_API_TEST_MATRIX.md`; test cases are authored, not executed.


### Moments public profile preview

The Moments feed includes a profile-preview action backed by `GET /api/v1/profiles/:userId`. It renders only the server-allowlisted public profile summary, honors protected-profile denials, shows a loading state, and discards stale profile responses. This does not yet resolve the separate raw account-ID exposure in Moment/comment DTOs.


### Opaque social actor references

The authenticated Moments and comment APIs now add viewer-bound, 12-hour encrypted `actorRef` values. New profile and direct-message routes accept these references and return allowlisted profile/message projections without account UUIDs. Android DTO, Retrofit and repository support is present. This is an additive migration: legacy `authorId` / `userId` fields are still returned because Room storage, feed filtering, profile actions and chat navigation still consume UUIDs. See `docs/SOCIAL_ACTOR_REFERENCE_CONTRACT.md`. No build or integration test has been run for this change.


Android persists the optional Moment `actorRef` in Room schema version 7 (non-destructive 6→7 migration). Fresh Moments use the opaque-reference profile endpoint; older cached rows temporarily fall back to the legacy UUID endpoint. The Moments chat action now prefers actorRef and opens a dedicated UUID-free chat screen backed by actor-reference profile/message APIs. Friend-list conversations and blocked-list local Room flows still use legacy UUID paths. Fresh Moment cards and comment actions now use actorRef for friend requests, blocks, reports and profile navigation. Raw UUID fields remain in feed/comment DTOs for compatibility until every remaining consumer migrates.


Actor-reference helper tests are available with `npm run test:social-actor-ref`; push-token hashing/encryption tests are available with `npm run test:push`. Neither test command has been executed in this environment.


The actor-reference chat UI includes isolated ViewModel state, safe 401/403/404/429 handling, expired-reference recovery through a Moment feed refresh, and a Compose instrumentation test specification. Actor-message database queries use a minimal column projection; API responses omit sender/recipient UUIDs. The UI test and all build/typecheck/integration validation remain unexecuted.


### Actor-reference friend, block and report actions

Authenticated action routes now accept viewer-bound encrypted actor references for friend requests, accepting incoming requests, block/unblock and user reports. Friend and incoming-request list responses now return viewer-bound actorRef without raw peer UUIDs. Android uses the opaque reference as the transient UI identity; it is not a database account ID. The Android Retrofit/repository/ViewModel layers expose these actions, and fresh Moments cards wire friend-request and block. The report-by-reference method is wired to the user-facing reason-selection dialog. Report creation and auto-block are committed atomically. Tests and builds have not been executed.


### Blocked-list actor references

The blocks list now returns a viewer-bound encrypted actorRef and applies the account-wide anonymous display name preference. Android carries the optional reference through its transient blocked-user view model and prefers actor-reference unblock. The legacy userId field and fallback remain for cached-client compatibility. The actor-reference unblock endpoint is rate-limited. Compose tests cover reference and legacy paths but have not been run.


### Friends and requests

The friends and incoming-request projections now provide viewer-bound actor references and masked display names. Android's Messages contacts view refreshes these projections when opened, and accept/decline actions use actorRef endpoints. Accepted friend chat opens through actor-reference profile and message APIs. The local Room friend list is retained as a fallback if remote reads fail. Legacy identifiers remain in the projection for existing voice-call compatibility; removal is pending a call-flow migration.


Friend-list hardening (2026-12-23): accepted-friend and incoming-request projections are now UUID-free. The Android list uses actorRef as a transient identifier and guards overlapping refreshes against stale-response replacement. The legacy local-only audio-call path is hidden/blocked for these actor-reference peers until a server-authoritative call invitation and session API is implemented. No tests or builds are claimed as executed.


### Direct-call invitation phase 1

Backend schema and authenticated APIs now define short-lived direct AUDIO invitations with accepted-friendship enforcement, block checks, 45-second expiry, duplicate-ringing protection, callee-only accept/decline, caller-only cancel, rate limits and masked caller names. Android Retrofit DTOs and repository methods are included. This is invitation signaling only: acceptance does not create a LiveKit 1:1 room or issue media credentials. Prisma migration/client generation, builds and tests remain outstanding.


### Direct-call LiveKit media authorization phase 2

Accepted direct-call invitations now have a dedicated media-token endpoint. It issues five-minute, invite-scoped LiveKit tokens to either participant only, uses an opaque HMAC identity and deterministic private room name, masks anonymous display names and restricts publication to microphone sources. Either participant can end the call; backend state transitions to ENDED and LiveKit room deletion is attempted. Android API/repository transport is added, but UI SDK connection wiring, Prisma migration/client generation, builds and two-device tests remain outstanding.


### Direct-call Android session lifecycle phase 3

Added participant-authorized call-status polling and Android ViewModel methods for outgoing invitation, bounded acceptance polling, incoming acceptance, LiveKit token retrieval, microphone toggle and call end. Both call paths connect through the existing LiveKitVoiceRoomSession using backend-issued short-lived credentials. Microphone remains disabled until explicit user action. Incoming-call UI and local notifications were subsequently wired; FCM delivery, Android build and two-device tests remain outstanding.


Direct-call signaling hardening: accepted friendship checks are symmetric, reverse-direction pending invitations are rejected, and invitation creation is serialized by a transaction-scoped PostgreSQL advisory lock keyed by the sorted participant pair. This protects the one-pending-call invariant across concurrent API instances. Runtime database behavior and concurrency tests have not yet been executed.


### Firebase Cloud Messaging for incoming calls (backend scaffold)

The backend now has authenticated Android device-token registration/removal at `POST/DELETE /api/v1/push/devices`. Tokens are stored AES-256-GCM encrypted, indexed by SHA-256 hash, never returned by the API, and redacted from request logs. A successfully created direct-call invitation triggers a best-effort FCM HTTP v1 notification with generic lock-screen text and only the invite ID/event type in data. Delivery failure does not roll back invitation creation; the foreground authenticated inbox remains the fallback. Invalid/unregistered FCM tokens are pruned.

Configure `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON` and a base64 32-byte `FCM_TOKEN_ENCRYPTION_KEY` as hosting secrets. The Android Firebase Messaging dependency/service and authenticated token registration lifecycle are not yet implemented. The additive `PushDeviceToken` Prisma model requires Prisma client generation and a reviewed database migration/schema sync before these routes can run. No Firebase credentials are committed, and FCM is not yet verified end-to-end.


Direct-call response hardening: incoming inbox results omit callers blocked in either direction. Callee acceptance rechecks the current friendship and block state transactionally with the RINGING→ACCEPTED transition. Caller cancellation cannot relabel an already-expired invitation as CANCELLED. These are code changes only; no concurrent database/API tests have been run.


Android FCM client integration: Firebase Messaging is now included in the Android version catalog and app dependencies. `JoyoFirebaseMessagingService` receives token refreshes and call-invite events; `JoyoPushRegistration` registers tokens on authenticated session activation using the existing authenticated Retrofit client. Tokens are associated with the `X-Device-Id` and the backend logout endpoint removes only that user's token for the logged-out device. Notification taps launch MainActivity; the existing resumed inbox polling remains the source of truth and no call is auto-accepted. The Firebase Android app must be configured in Firebase Console for the exact application ID in Gradle, and `google-services.json` must be supplied privately. No Firebase configuration file or credentials are committed.


## Direct-call push notifications (FCM)

The Android FCM client scaffold is now present: Firebase Messaging dependency/service, authenticated token registration and startup synchronization are wired. The exact Firebase Android package is the Gradle `applicationId` `com.aistudio.karsima.mxtqzp` (not the Kotlin namespace). Install the Firebase Console-generated `app/google-services.json` privately. The backend requires `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON` and a base64-encoded 32-byte `FCM_TOKEN_ENCRYPTION_KEY`; keep these only in the hosting secret manager. The Android HTTP interceptor sends `X-Device-Id`, and logout revokes only that user's push tokens for the same device. Notification text is generic and tapping it opens the app without accepting the call. See [Android FCM setup and release gate](../docs/FCM_ANDROID_SETUP.md).

FCM is not yet production-enabled: Prisma client generation, a reviewed additive database migration, backend/Android builds, Firebase credentials and two-device/terminated-app delivery tests remain outstanding. Foreground authenticated inbox polling remains the fallback. Do not run a production schema sync or migration until the database and migration history are reviewed.


### Android notification permission and token-refresh behavior

- Android 13+ asks for `POST_NOTIFICATIONS` through a separate optional action on the onboarding permissions screen; microphone consent remains independent.
- Declining notifications does not block onboarding or authenticated in-app incoming-call polling.
- Firebase token refresh uses `goAsync()`, finishes its pending result in a `finally` block, and limits the best-effort registration attempt to eight seconds. If it fails, the authenticated app-start token sync retries on the next launch.
- This is source-level behavior only until Android builds and device-level FCM tests pass.

### FCM sender concurrency and configuration

- FCM sends are processed in batches of at most ten concurrent device requests; all devices are retained across batches.
- If FCM is enabled, project ID, service-account JSON and a valid base64 AES-256-GCM key are required together. The service-account project ID must match the configured Firebase project.
- FCM configuration is validated at backend startup; do not place service-account credentials or encryption keys in source control.
- Container startup no longer runs `prisma db push`. Schema changes must be applied as a separately reviewed release step.

- Run `npm run test:fcm-config` to exercise FCM environment validation before enabling the sender.

### Health checks and process lifecycle

- `GET /health/live` is a dependency-free liveness endpoint for container restart checks.
- `GET /health/ready` checks PostgreSQL and, when configured, Redis. It returns HTTP 503 when a required dependency is unavailable. `GET /health` remains a compatibility alias for readiness.
- Health responses are not cacheable and expose only dependency state, never credentials or connection strings.
- SIGTERM/SIGINT close Fastify gracefully; the retention timer, Redis client and Prisma client are closed through lifecycle hooks.
- Expired-account cleanup starts after the listener is ready and uses a PostgreSQL transaction advisory lock so API replicas do not run the deletion simultaneously.
- Run `npm run test:health` for the dependency-state helper tests.

- Each PostgreSQL/Redis readiness probe has a 2.5-second timeout; a stalled dependency yields HTTP 503 instead of hanging the health endpoint.


### Push-token logout race protection

FCM token registration and authenticated-device logout share a PostgreSQL transaction advisory lock keyed by account and installation. Registration rechecks the exact access-token refresh-session ID after acquiring the lock. This closes the late-token-refresh race: a registration that runs after logout sees the revoked session and is rejected; a registration that wins the lock first is removed by the following logout transaction. The lock is transaction-scoped and does not serialize unrelated devices. This change is code-only until backend build and concurrent PostgreSQL integration tests pass.


Android incoming-call notification lifecycle: once the authenticated in-app incoming-call prompt is visible, the matching OS notification ID is cancelled to avoid a duplicate alert. The prompt and server-authoritative accept/decline flow remain available independently of notification permission. Android compilation and notification behavior still require device verification.


## Legacy Express sample adaptation

A review of the separately supplied Express/Socket.IO sample and its feature-by-feature mapping to JOYO's existing Fastify/Prisma/LiveKit architecture is documented in [`docs/LEGACY_EXPRESS_SERVER_ADAPTATION.md`](../docs/LEGACY_EXPRESS_SERVER_ADAPTATION.md). The sample is not a second backend to import; JOYO's existing discovery/matching routes are the target adaptation. Discovery remains disabled for production until migration, Prisma Client generation, build and integration validation are complete.


The Android navigation now includes a dedicated Keşfet tab. It uses the server's viewer-bound actorRef for LIKE/PASS, displays the latest mutual matches, and hands a match to the existing actor-reference chat flow. Profile avatars are not yet rendered in this first screen pass; the UI deliberately does not use raw media URLs. Compose tests are authored but no Gradle build or device test is claimed.


Discovery UI follow-up: the profile card now exposes a confirmation step for blocking and a reason selector for reports. These actions reuse the existing actor-reference moderation endpoints; after success the ViewModel refreshes discovery and match lists so blocked/reported accounts disappear. Compose tests cover swipe dispatch, empty/error recovery and match-to-chat handoff; moderation dialog behavior still needs device/UI test execution.


## Publisher weekly quota (migration pending)

- `GET /api/v1/publisher/quota` returns the current UTC Monday–Monday period, active publisher status, eligible settled room-gift diamonds, recorded microphone seconds, configured plans and claim state.
- `POST /api/v1/publisher/quota/:planId/claim` atomically rechecks publisher membership and both thresholds, credits the diamond wallet, writes a wallet ledger entry and creates the unique weekly claim in one serializable transaction.
- Admin plan management: `GET /api/v1/admin/publisher/quota-plans`, `POST /api/v1/admin/publisher/quota-plans`, and `PATCH /api/v1/admin/publisher/quota-plans/:planId`. These routes use the existing `WALLET_RECONCILIATION_ADMIN_USER_IDS` server-side UUID allowlist; client-supplied role flags are ignored.
- The initial `Başlangıç` plan is 500 eligible diamonds + 120 microphone minutes for a 50-diamond reward.
- `PublisherMicTime` is server-owned data. Client-supplied durations are never accepted. **LiveKit track-published/track-unpublished webhook accounting is not yet connected**, so microphone time remains zero until that trusted event pipeline is implemented; quota claims requiring microphone time will correctly fail.
- The additive Prisma migration is committed but has NOT been applied. Run Prisma validation/client generation and test against a disposable PostgreSQL database before deployment. Do not use `db push` as a substitute.


Publisher quota audit endpoints:
- Publishers can inspect their own paginated reward history at `GET /api/v1/publisher/quota/history?page=1&pageSize=20`. Responses are private/no-store and never accept a user ID from the client.
- Allowlisted administrators can inspect paginated claim records at `GET /api/v1/admin/publisher/quota-claims?page=1&pageSize=25`. The response exposes only claim identifiers, publisher IDs, plan labels, week boundaries, reward amounts and timestamps.
- Claim IDs are validated as UUIDs before database access. The wallet claim transaction first ensures a `WalletAccount` exists, then credits its existing `diamondBalance` and writes a matching `WalletLedgerEntry`; no parallel balance column is introduced.
- Microphone session duration helpers reject invalid/reversed timestamps, floor partial seconds, and reject unsafe accumulated totals. They are preparatory primitives only: verified LiveKit webhook ingestion is not yet connected, so microphone seconds are not currently accrued from live rooms.


### LiveKit publisher microphone accounting

- Configure the LiveKit webhook URL as `/api/v1/webhooks/livekit` and send the `application/webhook+json` content type. The endpoint verifies the Bearer JWT issuer/signature and SHA-256 digest of the exact raw request body.
- `track_published`, `track_unpublished`, `track_muted`, `track_unmuted` and `participant_disconnected` are processed. Muted intervals are excluded; microphone source is required for track events. Room-scoped opaque participant identities, including account-wide anonymous identities, are resolved against current room membership.
- Webhook payload hashes are stored under a unique constraint for duplicate delivery protection. Member-level advisory locks, event timestamps and active track SIDs protect against replay, stale ordering and unrelated track-unpublish events.
- Completed sessions are split at UTC Monday boundaries before incrementing `PublisherMicTime`; client-submitted microphone duration is never accepted.
- Apply the new migration `202612230002_livekit_mic_webhooks` only after review in a disposable database. The migration is committed but not applied.


## Room moderation endpoints

All moderation endpoints require an authenticated, verified room member and use room-scoped opaque participant keys for member targeting.

- `POST /api/v1/rooms/:roomId/moderation/mute` — body: `{ participantKey, muted, reason? }`
- `POST /api/v1/rooms/:roomId/moderation/kick` — body: `{ participantKey, reason? }`
- `POST /api/v1/rooms/:roomId/moderation/ban` — body: `{ participantKey, durationHours: number | null, reason? }`; returns an opaque `actionId`.
- `POST /api/v1/rooms/:roomId/moderation/unban` — body: `{ actionId }`; use the ban action ID rather than exposing a hidden user's account ID.
- `POST /api/v1/rooms/:roomId/moderation/moderator` — host-only body: `{ participantKey, moderator, reason? }`.
- `GET /api/v1/rooms/:roomId/moderation/actions?limit=30&before=<ISO date>` — host/moderator audit history.

Room bans are checked before membership creation and again inside the serializable join transaction. Mute state is persisted and reflected in both newly issued LiveKit tokens and connected participant permissions.


## Google sign-in and Play Billing setup

- Android Google sign-in uses Credential Manager with `GOOGLE_WEB_CLIENT_ID` as the server client ID. Set the identical Web application OAuth client ID in Android build secrets and backend hosting secrets. Register the Android OAuth client with application ID `com.aistudio.karsima.mxtqzp` and the actual signing-certificate fingerprints.
- The backend verifies Google ID tokens against that audience at `POST /api/v1/auth/google`; first-time Google registration requires an 18+ birth date and explicit KVKK acceptance.
- Play purchase flows attach a SHA-256 obfuscated JOYO user reference; the backend compares it with Google Play's `obfuscatedExternalAccountId` before first-time wallet credit or VIP activation.
- Play Billing product IDs are fixed in source: INAPP `joyo_coins_100`, `joyo_coins_300`, `joyo_coins_750`; SUBS `joyo_vip_monthly`, `joyo_vip_plus_monthly`. Create matching products and active subscription base plans in Play Console.
- For receipt verification, set `GOOGLE_PLAY_PACKAGE_NAME=com.aistudio.karsima.mxtqzp` and `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` in backend secrets. Grant the service account Android Publisher access to this exact Play app. Never place the JSON key in Android or Git.
- Configure Pub/Sub authenticated push only after the RTDN migrations are reviewed/applied and set `GOOGLE_PLAY_RTDN_PUSH_AUDIENCE` plus `GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL`.
- Source integration is not a completed provider setup. OAuth consent/testing, Play Console product publication, license-test purchases, RTDN delivery, backend build, Android build and device testing remain external release gates. See [`docs/GOOGLE_INTEGRATION_TEST_PLAN.md`](../docs/GOOGLE_INTEGRATION_TEST_PLAN.md).


## Local test-service commands

From `backend/`:

- `npm run test:services:up` starts the isolated PostgreSQL 16 and Redis 7 containers and waits for health checks.
- `npm run test:services:check` performs read-only PostgreSQL readiness and Redis PING checks.
- `npm run test:services:down` stops the containers without deleting their named volumes.
- These commands use only `docker-compose.test.yml`; they do not connect to Render or any production database. Do not add `-v` to the down command unless you intentionally want to delete local test data.


For the complete step-by-step local backend and Android verification procedure, see [Local Backend QA Runbook](../docs/LOCAL_BACKEND_QA.md).

## Monthly agency P2/P3 incentive preview

- `GET /api/v1/agency/:agencyId/incentives/monthly` is a read-only, owner/admin-only preview endpoint.
- It aggregates successful room-gift diamond rewards for direct active publisher memberships within the Istanbul calendar month, starting no earlier than each publisher’s agency join timestamp. Child-agency production is not rolled into a parent agency in this first version, preventing accidental double counting. Inactive user accounts are excluded; the query returns only aggregate totals and never exposes individual publisher earnings.
- P2 reference tiers are 9,850,000 diamonds => 3% and 10,070,000 => 4%; the 2% base tier is provisional because the reference image did not show its qualifying threshold.
- P3 reference tiers are 37 active publishers => 1% and 38 => 2%. The first-pass active definition is at least 10,000 eligible gift diamonds per publisher in the month. This is provisional and must be approved/versioned before financial settlement.
- The endpoint returns estimated reward diamonds only. USD/TRY conversion, finalized periods, wallet credits, and payouts are deliberately disabled until finance policy and audit-ledger requirements are approved. Hierarchy commission settlement is a separate admin operation, uses the same Istanbul month boundaries, excludes pre-membership gifts and inactive accounts, and handles concurrent retries idempotently. It creates `ACCRUED` commission records only; it does not credit wallets or create completed wallet-ledger entries. A separately approved, audited payout workflow is still required. The response includes the exact Istanbul `periodStart`/`periodEnd`, processed record count, and a string-valued `totalAccruedDiamonds` for reconciliation. Each record stores policy version `hierarchy-commission-v1`; changing rates later must use a new policy version rather than silently rewriting prior accruals. The P3 threshold is counted against unique publisher accounts with at least the configured monthly diamond minimum; the query excludes inactive user accounts.
- The Android screen reads the server snapshot; it must not calculate eligibility or award money locally.
- Focused calculation tests: `npm run test:agency-incentives`. Combined agency tests: `npm run test:agency`. Both use the built-in Node test runner through `tsx --test`. Hierarchy commission settlement now uses the same `Europe/Istanbul` month window as the monthly P2/P3 preview; it excludes gifts earned before the publisher joined and excludes inactive user accounts.


## Migration structure preflight

- Run `npm run db:migrations:check` to verify the PostgreSQL migration lock, timestamped directory naming, unique migration timestamps, and non-empty SQL files. This is a read-only filesystem check; it does not connect to a database or apply migrations.
- `npm run preflight` now runs this structural check before Prisma validation, TypeScript compilation and unit tests.
- `npm run preflight:offline` skips Prisma datasource validation for environments that intentionally have no database URL; it still builds and runs unit tests. Neither command applies migrations.
