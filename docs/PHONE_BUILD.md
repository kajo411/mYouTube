# Build mYouTube from an Android phone

This branch is a phone-build compatibility branch for Code on the Go (CoGo).
It is intentionally separate from `main`; do not merge it until a phone build
has been produced, installed, and tested.

## Toolchain

- Gradle 9.6.1
- Android Gradle Plugin 9.3.1
- Kotlin 2.3.21 (CoGo toolchain)
- JDK 21 supplied by CoGo; app bytecode target remains Java 17

The Gradle/Kotlin configuration follows the CoGo migration guidance for older
projects. The regular `main` branch and its GitHub Actions workflow are not
changed by this phone-build branch.

## Local signing (never commit credentials)

1. Copy `keystore.properties.example` to `keystore.properties`.
2. Put the release keystore file in a private folder on the phone, not inside
   a folder that will be committed or shared with the repository.
3. Edit `keystore.properties` locally. Set `storeFile` to the full path of
   the keystore on the phone, and fill in the two password values locally.
4. Confirm that `keystore.properties` and the keystore file are ignored by Git.
5. Build the Release variant in CoGo. The Gradle script reads local properties
   first; local environment variables are also supported where available.
6. Keep the same keystore, alias, passwords, and application ID for every
   subsequent release. Increase `versionCode` before each release.

Do not paste passwords into chat, commit them, upload them to a public
repository, or attach the keystore to a GitHub Release. This branch's CI only
builds and lints a debug APK; it does not publish a signed Release or require
GitHub signing secrets.

## Security review status

The source review so far found only the expected `INTERNET` and
`ACCESS_NETWORK_STATE` permissions. Backup is disabled, cleartext traffic is
disabled, WebView Safe Browsing is enabled, file/content access and popups are
disabled, and WebView debugging is disabled. The reviewed source did not show
a JavaScript bridge, dynamic DEX loading, shell execution, or code that
requests package installation or accessibility privileges.

The app needs JavaScript, cookies, and DOM storage for the YouTube website to
work. It loads YouTube over HTTPS and sends Google sign-in to an external
browser. The WebView still processes content supplied by YouTube and its
infrastructure; this is not an independent audit of Google's web content.

CI runs Android Lint in addition to building the debug APK. A successful build
or lint run does not guarantee a Play Protect verdict. The final signed APK
still needs signature inspection, installation testing, and (if a warning
appears) review of the exact Play Protect message.

## Important update compatibility

The current GitHub Actions Beta APK is debug-signed. A release APK signed with
the permanent release key will generally not install over a debug-signed APK.
The first transition may therefore require one uninstall/reinstall. After the
app is installed with the permanent release key, future APKs signed with that
same key can update it without uninstalling, provided the application ID stays
the same and the version code increases.

A GitHub Release does not by itself add an in-app update checker. That would be
a separate app feature.

## Acceptance checks

- Release APK builds successfully in CoGo.
- APK signature is the expected permanent release certificate.
- APK installs and launches on the target Android phone.
- A later APK with the same signing key and higher version code installs as an
  update without uninstalling.
- Do not label the build Stable until the user has tested and approved it.
