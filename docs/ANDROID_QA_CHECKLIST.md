# Joyo Android release and QA checklist

This checklist covers the Android client only. Backend/API integration, payment settlement, and production voice authorization are tracked separately in `backend/READINESS.md` and `docs/LIVEKIT_SETUP.md`.



### Biometric app-lock security regression checks

- [ ] With app lock enabled, a successful biometric or device-credential prompt is the only path that unlocks the session.
- [ ] Confirm that local device unlock, audio SHA-256 capture, and selfie capture never set `biometricVerified` or `voiceVerified`; only a trusted server verification result may grant those flags.
- [ ] If the Activity cannot be resolved, keep the app locked and show a recoverable error; never bypass authentication.
- [ ] If no supported authenticator is enrolled or the sensor is unavailable, keep the app locked and allow the user to sign out.
- [ ] Verify the prompt supports the combined weak-biometric and device-credential authenticator policy on the minimum supported Android version and current Android.
- [ ] Cancel, fail, or dismiss the prompt and confirm the protected app content remains hidden.

## Automated checks

Run locally or in Android Studio / AI Studio when a build environment is available:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

The repository's GitHub Actions workflow is intentionally not part of this checklist; no paid Actions usage is required.

- [ ] Debug APK assembles with no Kotlin, resource, or manifest errors.
- [ ] JVM/Robolectric tests pass, including the seven-locale welcome copy test.
- [ ] Lint findings are reviewed; new errors and fatal warnings are resolved.
- [ ] Release APK/AAB can be signed using locally configured signing credentials (never commit keystores or passwords).

## Onboarding and account

- [ ] Welcome screen fits short and tall phones; CTA remains reachable with large font/display scaling.
- [ ] Turkish and English welcome copy, safety note, and image/logo descriptions are localized.
- [ ] All seven supported locales (TR, EN, DE, IT, RU, HI, AZ) render the welcome screen without fallback or clipped text.
- [ ] Registration rejects users under 18 and malformed birth dates.
- [ ] KVKK consent is not preselected and registration cannot proceed without explicit consent.
- [ ] Login, logout, password reset, email verification, and session restoration work through their configured providers.
- [ ] Rotation/process recreation does not erase in-progress form input unexpectedly.

## Profile, permissions, and privacy

- [ ] Profile creation/editing handles avatar cancellation, unsupported image, and storage failure.
- [ ] Microphone and camera permissions are requested only at the point of use.
- [ ] Denied permissions produce a clear explanation and a working Settings shortcut.
- [ ] Notification permission denial does not block core voice-room use.
- [ ] Biometric lock handles unavailable hardware, no enrollment, cancellation, lockout, and successful unlock.
- [ ] Account freeze/delete flows clearly explain consequences and require confirmation.
- [ ] Sensitive screens apply the intended screenshot protection; non-sensitive screens remain capturable.
- [ ] TalkBack labels are meaningful for icon-only actions; touch targets are comfortably tappable.

## Voice and lifecycle (device QA required)

- [ ] Microphone foreground service starts only after permission is granted and stops on leave/disconnect.
- [ ] Audio focus is released after a call/room ends.
- [ ] Speaker, earpiece, wired headset, and Bluetooth routes are tested on supported devices.
- [ ] Incoming call/room audio behaves correctly when the app is backgrounded or screen is locked.
- [ ] Network loss/recovery does not leave a phantom local session or permanently mute the microphone.
- [ ] Android 13, 14, and current target-SDK behavior is checked on physical devices.
- [ ] Two-device LiveKit audio and host/moderator seat permission synchronization pass before release.

## Voice-room screen and interaction checks

- [ ] Room header truncates long titles without hiding leave, audio-route, participant, info, PK, plugin, and minimize actions.
- [ ] System Back minimizes the active room; explicit leave disconnects the session.
- [ ] Speaker, earpiece, and Bluetooth route labels/icons match the active audio route.
- [ ] Connected, listening, and microphone-publishing states are visually distinct.
- [ ] Seat grid remains readable with 8, 12, 16, 24, and 48 seats on narrow and large screens.
- [ ] Empty final seat rows keep equal-width tiles and do not overflow horizontally.
- [ ] Host and moderator seat-management controls are hidden from ordinary listeners.
- [ ] Host seat cannot be locked or demoted through the seat tile.
- [ ] Hidden participants show the generic identity label and do not expose avatar or verification marker.
- [ ] Listener microphone request is available only when the current user has no seat.
- [ ] Speaker self-mute control reflects both seat mute and room-wide mute state.
- [ ] Whitespace-only chat cannot be sent; surrounding whitespace is trimmed.
- [ ] Chat input enforces the 280-character client limit and remains usable with the keyboard open.
- [ ] Gift sheet balance matches the latest wallet snapshot; insufficient-balance errors are clear.
- [ ] Participant sheet refreshes moderation history for host/moderator access.
- [ ] Kick, ban, moderator grant/revoke, and speaker-request decisions require the expected confirmation/authorization.
- [ ] PK controls reject unauthorized actions server-side even if a client exposes the dialog.
- [ ] Room plugin switches reflect persisted server state after reopening the sheet.
- [ ] Room minimization preserves audio; explicit leave stops foreground audio service and LiveKit.
- [ ] Test 8/12/16/24/48-seat layouts at 360 dp width and font scale 1.0/1.3/1.5.

## Layout and accessibility matrix

Test at minimum:
- [ ] 360 dp narrow phone and a large phone.
- [ ] Font scale 1.0, 1.3, and 1.5.
- [ ] Light, dark, and system theme.
- [ ] Turkish, English, German, Italian, Russian, Hindi, and Azerbaijani.
- [ ] TalkBack navigation through welcome, registration, room controls, wallet, and settings.
- [ ] Keyboard navigation/input behavior for email, password, and date fields.

## Release gate

Do not publish a production build until:
1. All automated checks above pass on the release commit.
2. Physical-device microphone, background audio, and Bluetooth checks pass.
3. Privacy policy, terms, community rules, and KVKK notices are reviewed and published at stable URLs.
4. API, LiveKit, and payment integrations are independently verified.
5. Store listing, age rating, data-safety declarations, signing, and crash reporting are reviewed.

Record device model, Android version, app version, test date, result, and defect link for every manual test. A checklist entry is not evidence of a passed test until a result is recorded.


## Publisher weekly quota
- [ ] A non-publisher account sees the active-publisher requirement and cannot claim a reward.
- [ ] An active publisher sees server-provided week boundaries, diamond totals and microphone minutes.
- [ ] Each plan shows separate diamond and microphone progress; client values never determine eligibility.
- [ ] An eligible plan exposes one claim action; repeated taps are disabled while the request is in flight.
- [ ] A successful claim refreshes the quota snapshot and claim history and shows the server reward amount.
- [ ] A duplicate claim does not credit the wallet twice and is presented as already claimed.
- [ ] HTTP 403, 404, 409, offline and unconfigured-backend states remain understandable and do not show a simulated reward.
- [ ] Narrow screens and 1.3x/1.5x font scaling keep quota cards and progress labels readable.


## Google authentication and Play Billing

Before marking the Android build ready for a connected test, complete every item in [`GOOGLE_INTEGRATION_TEST_PLAN.md`](GOOGLE_INTEGRATION_TEST_PLAN.md). In particular, use the same Web OAuth client ID in Android and backend, confirm the Play package ID and signing certificate, create all five exact Play products, and run license-test purchases from an Internal testing install. A source-level test of product IDs is not a substitute for Play Store runtime verification.
