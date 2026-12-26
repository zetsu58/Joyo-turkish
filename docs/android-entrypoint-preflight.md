# JOYO Android source preflight

Run these static checks from the repository root before attempting a debug APK:

```bash
python3 app/scripts/check-joyo-launcher.py
python3 app/scripts/check-android-entrypoints.py
```

The entry-point check verifies that the welcome, authentication, registration, email verification, profile, permission, and main-shell routes are wired in the Android activity. It also checks the launcher activity and microphone foreground-service declarations.

These are source-level checks only. They do not compile Kotlin, render Compose screens, exercise registration against a backend, or validate microphone behavior on a physical device. Those still require a Gradle build and runtime QA.
