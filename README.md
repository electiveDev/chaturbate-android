<p align="center">
  <img src="assets/logo-512.png" width="200" alt="Project logo: a stylized figure in front of a monitor with a play symbol">
</p>

# chaturbate-android

An unofficial, open-source Android client for Chaturbate, built with Kotlin, Jetpack Compose and the system Android WebView.

> **Unofficial third-party project.** This app is not affiliated with, endorsed by, sponsored by, or connected to Chaturbate or its operator. "Chaturbate" and all related marks belong to their owners. The app uses its own icon and contains no official branding. All content is served by the website; the app only displays it.
>
> **Adults only.** The website contains adult material. Use is limited to persons who are of legal age in their jurisdiction and for whom accessing such material is legal.

[![CI](https://github.com/electiveDev/chaturbate-android/actions/workflows/ci.yml/badge.svg)](https://github.com/electiveDev/chaturbate-android/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

## What this is

A deliberately small, maintained browser shell for one site:

- **One job, done well.** A hardened WebView with a native chrome, not a general-purpose browser and not a scraper.
- **No backend, no telemetry.** No analytics SDKs, no advertising, no tracking. The only outbound request the app makes on its own is an optional update check against this repository's public GitHub releases.
- **No JavaScript bridge.** The site runs in the normal WebView sandbox. There is no `addJavascriptInterface`, no injected userscript and no response rewriting; the app lock only calls `pause()` on videos that the site is already playing, so nothing plays on behind the authentication screen.
- **Least privilege.** `INTERNET` and `ACCESS_NETWORK_STATE`; `CAMERA`/`RECORD_AUDIO` are declared but requested only if the signed-in page asks to capture, one dialog at a time.

## Features

| Area | Implementation |
|---|---|
| Video and audio | System WebView (Chromium); HTML5, MediaSource/hls.js and WebRTC playback paths |
| Sessions | Persistent WebView cookie store and DOM storage; survives restarts |
| Start page | Home or your followed cams (requires a signed-in session) |
| Chat | Runs in the page; WebSocket transport |
| Video fullscreen | The site's own HTML5 fullscreen through `WebChromeClient`, with its controls and orientation |
| Rotation | Handled in place; the page is not reloaded |
| Leaving the app | Home stops playback, removes the task and ends the process; the recents overview also stops playback but only ends the process on Android versions that deliver `onUserLeaveHint` for it; no background or small-window playback |
| Back | Predictive back enabled; video fullscreen then WebView history take priority |
| Display | Edge-to-edge, dark/light/system theme, own Material 3 palette |
| Errors | Classified connection, timeout, TLS and HTTP failures with retry |
| Privacy | One-tap deletion of cookies, cache, DOM storage and form data |
| App lock | Optional PIN (4-8 digits) or biometrics with PIN fallback, automatic locking and hidden recent-apps thumbnail |
| Updates | Optional check against GitHub releases with semantic-version comparison; download and install happen in the browser |

## Requirements

- Android 9 (API 28) or newer; developed and tested against Android 17 (API 37)
- A current Android System WebView (the app reports the installed engine version in Settings)
- No special hardware; the APK is architecture-independent (no native libraries), so it runs on ARM64, ARMv7 and x86_64

## Install (test builds)

Download the APK from [Releases](https://github.com/electiveDev/chaturbate-android/releases), verify the published SHA-256, then:

```bash
sha256sum -c chaturbate-android-<version>-universal.apk.sha256
adb install -r chaturbate-android-<version>-universal.apk
```

Release builds are signed by the maintainer. Debug builds use the debug key and a `.debug` application id so both can coexist.

## Build

```bash
./gradlew assembleDebug          # debug APK
./gradlew testDebugUnitTest       # JVM unit tests
./gradlew lintDebug               # Android Lint
./gradlew connectedDebugAndroidTest  # instrumentation tests (device/emulator)
./gradlew assembleRelease         # signed release, needs keystore.properties
```

Full instructions, signing setup and CI secrets: [docs/BUILD.md](docs/BUILD.md).

## Tested vs. still manual

Honesty matters more than a feature checklist. Details and raw results: [docs/TESTING.md](docs/TESTING.md).

**Verified on an Android 17 emulator (Pixel 10a profile, WebView 145):**

- Install, first-run disclaimer, launch (cold start ~0.7 s in the emulator)
- Site loads and renders; Cloudflare challenge passes; title and history update
- Native HTML5 video fullscreen and rotation without reload
- App lock: PIN creation and confirmation, wrong-PIN feedback, rate limiting with a growing delay, change and removal, automatic locking after 30 s, cold start, rotation, background return and the forgotten-PIN reset
- Recent-apps thumbnail hidden while the lock is enabled
- Offline detection and the classified error screen, then recovery via retry
- Deleting browsing data (cookies/session gone, site asks for age confirmation again)
- Dark and light theme, edge-to-edge insets
- Engine capabilities: MediaSource, H.264/AAC via MSE, native HLS `canPlayType`, WebRTC, WebSocket, WebGL, IndexedDB, DOM storage
- Real H.264/AAC decode from a local fixture, including decoded audio frames
- Cookie and `localStorage` persistence across WebView recreation
- Release APK installs, runs in its production configuration, and is `apksigner`-verified

**Requires manual verification on a physical device (account or hardware dependent):**

- Sign-in with a real account and session persistence across app restarts
- Biometric unlock with an enrolled fingerprint or face (the emulator has none)
- Live video playback being paused and resumed by the lock
- Age verification (performed by the user; the app does not bypass it)
- Live stream playback with sound, chat send/receive, broadcaster/camera flow
- Predictive-back animation on gestural navigation
- Battery and thermal behaviour under sustained playback
- Update check against a real published release

## Privacy and security

- No analytics, crash reporting, advertising or third-party SDKs.
- No embedded credentials; nothing is sent anywhere except the site and the optional GitHub release check.
- TLS and certificate validation are never disabled; certificate errors are surfaced and the connection is cancelled.
- Only the site's own domain and its subdomains load in-app; other links open in the system browser, non-HTTP(S) schemes are refused. The allowlist lives in `web/SitePolicy.kt`.
- Sessions live in the app-private WebView profile, protected by the Android app sandbox and file-based encryption; backups are disabled.
- The optional app lock stores only a salted PBKDF2-HMAC-SHA256 verifier, encrypted with a key that never leaves the Android Keystore. The PIN itself is never stored or logged, the keypad is drawn in-app so no keyboard learns the digits, and failed attempts are rate limited persistently.
- With the app lock enabled, the recent-apps snapshot is suppressed (`setRecentsScreenshotEnabled` on Android 13+, `FLAG_SECURE` before that) and the site is not composed at all before the first unlock of a process.
- See [SECURITY.md](SECURITY.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Known limitations

Read [docs/LIMITATIONS.md](docs/LIMITATIONS.md). Highlights: service-worker and IndexedDB data has no public delete API before Android 14 (the app links to system storage settings), downloads are not implemented, and site behaviour can change at any time. CodeQL scanning is temporarily unavailable because the pinned CodeQL CLI does not support Kotlin 2.5.0 yet; the workflow is kept but disabled, so there are no code-scanning results — see the security tooling constraints in the same file.

## Why WebView and not GeckoView

Measured trade-offs, engine data and the decision record: [docs/WEBVIEW_VS_GECKOVIEW.md](docs/WEBVIEW_VS_GECKOVIEW.md).

## Legal

The site's own terms and the distribution implications are summarised in [docs/LEGAL.md](docs/LEGAL.md). This project is not legal advice. It does not bypass age verification, geo-restrictions, paywalls or DRM.

## Roadmap to 1.0.0

- [x] 0.1.0-alpha: browser shell, hardened WebView, fullscreen, data deletion, update check, CI
- [x] 0.1.1-alpha: supported-browser user agent, Home quits the app
- [x] 0.2.0-alpha: start-page option, project logo
- [x] 0.2.1-alpha: logo across app and repository
- [x] 0.3.0-alpha: app lock with PIN and biometrics, automatic locking, privacy hardening, native fullscreen only
- [x] 0.3.1-alpha: biometric enrolment fix, debug-only biometric diagnostics, keystore regression tests
- [x] 0.4.0-alpha: fail-closed navigation policy, monotonic lock timing, updater reliability, runtime-permission fixes, licensing and release-workflow hardening
- [x] 0.4.1-alpha: device-credential-gated PIN recovery, quiesced browsing-data deletion, validated renderer recreation, persisted legacy lockout migration
- [ ] 0.4.0: physical-device verification of login, playback, chat and biometrics; accessibility pass
- [ ] 0.5.0: download handling decision, tablet/foldable layout
- [ ] 0.9.0: release candidate with signed reproducible builds and a documented test matrix
- [ ] 1.0.0: stable API/UX freeze, public release after explicit maintainer approval

## Contributing

Bug reports and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first; by participating you agree to the [Code of Conduct](CODE_OF_CONDUCT.md).

## Brand assets

The project logo was generated specifically for this project with OpenAI's ChatGPT Image
Generation. It is not an official Chaturbate brand asset and is not affiliated with,
endorsed by, or connected to the site operator. The original file is kept at
`assets/logo.png`; its separate licence, the scope of the rights held and the clearance
caveats are documented in [assets/LOGO-LICENSE.md](assets/LOGO-LICENSE.md).

The adaptive, round and monochrome launcher icons, the splash artwork and the mark in the
About dialog are all derived from it by `scripts/generate-icons.py` (Python 3 + Pillow).
Re-run that script after replacing the source file; the original is never modified.

## License

The source code is MIT licensed — see [LICENSE](LICENSE). The project logo is licensed separately under CC BY 4.0; see [assets/LOGO-LICENSE.md](assets/LOGO-LICENSE.md). Third-party components distributed in the app are Apache-2.0 licensed; their licence text and attribution are in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md). Neither licence covers the website, its content or its trademarks.
