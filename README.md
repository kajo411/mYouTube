# mYouTube

A lightweight Android app that opens **YouTube Mobile** in a focused, kiosk-style WebView.

> **Status: Beta** — builds are for testing. The app has not been declared stable.

## Features

- Opens `https://m.youtube.com/` directly, without an address bar, tabs, or an in-app header.
- Bottom navigation with native **Back**, **Reload**, and **Home** controls.
- Native Android UI surfaces and system fonts.
- An opaque status bar whose color follows the visible webpage, with matching icon contrast.
- WebView pop-ups are blocked and navigation is restricted to the app's domain allowlist.
- Lightweight ad-request filtering is always enabled.
- Offline screen with a **Retry** action.
- Google sign-in is handed off to the system browser.

## Build

### Requirements

- Android SDK
- JDK 17 or newer
- Gradle 9.6.1
- Android Gradle Plugin 9.3.1

The project targets Android SDK 34 and compiles against SDK 35. The CI workflow uses JDK 17.

### Build a debug APK

Open the project in Android Studio or a compatible Android build environment, then run:

```bash
gradle assembleDebug
```

The APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

Run Android lint checks with:

```bash
gradle lintDebug
```

## Local release signing

Release signing is configured to read credentials from a local `keystore.properties` file or environment variables. Keep the keystore and its passwords private.

Example `keystore.properties` structure (replace the placeholder values locally):

```properties
storeFile=/absolute/path/to/your-release-key.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

Then build:

```bash
gradle assembleRelease
```

The signed APK is generated at:

```
app/build/outputs/apk/release/app-release.apk
```

**Never commit** `keystore.properties`, keystore files, or signing passwords. Keep the same private key for future updates and increase `versionCode` for each installable update.

## Continuous integration

GitHub Actions runs on pushes to `main` and `cogo-phone-build`, pull requests targeting `main`, and manual dispatches. It:

1. Builds the debug APK.
2. Runs Android lint.
3. Exports the resolved debug runtime dependencies.
4. Uploads the debug APK and dependency report as workflow artifacts.

CI artifacts are **unsigned debug builds** and are retained for 7 days. CI does not receive the private release keystore and does not publish signed releases.

## Known limitations

- This is a Beta project; real-device testing is still required.
- Google sign-in may not share cookies between the external browser and the WebView. The complete login flow needs device testing.
- Ad filtering is intentionally lightweight. It is not equivalent to EasyList or uBlock Origin, and aggressive filtering can interfere with YouTube playback.
- Android system navigation remains under Android's control. The app is kiosk-style, not device-owner lock-task mode.
- Domain restrictions are not a security boundary against hostile web content. WebView redirects, service workers, and platform behavior can affect navigation.

## License

The project source is provided under the MIT License. AndroidX libraries and the Android Gradle Plugin retain their respective licenses.
