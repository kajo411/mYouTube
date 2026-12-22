# Changelog

All notable mYouTube changes are documented here. Project-facing documentation is maintained in English.

## Current status — 22 December 2026

- Current channel: Beta
- Latest known build: #208 — queued at the time this log was updated
- Build #207: CI build succeeded, but the user reported that the app crashes on device.
- Stable release: not approved or published.

## Recent changes

### Build #208 — startup crash fix (in progress)
- Corrected the WebView renderer-priority setup call in `MainActivity.kt`.
- The previous code referenced the WebView instance from inside its own initializer; the call now uses the initialized instance.
- This is a suspected cause of the Build #207 startup crash, not yet confirmed as the only cause.
- APK must be tested by the user before the fix can be considered verified.

### Build #207 — ad-filtering update (CI passed; device test failed)
- Added a lightweight declarative network-filter engine using a supported subset of ABP-style rules.
- Added first-party ad endpoint matching while preserving normal YouTube playback resources.
- Expanded cosmetic selectors for common YouTube ad placements.
- Removed a broad YouTube event-endpoint rule to reduce playback and navigation side effects.
- User reported that Build #207 crashes on device. Do not treat this build as usable.

### Earlier project updates
- Set the app to a full-screen YouTube WebView experience.
- Enabled pure-black dark appearance and hid the Settings interface.
- Bundled Dark Reader locally during CI.
- Added HaGeZi Multi PRO host filtering and a custom WebView-compatible filter layer.
- Added background playback compatibility and native picture-in-picture support; behavior still requires device testing.
- Kept the original user-provided launcher icon unchanged.
- Fixed the initial white launch flash at the app-window/system-bar level; first-launch behavior still requires user confirmation.

## Known issues / pending verification

- Pre-roll and in-stream YouTube ads may still appear. YouTube can deliver ads through infrastructure also used for normal video playback.
- Do not block all of `googlevideo.com`; that can break ordinary video playback.
- Pre-roll ad detection and conditional Skip Ad handling are not implemented yet.
- Background playback, PiP, ad filtering, and first-launch visuals require user testing on the target device.
- No emulator test is claimed. The user performs all functional device/emulator testing.

## Release policy

- Beta builds only until the user tests and approves them.
- Do not promote to Stable without explicit user approval.
- Never cancel an active GitHub Actions build or overwrite active work.
