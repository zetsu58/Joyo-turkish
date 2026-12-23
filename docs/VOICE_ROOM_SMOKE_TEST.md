# JOYO Voice Room — Manual Smoke Test Checklist

Status: prepared, not executed. This checklist is for a staging backend and Android debug builds.

## Test setup

- Use a staging PostgreSQL database and a staging JOYO API.
- Configure `DATABASE_URL`, `JWT_ACCESS_SECRET`, `LIVEKIT_URL`, `LIVEKIT_API_KEY`, and `LIVEKIT_API_SECRET` in the backend secret store. Never place secrets in this file or the APK.
- Build/install the Android app on at least two physical Android devices.
- Prepare three verified test accounts: room owner, assigned moderator, and listener/speaker.
- Create a disposable room with spare seats. Record the room ID and test account labels in the test run, not in source control.
- Keep purchases, real payouts, production accounts and production databases out of this test.

## 20 test cases

| # | Test | Expected result |
|---|---|---|
| 1 | Owner creates a room and joins it | Room is active; owner is HOST at seat 0; microphone starts muted. |
| 2 | Listener joins with valid access | Membership is persisted; listener receives a short-lived token with publish disabled. |
| 3 | Join with invalid room PIN | API rejects the request; no membership is created. |
| 4 | Join a full room | API returns `409 ROOM_FULL`; no extra member is inserted. |
| 5 | Fetch participant roster as a room member | Roster contains opaque participant keys and no account UUIDs. |
| 6 | Fetch roster as a non-member | API returns `403 ROOM_MEMBERSHIP_REQUIRED`. |
| 7 | Enable hidden identity and fetch roster | Display name is `Gizli Kişi`; real username/account ID is not exposed. |
| 8 | Moderator resolves a room participant key | Only an authorized owner/moderator gets a room-scoped opaque key; response has no target UUID. |
| 9 | Ordinary listener tries key resolution | API returns `403 ROOM_MODERATION_REQUIRED`. |
| 10 | Moderator promotes a listener to an available seat | API accepts once; persisted role/seat and LiveKit publish permission agree. |
| 11 | Promote the same already-seated participant again | API returns `409 MEMBER_ALREADY_HAS_SEAT`; existing seat is unchanged. |
| 12 | Two moderators race to claim the same seat | One action succeeds; the other receives a conflict; no duplicate seat assignment exists. |
| 13 | Moderator demotes a seated speaker | API accepts; seat is cleared; LiveKit publish permission is revoked. |
| 14 | Demote a listener who has no seat | API returns `409 MEMBER_NOT_ON_SEAT`; membership remains unchanged. |
| 15 | Drop network, restore it, reconnect, then leave | Client obtains a fresh server token, roster/permission refresh resumes, and leave removes membership/LiveKit presence. |
| 16 | Upgrade local Room database from version 5 to 6 | `processingStartedAtMillis` is added and existing user, room, wallet and request rows remain intact. |
| 17 | Recover a legacy `PROCESSING` request with a null lease timestamp | Review operation restores it to `PENDING` before evaluating the requested action. |
| 18 | Recover a `PROCESSING` request whose lease is older than 10 minutes | Request is restored to `PENDING` and can be reviewed again. |
| 19 | Review a request whose lease is younger than 10 minutes | Recovery does not release the active claim; a second reviewer is rejected. |
| 20 | Two moderators approve/reject the same speaker request simultaneously | Exactly one compare-and-set claim succeeds; only one final decision and one seat assignment are recorded. |

## Additional checks before beta

- Repeat tests 5–7 with the hidden user as host/moderator observer and confirm no hidden identity is revealed in any room-facing API response.
- Verify rate-limit responses for room discovery, room create/close, join, token, roster, key lookup, promote, demote, mute, kick, ban, unban, moderator assignment, moderation history and leave endpoints.
- Verify a LiveKit permission-sync failure compensates the database seat/role change.
- Confirm the room owner can close the room but a moderator cannot.
- Capture API status, app version, Android version, device model and sanitized logs for each failed case.

## Exit criteria

Do not call the voice-room flow beta-ready until all 20 cases pass on staging, backend and Android builds succeed, and two-device audio tests confirm microphone publish/subscription, moderation revocation, reconnect and clean leave. This checklist itself is not evidence that any test has passed.


## Moderator microphone-seat regression
- [ ] A moderator promoted to a microphone seat can publish audio while retaining the MODERATOR role in the persisted membership row.
- [ ] A seated moderator demoted to listener loses publish permission but retains the MODERATOR role and moderation permissions.
- [ ] A moderator can still manage seats after being demoted from a microphone seat.
- [ ] If LiveKit permission sync fails during moderator promotion or demotion, the seat is rolled back without changing the MODERATOR role.
- [ ] A listener promotion/demotion still changes effective audio permission and roster role as expected.

- [ ] Moderator promotion update writes the same MODERATOR role plus the newly assigned seat index.
- [ ] Moderator promotion compensation clears only the seat index and retains MODERATOR.
- [ ] Moderator demotion clears only the seat index and retains MODERATOR.
- [ ] Moderator demotion compensation restores the previous seat index and retains MODERATOR.

## Room moderation API
- [ ] Only room host or assigned moderator can mute, kick or ban.
- [ ] Moderators cannot mute/kick/ban host or another moderator.
- [ ] Muting a seated speaker revokes LiveKit publish permission immediately; unmuting restores it only if a seat remains assigned.
- [ ] LiveKit permission-sync failure restores the previous persisted mute state.
- [ ] Kicked participant is removed from LiveKit and room membership; microphone time is flushed first.
- [ ] Banned participant is removed and cannot rejoin until ban expires or host/moderator revokes it.
- [ ] Permanent and timed bans report correct expiry; expired bans do not block joining.
- [ ] Unban revokes the latest active ban; subsequent join is allowed.
- [ ] Moderation history is visible only to host/moderators and does not expose participant account IDs.
- [ ] Moderation action reasons are capped at 240 characters and list pagination is capped at 100.

- [ ] Only the room owner can grant or revoke moderator authority.
- [ ] A moderator cannot promote another moderator or change their own role.
- [ ] Revoking moderator authority preserves an existing microphone seat and restores SPEAKER role.
- [ ] Revoking moderator authority without a seat restores LISTENER role.
- [ ] Participant roster displays persisted mute state without exposing account IDs.

- [ ] Ban response returns an opaque moderation `actionId`; unban accepts that ID and never requires a hidden account UUID.

## Android remote moderation UI
- [ ] Remote roster shows persisted mute state and role/seat labels.
- [ ] Mute/unmute actions use the opaque participant key and update the roster after server success.
- [ ] Kick requires confirmation and removes the participant after server success.
- [ ] 24-hour and permanent bans require confirmation and show the correct success state.
- [ ] A moderator cannot see actions against the host or another moderator.
- [ ] Only the host sees moderator grant/revoke controls.
- [ ] Moderator grant/revoke refreshes roster and audit history.
- [ ] Active ban history hides revoked and expired bans; unban submits the opaque action ID.
- [ ] Moderation history is cleared when leaving the room and reloaded when opening the moderation panel.
- [ ] Backend-unavailable and permission errors are shown without applying local-only moderation changes.

- [ ] Android minSdk 24 devices parse ban expiry timestamps without java.time runtime dependencies.
- [ ] Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` before release.


## Moderation hardening regression checks
- [ ] Join with `anonymousEverywhere=true`, then kick the participant; verify the exact hidden LiveKit identity is removed before membership deletion.
- [ ] Join with `hiddenRoomIdentity=true`, then ban the participant; verify the hidden LiveKit identity is removed and the active ban blocks rejoin.
- [ ] Join with both privacy switches false; verify the normal LiveKit identity is removed on kick/ban.
- [ ] Two moderators submit unban for the same active action ID simultaneously; exactly one conditional update succeeds and the other receives `404 ACTIVE_ROOM_BAN_NOT_FOUND`.
- [ ] Repeat the unban race for an expired ban and a previously revoked ban; neither can be reported as newly revoked.
- [ ] Confirm roster, token issuance, permission synchronization and kick/ban removal agree when only `anonymousEverywhere` is enabled.
