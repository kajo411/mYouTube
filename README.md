# mYouTube

A lightweight Android app for YouTube Mobile, built with a native WebView and a Liquid Glass interface.

**Status: Beta**

## Features

- YouTube Mobile in a focused, full-screen WebView.
- Native Back, Reload, and Home navigation.
- Liquid Glass toolbar and Settings surfaces.
- AdGuard-compatible network and cosmetic filtering in WebView, with AdGuard Base and Tracking Protection subscriptions.
- Optional dark mode, background playback, and Picture-in-Picture.
- Offline screen with Retry.
- Google sign-in opens in the system browser.

## Requirements

- Android 7.0 (API 24) or newer.
- JDK 17.
- Android SDK 36.
- Gradle 9.6.1.

## Build

Open the project in Android Studio or a compatible Android build environment:

```bash
gradle assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Release signing

Configure signing locally with `keystore.properties` or environment variables. Never commit keystores, passwords, or signing credentials.

## CI

GitHub Actions builds the debug APK, runs Android Lint, and uploads the APK and dependency report as workflow artifacts. CI debug APKs are unsigned and retained for 7 days.

## Notes

- This project is in Beta; test on a real device before relying on it.
- Background playback and PiP depend on Android, WebView, and YouTube behavior.
- Ad filtering uses the third-party AdblockAndroid engine (LGPL-2.1) with AdGuard filter lists. Ads delivered inside the same YouTube video stream may remain, and filter updates require an internet connection.
- Liquid Glass effects may vary with Android version and device performance.

## License

Project source: MIT. Third-party dependencies retain their respective licenses.
