# Legacy Express voice-room sample — JOYO adaptation review

Reviewed against the current `main` branch on 2026-12-23.

## Decision

Do not import this Express application, `schema.sql`, PGlite/pg wrapper, JWT format, Socket.IO bus, or in-memory call/queue implementation into JOYO. The sample is a separate product skeleton. JOYO already has a Fastify + TypeScript + Prisma + PostgreSQL backend, Android Kotlin/Compose client, refresh-session authentication, opaque actor references, and LiveKit voice transport. Keep one backend and one identity/session system.

## Feature mapping

| Sample feature | JOYO destination | Adaptation decision |
|---|---|---|
| Register/login/logout | Existing account/auth routes and refresh sessions | Keep JOYO email verification, access/refresh token rotation and revocation. Do not adopt the sample's seven-day custom HMAC token or password-only registration. |
| Public profile and profile edit | Existing profile/media routes | Return the existing public DTO only. Keep avatarAssetId and authenticated signed-media resolution; never expose raw object keys. |
| Block/report | Existing `/api/v1/blocks` and report routes | Keep UUID-free viewer-bound actorRef for peer actions. Preserve transactional block + friendship cleanup and cross-feature enforcement. |
| Discover and swipe | `backend/src/discovery.ts` | Already added: paginated adult-only discovery, privacy filters, actorRef, LIKE/PASS and canonical mutual match. This is the JOYO adaptation of `/discover` and `/swipes`; do not add duplicate Express endpoints. |
| Matches | `GET /api/v1/discover/matches` | Already added. Android discovery/match UI and migration/runtime validation remain pending. |
| Direct messages | Existing friend/message API and actor-reference contracts | Keep friendship authorization and server-side block checks. Do not use the sample's numeric IDs or unrestricted `SELECT *`. |
| Voice calls | Existing direct-call invitation API + LiveKit | Keep participant-scoped invitations, short-lived LiveKit tokens and foreground fallback. Do not port Socket.IO WebRTC signaling or the in-memory `calls` Map. |
| Voice rooms/seats/moderation | Existing room API + LiveKit RoomService | Keep persisted room membership and server-authoritative publish permissions. Do not use the sample's in-memory socket room bus as source of truth. |
| Moments/feed | Existing Moments API + media assets | Keep moderation, block filtering, asset ownership and signed media URLs. |
| Wallet/gifts/VIP | Existing wallet ledger, Play Billing verification and room gift settlement | Never adopt client-trusted coin balances or sample's demo daily reward/gift prices. Preserve idempotent ledger transactions and Play verification. |
| Families/couples/agency | Existing JOYO family/agency/coin-bank domains | Reuse current models and policy routes; do not create parallel tables from the sample. |
| Random matching queue | New durable matching design, only if product approves | The sample's process-local Set is not multi-instance safe. Use PostgreSQL state + Redis coordination/expiry, explicit consent, block filtering, rate limits and cancellation semantics. Not imported. |
| Realtime match notification | FCM/realtime delivery layer | Not yet implemented for mutual matches. Add a generic match event only after the persisted match transaction commits; use an outbox/retry pattern so a push failure cannot roll back the match. Do not expose raw peer UUIDs in the notification payload. |

## Security and correctness issues in the sample

1. `pool.query(schema)` executes the entire schema on every production startup. JOYO must use reviewed, versioned Prisma migrations as an explicit release step.
2. `calls` and `queue` are process-local Maps/Sets. Restart loses state; multiple replicas disagree. They are not suitable for JOYO's horizontal scaling target.
3. Socket.IO authenticates only at connection time. The sample must also handle revoked sessions, account suspension and device/session expiry during a long-lived connection.
4. The sample's custom JWT has no JOYO session ID/refresh-session revocation semantics. Do not merge token formats.
5. The sample returns database-shaped rows in several routes (`SELECT *`, raw room state/messages). JOYO must keep explicit response projections and viewer-bound actorRef.
6. The sample's public profile and discover routes do not implement JOYO's hidden-age, anonymous-everywhere, protected-profile, email-verification and media-asset privacy rules.
7. The sample's swipe endpoint accepts numeric target IDs and performs a separate match lookup after the write. JOYO uses opaque actorRef, canonical pair uniqueness and a PostgreSQL transaction advisory lock.
8. The sample's age validation checks a date string shape but does not strictly round-trip calendar dates. JOYO's UTC age-bound helpers should remain the source of truth.
9. The in-memory limiter is per process and clears all buckets when its map grows beyond 10,000 keys. JOYO should use the configured shared rate-limit infrastructure for multi-replica enforcement.
10. Several operations in the sample are not transactionally complete (for example family/couple flows and notifications after wallet writes). JOYO must preserve atomic DB writes and idempotency keys for money movement.
11. The sample's `trust proxy = 1` is deployment-specific. JOYO must only trust the actual hosting proxy chain; never copy blindly.
12. The sample's room chat and mute checks are not a substitute for LiveKit publish permissions or durable moderation state.

## JOYO work already present

- Fastify backend and Prisma/PostgreSQL schema.
- Verified-email + refresh-session authentication.
- Actor-reference contracts for privacy-sensitive social actions.
- Persistent block/report/friendship enforcement.
- Moments, signed media assets and direct messages.
- LiveKit room tokens, membership and server-side participant permission synchronization.
- Wallet ledger, Play purchase verification and server-side room gift settlement.
- Discovery/mutual-match routes and `UserSwipe`/`UserMatch` schema code.

## Remaining work before enabling discovery/matching

1. Review the current Prisma migration history and generate a new migration for `UserSwipe`/`UserMatch` (and any other schema deltas discovered). Do not apply it to production from this change.
2. Regenerate Prisma Client in the backend build environment.
3. Run Prisma validation, backend TypeScript build, discovery utility tests and PostgreSQL integration tests, including concurrent reciprocal LIKE and block races.
4. Add Android DTO/Retrofit/repository/ViewModel and a native JOYO Discover screen with loading, empty, error, filter and swipe states.
5. Add match detail and handoff to the existing actor-reference message/friend flow; do not create a second chat system.
6. Add report/block affordances to discovery and match surfaces.
7. Add durable post-commit match notification delivery (outbox + FCM/realtime) without leaking peer identifiers.
8. Test two separate accounts/devices, session revocation, age/privacy filters, pagination, block in both directions, duplicate swipes, concurrent likes and offline notification recovery.

## Explicit non-goals

- No Express server or second database.
- No raw UUIDs in public discovery DTOs.
- No custom JWT/session system.
- No Socket.IO WebRTC implementation replacing LiveKit.
- No in-memory queue/call state as production authority.
- No automatic schema push, production migration, deployment, billing change or secret change in this adaptation review.
