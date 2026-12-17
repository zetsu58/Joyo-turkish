# Joyo LiveKit setup

## 1. Create a LiveKit project

1. Sign in at https://cloud.livekit.io and create a project.
2. Copy the project's WebSocket URL, API key and API secret.
3. Keep the API secret private. Do not commit it, place it in Android resources, or send it in a chat message.

## 2. Configure the Joyo API on Render

Open the `joyo-api` service in Render, then add these environment variables:

- `LIVEKIT_URL` — project WebSocket URL, normally `wss://<project-host>`
- `LIVEKIT_API_KEY` — project API key
- `LIVEKIT_API_SECRET` — project API secret

Save the environment changes and deploy the backend. All three values must be present together. The API deliberately returns `503 VOICE_MEDIA_NOT_CONFIGURED` for room joins until the configuration is complete.

## 3. Configure the Android release build

Build the existing Android project with the production API base URL:

```bash
./gradlew :app:assembleRelease -PKARSIMA_API_BASE_URL=https://<your-joyo-api-host>/
```

The app asks for microphone permission when a voice room opens. It obtains a short-lived LiveKit participant token from the Joyo API; the LiveKit API secret never ships in the APK.

## 4. Verify on two physical Android devices

1. Register two accounts and verify both email addresses.
2. On device A, create a voice room and allow microphone access.
3. On device B, open the room lobby, refresh by re-entering the tab, and join the room (enter its PIN if locked).
4. Confirm device B hears device A. The listener is initially receive-only.
5. Leave from both devices and confirm the room membership is removed.
6. Repeat over Wi-Fi and mobile data; test permission denial, app backgrounding, network loss/recovery and Bluetooth audio routing.

## Current integration boundary (repository audit: 2026-12-17)

Implemented in the Android source and backend contract:
- Authenticated Android room entry calls `POST /api/v1/rooms/:roomId/join`; the server verifies the PIN, membership, capacity and block rules, then returns a short-lived LiveKit token plus server-derived `grantedRole` and `canPublishAudio`.
- Android now creates a LiveKit SDK `Room`, connects with the returned URL/token, and keeps the microphone disabled on entry. The local microphone toggle is gated by the server-issued publish permission; permission refresh updates that gate.
- Android periodically refreshes the server's role/seat grant while the room is active, then syncs the current user's seat into the local room layout. This lets a promoted speaker receive the updated microphone grant without trusting a local-only role.
- Android disconnects the LiveKit room before calling `POST /api/v1/rooms/:roomId/leave`. The backend removes a departing participant from LiveKit; host leave deletes the LiveKit room and clears persisted member rows.
- Host room closure calls the backend `DELETE /api/v1/rooms/:roomId` endpoint, which deletes the LiveKit room before updating room/member persistence.
- The old AudioManager mute path is not used for LiveKit room microphone state; LiveKit owns track mute/publication.

Still unverified or incomplete:
- No Android Gradle build, backend TypeScript build, Prisma validation, or live API test has been executed after these changes.
- Two-device audio receive/publish tests, runtime microphone permission behavior, background/foreground recovery, Bluetooth routing, and network reconnect tests remain outstanding.
- Remote seat roster synchronization and automatic permission refresh after every moderation/seat change are not yet complete. The room permission refresh method must be invoked after role changes.
- A process crash can leave a persisted listener membership until explicit cleanup; host leave is handled, but a heartbeat/expiry cleanup job is not implemented.
- The backend LiveKit environment variables must be configured on the actual API service. Never place the LiveKit API secret in Android configuration.

Treat the connection flow as implemented in source but not release-verified until the builds, migrations, API authorization checks and two-device tests pass.
