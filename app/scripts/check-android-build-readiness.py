#!/usr/bin/env python3
"""Read-only 32-point preflight for building the JOYO Android debug APK."""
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
check("06 compile SDK declaration", bool(re.search(r"compileSdk\s*=\s*36\b", app_gradle) or re.search(r"compileSdk\s*\{\s*version\s*=\s*release\(36\)", app_gradle)), "Stable Android API 36 compile SDK declaration exists")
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

check("21 Kotlin Compose plugin applied", "alias(libs.plugins.kotlin.compose)" in app_gradle, "Compose compiler plugin is applied to the Android module")
check("22 KSP plugin applied", "alias(libs.plugins.google.devtools.ksp)" in app_gradle, "KSP plugin is applied for Room/Moshi code generation")
check("23 Google Services plugin applied", "alias(libs.plugins.google.services)" in app_gradle, "Google Services plugin is applied with missing-config warning strategy")
check("24 Kotlin Compose plugin declared at root", "alias(libs.plugins.kotlin.compose) apply false" in root_gradle, "Root plugin management declares Kotlin Compose plugin")
check("25 Java source compatibility", "sourceCompatibility = JavaVersion.VERSION_11" in app_gradle, "Java source compatibility is explicitly set to 11")
check("26 Java target compatibility", "targetCompatibility = JavaVersion.VERSION_11" in app_gradle, "Java bytecode target is explicitly set to 11")
check("27 Compose build feature", "compose = true" in app_gradle and "buildFeatures {" in app_gradle, "Jetpack Compose build feature is enabled")
check("28 BuildConfig generation", "buildConfig = true" in app_gradle, "BuildConfig generation is enabled for configured API base URL")
check("29 app version metadata", bool(re.search(r"versionCode\s*=\s*[1-9]\d*", app_gradle)) and bool(re.search(r'versionName\s*=\s*"[^"]+"', app_gradle)), "Positive versionCode and non-empty versionName are configured")
check("30 release keystore path externalized", 'System.getenv("KEYSTORE_PATH")' in app_gradle, "Release keystore path is supplied through environment")
check("31 release passwords externalized", 'System.getenv("STORE_PASSWORD")' in app_gradle and 'System.getenv("KEY_PASSWORD")' in app_gradle, "Release signing passwords are not hardcoded")
check("32 API base URL configurable", "providers.gradleProperty(\"KARSIMA_API_BASE_URL\")" in app_gradle and "providers.environmentVariable(\"KARSIMA_API_BASE_URL\")" in app_gradle, "API base URL can be supplied through Gradle property or environment")


failed = [item for item in checks if not item[1]]
for name, ok, detail in checks:
    print(f'{"PASS" if ok else "FAIL"} {name}: {detail}')
print(f"\n{len(checks) - len(failed)}/{len(checks)} build-readiness checks passed")
if not google_json.is_file():
    print("WARN Firebase runtime configuration is absent; FCM/Google sign-in must not be considered production-ready.")
sys.exit(1 if failed else 0)
