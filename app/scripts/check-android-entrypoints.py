#!/usr/bin/env python3
"""Static preflight for JOYO Android app entry points and platform declarations.

This checks source wiring only. It does not replace Gradle, emulator, or device tests.
"""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "app" / "src" / "main"
checks = []

def check(name, condition, detail):
    checks.append((name, bool(condition), detail))

def read(path):
    target = APP / path
    return target.read_text(encoding="utf-8") if target.is_file() else ""

activity = read("java/com/example/MainActivity.kt")
manifest_text = read("AndroidManifest.xml")
auth = read("java/com/example/ui/screens/AuthScreen.kt")
permissions = read("java/com/example/ui/screens/PermissionsScreen.kt")
push = read("java/com/example/notifications/JoyoPushRegistration.kt")
voice_service = read("java/com/example/audio/VoiceSessionForegroundService.kt")

for label, token in [
    ("welcome screen route", "AppStep.WELCOME -> WelcomeScreen"),
    ("welcome starts authentication", "onStartClick = { viewModel.navigateTo(AppStep.AUTH) }"),
    ("authentication screen route", "AppStep.AUTH -> AuthScreen"),
    ("email registration callback", "viewModel.registerWithEmail(email, password, birthDate, kvkk)"),
    ("email login callback", "viewModel.loginWithEmail(email, password)"),
    ("email verification route", "AppStep.EMAIL_VERIFY ->"),
    ("profile setup route", "AppStep.PROFILE_SETUP ->"),
    ("permission route", "AppStep.PERMISSIONS -> PermissionsScreen"),
    ("main shell route", "AppStep.MAIN_SHELL ->"),
]:
    check(label, token in activity, f"MainActivity contains {token}")

check("auth screen source", bool(auth), "AuthScreen source file exists")
check("registration UI marker", 'testTag("auth_tab_register")' in auth and 'Text("Kaydol")' in auth,
      "Visible Kaydol tab has a stable Compose test tag")
check("registration submit control", 'testTag = "register_submit_button"' in auth,
      "Registration submit button has a stable Compose test tag")
check("registration callback wiring", "onRegister(email, password, birthDateIso, kvkkAccepted)" in auth,
      "Registration form submits email, password, birth date, and KVKK consent")
check("login submit control", 'testTag = "login_submit_button"' in auth or 'onLogin(email, password)' in auth,
      "Login form exposes callback wiring")
check("microphone runtime permission", "Manifest.permission.RECORD_AUDIO" in permissions,
      "Permissions screen requests RECORD_AUDIO at runtime")
check("notification permission is optional", "Manifest.permission.POST_NOTIFICATIONS" in permissions,
      "Notification permission has a separate optional request path")
check("push failure is non-fatal", "catch (_: Exception)" in push and "return false" in push,
      "Push registration failures are handled without crashing the caller")
check("voice service checks microphone", "Manifest.permission.RECORD_AUDIO" in voice_service,
      "Voice foreground service checks microphone permission")
check("voice service uses microphone type", "FOREGROUND_SERVICE_TYPE_MICROPHONE" in voice_service,
      "Voice service starts with microphone foreground-service type")

try:
    root = ET.fromstring(manifest_text)
    ns = {"android": "http://schemas.android.com/apk/res/android"}
    app = root.find("application")
    activity_node = app.find("activity") if app is not None else None
    filters = activity_node.findall("intent-filter") if activity_node is not None else []
    launcher = any(
        any(node.attrib.get("{http://schemas.android.com/apk/res/android}name") == "android.intent.action.MAIN"
            for node in filt.findall("action"))
        and any(node.attrib.get("{http://schemas.android.com/apk/res/android}name") == "android.intent.category.LAUNCHER"
                for node in filt.findall("category"))
        for filt in filters
    )
    check("manifest XML", True, "AndroidManifest.xml parses")
    check("launcher activity exported", activity_node is not None and activity_node.attrib.get("{http://schemas.android.com/apk/res/android}exported") == "true" and launcher,
          "Main launcher activity is exported and has MAIN/LAUNCHER filter")
    declared = {node.attrib.get("{" + ns["android"] + "}name") for node in root.findall("uses-permission")}
    for permission in [
        "android.permission.INTERNET",
        "android.permission.RECORD_AUDIO",
        "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_MICROPHONE",
    ]:
        check(f"manifest permission {permission.rsplit('.', 1)[-1]}",
              permission in declared, f"{permission} is declared")
except ET.ParseError as exc:
    check("manifest XML", False, str(exc))

failed = [item for item in checks if not item[1]]
for name, ok, detail in checks:
    print(f'{"PASS" if ok else "FAIL"} {name}: {detail}')
print(f"\\n{len(checks) - len(failed)}/{len(checks)} checks passed")
sys.exit(1 if failed else 0)
