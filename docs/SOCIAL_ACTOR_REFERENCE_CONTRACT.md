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
- Android DTOs and Retrofit/repository contracts now understand actor references. Existing local Room records and chat navigation still rely on UUIDs.
- Do not remove legacy UUID fields until Room persistence, followed-feed filtering, own-post detection, profile navigation, comment actions, and the complete chat UI have all moved to actor references.
- Actor references expire after 12 hours. The client must refresh the feed or comment list after an expired-reference response.
- Rotate `JWT_ACCESS_SECRET` only with a planned session/token migration; rotation invalidates actor references and existing access tokens.


## Unit test command

Run `npm run test:social-actor-ref` in the backend package. The suite covers viewer binding, authenticated-ciphertext tampering, expiry, malformed/oversized tokens and invalid viewer IDs. Tests are authored but not yet run.
