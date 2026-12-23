# mYouTube — Latest Changes & Build Log

This file is the durable project change record. Keep existing entries; append new entries instead of replacing history.

## Logging rules

- Before or alongside every code change, record the reason and intended change.
- For every Android CI build, record the build number, commit, concise changes, CI result, and APK/release link when available.
- Distinguish **CI build result** from **real-device testing**. Never mark device testing as passed unless the user reports it.
- Record failed, reverted, and superseded changes too, so the project history stays understandable.
- Keep public release notes short and use only **Changes** and **Fixes**.
- Commits that change only this file are excluded from Android CI, so maintaining the log does not create meaningless APK releases.

## 2026-12-23 — Startup splash cleanup

### Build #249
- **Commit:** [7362874261ace65e4c0727c23657682d4a992faf](https://github.com/kajo411/mYouTube/commit/7362874261ace65e4c0727c23657682d4a992faf)
- **Change:** Keep the WebView hidden on startup and page navigation until the first styled visual frame is ready, then reveal it. This is intended to prevent a white/un-styled flash during startup.
- **CI:** Success.
- **Device test:** Pending user feedback.
- **Run:** [Android CI #249](https://github.com/kajo411/mYouTube/actions/runs/51117838550)

### Build #248
- **Commit:** [b7b646c19d34a0832646ee539b829adec2d9af73](https://github.com/kajo411/mYouTube/commit/b7b646c19d34a0832646ee539b829adec2d9af73)
- **Change:** Set the Android 12+ system launch frame to plain black and make the animated splash icon transparent.
- **CI:** Success.
- **Device test:** Pending user feedback.
- **Run:** [Android CI #248](https://github.com/kajo411/mYouTube/actions/runs/51117734864)

### Build #247
- **Commit:** [0c241bdb1bb3750a635969c6c27da685d1290237](https://github.com/kajo411/mYouTube/commit/0c241bdb1bb3750a635969c6c27da685d1290237)
- **Change:** Remove the custom startup splash overlay, its timer, gradient, and app-name text. Render a black launch surface immediately instead.
- **CI:** Success.
- **Device test:** Pending user feedback.
- **Run:** [Android CI #247](https://github.com/kajo411/mYouTube/actions/runs/51117707170)

## Related history

- **Splash introduced:** Commit [a19493edcc8879111123ba205adc9bc3a3ebf01c](https://github.com/kajo411/mYouTube/commit/a19493edcc8879111123ba205adc9bc3a3ebf01c), dated 2026-12-22 23:11 WITA. Added a blurred fullscreen startup splash with the visible “mYouTube” title.
- **Splash removed:** Build #247, dated 2026-12-23 around 01:03 WITA. The custom splash and its “mYouTube” text were removed from the app source.
- **Current startup approach:** Plain black Android launch frame, with the WebView revealed after its first styled visual state is ready.

### Build #250
- **Commit:** [a58c392d3ae54c557cd7b34163d2f18d49d3c8d5](https://github.com/kajo411/mYouTube/commit/a58c392d3ae54c557cd7b34163d2f18d49d3c8d5)
- **Change:** CI workflow only. Exclude commits that modify only `LATEST_CHANGES.md` so routine log updates do not generate redundant APKs. No app source changes in this build.
- **CI:** In progress at the time this log was updated.
- **Run:** [Android CI #250](https://github.com/kajo411/mYouTube/actions/runs/51135929020)

## Log maintenance

- Latest recorded Android build: **#249**
- Latest recorded app commit: `7362874261ace65e4c0727c23657682d4a992faf`
- Real-device verification: **Not yet reported by user**
- Add the next entry whenever a new app-code build is created. Do not delete or rewrite previous build entries.


## 2026-12-23 — Website live APK build activity

- **Change:** Added a live APK build card showing the Android CI build number, derived app version, workflow status, current step, and progress percentage based on completed GitHub Actions steps.
- **Refresh:** The page updates its display every second and polls GitHub Actions every 15 seconds to stay within unauthenticated API limits.
- **Progress note:** Percentage represents completed workflow steps, not byte-level compilation progress.
- **Website:** Updated on the primary Tiiny Host site and mirrored in the repository.
- **Android CI:** Website-only changes are now excluded from Android APK builds.
- **Device test:** Not applicable; website UI needs browser verification.


### Build #251
- **Commit:** [91c3f6299a81b89d88e1f2629b35413d07d30e4d](https://github.com/kajo411/mYouTube/commit/91c3f6299a81b89d88e1f2629b35413d07d30e4d)
- **Version:** 1.97
- **Change:** Android CI workflow filter adjustment only; no app source changes. This run was triggered by the workflow-file update itself.
- **CI:** In progress when recorded.
- **Run:** [Android CI #251](https://github.com/kajo411/mYouTube/actions/runs/51136674475)

- **Website publish:** Tiiny Host update completed successfully at https://myoutube.tiiny.site. The separate GitHub Pages workflow failed at “Configure GitHub Pages”; GitHub Pages is not the primary hosting target.


## 2026-12-23 — Native header removal

### Build #251 verification
- **APK:** [mYouTube v1.97 RC (Build #251)](https://github.com/kajo411/mYouTube/releases/tag/v1.97)
- **Emulator finding:** Confirmed the visible “mYouTube” header is an Android native ActionBar (`android:id/action_bar_container` / `android:id/action_bar`), not YouTube Web content. The ActionBar was still being created despite the intended no-action-bar theme.
- **CI:** Success.
- **Emulator:** Installed and inspected Build #251; issue reproduced and identified.

### Build #252
- **Commit:** [6552b6e3c2b8d9564a83174e4a469b1f533a9497](https://github.com/kajo411/mYouTube/commit/6552b6e3c2b8d9564a83174e4a469b1f533a9497)
- **Change:** Explicitly disable `android:windowActionBar` in the app theme while retaining the title-free black full-screen theme.
- **CI:** Pending.
- **Emulator retest:** Pending Build #252 APK.


## 2026-12-23 — Native HDR player foundation

### Next build (planned version 2.00)
- **Change:** Add an optional Media3 native player for direct HTTP/HTTPS video URLs shared to mYouTube. Keep YouTube playback in its existing WebView and do not extract or intercept YouTube streams.
- **Change:** Display HDR10, HDR10+, Dolby Vision display capability and HEVC Main10 decoder diagnostics; identify HDR transfer metadata when Media3 reports the input format.
- **Testing:** CI and emulator playback checks pending. Emulator capability limits must be reported separately from device support.
- **Version:** 2.00 (new playback feature).


## 2026-12-23 — Ad-filter protected-host rule handling

### Build #268 (planned)
- **Version:** 2.00 rev 8
- **Reason:** rev7 emulator check showed a video ad still played. Code review found that protected YouTube/Google hosts returned before path-specific filter rules could be evaluated.
- **Fix:** Evaluate ABP exceptions first, then allow only explicit path-scoped rules on protected hosts; keep broad host-only blocking disabled for YouTube/Google media and account resources.
- **CI:** Pending.
- **Device test:** Pending user feedback. Stream-delivered YouTube ads may still use the same media infrastructure as normal video and cannot be guaranteed blockable by URL rules.


## 2026-12-23 — Embedded extension framework

### Planned build — mYouTube 2.01 RC
- **Base:** f090c059d5e61da28ea18a4ba3f862dd930075d8
- **Change:** Add an internal registry for APK-bundled extensions and route ad filtering plus SponsorBlock/DeArrow page integration through it. Modules remain automatically enabled and isolated, with no extension manager UI, external package installation, or downloaded executable code.
- **Release type:** New feature; base version advances from 2.00 rev 8 to 2.01.
- **Device test:** Pending user testing.
- **CI / APK:** Pending.


## 2026-12-23 — In-player ad handling revision

### Planned build — mYouTube 2.01 rev 1
- **Base:** 93ae4483e2ca0dc95b88cb1d5a19996609e710e6
- **Finding:** Emulator testing of 2.01 RC surfaced a Haagen-Dazs in-player ad during a The Weeknd video. Testing was stopped immediately after the first ad, as requested.
- **Fix:** Detect YouTube's explicit active-ad player state more frequently, keep skip-button handling scoped to ad controls, attempt a guarded seek, and mute/hide the ad surface while an unavoidable ad is active. Restore the previous audio state after normal playback resumes.
- **Version:** 2.01 rev 1 (bug-fix revision).
- **Device test:** Pending user testing; no second emulator run started.
- **CI / APK:** Pending.


## 2026-12-23 — Native embedded ad-filter engine migration

### Planned build — mYouTube 2.01 rev 2
- **Base:** e253b9fddca6d42a0840e467820fc05c970e88ef
- **Reason:** The custom ABP subset parser and host lists did not reliably handle modern filter syntax or YouTube page cosmetics.
- **Change:** Replace the custom ABP subset parser with `io.github.mlm-games:adblock:0.1.3`, a Kotlin/JNI wrapper around Brave adblock-rust. Enable AdGuard Base, EasyList, and EasyPrivacy network rules plus CSS cosmetic filtering. Optional scriptlet/redirect resources are not bundled in this revision.
- **Integration:** Keep the existing embedded extension registry, SponsorBlock/DeArrow integration, WebView playback code, and ad-player fallback behavior.
- **Filter updates:** Download subscriptions automatically on first launch, cache them locally, and refresh on a seven-day schedule. If a list update fails, retain its cached copy.
- **Build compatibility:** CI and app bytecode target JDK 21 to support the native wrapper's Java 21 class files.
- **Device test:** Pending user testing. No emulator test performed for this revision.
- **CI / APK:** Pending.


## 2026-12-23 — Revert Brave adblock-rust migration

### Planned build — mYouTube 2.01 rev 3
- **Base:** edd86e13dd02d55b6c4777af651e2a8b23806ae0
- **Reason:** The Brave adblock-rust extension migration caused severe application bugs during user testing.
- **Revert:** Restore the previous built-in AdBlockEngine and its EasyList, EasyPrivacy, and HaGeZi rule pipeline from the pre-migration revision.
- **Preserved:** Keep the embedded extension framework, SponsorBlock/DeArrow community video tools, and the prior in-player ad-handling changes.
- **Removed:** Remove the Brave adblock-rust integration and its migration-specific dependency/resources from the active app tree.
- **Version:** 2.01 rev 3 (bug-fix rollback).
- **Testing:** Pending CI and user retest. No test-pass claim.


## 2026-12-23 — Isolated Brave adblock extension

### Planned build — mYouTube 2.01 rev 4
- **Base:** 54acbf4f6ffb2615d6289ce3c5caa647212753b9
- **Change:** Reintroduce Brave adblock-rust as the built-in `BraveAdBlockExtension`, managed by the existing embedded extension registry.
- **Isolation:** Load the native engine in a dedicated Android service process (`:adblock`). WebView and the main app remain in the primary process if the native engine fails.
- **Filtering:** Fetch Brave's default adblock and privacy filter catalog during CI, then load it and the wrapper's bundled resources through Brave's native engine.
- **Preserved:** Android WebView, SponsorBlock/DeArrow, background playback, and PiP.
- **Version:** 2.01 rev 4 (bug-fix revision).
- **Testing:** Pending CI and user device testing. No test-pass claim.


## 2026-12-23 — YouTube playback allowlist correction

### Build #294 — mYouTube 2.01 rev 5
- **Reason:** User reported videos remain buffering on 2.01 rev 4 after enabling Brave default filters.
- **Fix:** Exclude only `googlevideo.com`, `youtubei.googleapis.com`, and `youtube.googleapis.com` from network blocking, including their subdomains. This protects video segments and essential playback configuration while leaving Brave filtering active for other requests.
- **Scope:** Applied in both the extension adapter and isolated native service as defense in depth.
- **Testing:** CI build pending; real-device playback test pending user verification.


## 2026-12-23 — Playback responsiveness optimization

### Next Beta build
- **Reason:** Reduce WebView main-thread work from frequent full-document ad-skip scans while preserving the active ad filters.
- **Change:** Scope skip-control lookup to YouTube's video player, reduce the polling frequency, and debounce mutation-triggered scans.
- **Preserved:** Brave network filtering, cosmetic ad-hiding CSS, playback-host allowlist, background playback, and PiP.
- **Testing:** CI and user playback/buffering verification pending. No performance improvement or ad-block result is claimed before testing.


## 2026-12-23 — Remove unused project leftovers
- Removed the unused legacy `myoutube-filters.txt` asset; runtime network filtering loads Brave default filters through the isolated Brave AdBlock service.
- Removed unused `SettingsActivity`, `KioskWebViewClient`, and `WindowGuard` classes after confirming they are not declared or referenced by the active app flow.
- Removed unused AndroidX Browser and Material Components dependencies; no imports or runtime references were found.
- Removed stale HaGeZi and YouTube Background third-party attribution folders; neither integration is included in the active build.
- Preserved Brave Adblock Rust, Brave default filters, mYouTube cosmetic filtering, ad-skip helper, Dark Reader, community video tools, playback, and PiP.
- Build/CI verification: pending. Device verification: pending.


## 2026-12-23 — AMOLED black page theme
- Expanded YouTube black-surface CSS variables and selectors across browse, watch, comments, menus, dialogs, and related panels.
- Kept Dark Reader disabled on the active video player page to avoid altering native player controls; applied the same pure-black theme to surrounding watch-page surfaces.
- Kept WebView force-dark disabled to prevent double inversion; Dark Reader remains the page dark-mode engine outside the player.
- Version: mYouTube 2.01 rev 7. CI and user device verification pending.


## 2026-12-23 — Smoother fullscreen video transition

### Build — mYouTube 2.01 rev 8
- **Reason:** The transition between inline playback and fullscreen felt abrupt and could visibly judder.
- **Change:** Add short hardware-accelerated alpha transitions when entering and leaving fullscreen. Avoid scaling the video surface during its initial layout, and guard against duplicate exit callbacks.
- **Version:** 2.01 rev 8.
- **CI:** Pending.
- **Device test:** Pending user verification on the device.


## 2026-12-23 — Playback speed and stream-request optimization

### Build — mYouTube 2.01 rev 9
- **Reason:** Add a direct playback-speed control and reduce avoidable work on streaming requests that could contribute to slow playback startup.
- **Changes:** Add an in-player speed menu with 0.5×, 0.75×, 1×, 1.25×, 1.5×, 1.75×, and 2× options. Preserve the selected speed for the current YouTube tab session and reapply it when the video element is replaced.
- **Optimization:** Skip synchronous Brave filter-engine IPC for requests identified as video/audio media or common HLS/DASH segments and manifests. Keep Brave filtering active for ordinary page, script, image, and tracking requests.
- **Version:** 2.01 rev 9.
- **CI / APK:** Pending.
- **Device test:** Pending user verification; buffering improvements are not claimed until tested.


## 2026-12-23 — YouTube connection warm-up

### Next Android build
- **Reason:** Reduce avoidable DNS and TLS setup delay for YouTube page and playback API connections.
- **Changes:** Add guarded WebView preconnect for `m.youtube.com` and `youtubei.googleapis.com` when the installed WebView provider supports it. Keep the default WebView profile, cookies, and cache unchanged.
- **Scope:** This warms origin connections only. YouTube continues to control video segment buffering and adaptive quality; no buffering increase is claimed.
- **CI / APK:** Pending.
- **Device test:** Pending user verification.


## 2026-12-23 — mYouTube 2.02

- **Merge:** PR #15 merged into `main` at `4d092922236ac599c8d8781da82405a491628c7a`.
- **Changes:** Remove the app-injected playback speed control and add guarded WebView preconnect for YouTube page and playback API origins.
- **Preserved:** Background playback, default WebView profile, cookies, cache, and YouTube-native player controls.
- **Version:** 2.02.
- **CI / APK:** Build #323 queued/in progress at the time of this log entry.
- **Device test:** User confirmed playback speed control is gone, preconnect behavior is acceptable, and background playback works on the previously supplied test APK.
