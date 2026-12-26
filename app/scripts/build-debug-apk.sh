#!/usr/bin/env bash
# Build and verify a local JOYO debug APK. Does not sign or publish a release.
set -Eeuo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"

fail() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
command -v java >/dev/null 2>&1 || fail "Java is missing. Install JDK 17."
command -v python3 >/dev/null 2>&1 || fail "Python 3 is missing."
command -v keytool >/dev/null 2>&1 || fail "keytool is missing; install a full JDK 17."
if ! command -v sha256sum >/dev/null 2>&1 && ! command -v shasum >/dev/null 2>&1; then fail "sha256sum or shasum is required."; fi
[[ -f ./gradlew && -s ./gradle/wrapper/gradle-wrapper.jar ]] || fail "Gradle wrapper script or bootstrap JAR is missing."

JAVA_VERSION="$(java -version 2>&1 | head -n 1)"
printf 'Java runtime: %s\n' "$JAVA_VERSION"
java -version 2>&1 | grep -Eq 'version "17([.+-]|")' || fail "JDK 17 is required by this project build configuration."

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
[[ -n "$SDK_ROOT" ]] || fail "Android SDK not configured. Set ANDROID_SDK_ROOT or ANDROID_HOME."
[[ -d "$SDK_ROOT" ]] || fail "Android SDK directory does not exist: $SDK_ROOT"

if [[ ! -s "$ROOT/debug.keystore" ]]; then
  printf 'Creating local Android debug keystore (ignored by Git)...\n'
  keytool -genkeypair -v -keystore "$ROOT/debug.keystore" -storepass android \
    -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1 \
    || fail "Could not create the local debug keystore."
fi

printf '\n[1/6] Checking APK build readiness (20 checks)...\n'
python3 app/scripts/check-android-build-readiness.py

printf '\\n[2/6] Checking launcher resources...\\n'
python3 app/scripts/check-joyo-launcher.py

printf '\n[3/6] Checking Android entry points...\n'
python3 app/scripts/check-android-entrypoints.py

printf '\n[4/6] Checking voice-room UI wiring...\n'
python3 app/scripts/check-voice-room-ui.py

printf '\n[5/6] Building debug APK...\n'
bash ./gradlew --no-daemon --stacktrace :app:assembleDebug

APK="app/build/outputs/apk/debug/app-debug.apk"
[[ -s "$APK" ]] || fail "Gradle finished without producing $APK"

printf '\n[6/6] Verifying artifact...\n'
printf 'APK: %s\n' "$APK"
printf 'Size: %s bytes\n' "$(wc -c < "$APK" | tr -d ' ')"
if command -v sha256sum >/dev/null 2>&1; then
  DIGEST="$(sha256sum "$APK" | awk '{print $1}')"
else
  DIGEST="$(shasum -a 256 "$APK" | awk '{print $1}')"
fi
printf 'SHA-256: %s\n' "$DIGEST"
printf '\nSUCCESS: Debug APK exists and has a SHA-256 checksum. Device installation/UI testing is still a separate step.\n'
