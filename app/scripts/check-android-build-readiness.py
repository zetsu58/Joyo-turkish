#!/usr/bin/env python3
"""Read-only 20-point preflight for building the JOYO Android debug APK."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "app"
MAIN = APP / "src/main"
checks = []

def check(name, ok, detail):
    checks.append((name, bool(ok), detail))

def read(path):
    p = ROOT / path
    return p.read_text(encoding="utf-8") if p.is_file() else ""

app_gradle = read("app/build.gradle.kts")
root_gradle = read("build.gradle.kts")
settings = read("settings.gradle.kts")
versions = read("gradle/libs.versions.toml")
wrapper = read("gradle/wrapper/gradle-wrapper.properties")
gradle_props = read("gradle.properties")
manifest = read("app/src/main/AndroidManifest.xml")
gitignore = read(".gitignore")

check("01 app module included", 'include(":app")' in settings, "Settings include the Android app module")
check("02 Android application plugin", "libs.plugins.android.application" in root_gradle and 'id = "com.android.application"' in versions, "Android application plugin is declared")
check("03 Gradle wrapper distribution", "gradle-9.3.1-bin.zip" in wrapper, "Pinned Gradle wrapper distribution is declared")
check("04 Gradle wrapper JAR", (ROOT / "gradle/wrapper/gradle-wrapper.jar").is_file(), "Gradle wrapper bootstrap JAR exists")
check("05 Android module build file", (APP / "build.gradle.kts").is_file(), "app/build.gradle.kts exists")
check("06 compile SDK declaration", bool(re.search(r"compileSdk\s*\{\s*version\s*=\s*release\(36\)", app_gradle)), "Compile SDK 36 release declaration exists")
check("07 minimum SDK declaration", bool(re.search(r"minSdk\s*=\s*24", app_gradle)), "Minimum Android API is 24")
check("08 target SDK declaration", bool(re.search(r"targetSdk\s*=\s*36", app_gradle)), "Target Android API is 36")
check("09 stable application ID", 'applicationId = "com.aistudio.karsima.mxtqzp"' in app_gradle, "Existing app identity is preserved; do not change without migration")
check("10 debug build type", re.search(r"buildTypes\s*\{[\s\S]*?debug\s*\{", app_gradle) is not None, "Debug build type is configured")
check("11 debug signing config", 'signingConfigs.getByName("debugConfig")' in app_gradle, "Debug variant uses its dedicated local signing config")
check("12 debug keystore path", 'file("${rootDir}/debug.keystore")' in app_gradle, "Debug signing points to root debug.keystore")
check("13 debug keystore ignored", "debug.keystore" in gitignore, "Local debug keystore is excluded from Git")
check("14 no release task in build script", ":app:assembleRelease" not in read("app/scripts/build-debug-apk.sh"), "Build helper only requests debug APK")
check("15 debug APK task present", ":app:assembleDebug" in read("app/scripts/build-debug-apk.sh"), "Build helper invokes assembleDebug")
check("16 launcher manifest icon", 'android:icon="@mipmap/ic_launcher"' in manifest, "Manifest references JOYO launcher icon")
check("17 launcher activity", "android.intent.action.MAIN" in manifest and "android.intent.category.LAUNCHER" in manifest, "Manifest contains launcher intent filter")
check("18 internet permission", 'android:name="android.permission.INTERNET"' in manifest, "Manifest declares network access")
check("19 microphone permission", 'android:name="android.permission.RECORD_AUDIO"' in manifest, "Manifest declares microphone permission")
google_json = APP / "google-services.json"
check("20 Firebase config status documented", google_json.is_file() or "missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN" in app_gradle,
      "google-services.json is present or the missing-file warning strategy is explicit")

failed = [item for item in checks if not item[1]]
for name, ok, detail in checks:
    print(f'{"PASS" if ok else "FAIL"} {name}: {detail}')
print(f"\n{len(checks) - len(failed)}/{len(checks)} build-readiness checks passed")
if not google_json.is_file():
    print("WARN Firebase runtime configuration is absent; FCM/Google sign-in must not be considered production-ready.")
sys.exit(1 if failed else 0)
