# mYouTube

A focused Android WebView kiosk shell for `https://m.youtube.com/`.

## Current scope (Beta 0.1)

- Opens YouTube Mobile directly; no address bar or in-app tabs.
- Native Back, Reload, and Home controls in a bottom toolbar using Material icons only.
- Native Android surfaces; the web page uses the system font stack.
- Dynamic status-bar icon contrast based on the visible page.
- Blocks WebView popups and denies navigation outside the allowlist.
- Lightweight ad-request filtering is always enabled (no user toggle).
- Offline panel with Retry.
- Google account sign-in is handed to the system browser.

## Important limitations

- This is a Beta build, not a verified stable release.
- Google sign-in cookies are not guaranteed to be shared between the system browser and WebView. The real-device login flow must be tested.
- The ad filter is intentionally conservative and is **not** equivalent to EasyList/uBlock Origin. YouTube serves ads and playback through overlapping infrastructure; aggressive filtering can break video playback.
- Android system navigation remains controlled by Android. This app is kiosk-style UI, not device-owner lock-task mode.
- Domain restrictions are applied to WebView navigations and intercepted requests; platform WebView behavior, redirects, service workers, and browser internals mean this is not a security boundary for hostile content.

## Build

Open the project in Android Studio, or run:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Signed updates

- Keep the same application ID: `com.kajo.myoutube`.
- Every published update must use the same private signing key and a higher `versionCode`.
- Create a Git tag beginning with `v` (for example, `v0.1.0-beta.1`) to trigger a signed APK build and GitHub Release.
- Configure these repository Actions secrets before creating the first release tag:
  - `SIGNING_KEYSTORE_BASE64`
  - `SIGNING_KEY_ALIAS`
  - `SIGNING_STORE_PASSWORD`
  - `SIGNING_KEY_PASSWORD`

The keystore and passwords must never be committed to this repository.

## License

The project source is provided under the MIT License. AndroidX libraries and Android Gradle Plugin retain their respective licenses.
