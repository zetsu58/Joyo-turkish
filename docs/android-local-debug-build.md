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

The script runs a 32-point Android build-readiness preflight, validates launcher resources, app entry points, and voice-room UI wiring, creates a local debug keystore only after those checks pass, invokes Gradle, validates the APK ZIP structure/CRC, attempts APK signature verification with `apksigner` when it is on `PATH`, and prints the artifact size and SHA-256 digest.

Expected artifact:

```
app/build/outputs/apk/debug/app-debug.apk
```

To install on a USB-connected Android device with ADB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Known project constraints

- The build targets the stable Android API 36 platform (without the optional extension-level 36.1 API surface) to avoid depending on an unavailable `android-36-ext1` SDK package. The package ID remains `com.aistudio.karsima.mxtqzp`. Do not change it until Firebase/Google OAuth registrations and app identity are reviewed.
- `app/google-services.json` was not present at the checked repository path. The Gradle configuration currently sets the Google Services plugin's missing-file strategy to `WARN`; Firebase-dependent runtime flows (including push and Google sign-in) still need real project configuration and must be tested separately. The debug APK can be built as a source/build artifact without treating those flows as production-ready.
- The debug APK is not a Play Store release and is not suitable for production distribution.
- A successful build does not prove room audio, authentication, push notifications, billing, or backend connectivity work.
- GitHub Actions run 979 for commit `9db7545ed78b1a8783dc831c0d271929c2b7e2fb` ended with `startup_failure` before jobs started. This local path is independent of that runner failure.

No build result is claimed by this document. The script must be run in an environment with the requirements above.

## Free cloud build with Codemagic

The repository also contains a manual-only `codemagic.yaml` workflow named **JOYO Android Debug APK**. It uses a personal `mac_mini_m2` build machine, installs/selects JDK 17, prepares the stable Android SDK Platform 36 and Build Tools 36.0.0 with the Android CLI, runs the same local debug build script, and stores the APK as a downloadable build artifact. It does not create a Play Store release or publish to Google Play.

Current free-tier note (checked 2026-12-26): Codemagic personal accounts include 250 free Mac mini M2 build minutes per month. Linux build minutes are not included in the current free tier. Free minutes reset monthly; usage beyond the allowance can incur charges if billing is enabled. Keep billing disabled if you want to prevent paid usage. See [Codemagic pricing](https://docs.codemagic.io/billing/pricing/) and [December 2026 quota change](https://codemagic.io/whats-new/).

### One-time setup

1. Create/sign in to a personal Codemagic account at [codemagic.io](https://codemagic.io/).
2. Connect GitHub and grant Codemagic access only to `zetsu58/Joyo-turkish` if the repository selector offers restricted access.
3. Add the repository as an application.
4. In the app configuration, scan the `main` branch for `codemagic.yaml`.
5. Select **JOYO Android Debug APK** and start a build manually.

The workflow is intended for manual starts; it does not configure automatic push builds. No Codemagic account has been connected or build started from this repository integration. Review the free quota and billing state in Codemagic before starting. The generated artifact is a debug APK for device testing only.
