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
