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

## Current integration boundary

The Android LiveKit SDK connection, token exchange, room listing/creation, listener join, audio subscription, host microphone publication, disconnect cleanup, and foreground microphone service are present in the codebase. These are implementation facts, not proof of end-to-end operation.

The server-side seat promote/demote routes currently persist membership changes but do not yet synchronize permissions for already-connected LiveKit participants. Remote seat roster synchronization, real-time room chat, and two-device QA remain open. Do not treat voice-room moderation as production-verified until the server permission synchronization and physical-device tests pass.
