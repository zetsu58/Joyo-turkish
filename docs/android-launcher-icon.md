# JOYO Android launcher icon

The Android 8.0+ adaptive launcher resources use the JOYO purple, black and gold microphone/crown mark.

- Adaptive icon: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- Round adaptive icon: `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`
- Foreground vector: `app/src/main/res/drawable/joyo_launcher_foreground.xml`
- Adaptive foreground wrapper: `app/src/main/res/drawable/ic_launcher_foreground.xml`
- Background: `app/src/main/res/drawable/ic_launcher_background.xml`

The manifest already points to `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`. The app label remains `Joyo`.

Note: pre-Android 8 devices use legacy density-specific mipmap assets. Replace those binary PNG assets with the approved final artwork before supporting those launchers. This source change does not itself produce an APK.
