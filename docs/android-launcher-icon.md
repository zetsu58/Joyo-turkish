# JOYO Android launcher icon

The Android 8.0+ adaptive launcher resources use the JOYO purple, black and gold microphone/crown mark.

- Adaptive icon: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- Round adaptive icon: `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`
- Foreground vector: `app/src/main/res/drawable/joyo_launcher_foreground.xml`
- Adaptive foreground wrapper: `app/src/main/res/drawable/ic_launcher_foreground.xml`
- Background: `app/src/main/res/drawable/ic_launcher_background.xml`
- Themed monochrome foreground: `app/src/main/res/drawable/joyo_launcher_monochrome.xml`

The manifest points to `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`. The app label is `JOYO`. Android themed icons use a separate transparent, single-color foreground so the launcher can apply its own tint without turning the entire icon into a solid square.

Note: pre-Android 8 devices use legacy density-specific mipmap assets. Their binary artwork still needs a visual comparison against the approved final mark. This source change does not itself produce an APK.
