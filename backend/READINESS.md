# Joyo backend readiness

## Deployment boot path

- The API listens on port 8080 by default and exposes `GET /health`.
- The Docker image builds the TypeScript API and generates the Prisma client.
- Container startup does not run `prisma db push` and does not mutate the database schema implicitly.
- Before deploying schema-dependent routes, create and review the required Prisma migration, apply it as an explicit release step, and verify it against a disposable database. Do not use schema push as a production startup strategy.

## Backend preflight command

- Run `npm run preflight` from `backend/` after setting a valid `DATABASE_URL`. It executes Prisma schema validation, TypeScript compilation, and the unit suite; it does not apply migrations or modify database data.
- The command has been added but has not yet been executed in this session. Successful source commits are not evidence of a passing build or test run.

## Isolated local test dependencies

- `backend/docker-compose.test.yml` provides PostgreSQL 16 and Redis 7 for local testing only; both ports bind to loopback and use explicitly disposable local credentials.
- Start with `docker compose -f docker-compose.test.yml up -d`, then use the connection strings documented in `backend/README.md`. This compose file is not a production deployment manifest.
- No cloud resources, production database, DNS, or paid hosting are changed by this local setup.

## Required environment

Required:
- `DATABASE_URL`
- `JWT_ACCESS_SECRET` (at least 32 characters)

Needed for production registration:
- `RESEND_API_KEY`
- `EMAIL_FROM` (a sender domain verified in Resend)

Optional integrations (enable only after configuring the corresponding provider):
- `GOOGLE_WEB_CLIENT_ID` — required to enable Google sign-in; use the same Web application OAuth client ID in Android Credential Manager and backend verification.

- `APP_ORIGINS` (comma-separated trusted origins)
- `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` (all three must be set together)
- For real Google Play verification: `GOOGLE_PLAY_PACKAGE_NAME` and `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` (service account with Android Publisher access)
- For encrypted payout destination storage: `WALLET_PAYOUT_ENCRYPTION_KEY` (base64-encoded 32-byte key)

Never commit real credentials to GitHub. Set them in the hosting provider's secret/environment settings.

## Startup configuration validation

- `config.ts` validates LiveKit credential pairing and secure URL scheme, Google Play package/service-account JSON, RTDN audience/email pairing, 32-byte payout encryption key, and complete S3 credentials/secure endpoint before the API starts.
- Optional integrations may remain unset for basic API smoke tests; partial configurations fail at startup instead of failing later on a user request.
- Run `npm run test:config` for the environment validation suite. The tests are authored but have not been executed in this session.

## Google identity and Play billing release gate

- Google sign-in source flow exists on Android (Credential Manager) and backend (`POST /api/v1/auth/google`). It is disabled until `GOOGLE_WEB_CLIENT_ID` is set on both sides to the same Web OAuth client ID. Android OAuth client registration must use the exact `applicationId` and signing certificate fingerprints; the Web client ID is the server audience, not the Android client ID. The Android flow now asks the backend whether an account exists before showing first-registration details, uses Google's stable `uniqueId` plus the credential email, and rejects conflicting subject/email links. ID tokens are size-bounded and email verification must be boolean true.
- Google Play Billing source flow exists in Android (`BillingClient` 9.2.1) and backend (`POST /api/v1/billing/play/verify`). The current Android application ID is `com.aistudio.karsima.mxtqzp`; do not assume `com.example` namespace is the Play package name.
- Exact product contract: INAPP `joyo_coins_100`, `joyo_coins_300`, `joyo_coins_750`; SUBS `joyo_vip_monthly`, `joyo_vip_plus_monthly`. Play Console product IDs and active subscription base plans/offers must match.
- Real receipt verification requires `GOOGLE_PLAY_PACKAGE_NAME` and `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` with Android Publisher access. Keep the JSON only in backend secrets. RTDN additionally requires the OIDC audience/email secrets and reviewed RTDN migrations.
- No Google Cloud OAuth setup, Play Console product setup, service-account grant, license test, RTDN delivery, Android Gradle build or backend build has been verified from this repository session. Follow `docs/GOOGLE_INTEGRATION_TEST_PLAN.md` before enabling test purchases.

## Current integration gaps found during repository review

The backend now has a server-owned wallet account, append-only ledger, Google Play purchase-token hash/idempotency records, authenticated JOYO account binding via Play obfuscated external account IDs, Play purchase verification route, and encrypted withdrawal-request storage. Wallet reads and transaction history are served from PostgreSQL. Coin packs are credited only after Google Play Publisher API confirms a completed purchase; subscription receipts are checked through subscriptionsv2. Purchases are consumed/acknowledged after the ledger transaction. Configure the Google Play service account and exact package name before enabling real billing. Wallet responses now calculate VIP entitlement against the expiry timestamp, so an expired subscription is not presented as active; concurrent receipt replays also re-check user, product and order identity before reusing a ledger entry.

Withdrawal requests are disabled for users until `User.payoutVerifiedAt` is set by a separately controlled identity/KYC process. They also require `WALLET_PAYOUT_ENCRYPTION_KEY`. Accepted requests reserve diamonds and remain PENDING for manual review. Allowlisted admin endpoints now support approval, rejection with an atomic diamond refund, and separate manual PAID confirmation after an external transfer; no bank-transfer provider initiates or verifies the transfer automatically. Withdrawal input now validates the Turkish IBAN MOD-97 checksum (not only its shape), and reusing an idempotency key with a different amount or payout IBAN is rejected. Do not mark withdrawals paid automatically.

Android wallet now refreshes its displayed balance and transaction cache from `/api/v1/wallet` and `/api/v1/wallet/transactions`; if the backend cannot provide a wallet, the UI falls back to zero rather than retaining a fabricated local credit. Local-only 1:1 gift transfers and coin-funded VIP activation have been blocked to prevent client-side balance manipulation. The Android app now includes Google Play Billing 9.2.1, establishes a BillingClient connection, queries the configured one-time and subscription product IDs, opens the Play purchase sheet using the selected product and subscription offer token, handles PURCHASED/PENDING updates, re-queries existing purchases on startup, and sends completed purchase tokens to the backend before updating the local wallet cache. The UI exposes purchase actions only when the backend is configured, all catalog products are returned by Play, and localized store prices are available; the wallet displays Play-returned prices rather than relying on hard-coded price labels. This code has not yet been Gradle-built or exercised with Play license-test purchases; verify Billing Library 9.2.1 API compatibility, product/offer configuration, pending purchase recovery and server consume/acknowledge behavior before production release. Subscription tokens are revalidated against subscriptionsv2 on repeat callbacks so renewals can extend the server VIP expiry without issuing duplicate VIP credits; one-time coin token replay remains blocked by the backend ledger; Android re-submits already-seen tokens using a deterministic token-hash idempotency key so transient consume/acknowledge failures can be retried without a second credit. HTTP 408/425/429/5xx responses remain pending for retry; non-retryable receipt conflicts are surfaced. Subscription auto-renewal state is returned from the authoritative subscriptionsv2 line item rather than assumed true.

Important remaining economy integration: Android wallet screens and most gift/VIP flows still use local Room state in the current app architecture. They must be switched to server-authoritative endpoints before production balances can be trusted. The backend now has atomic server-side room gift settlement with idempotency, server-owned pricing, sender coin debit, recipient diamond credit and ledger entries. Android still needs to route its gift UI through this endpoint. Agency commission distribution and weekly publisher bonus accrual remain incomplete pending explicit settlement-period and gross/net rules. Google Play RTDN and allowlisted manual reconciliation of matched coin-pack voids are implemented, but VIP refunds, unmatched voids, automated dispute workflows and payout settlement still require work. Weekly bonus/mission claims remain unavailable.

The backend exposes the Android room-token route `/api/v1/rooms/{roomId}/token` and host-only promote/demote endpoints. Promote/demote now query the active LiveKit room participant list and call `RoomService.UpdateParticipant` to change `canPublish` immediately for connected users. If LiveKit permission synchronization fails, the persisted membership change is rolled back and the API returns `503 VOICE_PERMISSION_SYNC_FAILED`; disconnected users receive the persisted role when they next request a token. This server-side implementation still requires a configured LiveKit project and two-device integration tests before production voice moderation is considered verified.

Android-compatible read endpoints `/api/v1/agencies/tier-policy` and `/api/v1/agencies/weekly-bonus` have been added. Weekly bonus claiming is intentionally not implemented until a server-side wallet ledger and idempotent credit transaction exist; the claim route must not be treated as available.

Google Play RTDN is now received through an OIDC-authenticated Pub/Sub push route. Notification message IDs and payloads are persisted in `PlayRtdnEvent`; subscription lifecycle events re-fetch the authoritative subscriptionsv2 resource and refresh the matching VIP entitlement without issuing a second purchase credit. Failed/unlinked notifications remain retryable. Voided-purchase notices are stored for manual reconciliation only; automated refund/chargeback ledger reversals are deliberately not enabled. Configure `GOOGLE_PLAY_RTDN_PUSH_AUDIENCE` and `GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL`, and configure the Play Console topic plus authenticated Pub/Sub push subscription. Container startup does not apply schema changes. Review and apply migration `202612140007_play_rtdn` as an explicit release step before enabling delivery.

## Validation still required

- Run `npm ci` (or `npm install` if no lockfile is present), `npm run db:validate`, and `npm run build` in the backend build environment.
- Deploy to a fresh disposable PostgreSQL database and confirm `/health` returns HTTP 200 with `database: connected`.
- Build the Android debug APK and run JVM/Robolectric tests in Android Studio or AI Studio.
- Exercise registration, email verification, login, refresh, profile update, room create/join/leave and social routes against the deployed API.
- Run `npm run db:validate` and `npm run build` after installing backend dependencies; this environment has not run those checks.
- Apply migration `202612140006_wallet_payments` to a disposable database and verify wallet creation, purchase-token replay rejection, balance/ledger atomicity, withdrawal reservation, and concurrent idempotency.
- Test Google Play receipts using license-test purchases and a real configured Android Publisher service account.
- Do not call the app production-ready until Android wallet/gift flows use the server ledger, payout review/settlement and refund paths exist, and the remaining moderation, storage/media upload and real-time voice authority flows are tested.

Play voided-purchase reconciliation now has a durable queue and allowlisted admin endpoints. RTDN voided notices are stored without automatic wallet mutation. A trusted administrator can reverse only a matched, completed coin-pack credit; the original credit and compensating negative ledger entry remain auditable, and spent refunded coins can produce a negative wallet balance (recorded debt). Unmatched notices and VIP/subscription voids stay in manual review. The earlier RTDN-only note above describes webhook ingestion; the admin reconciliation flow is documented below. Configure `WALLET_RECONCILIATION_ADMIN_USER_IDS`. Container startup does not apply schema changes. Review and apply migration `202612140008_play_voided_reconciliation` as an explicit release step. The allowlist must contain only trusted admin user UUIDs; no client-provided role can grant access.

Withdrawal operations now have allowlisted admin review endpoints. Admins can inspect pending requests (including decrypted IBAN), approve or reject them, and separately mark an approved request paid with an external bank-transfer reference. Rejection atomically refunds reserved diamonds and creates a compensating ledger entry. This is a manual workflow only; no bank/payment provider integration or automatic transfer exists. Configure `WALLET_RECONCILIATION_ADMIN_USER_IDS` and protect the payout encryption key. Container startup does not apply schema changes. Review and apply migration `202612140009_withdrawal_review_settlement` as an explicit release step.


## Room gift settlement

`POST /api/v1/rooms/{roomId}/gifts` accepts `recipientId`, `giftType` and a unique `x-idempotency-key`. Both users must be current members of the active room. The server controls the coin cost and diamond reward; sender debit, recipient credit, two ledger entries and gift history commit atomically. The Galaxy Jet requires an active VIP entitlement. Android's room-gift API DTO and VoiceAgencyRepository now call this endpoint and apply server-returned balances to the local cache. The Android build and live integration test have not yet been run. Agency commission accrual is not enabled until the commission basis and accounting period are explicitly defined. Apply `202612140010_room_gift_settlement` in Prisma Migrate environments.


## Latest repository work (2026-12-15)
- Hidden room identity now uses a room-scoped HMAC-derived LiveKit participant identity instead of the account UUID, while the visible participant name is `Gizli Kişi`. Existing room permission synchronization resolves the same opaque identity, so host seat promotion/demotion continues to target the correct LiveKit participant. The setting cannot be changed while the user is a member of any active room; the user must leave and rejoin for the new identity to take effect.
- Limitation: this masks the LiveKit participant identity and name; it does not guarantee anonymity against platform operators, backend administrators, payment records, or information a user voluntarily reveals. The room listing DTO still contains the room host account ID and needs a separate client-compatibility review before safely redacting host identity.


- Added authenticated progression endpoints. Server wealth XP is currently derived from successfully settled room gifts sent by the user (sum of server-stored coin costs); charm XP is derived from received room gifts. The hidden-identity toggle is persisted in `Profile.hiddenRoomIdentity` and the server rejects enabling it below 40,000 server-derived wealth XP. This intentionally does not trust Android's local XP value.
- Android's hidden-identity toggle now reads the server progression and persists the setting remotely whenever the API client is configured; without a configured API it retains the local demo/offline behavior. A full remote progression refresh on every app/session start and server-side XP coverage for non-room-gift progression sources remain follow-up work.


- Added server-side active LiveKit participant permission synchronization for host seat promotion/demotion. Existing connected participants are updated through the LiveKit RoomService API; membership changes roll back if the LiveKit permission update fails.
- Added the `Profile.hiddenRoomIdentity` database flag and use it as the LiveKit participant display name source (`Gizli Kişi` when enabled). The flag defaults to false. A user-facing, entitlement-checked privacy preference endpoint and Android settings synchronization are not yet implemented; do not claim that users can currently enable this server-side setting.
- The repository's Render service currently points to `https://github.com/zetsu58/Joyo`, not `https://github.com/zetsu58/Joyo-turkish`, and its configured commands are root-level `npm install` / `npm start`. Do not deploy this repository to that service until its source and monorepo `backend` build configuration are corrected. The current Render Postgres instance is on the free plan and reports an expiry date; verify its lifecycle in the dashboard before production data is stored.
- Backend build, Prisma validation, Android Gradle build, physical-device tests, Play license tests and live API verification have not been run in this environment. GitHub Actions remains intentionally unused.

## Media storage implementation (2026-12-15)

- Added S3-compatible storage using short-lived presigned PUT and GET URLs. Uploads are owner-scoped, file types are allowlisted (JPEG/PNG/WebP/MP4), byte limits are enforced at presign time, and completion checks the stored object's actual content type and size before marking it READY.
- Added the `MediaAsset` Prisma model and registered `POST /api/v1/media/presign`, `POST /api/v1/media/:assetId/complete`, and owner-only `GET /api/v1/media/:assetId/url`.
- Configure `S3_BUCKET`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`, `S3_REGION`, and optionally `S3_ENDPOINT` in hosting secrets. No storage credentials are committed.
- Android avatar/Moments upload wiring, moderation scanning, orphan cleanup, storage retention and real object-store tests are still outstanding. The API returns 503 until the storage provider is configured.


## Android withdrawal integration (2026-12-15)

- `VoiceAgencyRepository.requestDiamondPayout` now calls `POST /api/v1/wallet/withdrawals` with an idempotency key and does not locally debit diamonds or create a payout unless the server accepts the request.
- After server acceptance, Android refreshes the wallet snapshot and records a local display cache entry for the pending request. The server remains authoritative.
- The client biometric prompt is not treated as KYC. The backend still requires `User.payoutVerifiedAt` and the encrypted payout-storage key; a real KYC process must set that field through a trusted workflow.
- Remaining economy issue: mission coin/diamond rewards and ALTIN store purchases still contain local-only paths in the Android repository. They must be moved to server-owned, idempotent ledger endpoints or disabled for production before real balances are considered fully protected. Weekly bonus claim is declared in the Android API interface but is not yet implemented on the backend.

## Weekly publisher bonus claim — implementation status
`POST /api/v1/agencies/weekly-bonus/claim` is now implemented. It requires an authenticated, email-verified user and an `X-Idempotency-Key`, reads the server-calculated `APPROVED` bonus, atomically marks it `CLAIMED`, credits the wallet diamond balance, and creates a `PUBLISHER_WEEKLY_BONUS` ledger entry. The client cannot choose the amount. Retries with the same key return the original ledger result. Production readiness still requires applying Prisma migrations and testing with the configured database; no runtime or integration test has been run in this workspace.

## Android media upload client
The Android API DTOs and `MediaUploadRepository` implement the presign → direct storage PUT → server completion verification → temporary read URL flow. The direct PUT client does not forward the app bearer token to the storage host. JPEG/PNG/WebP are accepted with a 10 MiB client-side cap. Do not persist the returned five-minute URL as a permanent identifier. The authenticated read endpoint permits cross-user access only for assets attached to a profile avatar or Moments post; unattached assets remain owner-only. Profile avatar upload is wired into remote profile saving, and the Moments tab is wired to remote feed/create/like/comment operations. Build and real S3/R2 tests remain outstanding.


## Durable media associations (2026-12-15)

- Added nullable, unique media-asset associations for profile avatars and Moments images. The media URL endpoint now allows the owner or an authenticated user to resolve an asset only after it is attached to a profile avatar or Moments post; unreferenced assets remain owner-only.
- Added authenticated `PUT /api/v1/users/me/avatar` to attach an already-uploaded READY image owned by the caller. Profile `GET /api/v1/users/me` now returns `avatarAssetId`.
- Moments create accepts an optional caller-owned READY image asset ID; feed/create responses expose `mediaAssetId`. Image-only Moments are allowed. An asset can be attached to at most one Moment.
- Android remote profile saving uploads local avatar files, attaches the READY asset, and resolves a fresh signed URL for the profile cache.
- Moments tab now fetches the authenticated remote feed on entry, resolves fresh image URLs, creates text/image posts, persists active-room association, and uses server-authoritative like/unlike plus comment list/create endpoints. The Android comment dialog loads the server comment list and refreshes it after a successful submission. Authors can delete only their own remote Moments; other users can submit a rate-limited report, stored against the post author with the Moment ID retained in report details. Reporting a Moment also blocks its author for the reporter. Server-backed user blocks now persist in PostgreSQL, sync from Android block/unblock actions, hide blocked peers' Moments, and prevent direct messages, Moment likes/comments and friend requests across a block. Local Room cache remains the UI source of truth after sync.
- Signed media URLs expire after five minutes; the feed refreshes when the Moments tab opens and every four minutes while the screen is in the foreground. Background/resume behavior, network retry UX and real-device validation remain outstanding.
- Schema changes require Prisma client regeneration and a reviewed database migration, or the controlled `prisma db push` startup flow used by this backend, before deployment. No build, migration, storage-provider, or device test was run in this change.

## Server-backed user blocks (2026-12-15)

- Added the PostgreSQL `UserBlock` relation and migration `202612150001_user_blocks`.
- Added authenticated block-list, block and unblock endpoints. Android block/unblock actions call the API before changing the local cache.
- Moments feed and comment lists filter blocked peers; likes, comments, direct messages and friend-request create/accept operations reject blocked pairs.
- A Moment report also creates a persistent block from reporter to post author.
- Migration is committed but has NOT been applied to a database. Run `npm run db:migrate:deploy` only after reviewing the target database and confirming it is the intended environment. Cross-device rendering of the blocked-users screen and runtime tests remain outstanding.


## Cross-device blocked-user list sync (2026-12-15)

- The authenticated Android blocked-users screen now fetches the server-authoritative list whenever the screen is opened, instead of relying only on the current device's Room cache.
- The block-list response includes only display fields needed by the screen (user ID, username, city and country); no email or private account fields are returned.
- Unblock actions refresh the server list after a successful API response. The local-only/demo path continues to read the Room cache when no backend API is configured.
- This change has been committed but has not been Android/Node built or exercised against a multi-device account. The PostgreSQL UserBlock migration still must be applied before the endpoint can operate against a fresh database.


## Voice-room block enforcement (2026-12-15)

- Room discovery now omits rooms containing a user blocked in either direction by the requesting user.
- Join and LiveKit token refresh routes reject a room when any current member has a block relationship with the requester, preventing blocked pairs from continuing into a room through the API.
- LiveKit token display names now honor the server-side hidden identity flag consistently with the join response.
- This is server code only; no backend build, database migration, or two-account voice-room integration test has been run. Existing active LiveKit participants are not forcibly disconnected at the instant a block is created; the new checks apply to subsequent joins/token requests.


## Hidden identity preference controls (2026-12-16)

- The user's **Gizli Kişi Ayarları** switch is available in the Parıltı & İhtişam Center and is persisted through the authenticated progression API.
- A user no longer has to leave the voice-room membership to change the preference. The API rejects a change only while the user still occupies a non-host microphone seat; after stepping down to listener status, the user may toggle the setting while remaining in the room.
- The new room-scoped LiveKit identity is applied when the voice transport obtains a fresh token and reconnects. The current LiveKit participant identity cannot be renamed in-place; automatic in-room reconnect orchestration and device-level validation are still pending.
- Host accounts are not blocked by the non-host mic-seat guard. Hosts should not assume this changes their already-connected LiveKit identity immediately.
- No Android/backend build, automated test, or live two-device verification has been run for this change.


## Device enforcement, biometric privacy and content moderation (2026-12-16)

### Device ban foundation
- Added a server-side `DeviceBan` registry. It stores only a keyed SHA-256 fingerprint of the app-generated installation `deviceId`, not IMEI, serial number, Android ID, phone number, biometric template, voiceprint or selfie.
- Registration, password login, Google login, refresh-token rotation and authenticated requests check the device-ban registry. A banned account's current app installation is fingerprinted when the account next attempts password/Google login.
- Existing `RefreshSession.deviceId` already records the app installation identifier. Reinstalling the app may create a new installation ID; this is not hardware-proof device identification. Play Integrity attestation is not integrated yet.
- A server-side moderator workflow to issue/revoke DeviceBan records is still required. The Android moderation repository currently has local/demo moderation actions and must not be treated as a production server ban console.
- The Prisma migration `202612160001_device_bans` is committed but has NOT been applied to a database.

### Biometric data boundary
- Do not upload or persist Android biometric templates, fingerprint/face scans, IMEI, serial number or phone hardware identifiers. Android's local BiometricPrompt result is only an authentication signal; it does not expose biometric data to the app.
- A future trusted biometric identity-verification provider must return a signed server-verifiable result. Store provider reference, verification status and timestamp only, with explicit purpose/retention notice.

### Content moderation
- Existing report endpoints and client-side safety UI do not constitute AI moderation or an automatic server ban system.
- AI text/audio moderation is NOT enabled: no model/provider, moderation queue, confidence calibration, appeal flow or production moderator console is configured. Do not auto-permanently-ban users from a single keyword match or an unverified AI score.
- Production design: normalize Turkish/Unicode text, detect obfuscation and repeated spam, classify threats/harassment/sexual exploitation/underage solicitation/self-harm encouragement, preserve minimal evidence with retention limits, apply rate limits and graduated actions (warn → temporary mute/restriction → human review → time-limited/permanent ban), with appeals and audit logs. Urgent child-safety threats should be escalated to trained human review.
- No build, Prisma validation, migration, API test or physical-device verification was run for this change.

## Publisher identity and agency transfer workflow (2026-12-16)

### Identity binding
- Added an IdentityVerification record that stores only a provider-scoped, one-way subject hash, verification state and timestamps. No selfie, face template, biometric vector, IMEI, serial number or hardware identifier is stored.
- userId becomes NULL if an account is deleted while the unique provider subject hash remains, so deleting/recreating an account cannot silently free the same verified identity for a second account. retentionUntil exists for a defined retention/erasure policy; configure and enforce that policy before production.
- This is a database foundation only. No face-verification provider is selected or integrated, no signed provider webhook/assertion is verified, and no endpoint currently creates a trusted IdentityVerification. Do not claim face matching or duplicate-person bans are active.

### Agency transfers
- Added a transfer record that snapshots the publisher's last 90 days of server-settled received gift diamonds and the three-month average. The figure is gross gift-diamond performance across the account; it is not yet agency-attributed quota, cash value, net payout or a transfer price.
- A publisher must explicitly consent and request a move to another active agency. The current agency remains active while the transfer is pending.
- The old agency owner/admin must submit an image or PDF receipt proving it received the agreed compensation. The new agency owner/admin must submit its payment proof. Evidence assets are private to the publisher, both agencies' active managers and allowlisted platform admins.
- Only an allowlisted platform admin can approve/reject. Approval requires both proofs and atomically marks the old membership TRANSFERRED and activates the new membership. This avoids simultaneous active agency membership.
- The approved TRY fee is recorded in kuruş (proposedFeeMinor); the backend does not invent a fee from diamonds. A published fee formula, quota definition, agency-attribution rules, dispute/chargeback policy and legal review are still required before setting amounts. The current quote endpoint intentionally returns no TRY fee (feeAmountMinor: null, policy UNSET).
- The existing S3-compatible media service must be configured for evidence upload. Evidence accepts JPEG/PNG/WebP/PDF up to 10 MiB. The storage provider does not verify bank authenticity; the admin must review the receipt independently.
- Apply migration 202612160002_identity_agency_transfers before using these endpoints. No Prisma validation, backend build, migration, API test or multi-agency integration test has been run.

## Agency transfer calendar, weekly missions, family room and Coin Bank (2026-12-16)

- Transfer initiation is restricted to day 15, 30 or 31 in the Europe/Istanbul timezone. The request is created by an OWNER/ADMIN of the publisher's current agency and identifies the publisher and target agency; the publisher no longer opens the transfer request.
- The transfer calculation snapshots the last 90 days of server-recorded received room-gift diamonds, limited to the current agency membership start date, and computes 90-day total / 3 * 1.5. This is a diamond-denominated quota value, not a TRY fee. A trustworthy net diamond-to-TRY conversion and a published fee policy are still needed before converting it to cash.
- Payment workflow order: current agency manager opens the transfer; target agency manager submits payment receipt; current agency manager confirms receipt; platform admin reviews both sides' evidence and approves/rejects. The publisher's membership changes only on final admin approval.
- The weekly gift mission endpoint now reads live settled room gifts and displays the existing 80% bonus milestones (for example, 5,000 gift diamonds -> 4,000 bonus; 15,000 -> 12,000). This is a display calculation; bonus claiming/crediting remains a separate server-ledger workflow.
- Added Agency.starLevel, agency-only family message persistence, and A-star-gated Coin Bank package/order models. Platform admins assign star level and configure package coin amount and TRY price in kuruş. Example values from the request (5,500 coins for 50 TRY versus an illustrative standard 5,000 coins for 60 TRY) are not silently seeded as live prices; an admin must configure the actual catalog.
- Coin Bank buyers upload a payment proof. Only allowlisted platform admins can approve an order; approval credits the buyer's wallet and writes a wallet ledger entry in one transaction. This is manual receipt review, not bank/payment-provider verification.
- Family room APIs are REST-based and restricted to active agency members. Android family-room UI, realtime delivery/push, Coin Bank screens, package seed/configuration, and publisher voice-duration mission tracking are not yet implemented.
- Migration 202612160003_agency_family_coin_bank is committed but not applied. No Prisma validation, backend build, migration, API integration test or Android build was run.
## Additional agency controls and edge-case rules (2026-12-16)

- Coin Bank eligibility is now A and S star levels (S is above A). Both package listing and purchase require an active membership in that exact agency; a user cannot browse or buy from an unrelated agency by guessing its ID. Package access is tied to the agency's current exact star level.
- Coin Bank receipt evidence is unique per order and readable only by the buyer, active OWNER/ADMIN of that agency, or allowlisted platform administrator. The order stores the package amount and price at purchase time, so later catalog edits do not alter an existing order.
- Weekly gift-bonus eligibility now checks for an active PUBLISHER membership in an active agency. Non-publishers do not receive the 80% bonus estimate. Historical approved bonuses remain visible as separate claimable records.
- Voice-income mission shown in the supplied reference requires at least four qualifying days per week and more than one hour per day. It is deliberately not credited from client timers or simple room join/leave calls: production measurement must use authenticated LiveKit participant events/webhooks, deduplicate reconnects, exclude listener-only time, cap implausible sessions, and reconcile session overlaps. LiveKit webhook verification/dependency and the voice-session ledger are not yet implemented.
- Agency family chat currently has active-member authorization, server persistence, message length limits and per-user rate limits. Realtime push, message reports, moderator deletion, attachment policy, retention/erasure policy and Android message-tab UI remain to be implemented.
- No claim of live operation: apply the migration, run Prisma validation and backend build, then exercise transfer/coin-bank workflows with two agencies, publisher, buyer, and allowlisted admin test accounts before enabling real money/coin credits.
## Agency Coin Bank wholesale stock and dealer delivery (2026-12-16)

- Customer-side Coin Bank orders no longer accept a receipt upload; the legacy customer receipt endpoint returns HTTP 410 with the replacement workflow.
- Only active A/S agency OWNER/ADMIN can request wholesale coin stock. The request includes coin quantity, price in kuruş, and a READY payment proof asset. Platform admins from WALLET_RECONCILIATION_ADMIN_USER_IDS review the proof; approval credits the agency's server-side coin inventory exactly once in a serializable transaction.
- Agency managers can register a dealer account by selecting an existing active agency member. Dealer accounts can be suspended and have a configurable daily transfer limit.
- An active dealer transfers coins by JOYO ID (profile username) or internal account UUID. The customer does not upload a receipt. The backend validates the recipient, checks agency stock and dealer daily limit, deducts inventory, credits the customer's wallet and writes a wallet ledger record in one serializable transaction. Idempotency keys prevent repeat delivery.
- Payment proof for wholesale stock is private to the submitting manager, active OWNER/ADMIN of that agency, and allowlisted platform admins. Dealer delivery is a digital wallet credit, not an external payment transfer.
- Remaining before production: Android dealer/stock-request UI, platform admin review UI, configured admin IDs and payout/storage secrets, migration application, Prisma validation, backend build and two-account integration tests. Coin inventory currently has a balance row plus immutable stock-request and dealer-transfer records; a dedicated movement-ledger view is a useful next hardening step.
## Agency network hierarchy, commissions and Coin Bank conversion (2026-12-16)

- Agency hierarchy is modeled as MANAGEMENT -> UPPER -> SUB. Platform policy can configure management commission in the 600-700 bps band (6-7%), upper-agency commission in the 100-200 bps band (1-2%), monthly diamond promotion quota, and minimum active publisher count.
- An authorized parent agency manager can attach an independent agency: a MANAGEMENT parent creates an UPPER child; an UPPER parent creates a SUB child. The hierarchy API exposes parent/children to authorized agency members/managers.
- Monthly network commission settlement reads closed-month RoomGift diamondReward totals for users who are currently ACTIVE PUBLISHER members of each agency. A SUB can earn 1-2% for its direct UPPER parent; the MANAGEMENT agency can earn 6-7% on descendant agency totals. Commission rows are unique per period/source/beneficiary/kind and wallet credits plus ledger records are committed atomically. Historical membership snapshots and late-arriving gift adjustments are not yet modeled; reconcile these before financial production use.
- A SUB meeting its configured monthly diamond quota and active-publisher count is promoted to UPPER at period close. It leaves its former UPPER parent and becomes a direct child of the same MANAGEMENT parent, so it no longer pays the former UPPER's commission while remaining in the management network. The promotion is applied after the current period's commission calculation.
- Coin Bank delivery now supports COIN delivery or DIAMOND conversion, with recipient mode SELF or OTHER by JOYO ID. Other-recipient delivery is restricted to an active publisher of that agency. The agency's Coin Bank inventory is debited; recipient wallet credit, ledger entry and immutable delivery record are committed in one serializable transaction with idempotency protection.
- Diamond conversion rate is stored per agency Coin Bank inventory in basis points; initial default is 8,000 bps (5,000 source coins -> 4,000 diamonds). Platform admin can adjust it through the hierarchy policy endpoint. This is an initial configurable policy, not a universal exchange guarantee.
- Added read APIs for agency commission statements and Coin Bank stock balance. Remaining before production: add Android agency tree/commission/Coin Bank screens, configure admin allowlist, apply migration, run Prisma validation/build, test parent-child commissions, promotion, duplicate requests and wallet reconciliation, and add historical publisher-membership snapshots plus late-gift reconciliation. Do not enable cash/coin sales until reconciled against payment provider records.
- Hierarchy links now require consent from both sides: a parent manager creates a pending request; an active OWNER/ADMIN of the child agency accepts or declines. The request and its audit fields are persisted; unilateral linking is disabled.
- Added authenticated agency commission statement and Coin Bank balance read endpoints. Monthly commission source is now RoomGift.diamondReward for active publisher memberships in the exact UTC month; the historical-membership snapshot limitation remains.
- Additional hierarchy-consent migration `202612160006_agency_hierarchy_consent` is committed but not applied.

## Coin Bank movement audit API (2026-12-17)

- Added authenticated `GET /api/v1/agency/coin-bank/movements?agencyId=<uuid>&limit=30`.
- Active agency OWNER/ADMIN managers can inspect wholesale stock requests, Coin Bank coin/diamond deliveries, dealer-to-customer transfers and the current inventory balance. An active dealer can inspect only their own initiated deliveries/transfers; unrelated members are denied.
- Monetary quantities are serialized as decimal strings. The endpoint is read-only and does not mutate inventory, wallets or ledger rows.
- This is a latest-activity feed capped at 100 rows per source before merging; it is not a full accounting export or a replacement for immutable wallet ledger reconciliation.
- Backend build, Prisma validation and live authorization tests have not been run in this environment.


## Android agency reporting API contracts (2026-12-17)

- Added Retrofit/Moshi response DTOs and authenticated API interface methods for `GET /api/v1/agency/commissions` and `GET /api/v1/agency/coin-bank/movements`.
- This is the network contract layer only. The Agency Hub UI and ViewModel do not yet display these responses; no fake/local fallback is presented as server data.
- Kotlin compilation, Moshi adapter generation and live API authorization tests have not been run.

## LiveKit Android join/leave integration (2026-12-17)

- Android room entry now calls the authenticated backend join endpoint instead of trusting the local cached PIN. The backend response includes the room DTO, short-lived LiveKit credentials, granted role and server-derived microphone publish permission.
- Android creates a LiveKit SDK Room and connects using only the returned participant URL/token. Microphone publication is disabled on entry; enabling it is gated by the server-issued permission and failures (including missing runtime microphone permission) are handled without crashing the ViewModel.
- Android leave disconnects the LiveKit SDK session before calling the backend leave endpoint. Host leave now deactivates the room and clears all persisted room members. Host close uses the backend DELETE endpoint.
- The room session keeps LiveKit microphone state separate from the global AudioManager mute path. Foreground microphone service starts only after the user enables their microphone in a live room.
- These changes are source-level integration only. Android Gradle build, backend TypeScript build, Prisma validation, API authorization tests, and two-device audio tests have not been executed. Remote seat roster synchronization, automatic permission refresh after every seat/moderation change, heartbeat expiry for crashed clients, and verified LiveKit webhook-based session accounting remain open.
- Follow-up hardening: LiveKit permission updates and participant removal now search both normal and room-scoped hidden identities, so toggling hidden identity during an existing session does not leave a participant with stale publish rights. The Android client polls the authenticated token/authority endpoint while the room is active and syncs its own server-assigned seat; this is a temporary consistency mechanism until realtime room events are implemented.
## 2026-12-17 voice-room test preparation

- Voice API rate limits now cover room leave, participant roster reads, LiveKit token issuance, opaque participant-key lookup, speaker promotion and demotion. Join already has its own per-minute limit.
- Promotion now refuses an already-seated member and uses a conditional state update so a stale moderation action cannot silently overwrite a concurrent room-member change.
- Demotion now refuses a member who is not currently seated, uses a conditional state update, and performs a guarded compensation update if LiveKit permission synchronization fails.
- Android roster refresh clears a stale room snapshot on restart and uses bounded retry backoff after errors instead of polling continuously at a fixed interval.
- Android permission-refresh jobs are restarted for the current room rather than allowing a still-running job for a previous room to block the new one.
- `connectLiveKitForActiveRoom()` now obtains a fresh server-issued token and reconnects when the session is no longer connected; after recovery it restarts roster and permission synchronization.
- These are source changes only. No Gradle build, TypeScript build, Prisma validation, migration, API test, LiveKit cloud call or physical-device test has been run in this turn.

- Speaker-request review uses an atomic Room compare-and-set from `PENDING` to `PROCESSING`/`REJECTED`; concurrent host/moderator decisions cannot both claim the same request. Processing claims carry a timestamped 10-minute lease; failed approvals clear the lease and return to `PENDING`, and the next authorized review recovers expired or legacy null-timestamp claims. Room database version 5→6 migration adds the nullable lease column without discarding existing rows. The recovery path is source-reviewed but not yet build- or device-tested.
- Confirmed `@fastify/rate-limit` is present in `backend/package.json` and registered globally in `backend/src/server.ts` (120 requests/minute default); the voice route-specific limits are therefore backed by the registered plugin.

- Android Room schema version is now 6. `MIGRATION_5_6` adds `processingStartedAtMillis` to `room_speaker_requests`; `fallbackToDestructiveMigration` remains only as the pre-existing fallback for other unsupported version paths, not the 5→6 upgrade.
- Voice-room manual smoke checklist now has 20 cases, including legacy processing recovery, expired lease recovery, live-lease protection and concurrent moderator review. The checklist is prepared, not executed.

- Added route-specific limits for room discovery (60/minute) and room closure (5/minute), complementing existing create, join, leave, token, roster and moderation limits. The Fastify rate-limit plugin is globally registered; limits are source-verified but not load-tested.


## Privacy preferences (2026-12-21)

- Added persistent per-profile privacy preferences and authenticated `GET /api/v1/privacy/me` / `PATCH /api/v1/privacy/me` endpoints.
- The API stores anonymous display, leaderboard anonymity, invisible room entry, winner-notification suppression, profile protection, age hiding, message cloud-sync preference, charm-level hiding, publisher-badge hiding, profile-view-history hiding and greeting opt-out.
- These are preference persistence endpoints only. Downstream public-profile, leaderboard, room-presence, notification, messaging and profile-view handlers must consume the corresponding flags before the options can be represented as fully enforced privacy features.
- Existing hidden room identity remains governed by the separate progression endpoint and its server-side 40,000 wealth-XP gate. Do not treat the new anonymous display preference as a replacement for that LiveKit identity mechanism.
- The message cloud-sync flag does not delete messages or disable server-side message storage; retention and cross-device retrieval semantics still need a product decision and implementation.
- Profile screenshot prevention cannot be guaranteed on all Android devices or against external cameras. Android secure-window protection can only restrict supported in-app capture paths and must be implemented/tested separately.
- No premium unlock thresholds have been assigned to these preferences yet; do not advertise tier-gated access until JOYO's entitlement rules are approved and enforced server-side.


## Android privacy controls (2026-12-21)

- Added 11 privacy preferences to the Android settings model and Preferences DataStore.
- Added all 11 switches to the profile/settings screen with stable test tags.
- Added Retrofit GET/PATCH contracts for `/api/v1/privacy/me`.
- Preference changes are sent as a partial PATCH (only fields changed from the local snapshot) to avoid overwriting unrelated server-side privacy values when another setting changes.
- The UI reports API save failures rather than silently claiming success.
- The Android client does not yet hydrate these values from the server on login/new device. Cross-device preference restoration remains open.
- The downstream public-profile, leaderboard, room entry notification, winner notification, publisher badge, charm display, profile-view history and greeting handlers still need to enforce these fields. The switches currently persist preferences; they are not proof that all user-facing surfaces already honor them.


- Android now fetches `GET /api/v1/privacy/me` when the authenticated ViewModel starts and merges the server-owned privacy fields into local Preferences DataStore. A failed fetch is surfaced as an error banner; local preferences remain available. This path still needs Android build and two-device integration tests.


- The `anonymousEverywhere` preference is now consumed by existing Moments feed/create responses, comment list/create responses, friend list and incoming friend-request responses. These surfaces return the display label `Gizli Kişi` while preserving internal IDs required for actions. This is a partial rollout, not a guarantee that every app surface is anonymized; room roster, agency, notifications and any future public-profile endpoints require their own explicit handling.


- Voice room anonymity enforcement: the room roster now returns `Gizli Kişi` when either `hiddenRoomIdentity` or the account-wide `anonymousEverywhere` preference is enabled. Initial room join tokens and token refreshes also use a room-scoped opaque LiveKit identity and the generic display name for either setting. The room roster continues to omit raw account IDs and returns room-scoped participant keys.
- Remaining privacy work: the codebase currently has no dedicated public-profile/leaderboard API or room-entry announcement pipeline to enforce `hideAge`, `anonymousLeaderboard`, `invisibleRoomEntry`, `hideCharmLevel`, `hidePublisherBadge`, `hideWinnerNotifications`, `hideProfileViewHistory` and `disableGreeting` end-to-end. These must be wired when those surfaces/events are implemented. Message cloud-sync semantics also need a product decision because the existing direct-message API is server-persisted chat, not merely optional device backup.
- Validation note for this change: GitHub source was updated and re-fetched, but no TypeScript build, Prisma validation, API tests, LiveKit integration test or Android build/device test was run.


## Privacy-aware public profile API (2026-12-23)

- Added authenticated `GET /api/v1/profiles/:userId` with a limited public DTO that omits account UUID, email and birth date.
- The route applies `anonymousEverywhere` to the display name, `hideAge` to the age projection, `protectProfile` to deny non-owner access, and returns visibility booleans for charm and publisher badge.
- Profile reads are rate-limited to 60/minute. Public profile and privacy preference responses use private no-store caching headers; preference responses also vary on Authorization.
- Added Android Retrofit DTO and GET contract. The Android public-profile UI is not wired yet.
- `protectProfile` currently denies all non-owner viewers; friend exceptions are not implemented. Charm level and publisher badge values are not returned by this endpoint, only their visibility flags.
- Added `docs/PRIVACY_API_TEST_MATRIX.md` with 34 API and cross-surface test cases. The matrix is authored, not executed.
- No backend build, Prisma validation, Android build, integration test or production deployment was performed for this change.


## Public profile privacy hardening (2026-12-23)

- Public profile responses now set `Cache-Control: private, no-store, max-age=0`, `Pragma: no-cache`, `Expires: 0` and `Vary: Authorization` before authentication/validation, including denied and malformed responses.
- Public age is calculated in UTC only when age visibility is enabled; values below 18 are suppressed as a defensive guard for legacy/inconsistent records.
- The response remains an allowlist and excludes account ID, email, birth date and raw privacy preference fields.
- `protectProfile` currently denies every non-owner, including friends. Friend exceptions require an explicit product rule and are not implied by this implementation.
- Android has the Retrofit DTO and GET method, but public-profile UI/repository navigation is not yet connected. No build, integration test or device test is claimed for this change.

- Android `JoyoFeatureRepository.fetchPublicProfile` now reads the current bearer token, calls the public-profile Retrofit endpoint, rejects missing service/token/empty body and maps 401/403/404/429 to safe user-facing errors. The screen/navigation and visibility-aware rendering are still pending.

## Social API cache isolation (2026-12-23)

- The shared verified-user guard in `backend/src/social.ts` now sets `Cache-Control: private, no-store, max-age=0`, `Pragma: no-cache`, `Expires: 0` and `Vary: Authorization` before token validation. This covers authenticated blocks, Moments, messages, friends, friend requests and comment routes, including rejected requests.
- This is a cache-isolation improvement only. It does not remove raw account IDs from Moments/comments/friends payloads; that requires a coordinated client action-reference migration.
- No automated tests or live API checks have been run for this change.

- Android now includes `PublicProfileSummaryCard`, which renders only server-approved public display name, location, bio and non-null age. A Compose instrumentation test covers anonymous-name rendering and hidden-age suppression. The component is reusable but has not yet been connected to profile navigation; the test has been authored, not executed.


## Public profile UI integration update

- The Moments feed now exposes a "Profili Gör" action for non-owner posts.
- The action calls the existing authenticated public-profile repository contract and renders `PublicProfileSummaryCard` in a dismissible dialog.
- The ViewModel tracks loading state, cancels an older request when another profile is selected, and ignores stale results.
- This is UI wiring only; it does not remove raw author UUIDs from the Moments API or complete anonymous identity protection.
- Instrumentation/build validation has not been run.


## Encrypted social actor-reference rollout

- Added `backend/src/social-actor-ref.ts`: AES-256-GCM opaque references derived from the access-token secret, bound to the requesting viewer and expiring after 12 hours.
- Moments and comment responses now include additive `actorRef` values. Legacy UUID fields are still present for compatibility and remain a known privacy gap.
- Added authenticated actor-reference profile and direct-message endpoints. Message projections expose direction but not sender/recipient UUIDs.
- Added Android DTO, Retrofit and repository contracts for actor-reference profile/message operations.
- Added `docs/SOCIAL_ACTOR_REFERENCE_CONTRACT.md` with rollout rules and security expectations.
- No database migration is required for this additive API layer.
- Build, typecheck, API integration tests and Android tests have not been run. Raw UUID removal remains pending until Room persistence, feed filtering, own-post detection, profile navigation and the chat UI are migrated together.


- Android Room schema advanced 6→7 with `MIGRATION_6_7`, adding nullable `actorRef` to `moment_posts`; existing rows and the 5→6 speaker-request lease migration are preserved.
- `MomentPostEntity` and `MomentPostItem` carry the optional reference. Remote feed and create responses persist it; cached legacy rows retain null and use the UUID profile endpoint as a temporary fallback.
- Moments profile preview now chooses the actor-reference profile endpoint for newly refreshed posts. Direct-message actor-reference repository methods exist, but the current chat screen is not yet migrated to use them.


- Added four Node test cases in `backend/src/social-actor-ref.test.ts` and `npm run test:social-actor-ref` for viewer binding, ciphertext tampering, expiry and malformed references. The command is authored but has not been executed.


## Actor-reference chat UI update

- Added `ActorReferenceChatScreen`; it accepts only `PublicProfileDto` and `SocialActorMessageDto`, not a peer UUID or legacy `UserProfile`.
- Wired the Moments chat action to pass the feed-issued actorRef when available. Cached legacy Moment rows without actorRef still use the compatibility fallback.
- Actor-chat ViewModel state is separate from `activeChatPeer`; stale async responses are ignored when the active actorRef changes or the chat closes.
- Repository methods map 401/403/404/429 to safe session, block, expired-reference and rate-limit messages.
- Actor-message database queries now select only required columns; the API projection contains no senderId or recipientId.
- Added `ActorReferenceChatScreenTest` and expanded privacy matrix cases 80–91. These tests are authored but not run.
- No backend build/typecheck, Android build, instrumentation run, API integration test or deployment has been performed.


## Actor-reference social actions update

- Added viewer-bound actor-reference routes for friend request, friend acceptance, block, unblock and user report.
- Friend list and incoming-request responses now include viewer-bound actorRef and omit raw peer/requester UUIDs. Android DTOs and the friend-list ViewModel use the opaque reference as transient UI identity.
- Android Retrofit and repository methods call the actor-reference action routes.
- Moments cards now expose friend-request and block actions only for posts with a fresh actorRef; legacy cached rows do not display these controls.
- ViewModel friend/block/report-by-reference operations are available. The Moments UI wires friend request, block and user report through the reason-selection dialog.
- Report-by-reference writes the report and creates the reporter's block in one Prisma transaction. Block-by-reference writes the block and removes friendship rows in one transaction.
- No backend typecheck/build, API integration tests, Android build or instrumentation tests have been run.


## Blocked-list opaque reference update

- `GET /api/v1/blocks` now returns viewer-bound actorRef values and masks anonymous usernames.
- Actor-reference unblock is rate-limited to 30 requests/hour.
- Android BlockedPeerDto carries the optional actorRef; ViewModel maps it into transient UserProfile state.
- BlockedUsersScreen now invokes unblock with actorRef when present, retaining an ID fallback for old cached entries.
- Added Compose instrumentation tests for both actor-reference and legacy fallback behavior. They are authored, not run.
- No Android/backend build, API integration tests, production DB migration or deployment was performed.


- Android now has typed API/repository reads for actor-reference friends and incoming friend requests, and a ViewModel method for accepting a request by actorRef. The existing FriendsTab still renders local Room rows and is not yet switched to those remote projections. No build/test execution has been performed.


## Friends UI actor-reference integration

- Added viewer-bound friend decline route; it changes only the current viewer's incoming PENDING edge to DECLINED.
- Friend and incoming-request list projections include masked display names, location and viewer-bound actorRef.
- Android contacts state now prefers server-backed friends and incoming requests, retaining local Room data as a fallback when remote loading fails.
- Messages tab refreshes the remote list on entry.
- Accept/decline callbacks route actorRef to the server; accepted-friend chat uses actor-reference profile and message routes.
- Voice-call flow still uses an in-memory legacy user ID; raw identifiers are not yet removed from API DTOs.
- Compose tests authored; no build, instrumentation or backend integration test executed.


## Friend projection privacy hardening

- Removed raw peer/requester UUIDs from `/api/v1/friends` and `/api/v1/friends/requests` projections.
- Removed `userId` from Android actor friend/request DTOs; the ViewModel uses actorRef as a transient list identity.
- Added a generation guard to prevent late friend-list refreshes from overwriting newer data.
- Disabled the legacy local-only audio-call path for actor-reference peers pending a server-routed call API.
- Regression cases 143–147 were added to `docs/PRIVACY_API_TEST_MATRIX.md`; they are specifications, not executed tests.


## Direct-call invitation signaling (phase 1)

- Added additive DirectCallInvite Prisma model with caller/callee relations and indexes.
- Added authenticated actorRef invitation create, incoming list, accept/decline and caller cancel routes.
- Enforced accepted friendship, no self-call, block checks, 45-second expiry, duplicate ringing prevention and rate limits.
- Caller identity is returned as a viewer-bound actorRef; incoming list masks account-wide anonymous display names.
- Android Retrofit DTOs and repository methods expose create/list/respond/cancel.
- Added privacy/regression cases 148–161.
- No Prisma migration was generated or applied, no client was regenerated, and no backend/Android build or test has run. API does not yet create LiveKit media rooms or tokens.


## Direct-call LiveKit media authorization phase 2

- Added participant-only LiveKit media-token endpoint for ACCEPTED invitations.
- Tokens use a five-minute TTL, invitation-specific room and opaque participant identity, masked anonymous display name and microphone-only publish source.
- Added participant-authorized end-call endpoint with idempotent ACCEPTED→ENDED transition and best-effort LiveKit room cleanup.
- Added Android Retrofit DTO/methods and repository wrappers for media-token retrieval and ending calls.
- Added privacy/security scenarios 162–171.
- LiveKit credentials are not inspected or changed; no external LiveKit request, database migration, build or tests were run. UI/SDK call lifecycle is still pending.


## Direct-call Android session integration (phase 3)

- Added authenticated participant-only invitation status endpoint and Android transport/repository method.
- Outgoing actorRef call flow creates invitation, polls for acceptance with a bounded timeout, fetches a media token and connects via LiveKitVoiceRoomSession.
- Added incoming-call accept method, explicit microphone toggle and end-call disconnect/cleanup method.
- Added cases 172–181 to the privacy/API test matrix.
- Incoming-call UI/notification layer is not wired. No Android build, coroutine test or two-device audio test has been executed.


- Media-token issuance rechecks that the accepted friendship still exists, in addition to block and account-status checks.
- ViewModel exposes incoming invitation refresh, decline and explicit outgoing cancellation. The app shell still needs to invoke incoming refresh and render the incoming-call prompt.
- Added API cases 182–186; not executed.


## Direct-call incoming UI phase 4

- Main shell polls the authenticated incoming invitation inbox every five seconds while active.
- Incoming calls appear in an in-app accept/decline dialog; local notification is posted when notification permission exists.
- Outgoing call waiting dialog supports cancellation. Connected call dialog exposes microphone toggle, audio-route cycling and end-call.
- Accepting an invite removes it from the local inbox; pending dialog is suppressed while a direct call is active.
- No FCM/push delivery is implemented; polling requires the app process and main shell to remain active. No Android build, UI test or device notification test has been executed.


- Incoming invitation polling is single-flight in the ViewModel to prevent overlapping requests during slow networks.
- Accepting an invitation immediately sets the active connecting state; failed acceptance clears that state.
- Polling is hosted by MainShell composition and therefore stops when that shell leaves composition.
- Test matrix now includes cases 199–203; none of the new UI/API cases have been executed.


## Direct-call Android lifecycle hardening (2026-12-23)

- Outgoing invitation creation now reserves the local call slot synchronously before launching network work, preventing rapid-tap duplicate requests.
- Incoming acceptance reserves the same slot before the network request, preventing concurrent accept jobs.
- Outgoing acceptance polling is represented by a cancellable job; user cancellation and call end cancel the job before teardown.
- Failed LiveKit connection attempts attempt local SDK disconnect before server-side call termination.
- Direct-call microphone controls are unavailable until the LiveKit session is connected.
- Notification taps open the JOYO activity. Notification text is generic and lock-screen visibility is private.
- The foreground audio notification no longer advertises a stop action that only stopped the Android service without ending the LiveKit/server call.
- FCM is not configured. The current incoming-call notification mechanism is foreground/in-app polling and does not provide reliable delivery while the app process is closed.
- Verification remains pending: Android compile, Android 13+ notification permission, process/lifecycle behavior, Bluetooth routing, and two-device LiveKit audio.


## Direct-call reliability phase (2026-12-23)

- Incoming invitation inbox polling is lifecycle-aware: it refreshes immediately on RESUMED, repeats every five seconds only while resumed, and is cancelled when the activity leaves the resumed state.
- Invitation authorization now accepts an accepted friendship in either requester/recipient direction.
- A ringing invitation in either direction between the same two users blocks a second simultaneous cross-invitation.
- Outgoing status polling verifies that the invite is still the active local invite before and after each network status request.
- LiveKit connection establishment is bounded to 20 seconds; temporary room cleanup is attempted on connection failure.
- Caller cancellation waits for server confirmation before clearing local call state. A simultaneous callee acceptance does not get silently discarded by cancelling the status poll too early.
- The foreground microphone service uses START_NOT_STICKY because Android process restart cannot recreate the in-memory LiveKit Room; restarting the notification alone would misrepresent an active call.
- FCM still requires Firebase project configuration, device-token registration and a server-side sender credential. None are assumed or fabricated.
- Build and device-level validation remain pending.


- Direct-call invitation creation now takes a PostgreSQL transaction-scoped advisory lock on the sorted user pair before checking for an existing RINGING invitation and inserting a new one. This closes the simultaneous opposite-direction invite race across API instances; no schema migration is required.


## FCM backend scaffold (2026-12-23)

- Added authenticated Android push-token registration/removal endpoints. Token values are AES-256-GCM encrypted at rest; SHA-256 hashes are used for unique lookup, and token request bodies are redacted from application logs.
- Added a best-effort Firebase Cloud Messaging HTTP v1 sender for new direct-call invitations. Lock-screen text is generic; data payload contains only the event type and invitation ID. Unregistered tokens are deleted. FCM delivery failure does not prevent invitation creation or foreground inbox polling.
- Required hosting secrets: `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON`, and `FCM_TOKEN_ENCRYPTION_KEY` (base64-encoded 32-byte AES key). Do not commit service-account JSON or encryption keys.
- Outstanding before this can be enabled: generate Prisma client, review/apply the additive PushDeviceToken migration in a controlled database, add Android Firebase Messaging service/dependency and token registration/unregistration, configure Firebase app package/SHA as required, then run backend/Android builds and real-device push tests. No credentials, migration, build, or delivery test has been performed.


### Direct-call invite authorization follow-up

- Incoming invite inbox excludes peers blocked in either direction.
- Callee response now checks current block state and, for ACCEPT, accepted friendship within the same transaction as the RINGING state transition.
- Caller cancellation is limited to unexpired RINGING invitations; an overdue invitation is marked EXPIRED instead of being mislabeled CANCELLED.
- These changes are source-level only. Concurrency behavior, Prisma client compatibility and API responses still require database-backed integration tests.


### Android FCM client scaffold

- Added Firebase Messaging dependency through the version catalog and enabled the Firebase BOM in the app module.
- Added a non-exported FirebaseMessagingService that registers refreshed tokens and displays a generic private incoming-call notification.
- Added authenticated Retrofit token registration/removal and startup synchronization whenever the app session becomes authenticated.
- Push-token records are associated with the app's X-Device-Id; auth logout removes the token for that user/device pair, not other devices.
- Notification tap opens MainActivity. The existing lifecycle-resumed incoming-call inbox remains authoritative; the notification never auto-accepts.
- Outstanding: add the Firebase Android app config for the exact Gradle applicationId, generate Prisma client, review/apply DB schema change, and run Android/backend builds plus real-device tests. If Firebase is not configured, client registration is best-effort and the in-app poll remains the fallback.


## FCM Android integration status (2026-12-23)

- Source integration is present: Firebase Messaging dependency/service, session-triggered token sync, token-refresh registration, Retrofit registration/removal, device-scoped backend storage and generic private notification tap.
- Confirmed Android `applicationId`: `com.aistudio.karsima.mxtqzp`; Google Services Gradle plugin is already configured and warns when the config file is absent.
- Confirmed OkHttp adds the stored `X-Device-Id` header. Android logout submits the same stored device ID; backend logout deletes tokens scoped to the authenticated user and that device.
- Backend package manifest already declares `google-auth-library`; no backend package lockfile was found at `backend/package-lock.json`.
- Still blocked on Firebase Console app config, private `app/google-services.json`, hosting secrets, Prisma client generation, reviewed migration, builds and real-device tests. No production migration/deployment was run.
- Follow [docs/FCM_ANDROID_SETUP.md](../docs/FCM_ANDROID_SETUP.md) for the 18-step release gate.


### Android notification permission follow-up (2026-12-23)

- Added an explicit, optional Android 13+ POST_NOTIFICATIONS request to the onboarding permissions screen.
- Notification permission is independent of RECORD_AUDIO; denial does not block onboarding or the in-app incoming-call inbox.
- Android 12 and older are treated as notification-permission-granted by platform policy and do not receive the Android 13 runtime prompt.
- Regression scenarios 267–274 were added to the test matrix. They are specifications, not executed tests.
- Still required: verify permission behavior on Android 13/14/15 devices, including denial, app-settings return, and notification delivery.


### FCM provider delivery hardening (2026-12-23)

- Stale-token cleanup now requires a structured FCM NOT_FOUND + FcmError UNREGISTERED response; generic 404 and transient provider errors preserve the token.
- Multi-device delivery attempts settle independently; aggregate errors are surfaced after all sends finish.
- FCM HTTP requests have an eight-second abort timeout and provider response bodies are not logged.
- Unit regression tests and matrix cases 277–285 were authored but not executed.


### FCM token lifecycle consistency (2026-12-23)

- Registering a rotated token transactionally removes older token rows for the same authenticated user/device before upserting the current token.
- Logout now transactionally revokes the matching refresh session and removes push tokens for that user/device pair, preventing a partially completed logout.
- These are source-level changes; Prisma generation and database-backed concurrency/rollback tests remain outstanding.

### FCM release safety follow-up (2026-12-23)

- Provider fan-out is bounded to ten concurrent sends per batch while preserving all registered devices.
- FCM configuration now fails fast on partial credentials, malformed/non-32-byte base64 encryption keys, invalid service-account JSON, or project-ID mismatch.
- Docker startup no longer runs `prisma db push`; schema changes must be explicit and reviewed.
- Regression scenarios 293–300 were authored, not executed.

- Added a dedicated `test:fcm-config` command for optional/partial secret sets, key length/encoding and service-account project matching. It has not been executed.

### Runtime health and shutdown hardening (2026-12-23)

- Added dependency-free `/health/live` and dependency-aware `/health/ready`; the existing `/health` remains a readiness alias.
- Readiness now checks PostgreSQL and configured Redis, uses HTTP 503 for unavailable dependencies, and sets Cache-Control: no-store.
- SIGTERM/SIGINT now trigger idempotent Fastify shutdown. Retention timer cleanup and Redis/Prisma disconnects are lifecycle-managed.
- Account retention begins after the HTTP listener is available and uses a PostgreSQL transaction advisory lock to avoid simultaneous cleanup by multiple replicas.
- Added `test:health` and cases 307–317. They are authored but not executed.

- Health probes bypass API rate limiting, and PostgreSQL/Redis readiness checks run concurrently. Shutdown stops the retention timer immediately before draining active requests.

- Each readiness dependency probe is bounded by a 2.5-second timeout; new cases 321–323 cover stalled dependencies and concurrent probe start.


## FCM registration/logout race follow-up

Push-token registration and logout now use the same transaction-scoped PostgreSQL advisory lock for the exact account/device pair. Registration revalidates the access JWT's refresh-session ID after acquiring the lock; logout re-reads the refresh session after acquiring the lock before revoking it and deleting device tokens. The code is committed, but the concurrency behavior still requires Prisma-backed integration tests against PostgreSQL.


## JOYO discovery and mutual matching — code added, not runtime-ready

The backend now contains authenticated GET /api/v1/discover, POST /api/v1/discover/swipes and GET /api/v1/discover/matches routes, plus Prisma UserSwipe and UserMatch models. Discovery excludes the viewer, either side of a block, prior swipes, current matches and protected profiles; it enforces an adult age floor and honours hidden-age/anonymous-profile preferences. Mutual LIKE writes are serialized with a pair-scoped transaction advisory lock and a canonical unique pair key.

Outstanding before deployment: review and generate a Prisma migration; regenerate Prisma Client; run prisma validate, discovery utility tests and TypeScript build; test concurrent reciprocal likes against disposable PostgreSQL; connect Android UI/repository; run privacy, pagination and device acceptance tests. No migration has been generated or applied, and these routes are not verified in a running environment.


## Android discovery client — code added, not build-verified

The Android app now contains discovery DTOs, Retrofit calls for list/swipe/matches, repository validation/error mapping, ViewModel loading and stale-request guards, a dedicated Compose Keşfet tab, LIKE/PASS actions, a match dialog, a recent-match list and handoff to the existing actor-reference chat flow. `DiscoveryTabTest` covers actorRef swipe dispatch and match-to-chat handoff. These changes are source-only until Gradle compilation, Compose tests, backend migration/client generation and two-account PostgreSQL integration tests pass. AvatarAssetId is retained as an opaque reference; the first UI pass intentionally does not fetch or render raw media URLs.


Discovery UI follow-up: the profile card now exposes a confirmation step for blocking and a reason selector for reports. These actions reuse the existing actor-reference moderation endpoints; after success the ViewModel refreshes discovery and match lists so blocked/reported accounts disappear. Compose tests cover swipe dispatch, empty/error recovery and match-to-chat handoff; moderation dialog behavior still needs device/UI test execution.


## Publisher weekly quota

- Prisma models and additive migration draft added for editable quota plans, per-user UTC-week microphone seconds, and one claim per user/week.
- Initial plan: 500 settled room-gift diamonds + 120 recorded microphone minutes => 50 diamonds.
- Read and claim APIs use verified authentication, active publisher membership, bounded requests, a serializable transaction, a per-user/week PostgreSQL advisory lock, a unique weekly claim and a wallet ledger credit.
- Microphone time is deliberately server-owned. LiveKit track event/webhook accounting is NOT yet wired to populate `PublisherMicTime`; therefore the default claim cannot satisfy a positive microphone-minute target yet. This is a release blocker, not a client-side workaround.
- Migration is committed as a draft only. It has not been applied; Prisma validation/client generation, backend build, unit tests, disposable-database migration test and LiveKit webhook integration remain outstanding.


## Publisher quota follow-up (2026-12-23)
- Added publisher-owned paginated quota claim history and allowlisted admin paginated claim audit endpoints.
- Tightened quota claim route parameter validation to a UUID schema. The wallet-account upsert is intentionally retained because first-time publishers may not yet have a wallet row.
- Added pure microphone-session duration/accumulation helpers and edge-case tests for UTC boundary handling, partial seconds, invalid intervals and integer overflow.
- **Still blocked:** no LiveKit webhook receiver is connected. The backend package manifest does not currently include the LiveKit server SDK, and no backend lockfile exists. Do not enable microphone-time quota plans as production-eligible until signature-verified webhook ingestion, duplicate/out-of-order event handling, migration/client generation, builds and integration tests are completed.


### LiveKit microphone quota ingestion (2026-12-23)
- Added `POST /api/v1/webhooks/livekit` for LiveKit `application/webhook+json` events. The handler verifies the JWT signature/issuer and compares its SHA-256 claim to the exact raw body using a constant-time comparison.
- Processes microphone `track_published`, `track_unpublished`, `track_muted`, `track_unmuted` and `participant_disconnected`; muted intervals are excluded. Non-microphone tracks and unknown participants are ignored.
- Added durable unique payload-hash receipts, per-room/member PostgreSQL advisory locks, active track SID tracking and monotonic event-time checks to make duplicate and stale deliveries non-crediting.
- Session seconds are split across UTC weekly boundaries and persisted into `PublisherMicTime`. The client has no endpoint to submit or edit microphone time.
- Added migration `202612230002_livekit_mic_webhooks` and five pure UTC-splitting test cases. They are authored, not executed.
- **Not yet verified:** Prisma schema validation/client generation, migration replay on disposable PostgreSQL, TypeScript build, LiveKit signed-webhook integration test and real LiveKit event delivery. Configure the LiveKit webhook destination explicitly; no production settings were changed.

- Room close and participant-leave APIs flush any active mic session under the same advisory lock before deleting membership rows, so a delayed disconnect webhook cannot lose the final session.
- Identity resolution also accounts for the account-wide anonymous mode. Invalid or excessively stale/future event timestamps are rejected with HTTP 400.


### Android publisher quota UI (2026-12-23)
- Added Moshi DTOs for quota snapshot, per-plan progress, claim result and paginated history.
- Added Retrofit contracts for snapshot, claim and history; authentication continues through the existing configured OkHttp session interceptor.
- Added repository methods with explicit backend-unavailable and HTTP error handling; no local/mock reward fallback exists.
- Added ViewModel loading/error/claim state and serialized claim action; successful claims refresh quota and history.
- Added an Agency Hub tab with weekly progress, two progress bars per plan, server eligibility/claimed states, refresh, claim action and reward history.
- The screen refreshes automatically when its tab becomes active.
- Added two Moshi DTO parsing unit tests. They are authored but not executed.
- **Outstanding:** run Gradle compilation/unit/Compose tests; verify the response contract against a migrated disposable PostgreSQL backend; verify a publisher, non-publisher, claim success, duplicate claim and history on two Android accounts. Do not treat the UI as production-ready until those gates pass.

- Weekly claim semantics: the database uniqueness key permits one publisher quota reward per user and UTC week. The quota snapshot now marks all plans as claimed after any plan is claimed, preventing a second eligible plan from showing another active claim button.


### Voice-room moderator seat-role preservation (2026-12-23)
- Microphone-seat promotion and demotion now modify only `seatIndex`; they do not overwrite the persisted HOST/MODERATOR/LISTENER role.
- Compensation paths restore the seat index using compare-and-set conditions while preserving the original role.
- Added a pure permission/role projection module and 19 unit tests covering host, listener, speaker, moderator, mute state, moderation hierarchy and seat preservation.
- Added a dedicated `test:voice-permissions` script and manual regression scenarios.
- These changes are committed but tests/builds have not yet been executed.

- Seat transition patches are now explicit pure helpers: promotion preserves the original role while setting a seat; demotion preserves the original role while clearing the seat. Four additional unit tests assert moderator/listener/speaker patch behavior.

### Room moderation API (2026-12-23)
- Added persisted room mute state and moderation action audit records.
- Added host/moderator endpoints for mute/unmute, kick, timed/permanent ban, unban and paginated moderation history.
- New room joins are checked against active bans before membership creation.
- Mute state controls both newly issued LiveKit tokens and permission updates for connected participants.
- Kick/ban flush active microphone sessions before membership deletion.
- Moderation responses use room-scoped participant keys; history omits actor and target account IDs.
- Migration is committed but has not been applied. Backend typecheck, Prisma validation and endpoint tests remain pending.

- Added owner-only moderator grant/revoke endpoint. Revocation preserves the microphone-seat entitlement; role updates are compare-and-set and compensated if LiveKit sync or audit persistence fails.
- Participant roster now includes the mute state. Two additional pure tests cover moderator revocation with and without a seat.

- Ban/unban API uses an opaque moderation action ID so the client can revoke a ban without receiving or submitting the hidden account UUID.

### Android room moderation UI (2026-12-23)
- Added Moshi DTOs and Retrofit calls for mute/unmute, kick, timed/permanent ban, unban, moderator grant/revoke and moderation history.
- Added repository and ViewModel orchestration with server-result handling and remote roster refresh.
- Participant sheet now displays server mute state, offers host/moderator actions, confirms kick/ban, shows active ban records and allows unban by opaque action ID.
- Host-only moderator controls are exposed separately from moderator mute/kick/ban controls.
- Added five Android DTO parsing tests for mute-state compatibility, timed/permanent ban response, moderation history, opaque moderator request and timed-ban request serialization. The active-ban date filter uses an API 24-compatible parser.
- Android Gradle tests/build and live API integration are not run yet.


### Room moderation hardening (2026-12-23)
- LiveKit participant removal now resolves the same hidden identity used when issuing a token, including account-wide `anonymousEverywhere`; kick/ban no longer rely only on the room-specific privacy flag.
- A shared pure policy helper now decides whether either privacy setting requires an opaque room identity. Room join/token/roster/permission-sync/removal paths use the same rule.
- Unban now uses a conditional database update (`revokedAt: null` plus active expiry) rather than read-then-write, preventing two concurrent moderators from both reporting the same ban as successfully revoked.
- Added a 20-case moderation authorization matrix and four hidden-identity policy tests to the backend pure test suite.
- **Not executed:** `npm run test:voice-permissions`, TypeScript build, Prisma validation, database migration replay, LiveKit two-device kick/ban tests. The changes are committed; this is not a passing test report.


### Room gift settlement input hardening (2026-12-23)
- Extracted the server-owned gift catalog into a pure module; lookup now requires an own catalog property, so JavaScript prototype keys such as `constructor`, `toString` and `__proto__` cannot be interpreted as gifts.
- Gift request bodies now use a strict Zod schema: recipient must be a UUID, gift type must be a bounded string, and client-supplied price/reward fields are rejected.
- Room IDs are validated as UUIDs and idempotency keys must be canonical UUIDs; malformed keys and malformed identifiers fail with HTTP 400 before Prisma access.
- Added dedicated `npm run test:room-gifts` and combined `npm run test:voice-economy` scripts with 35 pure validation/catalog regression cases.
- **Not executed:** room gift unit tests, backend TypeScript build, Prisma validation, or transactional PostgreSQL concurrency tests.
  
### Wallet payout validation and state-transition hardening (2026-12-23)
- Extracted pure Turkish IBAN MOD-97 validation, canonical UUID, bounded idempotency-key, payout-reference, and safe-integer withdrawal amount checks into `wallet-validation.ts`.
- Withdrawal requests now normalize spaces/case before checksum validation and reject string/fractional/unsafe numeric amounts rather than coercing them.
- Google Play receipt verification and withdrawal creation share a bounded printable idempotency-key policy; admin payout references reject control characters and invalid withdrawal IDs use canonical UUID validation.
- Admin withdrawal approve/reject now conditionally claims only a PENDING row inside the serializable transaction before changing the ledger or refunding diamonds. Concurrent duplicate decisions cannot both pass the state transition.
- Mark-paid now conditionally transitions only APPROVED rows before completing the ledger entry, preventing duplicate settlement confirmations.
- Added 28 pure wallet validation regression cases and `npm run test:wallet-validation` / `npm run test:wallet`.
- **Not executed:** wallet validation tests, backend TypeScript build, Prisma validation, PostgreSQL concurrent withdrawal review/settlement tests, or deployment.

### Google Play billing and Pub/Sub RTDN hardening (2026-12-23)
- Extracted Play product catalogs into own-property-safe lookup helpers. Prototype keys such as `constructor`, `toString` and `__proto__` are no longer mistaken for configured products.
- RTDN now validates Pub/Sub message IDs and canonical base64 encoding before JSON parsing; malformed, oversized, non-object payloads are rejected before database writes.
- Google Play package names, purchase tokens and order IDs now have explicit format/length checks.
- Voided-purchase reversal conditionally claims a PENDING/REVIEW_REQUIRED record inside the serializable transaction before applying the wallet debit and reversal ledger entry. A failed transaction rolls back the claim; concurrent requests cannot both reverse the same record.
- Admin Play billing and withdrawal list limits now reject malformed/out-of-range values instead of silently coercing them.
- Added 43 pure Play billing/Pub/Sub regression cases and `npm run test:play-billing-validation` / `npm run test:billing`.
- **Not executed:** Play billing unit tests, backend TypeScript build, Prisma validation, Pub/Sub authenticated delivery tests, PostgreSQL concurrent reversal tests, or deployment.


## Media upload hardening (2026-12-23)

- Upload MIME and size policy is centralized in a pure allowlist helper. Unsupported/prototype MIME keys, non-safe integers, non-positive sizes and per-type oversize files are rejected before a media row is created.
- Completion compares exact S3 Content-Length and Content-Type with the pending asset record. A successful completion uses a conditional PENDING-to-READY update so parallel completion calls cannot both claim the transition; a rejected or changed asset cannot be resurrected by a stale request.
- Metadata mismatch cleanup only marks a still-pending asset rejected. These checks validate object metadata, not actual file signatures or malware status; content scanning/signature inspection is still required before production public delivery.
- Added pure regression tests and test:media-validation / test:uploads scripts. Tests have been authored but not executed in this environment.


## Authentication code hardening (2026-12-23)

- Email verification and password reset now claim matching codes with a conditional database update requiring an unconsumed, unexpired code with fewer than five attempts. The claim and corresponding user/session mutation occur in the same transaction, preventing parallel requests from consuming one code twice.
- Incorrect code attempts increment only while the code remains unconsumed, unexpired and below the five-attempt cap. Resending a verification or reset code consumes prior outstanding codes of the same purpose before creating the replacement.
- Email inputs are normalized consistently to lowercase and trimmed in authentication lookup paths. Verification codes are constrained to six ASCII digits.
- Password reset revokes every active refresh session in the same transaction as password update and code consumption.
- Added pure auth validation regression tests and `test:auth-validation` / `test:auth` scripts. Tests and TypeScript build have not been run in this environment; database-level race behavior still requires disposable PostgreSQL integration tests.


## Additional authentication safeguards (2026-12-23)

- Google sign-in is rate-limited to 10 requests per 15 minutes; refresh and logout are limited to 30 per minute; email verification is limited to 8 per 15 minutes. Existing registration, login, resend and password-reset limits remain in place.
- Password reset confirmation is restricted to ACTIVE accounts. Authentication email lookups use the same trim/lowercase normalization across registration, password login, Google account matching/creation, verification and reset flows.
- These route-level limits are backed by the configured Fastify rate-limit store. In production without Redis, limits are process-local and cannot be relied on across multiple replicas; configure Redis before horizontal scaling.


## Local dependency smoke check

- Start isolated dependencies with `npm run test:services:up`.
- Verify both containers without writing test data using `npm run test:services:check`.
- Stop with `npm run test:services:down`; named volumes are retained.
- The health check does not run migrations, issue SQL writes, or access production resources.


## Reproducible local environment

- Copy `.env.test.example` to `.env` from the backend directory and replace the local JWT placeholder.
- Use `npm run test:services:up` and `npm run test:services:check` for loopback-only PostgreSQL/Redis.
- `npm run test:local` combines the non-mutating dependency check with Prisma validation, TypeScript compilation and the unit suite.
- `npm run test:services:down` stops containers but retains named volumes. The local test environment is never a production configuration.


## Follow-up static audit — 2026-12-23

- Corrected Firebase service-account email validation and aligned the mismatch regression expectation.
- Google Play package name and service-account JSON are now required as a complete pair; service-account email/private-key fields and RTDN audience query strings are validated.
- LiveKit webhook event ordering now tolerates equal second-precision timestamps and compares event-vs-join time at second precision to avoid dropping valid events within the join second.
- Added focused regression cases for stale/equal/new event timestamps and join-time precision.
- A separate local Node.js check executed 19 focused assertions for the Firebase/Play validators and LiveKit time-ordering rules. This is **not** a run of the repository's full TypeScript test suite.
- Still pending: install backend dependencies, run `npm run db:validate`, `npm run build`, `npm run test:unit`, replay migrations on disposable PostgreSQL, and run Android Gradle unit/build/device tests. Docker and repository checkout are not available in this execution environment; no CI run exists for the latest push.

- Additional isolated Kotlin/JVM check executed 17 assertions against the current `BackendUrlPolicy` implementation, including HTTPS enforcement, emulator/IPv6 loopback, encoded paths, credentials, query/fragment and invalid ports. This is not an Android Gradle/Robolectric run.

## Monthly agency incentive preview status

- Added read-only owner/admin endpoint `GET /api/v1/agency/:agencyId/incentives/monthly`.
- P2/P3 arithmetic is isolated in `src/agency-incentives.ts` with unit tests for inclusive boundaries, additive rates, BigInt rounding, invalid inputs, and Istanbul month boundaries. Policy validation now rejects malformed tiers, duplicate thresholds, decreasing rates, and combined rates above 100%; P3 tiers are evaluated by the highest qualifying threshold regardless of declaration order.
- P2 2% base threshold is not present in the supplied reference image and currently uses a provisional zero-diamond threshold.
- P3 active publisher currently means at least 10,000 monthly eligible gift diamonds. This is a provisional placeholder, not a confirmed business rule.
- Preview includes direct active publisher members only; gift earnings before each publisher joined the agency are excluded; child-agency roll-up is not enabled.
- Hierarchy commission settlement now resolves `YYYY-MM` periods with the same Istanbul calendar helper as the monthly preview, and rejects any period whose Istanbul month-end has not passed.
- Hierarchy commissions are accrued as `ACCRUED` records only. They do not directly increase wallet balances or create completed wallet-ledger entries; a separately approved and audited payout flow is required.
- Migration `202612260001_hierarchy_commission_checks` adds database-side nonnegative amount, basis-point range, and Istanbul period-key format checks as `NOT VALID` constraints. It is committed but has not been applied to any database.
- Migration `202612260002_hierarchy_commission_policy_version` adds the `policyVersion` snapshot column with default `hierarchy-commission-v1`.
- Migration `202612260003_hierarchy_commission_period_status_index` adds an index for period/status reconciliation queries. All three hierarchy commission migrations are committed only; none has been applied to a database.
- Settlement gift aggregation excludes inactive accounts and gifts before the publisher's agency join date. Concurrent retries on the unique commission key are treated as idempotent; the losing serializable transaction rolls back wallet and ledger changes. Inactive user accounts are excluded from the SQL aggregation.
- PostgreSQL SUM(bigint) is returned as decimal text and parsed to JavaScript BigInt, avoiding Prisma Decimal/BigInt runtime mixing.
- No incentive ledger, month-close snapshot, FX conversion, wallet credit, or payout is implemented. Do not use this preview to make payments.
- Android API, repository, ViewModel, and Agency Hub screen are connected to the preview endpoint. Android build and Compose tests remain outstanding.


## Free local validation path (without GitHub Actions)

- GitHub Actions run `startup_failure` on the latest observed commit before any job was created; this is an infrastructure/account-level workflow startup result, not a failed compiler or test step.
- Do not treat Actions as the validation source until the repository can start jobs again. From `backend/`, run `npm install` (the repository currently has no `package-lock.json`), `npm run db:migrations:check`, `npm run db:validate` (with a syntactically valid `DATABASE_URL`), `npm run build`, and `npm run test:unit` locally or in another free runner.
- `db:migrations:check` only inspects migration files; `test:migrations:checker` exercises the checker against isolated temporary fixtures. No migration is applied by these checks or by `preflight`.
- The local commands have been committed as source changes but have not been executed in this session.
## Security and lifecycle follow-up (2027-01-01)

- Direct-call blocking: the block endpoint now cancels ringing/accepted invites between the two accounts and attempts to delete the corresponding LiveKit call rooms. Provider cleanup is best-effort and logged; the database state is authoritative.
- LiveKit room completion: the webhook now accepts room_finished, accrues any open microphone sessions through the event time, marks the JOYO room inactive, and removes persisted room memberships. This supplements the explicit host leave/close endpoints and handles provider-side room termination.
- Payout identity: withdrawal requests now require both the payout verification timestamp and an active, non-revoked IdentityVerification record. Admin approval/revocation endpoints are guarded by the PAYOUT_VERIFICATION_ADMIN_USER_IDS allowlist. This is not an identity-verification provider integration; the provider flow and operational admin provisioning must exist before payouts can be enabled.
- Large purchase amounts in the voided-purchase admin response are serialized as decimal strings to avoid JavaScript number precision loss.
- Validation limitation: these changes were committed and source-reviewed, but no backend TypeScript build, Prisma validation, route integration test, LiveKit provider test, or production deployment was run in this environment.
## Follow-up: Play Billing retry and privacy response (2027-01-01)

- Play purchase consume/acknowledge failures no longer return a successful verification response. The API returns HTTP 503 with PLAY_PURCHASE_FINALIZATION_PENDING and retryable=true. Repeating the same idempotent verification request enters the existing-purchase path and retries Google Play finalization without crediting the wallet twice.
- Anonymous moment creation now omits authorId from the response, matching the feed response behavior; actorRef remains the opaque interaction reference.
- Hidden room identity is already changed through the tier-gated /api/v1/progression/me/hidden-identity endpoint. It is intentionally not added to the general privacy patch endpoint, which would bypass the progression eligibility check.
- Several persisted privacy preferences (invisibleRoomEntry, disableGreeting, anonymousLeaderboard, hideProfileViewHistory, hideWinnerNotifications, messageCloudSyncEnabled) still have no corresponding behavior in the currently inspected backend routes. They remain implementation gaps rather than being marked complete.
- Validation limitation: source changes were re-read on GitHub. Backend build, Prisma validation, unit tests, Google Play sandbox calls, and LiveKit integration tests have not been run.
## Agency concurrency and weekly-period follow-up (2027-01-01)

- Agency invitation acceptance now performs the active-membership check and PENDING-to-ACTIVE transition inside a Serializable transaction. This prevents two concurrently accepted invitations from silently creating multiple active agency memberships; conflicts return HTTP 409.
- Publisher weekly bonus period boundaries now use Europe/Istanbul local Monday 00:00 through the following Monday 00:00 in both the read endpoint and claim endpoint. The previous UTC-based calculation could shift the business week for users in Türkiye.
- Added unit-test cases for Monday/Sunday boundary behavior and invalid dates in agency-incentives.test.ts. The tests have been authored but not executed in this environment.
## Invisible room entry enforcement (2027-01-01)

- The room participant roster now applies the persisted invisibleRoomEntry preference. Ordinary peers do not receive hidden entrants in the roster; the user still sees their own entry, while the room host and moderators retain visibility for safety and moderation.
- Added a pure visibility-policy helper and unit tests covering ordinary peers, self, host, moderator, and visible-entry behavior.
- The roster endpoint selects room host ID and membership role explicitly for the policy check. This is source-reviewed only; the unit tests and TypeScript build have not been executed.