# tv-launcher

A clean home screen for Android TV: just your apps, nothing else.

- **No ads or paid recommendations.** Only the apps you have installed.
- **No tracking.** The app has no internet permission (only `ACCESS_NETWORK_STATE`, to show
  whether you are on Ethernet, WiFi or offline), so it cannot send data anywhere.
- **Open source** under the MIT license.
- **Themes.** Five layouts (classic, rows, grid, minimal, sidebar) and styles defined by a
  `theme.json`, from the [tv-launcher-themes](https://github.com/develoverli/tv-launcher-themes)
  catalog or your own.

## Install

The easy way is [adb-tv-studio](https://github.com/develoverli/adb-tv-studio): connect your TV,
open **Themes** or **Overview → Launcher** and press **Install tv-launcher**. It installs the
launcher, sets it as the home screen and can switch back to the stock one at any time.

By hand, with the APK from the [releases](https://github.com/develoverli/tv-launcher/releases):

```bash
adb install -r tv-launcher-1.1.0.apk
adb shell cmd role add-role-holder --user 0 android.app.role.HOME lol.develover.tvlauncher
```

## Using it

- **Dock:** the first row. Hold OK (or press Menu) on an app to add it, move it or remove it.
- **Hide apps:** hold OK on an app in the grid → Hide. Hidden apps come back from the settings.
- **Settings:** hold OK on the Settings pill: theme, background photos, rotation, screensaver,
  hidden apps.
- **Wallpaper photos:** push JPG, PNG or WebP files to the folder shown in the settings, e.g.
  `adb push photo.jpg /sdcard/Android/data/lol.develover.tvlauncher/files/wallpapers/`.

## Themes

A theme is data only: a `theme.json` and an optional background image, validated against
[the schema](https://github.com/develoverli/tv-launcher-themes/blob/main/schema/theme.schema.json).
Themes live in `/sdcard/Android/data/lol.develover.tvlauncher/files/themes/<id>/` and are switched
with:

```bash
adb shell am start -n lol.develover.tvlauncher/.MainActivity --es lol.develover.tvlauncher.extra.THEME <id>
```

`default` is the built-in look. The launcher writes the active id to `themes/active`.

## Build

Requirements: JDK 17 and the Android SDK (API 36).

```bash
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

Release builds are signed by CI when a tag `vX.Y.Z` matching `versionName` is pushed
(see `.github/workflows/release.yml`). Locally, set `TV_LAUNCHER_KEYSTORE`,
`TV_LAUNCHER_KEYSTORE_PASSWORD`, `TV_LAUNCHER_KEY_ALIAS` and `TV_LAUNCHER_KEY_PASSWORD` and run
`./gradlew assembleRelease`. Bump `versionCode` and `versionName` for every release.

## Credits

The visual direction was inspired by [cleanyourtv](https://github.com/Gathin23/cleanyourtv) (MIT).
Outfit font by the Outfit Project Authors, under the SIL Open Font License
(`app/src/main/assets/licenses/OFL-Outfit.txt`).

## License

[MIT](LICENSE)
