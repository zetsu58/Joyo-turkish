# JOYO privacy enforcement plan

Status: implementation plan based on the current `main` source review. This document does not claim that the privacy switches are fully enforced.

## Current source-backed state

- `Profile` stores 11 privacy preferences and `backend/src/privacy.ts` exposes authenticated GET/PATCH endpoints.
- Android exposes the 11 switches in `ProfileSettingsTab.kt` and stores them in Preferences DataStore.
- `backend/src/voice.ts` masks LiveKit display names and room roster display names when `hiddenRoomIdentity` or `anonymousEverywhere` is enabled.
- `backend/src/social.ts` masks the displayed username in Moments, comments and friend lists when `anonymousEverywhere` is enabled. Some social DTOs still expose account UUID fields (for example Moment `authorId` and comment `userId`); do not describe this as identity-proof anonymity.
- `backend/src/server.ts` currently returns the authenticated user's own birth date in `GET /api/v1/users/me`. This is a self endpoint, not a public-profile endpoint; keep account-owner access intact.
- The current repository review did not identify a dedicated public-profile read route, profile-view-history route, winner-announcement route, greeting-send route, or room-entry announcement publisher. These preferences cannot be honestly marked enforced until those surfaces exist and consume the settings.

## Enforcement matrix

| Preference | Required enforcement point | Current status |
|---|---|---|
| anonymousEverywhere | Every public user DTO, social feed, comments, room roster and event payload | Partial; display-name masking exists, UUID leakage remains in some social DTOs |
| anonymousLeaderboard | Every leaderboard query and row serializer | Not verified / no enforcement found |
| invisibleRoomEntry | Room join event publisher and room activity feed | Not verified; no event publisher identified |
| hideWinnerNotifications | Winner/reward announcement producer and recipient payload | Not verified; producer not identified |
| protectProfile | Public profile DTO, media authorization and profile interaction policy | Not verified; no public-profile route identified |
| hideAge | Public profile DTO only; never alter age eligibility checks | Not verified; preserve age-gate logic |
| messageCloudSyncEnabled | Message persistence, history retrieval and cross-device sync policy | Preference only; does not delete stored messages |
| hideCharmLevel | Public profile, room roster and leaderboard serializers | Not verified |
| hidePublisherBadge | Public profile and room participant card serializers | Not verified |
| hideProfileViewHistory | Profile-view write path and viewer-history read path | Not verified; history routes not identified |
| disableGreeting | Greeting eligibility check and greeting action endpoint | Not verified; greeting endpoint not identified |

## Required engineering rules

1. Treat privacy settings as server-authoritative. Never trust a client-side switch to hide data.
2. Apply filtering before serialization. Do not send private fields and rely on Android to hide them.
3. Keep age verification and legal eligibility checks independent from `hideAge`; the setting affects display only.
4. For anonymous identities, avoid returning raw account UUIDs in public DTOs. If actions need a target reference, introduce a short-lived, audience-scoped opaque reference and resolve it server-side with authorization checks.
5. Do not reveal real identities to room hosts or moderators when the product promise says anonymous to everyone in the room.
6. Profile protection must be described accurately: server-side access restrictions can be enforced, but screenshots cannot be universally prevented on all devices.
7. Turning off cloud message sync requires an explicit retention and delivery policy. It must not silently delete messages or break message delivery.
8. Add regression tests for each preference in both enabled and disabled states, including authorization boundaries and blocked-user cases.

## Implementation order

1. Inventory and add public profile DTO/read endpoint, with age/charm/publisher badge redaction.
2. Complete the Moments profile-preview UI using the existing privacy-filtered public-profile endpoint (implemented); then remove raw identity leakage from anonymous Moments/comment DTOs using opaque action references and update Android DTOs/actions together.
3. Implement leaderboard filtering and anonymous row serialization.
4. Add room-entry and winner-announcement event producers, then suppress only the relevant public event while preserving room membership and reward accounting.
5. Implement greeting eligibility checks.
6. Define message sync semantics, then enforce retrieval/device sync behavior.
7. Implement profile-view history write/read policy and profile protection.
8. Add integration tests and verify all cases against a disposable PostgreSQL database and two Android clients.

## Acceptance criteria

- No hidden field appears in public API JSON, LiveKit metadata, push payloads, logs exposed to clients, or analytics payloads.
- A privacy preference change takes effect on the next relevant request/event and does not require reinstalling the app.
- Turning a preference off restores the normal public presentation without changing underlying account data.
- Account owner and authorized moderation workflows retain only the access needed for safety and operations; no hidden identity is exposed to room participants.
- Backend build, Prisma validation, API integration tests and Android build pass before release.

## Validation status

No build, integration test, migration, load test, or production deployment is implied by this plan. Validate on a disposable environment before production rollout.


## December 2026 UI wiring note

The Moments feed now offers a profile-preview action backed by the existing public-profile API. The preview uses the server-filtered DTO and does not expose email, birth date or account ID in its rendered card. The feed's transport DTO still contains raw `authorId` and comment DTOs still contain raw `userId`; anonymous identity protection therefore remains incomplete until the opaque-reference migration is implemented end-to-end.


## Actor-reference migration status

The first additive migration layer is implemented: viewer-bound encrypted references (12-hour expiry), actor-profile lookup and actor-message GET/POST routes, plus Android API/repository contracts. The old UUID fields are intentionally still present in Moments and comment DTOs. Next, migrate Room persistence and all UI actions to actorRef; only then remove the legacy UUIDs. This change has not been built or integration-tested.


## Android actor-reference persistence update

The Android Moment cache stores optional actorRef values through a non-destructive Room 6→7 migration. New feed responses persist the encrypted reference; profile preview and Moment chat use it where available. Legacy cached rows still use the UUID fallback for profile/chat compatibility. Friend-list and blocked-list local Room flows remain UUID-backed; legacy UUID fields therefore remain exposed pending their migration.


## Actor-reference action migration update

- Viewer-bound actor-reference endpoints now cover friend requests, request acceptance, block/unblock and user reports.
- Friend and incoming-request server projections include viewer-bound actorRef and no longer include raw userId fields. Android friend DTOs use actorRef as transient UI identity.
- Moments cards wire friend-request, block and the reason-selection report dialog through actorRef. Comment rows use actorRef for profile navigation, friend request and block.
- Report-by-reference stores the report, creates the block and removes friendship rows atomically. Block-by-reference stores the block and removes friendship rows atomically.
- Android reason mapping keeps the API enum contract aligned for audio-inappropriate and scam report choices.
- Remaining: friend-list and blocked-list UI still use local UUID-backed models; remove legacy response IDs only after those consumers and all moderation/call/report paths migrate. All tests/builds remain unexecuted.


## Friend-list actor-reference update

Accepted friends and incoming requests now omit raw account UUIDs from server projections. Android DTOs and ViewModel use the viewer-bound actorRef as a transient UI identity; overlapping refreshes are generation-guarded. Audio calling remains unavailable for actor-reference friends until a server-authoritative call invite/session API replaces the legacy local-only helper. This change is code-only and has not been built or tested.
