# JOYO local debug APK build

This path does not use GitHub Actions and does not publish a release. It builds a locally signed **debug** APK only.

## Requirements

- JDK 17
- Android SDK installed, with `ANDROID_SDK_ROOT` or `ANDROID_HOME` set
- Python 3
- Network access for Gradle and Android dependencies
- Enough free disk space for Gradle caches and Android SDK packages

## Run

From the repository root:

```bash
chmod +x ./gradlew
bash app/scripts/build-debug-apk.sh
```

The script runs a 20-point Android build-readiness preflight, validates launcher resources, app entry points, and voice-room UI wiring, creates a local debug keystore only after those checks pass, invokes Gradle, validates the APK ZIP structure/CRC, attempts APK signature verification with `apksigner` when it is on `PATH`, and prints the artifact size and SHA-256 digest.

Expected artifact:

```
app/build/outputs/apk/debug/app-debug.apk
```

To install on a USB-connected Android device with ADB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Known project constraints

- The package ID remains `com.aistudio.karsima.mxtqzp`. Do not change it until Firebase/Google OAuth registrations and app identity are reviewed.
- `app/google-services.json` was not present at the checked repository path. The Gradle configuration currently sets the Google Services plugin's missing-file strategy to `WARN`; Firebase-dependent runtime flows (including push and Google sign-in) still need real project configuration and must be tested separately. The debug APK can be built as a source/build artifact without treating those flows as production-ready.
- The debug APK is not a Play Store release and is not suitable for production distribution.
- A successful build does not prove room audio, authentication, push notifications, billing, or backend connectivity work.
- GitHub Actions run 979 for commit `9db7545ed78b1a8783dc831c0d271929c2b7e2fb` ended with `startup_failure` before jobs started. This local path is independent of that runner failure.

No build result is claimed by this document. The script must be run in an environment with the requirements above.
