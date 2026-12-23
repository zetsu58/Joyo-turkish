# JOYO Product Roadmap & Repository Audit

Last reviewed: 2026-12-23
Repository: `zetsu58/Joyo-turkish`

This roadmap is based on the current repository code and the backend readiness notes. A feature listed under a phase is a proposal or a known integration gap; it must not be represented in the app as production-ready until its server, Android, privacy and QA work is complete.

## Current product foundation

- Android Kotlin + Jetpack Compose client with five main navigation areas.
- Account foundation: registration, email verification, Google sign-in, session rotation, password reset, account freeze/deletion.
- LiveKit token issuance and persisted room membership.
- Social foundations: Moments text feed, likes/comments, direct messages, friend requests.
- Server wallet ledger, Play purchase verification, withdrawal review, and idempotent room-gift settlement.
- Progression: Parıltı 1–10, İhtişam 1–5; subscriptions are presented as JOYO PLUS / JOYO PLUS+.

## Google integration gate (source present; provider setup and runtime verification pending)

- Android Credential Manager and backend ID-token verification are implemented; configure the same Web OAuth client ID in Android and backend secrets and test first-time registration, account linking, 18+ and KVKK gates.
- Android BillingClient 9.2.1 and backend Publisher API receipt verification are implemented; create the five exact Play Console product IDs, activate subscription base plans, grant Android Publisher access to the backend service account, and run license-test purchases.
- Configure authenticated Pub/Sub RTDN and apply the reviewed RTDN migrations before enabling subscription event delivery.
- The exact package ID is `com.aistudio.karsima.mxtqzp`; signing keys and Play app identity must be confirmed before publishing.
- Follow `docs/GOOGLE_INTEGRATION_TEST_PLAN.md`; no real OAuth, billing, RTDN, build or device verification is claimed yet.

## P0 — Production integrity and safety (do before growth features)

1. **Server-authoritative hidden identity**
   - Persist the hidden-identity preference on the backend, not only in Room/local state.
   - When enabled, issue LiveKit participant tokens with a neutral display name and never return the real username in room roster/chat/gift payloads to hosts, moderators or members.
   - Keep moderation actions bound to opaque internal IDs; do not reveal the account identity to room staff.
   - Add API tests proving that every room-facing response masks the identity.

2. **Live voice role enforcement**
   - Connect seat promotion/demotion and mute/kick actions to LiveKit server-side participant permissions.
   - Revoke publish permission immediately when a speaker is demoted or removed; do not rely on the Android UI to stop audio.
   - Add host transfer, moderator role policy, room lock state and membership ban checks on the server.
   - Verify token refresh/reconnect cannot restore an old privilege.

3. **Room lifecycle and consistency**
   - Make join/leave, capacity checks, seat allocation and room shutdown transaction-safe.
   - Handle disconnect/heartbeat expiry so crashed clients do not occupy seats indefinitely.
   - Add room event history for joins, leaves, role changes, kicks and moderation decisions.

4. **Member safety controls**
   - Add a persistent block list and enforce it in Moments, friend requests, direct messages and room invitations.
   - Add report review states, moderator/admin queue, evidence retention policy and appeal path.
   - Add per-user and per-device anti-spam limits for friend requests, comments, DMs and reports.

5. **Social access rules**
   - Enforce DM authorization and block rules on both read and send endpoints.
   - Add conversation pagination and message deletion/retention policy.
   - Add private Moments visibility (public/friends/private) and enforce it server-side.

## P1 — High-value product features

1. **Real-time social layer**
   - WebSocket or managed realtime events for room rosters, chat, seat queue, gifts, reactions and DM delivery.
   - Typing indicators, delivered/read states, online presence and last-seen privacy controls.
   - Push notifications for messages, friend requests, room invitations and followed creators going live.

2. **Richer Moments**
   - Signed object-storage uploads for photos/video, thumbnail generation and moderation scanning.
   - Feed filters: Following, Popular, Nearby (opt-in only), and newest.
   - Save/bookmark, share, comment replies and creator profile links.

3. **Discovery and matching**
   - Interest-based room recommendations and searchable room tags.
   - Optional match preferences (language, interests, age band) with transparent controls.
   - Random voice matching with block/skip/report safeguards, cooldowns and abuse prevention.
   - “Join with a friend” and invite links with expiry.

4. **Creator and agency tools**
   - Host dashboard: room visits, peak concurrent listeners, session duration and gift summaries.
   - Agency roster, role audit, publisher activity and period-based statements.
   - Keep commission/bonus settlement disabled until accounting period, eligible gross/net basis and approval rules are explicitly defined.

5. **Retention and engagement**
   - Server-authoritative daily/weekly missions with idempotent reward claims.
   - Seasonal events, limited-time room themes and transparent event leaderboards.
   - Streaks and achievement badges that do not require paid purchases.
   - Referral program with fraud checks and delayed reward settlement.

## P2 — Differentiating JOYO experiences

- **Live subtitle / translation:** opt-in speech-to-text and translation with clear recording/processing consent and per-room controls.
- **Room soundboard:** host-controlled sound effects with volume normalization, rate limits and listener mute.
- **Co-host stage:** scheduled speaker slots, queue priority rules and host handover.
- **Private circles:** invite-only groups with shared rooms, group chat and event calendar.
- **Profile showcase:** pinned Moments, interest badges, earned achievements and privacy-aware visitor controls.
- **Accessibility:** live captions, larger controls, reduced motion and stronger TalkBack semantics.
- **Creator safety mode:** slow mode, follower-only chat, new-account restrictions and temporary room lockdown.

## Implementation order

| Order | Workstream | Why it comes first | Completion evidence |
|---|---|---|---|
| 1 | Backend hidden identity | UI masking alone does not protect API/token identity | API tests inspect all room responses and LiveKit participant name |
| 2 | LiveKit role revocation | A demoted speaker must lose publish rights immediately | Two-device tests for promote/demote/kick/reconnect |
| 3 | Block/report moderation | Core user safety and abuse prevention | API authorization tests + moderator queue workflow |
| 4 | Room lifecycle/realtime | Prevent phantom members and stale seats | Concurrent join/leave and reconnect tests |
| 5 | DM/privacy rules | Protect private conversations and user controls | Block/read/send/visibility tests |
| 6 | Media storage + Moments | Unlock the visual social feed safely | Signed upload, size/type validation and moderation tests |
| 7 | Presence/push/discovery | Improve return visits and room discovery | End-to-end notification and privacy tests |
| 8 | Creator/agency analytics | Support sustainable creator ecosystem | Auditable period statements and reconciled ledger |

## Confirmed repository gaps from this review

- Voice tokens now apply the profile hidden-identity preference to the LiveKit participant display name and use a room-scoped opaque LiveKit identity for hidden participants. The REST roster returns `Gizli Kişi` plus opaque room-scoped participant keys, not account UUIDs; staging API and LiveKit verification is still required.
- Voice promotion/demotion code synchronizes active LiveKit publish permissions and uses guarded database compensation on synchronization failure; this needs two-device staging verification, including disconnect/reconnect and newly blocked peers.
- Remaining voice gaps include full multi-speaker/realtime roster delivery, forced removal of already-connected peers when a new block is created, and foreground audio lifecycle/device reconnect verification.
- The social API is currently a REST persistence layer; realtime delivery, typing/presence, block lists, media uploads and moderator/admin workflows are not connected.
- Moments currently expose author usernames in the feed response and the current backend schema does not define per-post visibility.
- Media upload is not production-ready; profile avatar upload requires object storage.
- Wallet/gift backend primitives exist, but every Android purchase, gift, withdrawal and balance display path still needs end-to-end integration and reconciliation testing.
- Agency commission and weekly bonus settlement must not be activated until the accounting basis and period are defined.

## Release discipline

- Do not mark a feature complete because a screen or local model exists.
- Every money-like reward must be server-authoritative, idempotent and ledger-backed.
- Every privacy preference must be enforced in API responses and realtime/media tokens, not just hidden in Compose.
- Every moderator action must be permission-checked server-side and audited.
- Run backend validation/build and Android assemble/unit tests before release; perform two-device voice, billing license-test and physical-device lifecycle checks.
- No GitHub Actions dependency is assumed; checks can be run locally or in the chosen build environment.

## 11-point completion tracker (updated 2026-12-15)

| # | Work item | Repository status | External gate |
|---:|---|---|---|
| 1 | Backend core API | Implemented foundation; endpoint coverage still incomplete | Build + API integration tests |
| 2 | LiveKit active-user permission synchronization | Code added for active participant promote/demote; rollback/compensation included | LiveKit secrets + two-device verification |
| 3 | Wallet and diamond ledger | PostgreSQL ledger and atomic room-gift settlement exist | Audit every local reward/store path; reconcile Android flows |
| 4 | Google Play purchase verification | Publisher API receipt verification and RTDN exist | Play service account, package ID, Play Console products and license tests |
| 5 | Diamond withdrawal/payment | Encrypted IBAN, MOD-97, reserve/review/refund/manual paid confirmation; Android now calls server withdrawal endpoint | KYC approval and real bank transfer provider; no automatic payout |
| 6 | Media storage/upload | S3-compatible signed upload/read API added; object ownership and metadata checked | Configure S3/R2 credentials; wire Android avatar/Moments and scan content |
| 7 | Android APK/device tests | Not run in this environment | Gradle build and physical Android devices |
| 8 | Render deployment | Existing `yakin-joyo` service points to a different repository (`zetsu58/Joyo`) | Correct source repo/root directory and configure secrets before deploy |
| 9 | Backend build/Prisma validation | Not run in this environment | Run `npm install`, `npm run db:validate`, `npm run build` |
| 10 | Financial server verification | Play purchases, room gifts and Android withdrawals use server-side validation; local mission coin/diamond claims and ALTIN store purchases are now fail-closed rather than fabricating local balances | Build server mission progress/reward and store-purchase endpoints before re-enabling these actions |
| 11 | Missing integration alignment | API contracts and docs updated; media and voice integrations remain partly unconnected | Android API wiring, credentials and end-to-end tests |

Do not label items 7–11 complete until their evidence gates have passed. Render deployment was intentionally not triggered because the connected free service is wired to a different GitHub repository and the current database is a temporary free instance with a stated expiry date.

### 2026-12-15 follow-up — weekly bonus claim
- Added `POST /api/v1/agencies/weekly-bonus/claim` for server-approved publisher bonuses.
- The API does not accept a client-supplied reward amount; it credits only the stored `APPROVED` bonus, marks it `CLAIMED`, and writes a wallet ledger entry in one serializable transaction.
- `X-Idempotency-Key` is required; repeated claims return the original ledger result instead of crediting diamonds again. Android API/repository call was already present and now has a matching backend route.
- Still requires Prisma migration/deploy and integration tests against a configured database before production use.

### 2026-12-15 follow-up — Android media upload client
- Added Android DTOs for media presign, completion, and temporary read URL; API calls explicitly carry the bearer token.
- Added `MediaUploadRepository`: validates JPEG/PNG/WebP, enforces a 10 MiB client limit, obtains a presigned PUT URL, uploads with a separate credential-free OkHttp client, asks the API to verify the stored object, and obtains a temporary read URL.
- Profile avatar upload is connected to remote profile saving. Moments image upload/create, authenticated feed reads, and per-viewer signed URL resolution are connected to the Moments tab. Signed URLs expire after five minutes and are refreshed when the tab is opened; they are not stored as permanent IDs.
- Android build and storage integration tests have not been run.


### Media association and authorization (2026-12-15)

- [x] Persist media asset references for profile avatars and Moments images.
- [x] Add owner-checked avatar attachment and READY-image validation for Moments creation.
- [x] Permit signed URL resolution for owned assets and assets referenced by a profile avatar or Moments post; unreferenced assets stay private.
- [x] Wire Android remote profile saving to upload/attach avatars and resolve fresh signed URLs.
- [x] Wire Moments screen/feed to upload, attach, display and refresh image URLs on tab entry.
- [ ] Apply the updated Prisma schema to the managed database through the controlled schema-sync process before enabling the routes.
- [ ] Add moderation scanning, orphan cleanup, and object-store/device integration tests.


### 2026-12-17 follow-up — voice moderation reliability
- Added an atomic Room compare-and-set for speaker-request review so concurrent host/moderator decisions cannot both process one request.
- Added a timestamped 10-minute processing lease, recovery of expired and legacy null-timestamp claims, and Room database migration 5→6 to preserve existing local data.
- Expanded the manual voice-room smoke checklist from 15 to 20 cases. These are prepared checks, not passing test evidence; Android build, backend build, Prisma validation and physical-device testing remain open.
