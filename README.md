<p align="center">
  <img src="assets/logo-512.png" width="140" alt="CB View logo">
</p>

# CB View

A small, open-source Android app for watching Chaturbate. No tabs, no clutter: it
opens the site, keeps you signed in and gets out of the way.

Unofficial project, not affiliated with Chaturbate or its operator. Adults only.
CB View is in alpha, so expect rough edges.

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![CI](https://github.com/electiveDev/chaturbate-android/actions/workflows/ci.yml/badge.svg)](https://github.com/electiveDev/chaturbate-android/actions/workflows/ci.yml)

## Features

- Video and chat run in the site itself, using Android's built-in web engine.
- You sign in once; the session survives restarts and app updates.
- Fullscreen video with the right orientation, and no reload when you rotate.
- Light, dark or system theme.
- Optional app lock with a PIN or fingerprint/face, plus automatic locking.
- No PIN recovery: forgetting it means clearing the app data.
- One tap clears cookies, cache and local data, as far as WebView allows (see [limits](docs/LIMITATIONS.md)).
- Optional update check against this repository's GitHub releases.

## Install

Download the APK and its `.sha256` file from
[Releases](https://github.com/electiveDev/chaturbate-android/releases), check the
checksum, then open the APK on your phone.

Android may warn about installing from outside Google Play. That is expected. Updates
install over the old version and keep your settings.

Step by step, including checksum verification and `adb`:
[docs/INSTALLATION.md](docs/INSTALLATION.md).

## Privacy

No accounts with us, no analytics, no additional ads, no tracking SDKs. Your session
stays in the app's private storage, and Android backup is off. Secure connections are
never weakened: certificate errors stop the page. Only Chaturbate and its subdomains
load in the app; other links open in your browser.

Deleting browsing data removes the cookies, cache and local data the WebView lets an
app remove; a few things survive on older Android versions, as listed in
[docs/LIMITATIONS.md](docs/LIMITATIONS.md). The website has its own privacy policy and
practices, which apply whenever you use it. [SECURITY.md](SECURITY.md) has the details.

## Compatibility

Android 9 or newer, with a current Android System WebView. English only for now.

## Feedback

Bugs and ideas go to [issues](https://github.com/electiveDev/chaturbate-android/issues).
For security problems, use private reporting as described in [SECURITY.md](SECURITY.md).

## Documentation

[Install](docs/INSTALLATION.md) · [Build](docs/BUILD.md) · [Testing](docs/TESTING.md) ·
[Architecture](docs/ARCHITECTURE.md) · [Release](docs/RELEASE.md) · [Legal](docs/LEGAL.md) ·
[Roadmap](docs/ROADMAP.md) · [WebView vs GeckoView](docs/WEBVIEW_VS_GECKOVIEW.md)

## Licence

Code is MIT, see [LICENSE](LICENSE). The logo was generated with OpenAI's ChatGPT Image
Generation and is CC BY 4.0 for the rights the maintainer holds; see
[assets/LOGO-LICENSE.md](assets/LOGO-LICENSE.md). Bundled Apache-2.0 notices are in
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
