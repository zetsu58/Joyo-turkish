# Local backend QA runbook

This runbook is for a disposable developer machine only. It does not deploy the API, apply production migrations, or connect to Render.

## 1. Prepare local configuration

From `backend/`:

```sh
cp .env.test.example .env
```

Replace `JWT_ACCESS_SECRET` with a random local value of at least 32 characters. Keep `.env` untracked and never copy production credentials into this file.

## 2. Start and verify dependencies

```sh
npm run test:services:up
npm run test:services:check
```

PostgreSQL is exposed only on `127.0.0.1:54329`; Redis is exposed only on `127.0.0.1:63799`.

## 3. Install and validate

```sh
npm install
npm run db:generate
npm run test:local
```

`test:local` checks the running local services, validates the Prisma schema, compiles TypeScript and executes the backend unit suite. It does not run `db push`, apply migrations, or mutate application data.

For a disposable local database only, the initial schema can be created with:

```sh
npm run db:push
```

Do not run that command against a shared, staging or production database. Production schema changes must use a separately reviewed migration and an explicit release step.

## 4. Android URL configuration

- Android emulator: set Gradle property or environment variable `KARSIMA_API_BASE_URL=http://10.0.2.2:8080/` for a debug build.
- Physical Android device: use the developer machine's LAN IP and ensure both devices share the same trusted network.
- Release builds must use an HTTPS endpoint.
- The URL must not contain credentials, query parameters or fragments.

## 5. Android verification

From the repository root:

```sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

These commands are documented checks; their presence here does not mean they have been executed. Install the debug APK on an emulator/device and verify login, token refresh, room join, moderation and wallet screens against the local API before any release decision.

## 6. Stop local dependencies

```sh
npm run test:services:down
```

Named volumes are retained. Use `docker compose -f docker-compose.test.yml down -v` only when intentionally deleting local test data.
