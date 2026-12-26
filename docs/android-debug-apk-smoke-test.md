# JOYO Android debug APK smoke test

## Launcher artwork
The launcher now has:
- Android 8+ adaptive and round adaptive resources under `mipmap-anydpi-v26`.
- Android 5-7 vector fallback resources under `mipmap-anydpi-v21`.
- A shared purple/black and gold crown-microphone vector mark.
- The visible launcher label `JOYO`.

Run the read-only resource check from the repository root:

```bash
python3 app/scripts/check-joyo-launcher.py
```

## Build a local debug APK

A machine with Android SDK, Java 17, and network access for Gradle dependencies is required:

```bash
chmod +x ./gradlew
./gradlew :app:assembleDebug
```

Expected output:

```
app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected Android device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Important compatibility note
The current package ID is still `com.aistudio.karsima.mxtqzp`. It has intentionally not been changed in this icon-only pass: changing it creates a different Android app identity and can break Firebase registrations, OAuth clients, update continuity, and existing installs. Decide the final package ID and update those provider registrations before changing it.

This document does not claim that an APK has been built or installed. The repository's latest GitHub Actions run returned `startup_failure`, before any job started; no Actions job/test result is available from that run.
