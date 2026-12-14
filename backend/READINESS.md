# Joyo backend readiness

## Deployment boot path

- The API listens on port 8080 by default and exposes `GET /health`.
- The Docker image builds the TypeScript API and generates the Prisma client.
- The repository did not contain an initial Prisma migration at the time of this change. The container therefore runs `prisma db push` before starting the API so a new, empty managed PostgreSQL database receives the current schema.
- Before production data is stored, create and review a committed initial migration and switch the container startup back to `prisma migrate deploy`. Do not use schema push as a long-term production migration strategy.

## Required environment

Required:
- `DATABASE_URL`
- `JWT_ACCESS_SECRET` (at least 32 characters)

Needed for production registration:
- `RESEND_API_KEY`
- `EMAIL_FROM` (a sender domain verified in Resend)

Optional integrations:
- `GOOGLE_WEB_CLIENT_ID`
- `APP_ORIGINS` (comma-separated trusted origins)
- `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` (all three must be set together)

Never commit real credentials to GitHub. Set them in the hosting provider's secret/environment settings.

## Current integration gaps found during repository review

The Android Retrofit contract declares wallet, Play purchase verification, diamond withdrawal, room seat authority, room gifts, weekly bonus claims and mini-game/mission claims. The current backend Prisma schema does not yet contain wallet ledger, purchase receipt, withdrawal, mission or idempotency persistence models, and the backend route modules do not implement the full set of those operations. These must remain unavailable rather than returning fake success.

The Android room-token DTO expects `/api/v1/rooms/{roomId}/token` and a `RoomLiveKitTokenResponseDto`; the backend currently exposes `POST /api/v1/rooms/{roomId}/join` and returns a nested `liveKit` object. Align the Android client and server response contract before enabling real room joins.

Agency backend routes currently expose `/api/v1/agency/policies` and `/api/v1/agency/me`. The Android contract's `/api/v1/agencies/tier-policy`, `/api/v1/agencies/weekly-bonus` and claim routes are not equivalent and must be aligned before showing live agency bonus balances.

## Validation still required

- Run `npm ci` (or `npm install` if no lockfile is present), `npm run db:validate`, and `npm run build` in the backend build environment.
- Deploy to a fresh disposable PostgreSQL database and confirm `/health` returns HTTP 200 with `database: connected`.
- Build the Android debug APK and run JVM/Robolectric tests in Android Studio or AI Studio.
- Exercise registration, email verification, login, refresh, profile update, room create/join/leave and social routes against the deployed API.
- Do not call the app production-ready until the financial ledger, receipt verification, moderation administration, storage/media upload and real-time voice authority flows have server-side implementations and tests.
