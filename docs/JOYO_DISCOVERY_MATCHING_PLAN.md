# JOYO — Discovery and mutual matching implementation plan

## Product boundary

JOYO uses the general social-discovery pattern (profiles, opt-in likes, mutual matches) without copying SoMatch branding, assets, screen layouts, animations or proprietary behavior. Existing Kotlin/Jetpack Compose + Fastify/TypeScript + PostgreSQL/Prisma + LiveKit architecture remains in place; no rewrite to React, Express, Zego or Socket.IO is planned.

## Existing JOYO capabilities confirmed in the repository

- 18+ account registration, email verification and Google sign-in.
- Profile, privacy controls, anonymous display, protected profiles and hidden age.
- Friends/requests, direct messages, blocks and reports.
- Moments feed, image/text posts, likes, comments and reports.
- LiveKit voice rooms, room moderation and direct audio-call invitations.
- Server wallet ledger, room gift settlement, Google Play purchase verification and agency/Coins Bank workflows.

## Newly added backend discovery contract

| Endpoint | Contract |
|---|---|
| GET /api/v1/discover | Page-limited profile discovery; optional gender, country, city, interest, minAge and maxAge filters. |
| POST /api/v1/discover/swipes | Viewer-bound actorRef + LIKE/PASS. Mutual LIKE creates one match. |
| GET /api/v1/discover/matches | Current active matches, masked and viewer-bound. |

Discovery excludes self, blocked peers in either direction, prior swipes, existing matches, protected profiles, unverified accounts and accounts below 18. It respects hidden age and anonymous display preferences. No precise GPS coordinates or distance are collected or exposed by this API. Avatar is exposed only as the existing avatarAssetId reference; clients must use the authenticated media resolver, never raw object keys.

## Data model

- UserSwipe: unique (actorId, targetId), action constrained by the Prisma enum LIKE or PASS, update timestamp and indexes for actor/target lookup.
- UserMatch: canonical ordered (userAId, userBId) pair, unique constraint and match timestamp.
- Reciprocal LIKE creation is serialized by a pair-scoped PostgreSQL transaction advisory lock, then upserted on the canonical pair.

## Release phases

1. Backend schema, routes and pure age/pair helper tests — code committed; runtime verification pending.
2. Prisma migration review, client generation, disposable-Postgres tests and backend build — not started.
3. Android Discover card/list UI, filters, swipe gestures, empty/loading/error states and match confirmation — not started.
4. Match-to-chat handoff using the existing direct-message and actorRef contracts — not started.
5. Abuse controls: rate limits, block/report affordances, user safety controls, moderation queue review and anti-spam telemetry — existing block/report primitives; UX and end-to-end review pending.
6. Realtime match:new delivery via authenticated push/WebSocket event — not started; do not add a permanent Socket.IO dependency before selecting the shared event transport.
7. Production readiness: two-account acceptance tests, concurrency tests, privacy review, metrics and load tests.

## Important non-goals for this batch

- No video matching, face recognition, gender inference, precise location, paid boosts or random stranger video calls.
- No new billing or wallet mutation from a swipe.
- No production migration, deployment, domain purchase or paid service activation.
- No use of SoMatch source code, credentials, private APIs, logo, images or distinctive trade dress.

## Verification status

The schema, backend route module, helper tests and documentation are committed to main. Prisma Client regeneration, Prisma validation, migration creation/application, TypeScript build, automated test execution, Android integration and two-device runtime tests have not been performed. Treat the feature as implementation-in-progress, not production-ready.


## Android client integration update

Android transport DTOs, authenticated Retrofit endpoints, repository methods, ViewModel loading/swipe/match state, a dedicated Compose Keşfet tab and existing actor-reference chat handoff have been added. A Compose test file covers swipe actorRef dispatch and match handoff. This is code committed only: Gradle build, Compose test execution, Prisma migration/client generation and backend integration tests remain outstanding. The initial card uses a safe initials placeholder; avatar media resolution is a separate follow-up.


Discovery UI follow-up: the profile card now exposes a confirmation step for blocking and a reason selector for reports. These actions reuse the existing actor-reference moderation endpoints; after success the ViewModel refreshes discovery and match lists so blocked/reported accounts disappear. Compose tests cover swipe dispatch, empty/error recovery and match-to-chat handoff; moderation dialog behavior still needs device/UI test execution.
