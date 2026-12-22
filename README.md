# mYouTube

A lightweight Android app that brings YouTube Mobile into a clean, full-screen WebView.

**Status: Beta**

## Features

- Full-screen YouTube Mobile experience.
- Google sign-in and persistent WebView session.
- Built-in ad and tracker filtering with HaGeZi host rules and YouTube-specific cosmetic rules.
- AMOLED-black dark mode powered by Dark Reader.
- Background playback compatibility and Android media controls.
- Picture-in-Picture support.
- Offline screen with a retry option.

## Notes

- Ad blocking is best-effort. Ads served inside video streams or through protected YouTube endpoints may still appear.
- Background playback and Picture-in-Picture depend on Android, WebView, and YouTube behavior; they are not guaranteed.
- The app currently has no in-app toolbar. Settings are hidden and built-in features are enabled by default.
- The interface uses simple, solid surfaces. Liquid Glass effects have been removed.
- This is a Beta build. Please test it on your device before relying on it.

## Requirements

- Android 15 (API 35) or newer.
- JDK 17.
- Android SDK 36.

## Build

Open the project in Android Studio and build the `app` module, or use the repository's GitHub Actions workflow.

For local builds, prepare the bundled Dark Reader script and HaGeZi host list as required by the build workflow before running:

```bash
gradle assembleDebug
```

The debug APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

## License

Project source: MIT. Third-party components retain their respective licenses. See the notices and license files under `third_party/`.


## Community Video Enhancements

mYouTube integrates the official community APIs for **SponsorBlock** and **DeArrow**:
- SponsorBlock automatically skips supported community-submitted video segments.
- DeArrow can replace supported clickbait titles and thumbnails with trusted community submissions.
- Video IDs are queried through the services' SHA-256 hash-prefix endpoints where supported.
- These features require an internet connection and may not have data for every video.

SponsorBlock and DeArrow are independent open-source community projects. mYouTube is not affiliated with or endorsed by their maintainers. API and community-data use is subject to their respective terms and licenses.

- SponsorBlock: https://github.com/ajayyy/SponsorBlock
- DeArrow: https://github.com/ajayyy/DeArrow
