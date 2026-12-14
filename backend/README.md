# Joyo API foundation

Additive backend for the existing Kotlin/Jetpack Compose app. Stack: Node.js 22, Fastify, PostgreSQL, Prisma, Argon2id and Google ID-token verification.

## Local run
1. Copy `.env.example` to `.env`; generate two independent secrets of at least 32 characters.
2. Start PostgreSQL and set `DATABASE_URL`.
3. Run `npm install`, `npm run db:generate`, `npm run db:push`, `npm run dev`.

## Endpoints
- `GET /health`
- `POST /api/v1/auth/register` — 18+ gate, KVKK acceptance timestamp, Argon2id, email verification dispatch.
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/google` — server-side Google ID token verification.
- `POST /api/v1/auth/refresh` — opaque device-bound refresh token rotation.
- `POST /api/v1/auth/verify-email`

The Android app currently instantiates `LocalAccountRepository`; this backend is not yet wired into the Android repository. That integration must be completed before real accounts are used. The remaining feature APIs (profile, rooms, messaging, economy, agency and moderation) are not implemented in this foundation.

## Production secrets
Set `DATABASE_URL`, `JWT_ACCESS_SECRET`, `GOOGLE_WEB_CLIENT_ID`, `RESEND_API_KEY`, `EMAIL_FROM` and `APP_ORIGINS` in the hosting environment. Never commit real secrets.

## Migration safety
The current schema is a starting point. Use reviewed Prisma migrations for production; do not use destructive schema changes against a live database.
