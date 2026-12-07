# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Planned

- Physical-device verification of sign-in, live playback, chat and biometrics
- Download handling decision and tablet/foldable layout
- Accessibility sweep (TalkBack labels, large font, high contrast)

## [0.3.1-alpha] - 2026-12-07

Biometric setup failed on real hardware with "Biometric setup was not completed".
This release fixes the cause and makes such failures diagnosable.

### Fixed

- **Biometric enrolment never completed.** The lock's keystore key is a
  randomised-encryption AES-GCM key, but the app handed its own IV to
  `Cipher.init(ENCRYPT_MODE, …)`. Android rejects that with
  `InvalidAlgorithmParameterException: Caller-provided IV not permitted`, so the
  setup failed before the prompt appeared and the UI could only show a generic
  message. Encryption now lets the keystore pick the IV and reads it back with
  `Cipher.getIV()`; decryption still uses the stored IV.
- A key or token left behind by a failed enrolment is deleted instead of leaving
  the lock half configured.
- A prompt whose `BiometricPrompt` call lands in a fragment transaction that
  cannot run (dialog dismissal in the same frame) is retried once instead of
  failing, and a finishing or destroyed host activity is reported as such
  instead of throwing.

### Added

- Debug-only biometric diagnostics under the `BiometricDiag` logcat tag: every
  stage (`status`, `enroll`, `authenticate`, `prompt`) logs the outcome, the
  exception class and message, and the `BiometricPrompt` error name. Debug
  builds also append the failing stage and detail to the error message; release
  builds log nothing and show the plain message. No PIN, token, IV or ciphertext
  is ever logged.
- Instrumentation tests that pin the keystore contract: the keystore supplies a
  fresh 12-byte IV per encryption, a caller-provided IV is rejected, and using
  the key without a fresh biometric authentication fails. Unit tests cover the
  diagnostic formatting and error-code names.

### Verified on the emulator

- Enrolment, unlock, cold start and the PIN fallback of "Biometrics with PIN
  fallback" with an enrolled emulator fingerprint driven over ADB.
- Invalidating the key by enrolling different biometric data, and the second
  physical fingerprint, remain manual checks on a device.

## [0.3.0-alpha] - 2026-12-07

The first feature release since the browser shell: an optional app lock, plus the
removal of the in-app immersive mode.

### Added

- **Privacy and security settings section** with an optional app lock:
  - PIN of 4 to 8 digits, entered on an in-app numeric keypad (no third-party
    keyboard ever sees the digits), created, confirmed, changed and removed with
    the current PIN required first.
  - Biometrics through AndroidX `BiometricPrompt` with the PIN as the always
    available fallback; enrolment changes are detected through a keystore key that
    is invalidated when the biometric data changes.
  - Automatic locking immediately when leaving the app, after 30 seconds, 1, 5 or
    15 minutes; every cold start asks for authentication again.
  - Persistent rate limiting for wrong PINs: four free attempts, then waits from
    30 seconds up to 15 minutes that survive restarts.
- Full-screen native authentication screen with the project logo, PIN dots, error
  feedback and a compact layout for landscape, in light, dark and dynamic colour.
- Forgotten-PIN recovery that deletes the lock, all settings and the browse session
  and restarts the app.
- Privacy: an opaque cover plus paused media and timers while locked, no site
  content composed before the first unlock of a process, and a suppressed
  recent-apps thumbnail while the lock is enabled (Android 13+ switch,
  `FLAG_SECURE` below that).

### Changed

- The three-dot menu now contains only data deletion, settings and about. The
  app-level immersive fullscreen mode, its exit affordance and the related system
  bar handling were removed; the site's own HTML5 video fullscreen, rotation and
  edge-to-edge layout are unchanged.
- User-facing text, README and docs refer to the site by name instead of repeating
  its domain, and state more clearly that this is an independent, unauthorised
  third-party project without affiliation or endorsement. Technically required
  URLs and the navigation allowlist are unchanged in the source code.

### Security

- PIN stored only as a salted PBKDF2-HMAC-SHA256 verifier, encrypted with an
  AES-256-GCM key held by the Android Keystore; constant-time comparison; no PIN
  or authentication secret is ever logged.
- Lock state lives in the process, rotation does not unlock, and every entry point
  into the UI goes through the lock screen.

## [0.2.1-alpha] - 2026-12-07

### Added

- Project logo integrated across the app and repository: adaptive, round and legacy
  launcher icons, Android 13 monochrome layer, splash screen artwork and the About dialog.
  The original file is preserved in `assets/logo.png`; derived assets are generated by
  `scripts/generate-icons.py` and use WebP to keep the APK small.

### Documentation

- Separate logo licence (CC BY 4.0) with an explicit note that no copyright or trademark
  clearance has been verified and that the logo is not an official Chaturbate asset.

## [0.2.0-alpha] - 2026-12-06

### Added

- Start-page option: open the site home or your followed cams. The choice is stored
  locally, applies on the next start and after deleting browsing data, and needs a
  signed-in session for the followed-cams view.

### Changed

- Gradle 9.9.3 and Kotlin 2.5.0 (Dependabot #1), built and tested locally and in CI.

## [0.1.1-alpha] - 2026-12-06

Compatibility and behaviour fix on top of the first alpha.

### Fixed

- The site's "unsupported browser" notice is gone: the WebView-only user-agent markers
  (`; wv`, `Version/4.0`) are stripped while the real Chromium version is kept.
  Measured before/after: notice `display:block` (371 px) to `display:none` (0 px).

### Changed

- Leaving with Home or Recents now quits: the task is removed and the process ends,
  so playback does not continue in the background or in a small window.
- Picture-in-Picture removed together with its setting and menu action.

## [0.1.0-alpha] - 2026-12-06

First internal alpha. Installable, signed APK for manual testing.

### Added

- Single-site Android WebView shell for Chaturbate with native Compose chrome
- Hardened WebView configuration: no JavaScript bridge, no file/content access, mixed content blocked, Safe Browsing, TLS failures cancelled
- Navigation policy: in-app only for the site and its subdomains, external links to the system browser, non-HTTP(S) schemes refused
- Persistent sessions (cookies + DOM storage), verified across WebView recreation
- HTML5 video with audio, MediaSource/hls.js and WebRTC playback paths; native fullscreen support
- Immersive fullscreen mode, rotation without reload, Picture-in-Picture (manual and optional auto-enter)
- Predictive back with history, fullscreen and immersive priority
- Edge-to-edge Material 3 UI with light/dark/system theme and an original adaptive icon
- Classified error handling for connection, timeout, TLS and HTTP failures, with retry
- One-tap deletion of cookies, cache, DOM storage and form data, plus a link to system storage settings
- Optional update check against GitHub Releases with strict semantic-version comparison
- Unit tests for URL policy, error mapping and version parsing; instrumentation tests for engine capabilities, media playback and session persistence
- GitHub Actions: build, unit tests, lint, CodeQL, dependency review, Gradle caching, signed tag releases with SHA-256 checksums
- Documentation: architecture, build, WebView decision record, testing, limitations, legal notes

### Known issues

- Sign-in, live playback, chat and PiP with a playing stream are not yet verified on a physical device
- Service workers and IndexedDB cannot be cleared through public APIs before Android 14
- Downloads are not implemented
- Battery and thermal behaviour are unmeasured on real hardware

[Unreleased]: https://github.com/electiveDev/chaturbate-android/compare/v0.3.1-alpha...HEAD
[0.3.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.3.1-alpha
[0.3.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.3.0-alpha
[0.2.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.2.1-alpha
[0.2.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.2.0-alpha
[0.1.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.1.1-alpha
[0.1.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.1.0-alpha
