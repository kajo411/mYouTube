# mYouTube

A lightweight Android app for YouTube Mobile, built with a native WebView and a Liquid Glass interface.

**Status: Beta**

## Features

- YouTube Mobile in a focused, full-screen WebView.
- Native Back, Reload, and Home navigation.
- Liquid Glass toolbar and Settings surfaces.
- Built-in host-based network filtering and YouTube ad-placement cosmetic rules in WebView (not a full AdGuard/uBlock filter engine).
- Official Dark Reader engine for dynamic YouTube dark mode.
- Background playback compatibility that keeps YouTube's page lifecycle visible while Android backgrounds the WebView.
- Picture-in-Picture support.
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
npm install --prefix .build-tools/darkreader --no-audit --no-fund --ignore-scripts darkreader@4.9.135
mkdir -p app/src/main/assets
cp .build-tools/darkreader/node_modules/darkreader/darkreader.js app/src/main/assets/darkreader.min.js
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
- Background playback and PiP depend on Android, WebView, and YouTube behavior. The background compatibility hook is adapted from alkisqwe/Youtube-Background (CC0-1.0); it does not guarantee playback when Android or YouTube restricts background media.
- Ad filtering uses a conservative local blocklist and targeted YouTube page cosmetics. It does not block googlevideo.com to protect playback. Some ads, especially those delivered within YouTube video streams or through first-party endpoints, may remain.
- Dark Reader 4.9.135 is bundled locally from its official npm package under the MIT license; CI downloads the pinned package before building. Local builds must run the same asset preparation commands above.
- Liquid Glass effects may vary with Android version and device performance.

## License

Project source: MIT. Third-party dependencies retain their respective licenses.
