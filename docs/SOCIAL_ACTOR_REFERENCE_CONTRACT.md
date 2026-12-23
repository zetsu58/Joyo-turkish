# JOYO Social Actor Reference Contract

Status: additive migration layer; legacy UUID fields remain until all Android call sites are migrated.

## Token properties

- Issued by the authenticated Moments and comment responses as `actorRef`.
- AES-256-GCM authenticated encryption; the key is derived from the server's `JWT_ACCESS_SECRET` with a JOYO-specific domain separator.
- Payload binds the target account to the authenticated viewer and the `social-actor` purpose.
- Lifetime: 12 hours. A new feed/comment response can issue a fresh reference.
- A reference copied to another account, modified, malformed, or expired is rejected.
- Token contents are not readable from the client; no account UUID is encoded in clear text.
- The token is a routing capability, not proof of friendship, consent, or permission. Each action rechecks account status, block state, and profile protection.

## Endpoints

- `GET /api/v1/social/actors/{actorRef}/profile`: returns the same allowlisted public profile projection as the UUID-based profile endpoint; protected profiles remain owner-only.
- `GET /api/v1/social/actors/{actorRef}/messages`: returns up to 100 messages with `direction` (`INCOMING` / `OUTGOING`) and no sender/recipient UUIDs.
- `POST /api/v1/social/actors/{actorRef}/messages`: sends a message with a 1–500 character body and returns a message projection without account UUIDs.

All routes require a verified authenticated session, apply private no-store cache headers, check blocks and active-account state, and have rate limits.

## Rollout constraints

- Current Moments and comment responses include both legacy `authorId` / `userId` and the new `actorRef`. This is intentionally transitional; raw UUID exposure is NOT yet removed.
- Android DTOs, Retrofit/repository contracts and the Moment-to-chat navigation now understand actor references. Moment chat opens a dedicated UUID-free screen that loads profile/message projections through actorRef and sends messages through the encrypted-reference endpoint. Existing friend-list chat and legacy local Room records still rely on UUIDs.
- Do not remove legacy UUID fields until Room persistence, followed-feed filtering, own-post detection, profile navigation, comment actions, and the complete chat UI have all moved to actor references.
- Actor references expire after 12 hours. The client must refresh the feed or comment list after an expired-reference response.
- Rotate `JWT_ACCESS_SECRET` only with a planned session/token migration; rotation invalidates actor references and existing access tokens.


## Unit test command

Run `npm run test:social-actor-ref` in the backend package. The suite covers viewer binding, authenticated-ciphertext tampering, expiry, malformed/oversized tokens and invalid viewer IDs. Tests are authored but not yet run.

## Android actor-reference chat rollout

- `MomentsScreen` prefers the feed-issued `actorRef` when opening a conversation; legacy cached posts without a reference temporarily fall back to the existing friend/chat flow.
- `JoyoViewModel` tracks actor-reference chat state separately from the legacy `UserProfile` conversation state, guards asynchronous results against a changed/closed conversation, and exposes refresh/send operations.
- `ActorReferenceChatScreen` receives only the sanitized public profile and ID-free message DTOs. It does not accept a peer UUID or expose the call action that requires a legacy local profile.
- HTTP 401/403/404/429 responses are mapped to session, block, expired-reference and rate-limit guidance.
- Compose instrumentation tests were added for rendering an anonymous actor chat and showing an expired-reference error. They are authored but have not been run.

Remaining migration: friend-list conversations, friend/block/report actions, and old cached Moment records still use legacy UUID paths. Raw `authorId` and `userId` response fields remain intentionally present until those paths migrate.


## Actor-reference social actions

The authenticated action routes now accept the same viewer-bound encrypted reference:

- `POST /api/v1/social/actors/{actorRef}/friend-request`
- `POST /api/v1/social/actors/{actorRef}/friend-accept`
- `POST /api/v1/social/actors/{actorRef}/block`
- `DELETE /api/v1/social/actors/{actorRef}/block`
- `POST /api/v1/social/actors/{actorRef}/report`

Friend-list and incoming-request server projections now add a viewer-bound `actorRef` alongside the legacy `userId` field for compatibility. Existing Android local Room friend flows are not migrated to consume these server projections yet; raw IDs remain a known transitional exposure.

The Android Retrofit and repository layers now expose all five actions. The Moments card offers actor-reference friend-request and block actions only when the cached post has an actorRef; old cached posts do not show inert action controls. The ViewModel exposes friend, block and report operations. Report-by-reference records the report and creates the reporter's block in one database transaction.

The Moments card and comment rows wire profile navigation, friend request and block through actorRef. The Moments card also opens a reason-selection user-report dialog. A report transaction stores the report, creates the viewer's block and removes either-direction friendship edges.

All added routes and UI paths are code changes only. API integration tests and Android build/instrumentation tests have not been executed.


## Blocked-list client migration

The authenticated `GET /api/v1/blocks` projection now includes a viewer-bound actorRef per blocked account and masks usernames when the target enables account-wide anonymity. The legacy userId remains temporarily for compatibility. Android maps actorRef into the transient UI profile object; the blocked-user screen passes that reference to the ViewModel, which prefers the actor-reference unblock endpoint. Old cached entries without actorRef retain the legacy fallback. Actor-reference unblock is rate-limited. The Compose tests are authored but have not been executed.


Android friend-list transport now has DTOs and authenticated Retrofit/repository reads for both accepted friendships and incoming requests, plus a ViewModel action for accepting a request by actorRef. The existing FriendsTab is still backed by local Room FriendItem rows; it has not yet been switched to the server projections, so its accept/reject/chat actions are not yet fully reference-based. Legacy UUID fields remain until that UI migration is complete.


## Friends and incoming requests UI integration

The Android ViewModel now seeds the contacts list from local Room data for fallback, then refreshes it from authenticated `GET /api/v1/friends` and `GET /api/v1/friends/requests`. Server projections provide viewer-bound actorRef, masked display name and location. The Messages tab triggers a refresh when opened. The existing FriendsTab callback now passes actorRef for incoming request acceptance and decline; decline is handled by `POST /api/v1/social/actors/:actorRef/friend-decline`, which only updates the viewer's incoming PENDING friendship edge. Accepted friend chat opens through the actor-reference profile/message routes. Legacy UUID remains in the in-memory peer model for existing voice-call code and has not been removed from API projections. Compose tests are authored but not executed.


## Friend-list payload hardening (2026-12-23)

The accepted-friends and incoming-request projections now omit raw peer/requester UUIDs. Android's `ActorFriendDto` and `ActorFriendRequestDto` carry the viewer-bound `actorRef` as the transient UI identity. The ViewModel uses that opaque reference for the temporary `UserProfile.id` field; it must not be persisted as an account UUID or passed to UUID-only endpoints. Overlapping refreshes are generation-guarded so a late response cannot replace a newer list. Audio calling is deliberately hidden/blocked for actor-reference friends until a server-authoritative call invitation/session API exists; the legacy local-only call-session helper is not a safe substitute.


## Direct-call invitation contract (phase 1)

- POST /api/v1/social/actors/{actorRef}/call-invites creates a 45-second AUDIO invitation only for an accepted friend.
- GET /api/v1/social/call-invites/incoming lists pending invitations for the authenticated callee and expires stale invitations.
- POST /api/v1/social/call-invites/{inviteId}/respond accepts or declines; only the callee can transition a RINGING invitation.
- POST /api/v1/social/call-invites/{inviteId}/cancel allows only the caller to cancel a ringing invitation.
- Peer references are viewer-bound actorRefs; raw peer UUIDs are not returned.
- Acceptance is signaling only. A separate LiveKit room creation/token/cleanup flow remains necessary for a real 1:1 call.
- Prisma schema is additive; a reviewed migration and generated client are required before deployment. No database migration was applied.


## Direct-call media phase 2

- POST /api/v1/social/call-invites/{inviteId}/media-token issues a five-minute LiveKit token only to either authenticated participant of an ACCEPTED invitation.
- The room name is deterministic per invitation; participant identities are HMAC-derived and invitation-scoped.
- Account-wide anonymous display names are masked. The token is restricted to microphone publishing and subscription; data publishing is disabled.
- POST /api/v1/social/call-invites/{inviteId}/end lets either participant end the accepted call and triggers best-effort LiveKit room deletion.
- No media token is returned for pending, declined, expired, cancelled or ended invitations.
- Android transport/repository methods are defined. The UI connection and SDK lifecycle still need wiring and device testing.


## Direct-call Android lifecycle phase 3

- Authenticated GET /api/v1/social/call-invites/{inviteId} exposes status only to caller or callee; expired ringing invitations are marked EXPIRED.
- Android outgoing actorRef calls create an invite and poll status for a bounded period. On ACCEPTED, the client obtains the server media token and connects through LiveKitVoiceRoomSession.
- Incoming call acceptance is exposed through acceptIncomingDirectCall; media credentials are fetched only after acceptance.
- Direct-call microphone starts disabled. An explicit ViewModel method toggles the LiveKit microphone. End-call disconnects the SDK and requests backend cleanup.
- Incoming-call UI and local notification surface have since been added. FCM delivery and real two-device testing remain open.
