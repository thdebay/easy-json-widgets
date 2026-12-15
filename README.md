# Easy JSON Widgets

Show any value from a JSON API in an Android home screen widget, with no code
and no formulas: paste the URL, tap the value, add the widget.

<p>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Your values, on your home screen">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Tap the value you want to show">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Works with any JSON API">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="A widget in two taps">
</p>

## Features

- Works with any existing JSON API, on your local network (`192.168.…`,
  `name.local`) or on the Internet, over HTTP or HTTPS.
- Pick a value by tapping it in the JSON tree, then give it a label, a unit and
  a number of decimals.
- Custom headers for protected APIs, such as `Authorization`.
- Widgets refresh about every 15 minutes, and right away when tapped. The time
  of the last update is always shown.
- Light and dark themes, Material You colours, English and French.
- No ads, no tracking, no account: see the [privacy policy](docs/privacy.md).

Android 8.0 or later. On Android 17 and later, reaching a server on your local
network requires the “Nearby devices” permission.

## Building

With Android Studio, or JDK 17 or later and the Android SDK (API 37):

```sh
./gradlew assembleDebug        # debug APK
./gradlew testDebugUnitTest    # unit tests
```

Release builds are signed with the key described in a `keystore.properties`
file at the project root, kept out of the repository: `storeFile` (full path
to the keystore), `storePassword`, `keyAlias` and `keyPassword`. Without it,
release builds fall back to the debug key.

The store listing (texts and images) lives in `fastlane/metadata/android/`,
the layout used by Fastlane and F-Droid. `python3 tools/store/make_graphics.py`
regenerates the images from the raw emulator captures in
`tools/store/captures/` (requires Google Chrome).

Releases are uploaded with [gplay](https://github.com/tamtom/play-console-cli), a Google Play
Console CLI, which reads the same listing directory. For example, to the
internal testing track:

```sh
./gradlew bundleRelease
gplay release --package com.easyjsonwidgets --track internal \
  --bundle app/build/outputs/bundle/release/app-release.aab \
  --release-notes "$(python3 tools/store/release_notes.py)"
```

`tools/store/release_notes.py` gathers the release notes of every language
for the current `versionCode`.

## License

[MIT](LICENSE)
