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

- The Android LiveKit SDK dependency is declared, but the Android source currently has no verified SDK room connection, audio-track publication/subscription, or LiveKit event-listener implementation.
- Retrofit declarations exist for room list/create/join/leave. Room creation is wired to the backend; the room-entry ViewModel still calls the local PIN/cache verifier instead of the backend join method and does not pass the returned token to the LiveKit SDK.
- The backend join route returns a LiveKit token only when all three LiveKit environment variables are configured. The Android leave Retrofit method now uses the backend's actual POST route, but the ViewModel's leave action does not yet call it.
- The current foreground audio session/controller is not evidence of a LiveKit media connection. Do not describe it as connected voice transport.
- Server-side seat promote/demote and permission synchronization, remote seat roster synchronization, real-time room chat, token refresh/reconnect orchestration, and two-device QA remain separate verification items.

Do not treat voice rooms as end-to-end functional or production-ready until Android join/leave is wired to the server, the SDK connects and publishes/subscribes audio according to server permissions, and two-device tests pass.
