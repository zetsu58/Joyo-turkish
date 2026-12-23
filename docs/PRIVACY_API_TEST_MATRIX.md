# JOYO privacy API integration test matrix

Status: test cases authored; none of these tests are claimed as executed.

## Public profile endpoint

Endpoint: `GET /api/v1/profiles/:userId`

1. Missing bearer token returns 401.
2. Expired or revoked session returns 401/403 according to the auth guard.
3. Unverified account cannot read a public profile.
4. Malformed UUID returns 400.
5. Deleted, frozen or missing account returns 404.
6. Missing profile row returns 404.
7. Public profile returns display name, city, country, bio and avatar asset reference.
8. `anonymousEverywhere=true` returns `Gizli Kişi` rather than username.
9. Public response does not include account UUID, email or birth date.
10. `hideAge=true` returns `age: null`.
11. `hideAge=false` returns age calculated from birth date and current UTC date.
12. Birthday boundary is calculated correctly before and on the birthday.
13. `protectProfile=true` blocks a different authenticated viewer with 403.
14. Profile owner can read their own protected profile.
15. `hideCharmLevel=true` returns `charmLevelVisible=false`.
16. `hidePublisherBadge=true` returns `publisherBadgeVisible=false`.
17. Repeated profile reads are rate-limited after 60 requests/minute.
18. Response includes `Cache-Control: private, no-store`.
19. Success and error responses include `Vary: Authorization`, `Pragma: no-cache` and `Expires: 0`.
20. Protected-profile denial responses also carry the no-store headers.
21. Under-18 or invalid legacy birth-date data never produces a negative public age.
22. A public profile payload contains only the documented allowlisted fields.
23. Public profile response never includes `userId`, email, birth date or raw privacy preference values.
24. Profile endpoint remains rate-limited when requests are malformed or denied.
25. Two users with different bearer tokens cannot receive a cached copy of each other's profile response.

## Privacy settings endpoint

19. GET returns only the authenticated account's 11 preference fields.
20. GET and PATCH include `Cache-Control: private, no-store` and `Vary: Authorization`.
21. PATCH rejects unknown keys.
22. PATCH rejects an empty object.
23. PATCH rejects non-boolean values.
24. PATCH changes only supplied fields and preserves all other preferences.
25. Unauthenticated requests cannot read or modify another account's settings.

## Cross-surface regression tests still required

26. Anonymous Moments and comments must not expose raw user IDs in public payloads; current DTOs still need a backward-compatible opaque action reference design.
27. Leaderboard anonymization must be tested once a leaderboard API exists.
28. Invisible room entry must be tested once room-presence announcement events exist.
29. Winner notification suppression must be tested once winner notification producers exist.
30. Greeting opt-out must be tested once the greeting action exists.
31. Message cloud-sync semantics must be approved before enforcing retrieval suppression; it must not silently delete server messages.
32. Profile view-history suppression must cover both event writes and history reads once those flows exist.
33. Room roster and LiveKit identity anonymity must be tested with host, moderator and listener accounts.
34. Blocked-user visibility and profile protection must be tested together.

## Scope notes

- The public profile endpoint currently blocks every non-owner when `protectProfile=true`; friend exceptions are not implemented.
- The endpoint returns visibility booleans for charm and publisher badge rather than actual progression/agency values. It does not invent missing data.
- Android has a Retrofit DTO and GET contract, but no public profile UI is wired to it yet.
- This matrix is a test specification, not a passing test report.


## Android public-profile repository contract

26. Repository refuses the call when the API service is unavailable.
27. Repository refuses the call when the access token is missing.
28. Repository sends the bearer token and requested profile ID to the existing Retrofit endpoint.
29. HTTP 401/403, 404 and 429 are mapped to user-safe messages.
30. Successful HTTP response with an empty body is rejected rather than treated as a valid profile.
31. UI does not render hidden age/charm/publisher values when the server visibility flags are false.
32. UI displays `Gizli Kişi` as supplied by the server and does not substitute a locally cached username.
33. The profile screen does not show the target account UUID or email.
34. Avatar media is resolved only through the authenticated media URL flow; raw object keys are never exposed.


## Authenticated social response cache isolation

35. `/api/v1/blocks` sends `Cache-Control: private, no-store, max-age=0`.
36. `/api/v1/moments` sends `Cache-Control: private, no-store, max-age=0`.
37. `/api/v1/messages/:peerId` sends `Cache-Control: private, no-store, max-age=0`.
38. `/api/v1/friends` and `/api/v1/friends/requests` send `Cache-Control: private, no-store, max-age=0`.
39. `/api/v1/moments/:postId/comments` sends `Cache-Control: private, no-store, max-age=0`.
40. All authenticated social responses include `Vary: Authorization`, `Pragma: no-cache` and `Expires: 0`, including auth failures.
41. A response fetched under one account's token must not be reused for another account by browser, proxy or CDN cache.

42. Compose `PublicProfileSummaryCard` renders the server-masked display name.
43. Compose profile summary omits age when the API returns `age: null`.
44. Compose profile summary renders age only when a non-null value is returned by the server.
45. Profile summary does not display account ID, email, birth date or avatar object key.
46. `PublicProfileSummaryCardTest` instrumentation tests are executed on an Android test target before release.


## Moments profile preview integration

47. Tapping "Profili Gör" on a Moment requests the authenticated public-profile endpoint.
48. A profile with `protectProfile=true` is not rendered to a non-owner; the API denial is surfaced safely.
49. While the profile request is pending, the UI shows a loading state rather than an empty or stale profile.
50. A slower response for a previously selected author cannot overwrite the latest selected profile.
51. Closing the profile preview cancels the pending request and clears the displayed profile.
52. The preview uses only `PublicProfileSummaryCard` and server-returned allowlisted fields.
53. The profile preview has an explicit close action and supports system back/dismiss behavior.


## Encrypted social actor-reference regression cases

54. Moments feed issues an encrypted actorRef bound to the authenticated viewer and the post author.
55. Moment creation response also includes an actorRef bound to the creator and requesting viewer.
56. Comment list issues a viewer-bound actorRef for each comment author.
57. Comment creation response includes a viewer-bound actorRef for its author.
58. Actor reference payload is not readable as a clear-text UUID.
59. A malformed, truncated, tampered or unsupported-version actorRef is rejected.
60. An actorRef issued to viewer A is rejected when presented by viewer B.
61. An expired actorRef is rejected and the client is instructed to refresh the feed/comments.
62. An actorRef cannot be used for a different purpose or route family.
63. Actor profile route rechecks active account status, block state and protected-profile access.
64. Owner can still view their own protected profile through their own actorRef.
65. Actor message GET rechecks block state and returns direction/body/timestamps without senderId or recipientId.
66. Actor message POST rejects empty/oversized bodies, blocked peers, inactive peers and self-targeting.
67. Actor message POST response contains no senderId or recipientId.
68. Actor profile and message endpoints apply private no-store cache headers and rate limits.
69. Existing UUID-based profile and messaging endpoints remain backward-compatible during the staged migration.
70. Legacy UUIDs are not removed from Moments/comment DTOs until Android persistence and all consumer paths have migrated.
71. Secret rotation invalidates actor references; verify expected 404 behavior and client feed refresh.


## Android persistence and navigation cases

72. Room 6→7 migration adds nullable `moment_posts.actorRef` without dropping existing Moment rows.
73. Legacy cached Moment rows with a null actorRef continue to open profiles through the legacy UUID endpoint during rollout.
74. Fresh remote Moments persist actorRef into Room and restore it through `MomentPostItem`.
75. Moments profile navigation selects the actor-reference endpoint when the cached actorRef begins with the supported version prefix.
76. A stale actorRef returns a safe refresh message; the user can refresh the feed and obtain a new reference.
77. Room migration 5→6→7 runs sequentially and retains the speaker-request lease column.
78. New actor-reference message repository methods do not deserialize sender or recipient UUIDs.


79. Run `npm run test:social-actor-ref`; viewer binding, ciphertext tampering, expiry and malformed-input unit tests pass.


## Actor-reference chat UI migration

80. Tapping the chat action on a fresh Moment passes the viewer-bound actorRef, not the Moment author's raw UUID.
81. Opening an actor-reference conversation requests the sanitized profile and message list using the actorRef endpoints.
82. Actor-reference chat state is isolated from the legacy friend-chat state.
83. A late profile/message response for a previously selected actorRef cannot overwrite a newer conversation or a closed chat.
84. Actor-reference chat message projections render using INCOMING/OUTGOING direction without senderId or recipientId.
85. Sending a message uses POST `/api/v1/social/actors/{actorRef}/messages` and never the UUID-based `/api/v1/messages/{peerId}` endpoint.
86. A 404 caused by an expired actorRef tells the user to refresh the Moment feed and reopen the chat.
87. A 403 block response is surfaced as a safe message and does not reveal the peer UUID.
88. Closing the actor-reference chat clears its actorRef, profile, messages, loading state and error.
89. Cached legacy Moments with a null actorRef remain compatible during the staged migration.
90. `ActorReferenceChatScreenTest` verifies masked profile rendering, ID-free message rendering, input/send controls and expired-reference messaging.
91. Android instrumentation tests are executed before release; authoring the test is not considered a pass.

Current execution status: cases 80–91 are specifications only; no Android build or instrumentation run has been performed.


## Actor-reference social action migration

92. Friend-request endpoint resolves a valid viewer-bound actorRef and creates/reuses the correct friendship without accepting a raw peer UUID.
93. A reference issued to viewer A is rejected for viewer B on friend-request, friend-accept, block, unblock and report routes.
94. Friend-accept only accepts a pending request from the referenced actor to the authenticated viewer.
95. Block-by-reference creates the viewer→target block and removes either-direction friendship rows atomically.
96. Unblock-by-reference deletes only the authenticated viewer's block edge.
97. Report-by-reference validates the reason/details, records the report and creates the reporter's block in one transaction.
98. Expired, malformed, tampered and self-target actor references are rejected without revealing the target UUID.
99. Rate limits apply to friend-request, friend-accept, block and report actions.
100. Friend-list and incoming-request projections include viewer-bound actorRef values for client migration.
101. Cached Moments without actorRef do not display actor-only friend/block controls.
102. Android friend/block actions on a fresh Moment use actor-reference Retrofit methods, not legacy UUID endpoints.
103. Android actor-reference user-report dialog submits a supported reason and sanitized details; INAPPROPRIATE_AUDIO and SCAM are mapped to backend-supported reason values.
104. All backend action-route integration tests and Android tests must run before release; these cases are specifications only.

Execution status: cases 92–104 have not been executed. No production database changes or deployments were performed.


## Moment user action UI migration

105. Fresh Moment cards show friend-request and block controls only when actorRef is present.
106. Friend-request and block controls call the actor-reference repository methods and do not pass the author's UUID.
107. The user-report dialog submits the selected reason and details through the actor-reference report endpoint.
108. Android report reasons INAPPROPRIATE_AUDIO and SCAM are normalized to the backend's INAPPROPRIATE_CONTENT and OTHER contract values.
109. Successful actor-reference reporting creates the report, viewer→target block and deletes either-direction friendship edges in the same server transaction.
110. Moment comment rows use actorRef for profile navigation, friend request and block actions; cached comments without actorRef show no actor controls.
111. A malformed or expired actorRef displays a safe error and does not fall back to a UUID action for newly issued references.
112. Legacy IDs remain in the server friend list during rollout; verify no client treats actorRef as a UUID.
113. Compose UI tests verify friend/block/report actions are available for referenced Moment users and hidden for legacy cached posts.
114. Backend route integration tests verify viewer binding, rate limits, block/friendship side effects and report transaction rollback behavior.

Execution status: cases 105–114 are specifications only; no Android build, instrumentation tests, backend typecheck or API integration tests have been run.


## Blocked-list actor-reference rollout

115. `GET /api/v1/blocks` returns a viewer-bound actorRef for every blocked user.
116. Blocked-list usernames respect the target profile's anonymousEverywhere preference.
117. Actor references in the blocked list cannot be reused by a different viewer.
118. Actor-reference unblock removes only the authenticated viewer's block edge.
119. Actor-reference unblock is rate-limited and rejects expired, malformed or tampered references.
120. Android blocked-list mapping preserves actorRef in the transient UserProfile UI model without writing it into the Room account table.
121. BlockedUsersScreen passes actorRef to the ViewModel when present and falls back to the legacy ID only for old cached entries.
122. Compose test verifies referenced entries pass the opaque token to the unblock callback.
123. Compose test verifies legacy cached entries retain their existing fallback behavior.
124. The ViewModel chooses actor-reference unblock when the current blocked-list item has a reference, and refreshes the list after success.
125. Backend integration tests must verify that actor-reference unblock does not remove the reverse-direction block edge.

Execution status: cases 115–125 are authored specifications. Android build, instrumentation and backend integration tests have not been run.


## Friends and incoming-request actor-reference UI migration

126. The authenticated friends projection returns viewer-bound actorRef plus privacy-safe display name and profile location.
127. The incoming request projection returns viewer-bound actorRef plus privacy-safe display name and profile location.
128. Friend DTOs accept optional location fields without requiring a Room migration.
129. Repository rejects malformed or oversized actorRef values in friend projections.
130. Friend list repository maps HTTP 401/403/429 into actionable errors.
131. ViewModel seeds its list from local Room data, then replaces it with server-backed accepted friends and incoming requests after a successful fetch.
132. The Messages tab refreshes server-backed friend data when opened.
133. FriendsTab acceptance passes actorRef to the callback and routes to the viewer-bound accept endpoint.
134. FriendsTab decline passes actorRef to the callback and routes to the viewer-bound decline endpoint.
135. Friend decline endpoint only updates the authenticated viewer's incoming PENDING edge to DECLINED.
136. Accepted friend chat opens through actorRef-based profile/message endpoints instead of the legacy UUID chat route.
137. If the remote friend list fails, the existing local list is retained instead of being cleared.
138. Compose instrumentation tests cover actorRef propagation for accept and decline actions.

Execution status: cases 126–138 are specifications; backend integration tests, Android build and instrumentation tests have not been run.


139. Friend-list GET is rate-limited to 60 requests/minute per authenticated caller.
140. Incoming-request GET is rate-limited to 60 requests/minute per authenticated caller.
141. Friend-list projections suppress city and country when the target enables protectProfile.
142. Incoming-request projections suppress city and country when the requester enables protectProfile.

Execution status: cases 139–142 are specifications; they have not been executed.


## Actor-reference friend-list identifier minimization

143. `GET /api/v1/friends` returns actorRef and privacy-safe profile fields without a raw `userId`.
144. `GET /api/v1/friends/requests` returns actorRef and privacy-safe profile fields without a raw requester ID.
145. Android friend DTOs decode the ID-free response contract and use actorRef as the transient UI key.
146. Overlapping friend-list refreshes cannot let an older response overwrite the latest response.
147. Actor-reference friends cannot enter the legacy local-only audio-call flow; the UI does not expose that call action until a server-routed call contract exists.

Execution status: cases 143–147 are specifications only; no backend or Android tests have been run.


## Server-authoritative direct-call invitation scenarios

148. Caller requires accepted friendship before creating an invitation.
149. Self-invites and invalid, expired or viewer-mismatched actorRefs are rejected.
150. Blocked peers cannot receive or accept invitations.
151. Duplicate active ringing invitations return conflict.
152. Incoming invitation list is restricted to the authenticated callee.
153. Stale ringing invitations are expired before list response.
154. Anonymous caller names are masked in incoming invitation responses.
155. Only the callee can accept or decline an invitation.
156. Expired invitations cannot be accepted.
157. Concurrent accept/decline attempts permit one state transition.
158. Only the caller can cancel their ringing invitation.
159. All invitation routes are rate-limited.
160. API responses do not expose raw peer account UUIDs.
161. Accepting an invite does not issue LiveKit credentials; separate media authorization is required.

Execution status: cases 148–161 are specifications only; no migration, typecheck, build or integration tests have been run.


## Direct-call media authorization scenarios

162. Only an accepted call participant can request a media token.
163. A third-party account cannot obtain either participant token.
164. A ringing, declined, expired, cancelled or ended invitation cannot issue a media token.
165. Missing LiveKit configuration returns 503 without leaking credentials.
166. Media tokens use a deterministic per-invitation room name and invite-scoped opaque participant identity.
167. Account-wide anonymous display names remain masked in LiveKit participant metadata.
168. Media tokens expire after five minutes and permit microphone-only publishing.
169. Either authenticated participant can end the accepted call.
170. Ending a call transitions ACCEPTED to ENDED exactly once and requests LiveKit room cleanup.
171. A repeated end request is safe and does not reactivate the call.

Execution status: cases 162–171 are specifications only; no LiveKit cloud request, migration, build or test has been run.


## Direct-call status polling and Android session lifecycle

172. Authenticated caller and callee can read only their own call invitation status.
173. A third party cannot poll another account's call invitation.
174. Expired ringing invitations transition to EXPIRED when status is queried.
175. Caller polling stops and cancels the invitation after the bounded wait.
176. Caller obtains media credentials only after the server reports ACCEPTED.
177. Callee must accept before the app requests media credentials.
178. Both Android paths connect using backend-issued LiveKit URL/token and keep the microphone disabled initially.
179. Microphone enablement is explicit and routed through the LiveKit session.
180. Ending the call disconnects the local SDK before server-side cleanup.
181. Failed media-token or SDK connection attempts end the server call and clear local pending state.

Execution status: cases 172–181 are specifications only; Android compilation, coroutine tests and two-device LiveKit tests have not been run.


## Direct-call final authorization and incoming inbox cases

182. Media-token issuance rechecks accepted friendship in addition to active account and block state.
183. If friendship is removed after invitation acceptance but before token issuance, media credentials are denied.
184. Android can refresh its incoming call invitation inbox from the authenticated endpoint.
185. Android can decline an incoming invitation and removes it from local pending state only after server success.
186. Caller can explicitly cancel a pending invitation from the ViewModel.

Execution status: cases 182–186 are specifications only; no Android UI, build or runtime test has been executed.


## Incoming-call UI and notification regression cases

187. Main shell refreshes the authenticated incoming-call inbox on a bounded five-second interval while active.
188. Incoming invitation displays the server-masked caller display name and never a raw account identifier.
189. User can accept an incoming invitation from the in-app call prompt.
190. User can decline an incoming invitation and the prompt advances to the next pending invitation.
191. Incoming call produces a local notification when Android notification permission is available.
192. Notification denial does not block in-app incoming-call presentation.
193. Outgoing caller sees a waiting state and can cancel a ringing invitation.
194. Connected direct call exposes microphone mute/unmute and audio-route controls.
195. Connected direct call can be ended from the call prompt.
196. Accepting an invitation removes it from the local pending inbox.
197. Incoming prompt is suppressed while another direct call is already active.
198. Call controls remain unavailable before LiveKit connection succeeds.

Execution status: cases 187–198 are authored specifications; Android build, UI instrumentation and real notification/device tests have not been run.


## Incoming-call polling and acceptance state hardening

199. Main-shell inbox polling does not launch overlapping repository requests while a previous refresh is active.
200. Accepting an incoming invitation immediately enters a visible connecting state before the response/token network calls complete.
201. Failed invitation acceptance clears the pending active-call UI state and surfaces an error.
202. Incoming call polling is cancelled automatically when MainShell leaves composition.
203. Incoming call prompt remains in-app available when notification permission is denied.

Execution status: cases 199–203 are specifications only and have not been executed.


## Direct-call race, notification and session cleanup hardening

204. Rapid repeated taps on the outgoing call action create at most one invitation while a request is being created.
205. Rapid repeated taps on the incoming accept action start at most one acceptance request for the same active call slot.
206. Cancelling an outgoing ringing invitation cancels the local acceptance polling job immediately.
207. Ending a direct call cancels any outstanding acceptance polling job before local SDK teardown.
208. Failed LiveKit connection attempts attempt local SDK disconnect before server-side call termination.
209. Direct-call microphone controls remain disabled until the LiveKit connection reports connected.
210. Notification taps open the JOYO app and do not auto-accept an incoming call.
211. Lock-screen notification content uses generic call text and private visibility; caller display names are not exposed in notification text.
212. Voice-session foreground notification does not offer a misleading “close call” action that only stops the service.
213. Voice-session notification opens the app and is private on the lock screen.
214. Notification permission denial still leaves the in-app call prompt usable.
215. Android notification action or tap never bypasses authenticated server-side invitation acceptance.
216. A cancelled or ended call cannot be reconnected by a stale client polling job.
217. Call teardown reports when server-side state could not be confirmed, while still releasing local audio resources.
218. Run Android compilation, notification permission tests, lifecycle tests and two-device call tests; documentation alone is not a passing result.
219. Direct-call microphone mute/unmute is controlled by the LiveKit participant and does not toggle Android's global `AudioManager.isMicrophoneMute` state.

Execution status: cases 204–230 are authored specifications only. No Android build, instrumentation test, FCM delivery test, backend integration/concurrency test or two-device audio test has been executed. FCM is not configured in this repository; incoming-call notifications currently depend on the active app polling the authenticated inbox.


## Direct-call foreground polling, backend authorization and connection timeout

220. Incoming invitation polling starts immediately on Android lifecycle RESUMED.
221. Incoming invitation polling is suspended when the app leaves RESUMED and resumes on foreground return.
222. The foreground polling loop is cancelled with the lifecycle coroutine when the screen is disposed.
223. A friendship accepted in either requester/recipient direction authorizes the direct-call invitation.
224. A pending reverse-direction invitation prevents a second simultaneous cross-invitation.
225. Outgoing invitation polling stops before processing a response if the active invite ID has changed.
226. LiveKit connection handshake has a 20-second timeout and cleans up the temporary Room on failure.
227. Caller cancellation clears the local call only after the backend confirms cancellation.
228. If the callee accepts while caller cancellation is in flight, status polling remains active rather than silently dropping the accepted call.
229. A killed Android process does not restart a microphone service that no longer owns a LiveKit Room.
230. Concurrent invite creation from both directions of the same accepted-friend pair is serialized; only one RINGING invite may be created.

Execution status: cases 220–229 are authored specifications only. No build, unit/instrumentation test or backend integration test has been run. Case 230 is also specification-only.


## FCM device-token registration and private call delivery

231. Authenticated Android device registration accepts only a bounded FCM token and supported platform value.
232. Unauthenticated or unverified accounts cannot register or remove push tokens.
233. Device registration tokens are encrypted at rest with AES-256-GCM and indexed by a SHA-256 token hash; raw tokens are never returned by the API.
234. The same FCM token cannot remain attached to two user accounts after a device account switch.
235. A user can remove only their own matching device token; repeated removal is idempotent.
236. Request logging redacts the push token body field.
237. Call invite creation persists the invitation even when FCM is unavailable; foreground inbox polling remains the fallback.
238. FCM notification title/body are generic and contain no caller identity, username or account identifier.
239. FCM data contains only the event type and invitation ID; tapping a push never auto-accepts the invitation.
240. FCM 404/UNREGISTERED responses remove stale device-token records; transient delivery failures do not roll back invitation creation.

Execution status: cases 231–240 are specifications only. Firebase project credentials, encryption key, Android Firebase Messaging client integration, Prisma client generation/migration, backend build and real-device delivery tests are still outstanding.

241. Caller cancellation after invitation expiry transitions an overdue RINGING invitation to EXPIRED rather than CANCELLED.
242. A callee's incoming invitation inbox excludes callers blocked in either direction.
243. Accepting a ringing invitation rechecks the accepted-friendship edge inside the same transaction as the state transition.
244. A block detected during response atomically cancels the still-ringing invitation and denies acceptance.
245. A simultaneous accept/decline/cancel race produces at most one successful terminal transition and never issues media credentials from a non-ACCEPTED state.

Execution status: cases 241–245 are specifications only; no database concurrency test or API integration test has been run.

246. An authenticated Android session becoming active triggers FCM token retrieval and authenticated device registration.
247. A Firebase token refresh registers the replacement token against the current authenticated device ID.
248. A logout revokes the refresh session and deletes push tokens belonging to that same user/device pair only.
249. A notification tap opens MainActivity; lifecycle-resumed incoming-call polling fetches the authoritative invite and does not auto-accept it.
250. Denied Android notification permission does not crash the app; incoming-call in-app polling remains available.
251. Missing google-services.json/default Firebase app or unavailable Firebase services fail silently at registration and preserve the existing in-app call flow.
252. A push token registered on another device for the same account is not deleted when the current device logs out.

Execution status: cases 246–252 are authored specifications only. Android build, Firebase app initialization, notification permission behavior, logout integration and physical-device push delivery have not been executed.


## FCM setup and device-isolation release gates

253. Firebase Android app package exactly matches Gradle `applicationId` `com.aistudio.karsima.mxtqzp`, not the Kotlin namespace.
254. Missing `google-services.json` does not crash startup or prevent the foreground call-inbox fallback.
255. Backend FCM service account and AES token-encryption key exist only in the hosting secret manager and are never included in Android assets or Git.
256. Prisma client generation and the reviewed additive `PushDeviceToken` migration complete before push endpoints are enabled against the target database.
257. Android registration sends the same persisted device ID in `X-Device-Id` that logout sends in its body.
258. A token refresh/reassociation updates the token owner/device pair without leaving a duplicate active association.
259. Foreground, background and terminated-app notification delivery, permission denial and two-device logout isolation pass on physical devices.

Execution status: cases 253–259 are release-gate specifications only; they have not been executed.

## FCM background notification routing hardening

260. Direct-call FCM payload is data-only; no top-level or Android notification object is present.
261. Android receives the data event and creates the notification with the custom call-invite action.
262. Each PendingIntent uses a unique invitation URI so two invite notifications cannot overwrite each other's tap target.
263. Malformed/non-UUID invite identifiers are ignored before notification creation.
264. Notification small icon resolves to the dedicated monochrome drawable, not the adaptive launcher icon.
265. FCM payload contains only the event type and invite ID; it excludes caller identity, phone, message body and LiveKit credentials.
266. Delivery TTL is 45 seconds and priority is HIGH; no shared collapse key is set, so simultaneous invitations are not silently coalesced.

Execution status: cases 260–266 are authored release checks; not executed on a device.

## Android FCM notification permission regression cases

267. Android 13+ with notification permission not granted shows an explicit optional notification-permission action on the onboarding permissions screen.
268. Requesting POST_NOTIFICATIONS does not replace, delay or implicitly grant RECORD_AUDIO.
269. Denying POST_NOTIFICATIONS does not block onboarding or prevent the user from continuing.
270. Granting POST_NOTIFICATIONS updates the visible permission status immediately.
271. Android 12 and lower treat notification permission as granted by platform policy and do not launch the Android 13 permission prompt.
272. Returning from Android settings and reopening the permissions screen reflects the current OS notification-permission state.
273. Notification-permission denial keeps authenticated in-app incoming-call polling available; it only disables OS notifications.
274. Notification permission is never requested before the user sees the explanation and taps the explicit optional action.

Execution status: cases 267–274 are test specifications only; they have not been executed on emulator or physical devices.


275. FCM onNewToken uses goAsync and always calls PendingResult.finish(), including registration failure and timeout.
276. Token-refresh registration is bounded to eight seconds; failure does not crash the messaging service and authenticated startup sync retries on the next app launch.

Execution status: cases 275–276 are test specifications only; no FCM emulator or physical-device test has been run.


## FCM provider error and multi-device delivery hardening

277. A device token is deleted only when FCM returns a structured NOT_FOUND response containing the FcmError detail `UNREGISTERED`.
278. Generic 404 responses (for example project/resource configuration errors) do not delete device tokens.
279. HTTP 429 and 5xx provider errors do not delete tokens and are surfaced as best-effort delivery failures.
280. Malformed provider error bodies never trigger stale-token deletion.
281. A successful FCM response is never interpreted as an unregistered-token result.
282. FCM request bodies use an eight-second abort timeout so a stalled provider request cannot hang indefinitely.
283. One device's failed delivery does not prevent send attempts to other registered devices.
284. Aggregate send failure is reported after all device sends settle; invitation creation remains successful because push dispatch is best-effort.
285. Provider response bodies are not copied into thrown errors or application logs.

Execution status: cases 277–285 are test specifications; no provider integration or unit test has been executed.


## FCM token rotation and logout atomicity

286. Registering a replacement FCM token removes older token records for the same authenticated user/device before upserting the current token.
287. Token rotation for device A does not remove token records belonging to device B.
288. Re-associating an identical token to a new authenticated owner/device updates the unique token record without leaving a duplicate hash.
289. Logout revocation and deletion of that user's push tokens for the same device occur in one database transaction.
290. A logout for device A preserves push registrations for the same user on device B.
291. An invalid or already-revoked refresh session does not delete push tokens for an unrelated user/device.
292. A database failure during logout rolls back both refresh-session revocation and device-token cleanup.

Execution status: cases 286–292 are specifications; no Prisma-backed integration tests have been executed.


## FCM sender bounded concurrency and configuration validation

293. FCM sends to more than ten registered devices are processed in sequential batches with no more than ten concurrent provider requests.
294. Batching preserves every registered device exactly once and does not silently drop devices.
295. Empty and exact-boundary device lists are handled without sending extra requests.
296. Invalid batch-size configuration is rejected before sending.
297. Partial FCM environment configuration fails backend startup with a clear non-secret error.
298. FCM encryption key must decode to exactly 32 bytes of valid base64.
299. Firebase service-account JSON must parse and its project_id must match FIREBASE_PROJECT_ID.
300. Docker container startup never executes Prisma db push or mutates database schema implicitly.

Execution status: cases 293–300 are test specifications only; no build, config boot test or database test has been executed.


## FCM environment validation unit cases

301. All three FCM settings absent is accepted, preserving deployments that have not enabled push yet.
302. Supplying only one or two FCM settings is rejected.
303. A valid 32-byte base64 encryption key is accepted.
304. Keys that decode to fewer/more than 32 bytes or contain invalid base64 are rejected.
305. Malformed service-account JSON is rejected without printing credential contents.
306. Service-account project_id mismatch is rejected before the sender initializes.

Execution status: cases 301–306 are test specifications; the dedicated config unit test file is authored separately and has not been run.


## Backend health and graceful-shutdown cases

307. Liveness returns success without requiring database or Redis availability.
308. Readiness reports PostgreSQL connected when SELECT 1 succeeds.
309. Readiness returns 503 when PostgreSQL is unavailable.
310. Readiness checks Redis when REDIS_URL is configured and reports 503 for connection errors or non-PONG responses.
311. Readiness treats unconfigured Redis as not_configured rather than a failed dependency.
312. Health responses include no-store cache headers and do not expose connection strings or credentials.
313. SIGTERM and SIGINT initiate one idempotent graceful close; repeated signals do not start parallel shutdowns.
314. Graceful close clears the account-retention timer and closes Redis and Prisma connections.
315. Account-retention cleanup begins only after the HTTP listener is available.
316. PostgreSQL advisory transaction lock prevents multiple API replicas from purging expired accounts simultaneously.
317. Container healthcheck uses the liveness endpoint and does not fail solely because a dependency is temporarily unavailable.

Execution status: cases 307–317 are authored specifications; no backend build, test suite, container build or live dependency test has been executed.


318. Liveness and readiness endpoints bypass API rate limiting so infrastructure probes cannot consume user quotas or receive probe-induced 429 responses.
319. PostgreSQL and Redis readiness probes execute concurrently to avoid serial dependency-check latency.
320. Shutdown clears the retention timer as soon as signal handling begins, before Fastify drains active requests.


321. A stalled PostgreSQL readiness probe times out and returns degraded readiness rather than hanging indefinitely.
322. A stalled Redis readiness probe times out and returns degraded readiness rather than hanging indefinitely.
323. PostgreSQL and Redis probes both start before either is awaited, preventing serial dependency-check latency.


## FCM registration/logout race and notification cleanup

324. Push-token registration and logout acquire the same PostgreSQL transaction advisory lock scoped to the account and device.
325. If registration acquires the lock first, logout subsequently revokes the session and removes the just-registered device token.
326. If logout acquires the lock first, a later token registration rechecks its exact refresh-session ID and returns SESSION_REVOKED without recreating the token.
327. Logout for one device does not serialize or delete push tokens for another device or account.
328. When the authenticated in-app incoming-call prompt is displayed, Android cancels the matching OS notification ID; notification permission denial remains non-fatal.
329. Notification cancellation for one invite does not cancel another invite with a different notification ID.

Execution status: cases 324–329 are authored specifications only; Prisma concurrency tests, Android compilation and device notification tests have not been run.

330. A token registration request whose access-token session ID is missing, expired, revoked or belongs to another device cannot create or reassign a push-token row.
331. The PostgreSQL advisory lock is transaction-scoped and is released on both commit and rollback; unrelated device locks remain independent.
332. When an incoming call is already presented in the authenticated in-app prompt, Android cancels the matching OS notification instead of reposting a duplicate alert.

Execution status: cases 330–332 are authored specifications only; no backend integration/concurrency test or Android notification test has been executed.


## Discovery and mutual swipe matching

333. Unauthenticated, expired-session, revoked-session and unverified-email callers cannot access discovery.
334. Discovery returns only ACTIVE, email-verified users whose profiles are not protected.
335. Discovery never returns the viewer, either side of a block, a previously swiped profile, or an existing match.
336. Discovery enforces an 18+ birth-date cutoff even when the caller supplies only a maximum-age filter.
337. Minimum and maximum age filters use UTC birthday boundaries and reject values below 18 or above 99.
338. Hidden-age profiles return age=null; birthDate and account UUID are never returned.
339. Anonymous-everywhere profiles return the server-masked display name.
340. City, country, gender and interest filters are validated and do not accept unbounded page sizes.
341. Discovery responses include private no-store cache headers and Vary: Authorization, including authorization failures.
342. Swipe requests accept only a viewer-bound, unexpired actorRef and LIKE/PASS actions.
343. A forged actorRef, expired actorRef, reference from another viewer, self-swipe or deleted account is rejected.
344. Either direction of a user block prevents a swipe and prevents a match from appearing in the match list.
345. A LIKE without a reciprocal LIKE does not create a match.
346. Reciprocal LIKE actions create exactly one canonical match row regardless of request order or concurrent requests.
347. Repeating a LIKE is idempotent and does not create duplicate matches.
348. PASS does not create a match.
349. Match list hides users whose accounts are no longer ACTIVE, email verification is removed, or profile protection is enabled.
350. Match list uses viewer-bound actor references and does not expose account UUIDs or birth dates.
351. Discovery page and limit are bounded to prevent unbounded database reads.
352. Database migration for UserSwipe and UserMatch is reviewed and applied to a disposable database before enabling these routes in a deployed environment.

Execution status: cases 333–352 are specifications only. No Prisma validation, client regeneration, TypeScript build, unit test, migration or API integration test has been executed.

353. Discovery returns the existing avatarAssetId reference for the authenticated media-resolution flow and never returns a raw storage object key or untrusted avatar URL.
354. Persisted swipe action is constrained by the database enum to LIKE or PASS.
355. Maximum-age filtering excludes a profile whose birthday is the exact date on which they turn one year older than the requested maximum.

356. A swipe actorRef cannot target a legacy or otherwise persisted account whose birth date is below the 18+ threshold.
357. Match-list serialization suppresses any legacy match whose counterpart is below 18, even if the match row already exists.


## Publisher quota and weekly diamond reward

358. UTC weekly periods start Monday 00:00 and end the following Monday 00:00.
359. Quota progress requires both the configured settled-gift diamond threshold and recorded microphone seconds threshold.
360. Quota plan target diamonds/reward must be positive; microphone target and accumulated seconds cannot be negative.
361. The quota API requires an authenticated, verified user and reports only that user's weekly progress.
362. Non-publishers cannot claim publisher quota rewards.
363. A claim rechecks active publisher membership, active plan, settled gift totals and server-recorded mic seconds inside one serializable transaction.
364. Concurrent claims for the same user/week serialize and at most one wallet credit and claim row are created.
365. Wallet balance update, ledger credit and unique quota claim commit or roll back together.
366. A repeated weekly claim is idempotent and does not credit a second reward.
367. A client cannot submit or override microphone seconds or eligible diamond totals.
368. A plan with unmet diamond or microphone threshold cannot be claimed.
369. Microphone seconds are not considered production-trusted until LiveKit track event/webhook accounting is connected and verified.

Execution status: cases 358–369 are specifications only. Migration is a draft and has not been applied. Prisma validation, client generation, backend build, tests, disposable PostgreSQL migration test and LiveKit webhook integration have not been executed.

370. Only UUIDs in the server-side WALLET_RECONCILIATION_ADMIN_USER_IDS allowlist can list, create or update quota plans.
371. Creating a quota plan rejects zero/negative thresholds, invalid minute bounds, malformed agency IDs and duplicate names.
372. Updating a quota plan accepts only explicit plan fields and rejects empty or unknown-field payloads.
373. Disabling a quota plan prevents new progress/claim eligibility without deleting historical claims.
374. An agency-scoped plan is visible only to an active publisher in that same active agency.
375. A global plan is visible to active publishers without requiring a particular agency.
376. Quota plan management never changes existing wallet balances or historical claim/ledger rows.

Execution status: cases 370–376 are specifications only; no route integration test or admin authorization test has been executed.
