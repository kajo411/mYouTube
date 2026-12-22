# mYouTube

A lightweight Android app for YouTube Mobile, powered by Mozilla GeckoView.

**Status: Beta — GeckoView migration**

## Features

- YouTube Mobile in a focused, full-screen GeckoView.
- Gecko's native media session integration for playback metadata and transport events.
- Native media notification bridge.
- Gecko Enhanced Tracking Protection (Strict), host-based request filtering, and YouTube ad-placement cosmetics.
- Official Dark Reader engine with an AMOLED-black surface treatment.
- Background playback compatibility hooks.
- Persistent last YouTube page restoration.

## Engine

mYouTube embeds GeckoView Stable `162.0.20261214154921`. GeckoView is a self-contained browser engine bundled in the APK, so the APK is larger than the previous Android WebView build.

## Sign-in

Google sign-in continues to open in a Chrome Custom Tab. Browser authentication is isolated from the embedded GeckoView profile, so signing in through the browser does not automatically transfer the account session into mYouTube.

## Build

CI downloads the pinned Dark Reader package and HaGeZi host rules before building. Local builds must prepare:
```bash
npm install --prefix .build-tools/darkreader --no-audit --no-fund --ignore-scripts darkreader@4.9.135
mkdir -p app/src/main/assets/web_extensions/myoutube
cp .build-tools/darkreader/node_modules/darkreader/darkreader.js app/src/main/assets/web_extensions/myoutube/darkreader.min.js
curl -fsSL --retry 3 --retry-all-errors https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/pro.txt -o /tmp/hagezi-pro.txt
awk 'substr($0,1,2)=="||" && substr($0,length($0),1)=="^" { domain=substr($0,3,length($0)-3); if (domain ~ /^[A-Za-z0-9.-]+$/) print tolower(domain) }' /tmp/hagezi-pro.txt | LC_ALL=C sort -u > app/src/main/assets/web_extensions/myoutube/hagezi-pro-domains.txt
gradle assembleDebug
```

## Notes

- This is an early GeckoView migration Beta. Verify browsing, sign-in, playback, background audio, media notification controls, and memory use on a real device.
- Picture-in-Picture is temporarily disabled in this migration baseline. It will be re-integrated using Gecko's native video PiP APIs rather than the previous WebView DOM workaround.
- Strict tracking protection and host filtering can block third-party advertising and trackers. Ads delivered through protected YouTube first-party video infrastructure may remain.
- Dark Reader 4.9.135 is bundled from its official npm package under the MIT license. The built-in Gecko extension lives in `app/src/main/assets/web_extensions/myoutube`.
- GeckoView is distributed under the Mozilla Public License 2.0. Third-party components retain their respective licenses.

## Release signing

Configure signing locally with `keystore.properties` or environment variables. Never commit keystores, passwords, or signing credentials.

## License

Project source: MIT. Third-party components retain their respective licenses.
