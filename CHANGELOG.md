# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Planned

- Physical-device verification of sign-in, live playback, chat and biometrics
- Download handling decision and tablet/foldable layout
- Accessibility sweep (TalkBack labels, large font, high contrast)

## [0.4.2-alpha] - 2026-12-08

### Meet CB View!

Same app, new name.

- The app is now called CB View.
- Cleaner, easier-to-read documentation.
- New installation guide.

Update normally to keep your existing settings, app lock and login session. No
reinstall required.

CB View is still in alpha development.

## [0.4.1-alpha] - 2026-12-08

Security hardening of the app lock, the forgotten-PIN reset and the browsing-data
deletion. No new browsing features and no changes to the accepted design
decisions: the typed `DELETE` fallback on devices without a screen lock and
third-party cookies for embedded payment/verification flows stay as they are.

### Security

- **The forgotten-PIN reset is authenticated.** On a device with a screen lock the
  OS device credential is required before anything is deleted (`BiometricPrompt`
  with `DEVICE_CREDENTIAL` only on API 30+, `KeyguardManager.
  createConfirmDeviceCredentialIntent` on API 28-29); on a device without one the
  user must type `DELETE`. Cancelling or failing authentication touches nothing,
  and the lock overlay plus the recent-apps suppression stay active until the task
  and process are gone.
- **The browsing-data wipe quiesces the page first.** Loading is stopped, page and
  timers are paused, and every navigation request — in any frame — is refused
  while the deletion runs, so a page cannot reload the site and write cookies or
  storage back into the profile mid-wipe. The settings wipe resumes timers,
  unblocks navigation and reloads the start page afterwards; the recovery wipe
  keeps the WebView quiesced until the process ends.
- **Renderer recreation fails closed.** A WebView recreated after a renderer crash
  loads its remembered URL through `SitePolicy` and falls back to the configured
  start page when that value is not an allowed in-app load.
- **A migrated lockout can no longer be skipped.** The legacy wall-clock failure
  anchor is converted to an unknown-boot monotonic anchor and persisted, so an
  upgrade followed by a force-stop cannot drop a pending PIN lockout. Failures are
  counted persistently, every restart re-imposes the full bounded wait (never more
  than one hour), and the wall clock is never consulted.
- Deletion is fail-closed: the wipe proceeds only when every issued callback fired
  within its timeout and nothing threw; `removeAllCookies`'s `false` value means
  "no cookies were removed", not a failure.
- When the runtime WebView supports `DELETE_BROWSING_DATA`, the wipe uses
  `androidx.webkit`'s `WebStorageCompat.deleteBrowsingData` (network cache,
  cookies, JavaScript-readable storage) in addition to the framework calls.

### Added

- Regression tests: the navigation gate during a wipe (`WipeQuiescenceTest`), the
  remembered-URL validation for renderer recreation (`SitePolicyTest`), the
  migrated wall-clock lockout anchor (`LockoutClockTest`), and the persisted legacy
  migration surviving a process restart (`AppLockStoreTest`, instrumentation).

### Documentation

- `docs/LIMITATIONS.md` states the remaining WebView gaps precisely: requests
  already in flight cannot be aborted through public APIs, so the wipe narrows but
  does not prove network quiescence; service-worker registrations have no public
  delete API; a migrated lockout restarts its bounded wait after a restart.
- `docs/TESTING.md` records the device regression results and the one
  non-reproducible instrumentation failure (see below).

### Known issues

- One instrumentation test (`WebEngineCapabilitiesTest.reportsMediaAndWebRtc
  Capabilities`) failed once on the first run after boot with "WebView did not
  answer" and passed on rerun with the unchanged build; it is treated as an
  environment flake, not a product defect.
- In-flight network responses can theoretically still add a cookie after a wipe
  reported success, and service-worker data remains on disk inside the app-private
  profile; both are documented and bounded.

## [0.4.0-alpha] - 2026-12-07

Release preparation for the first public distribution. No new browsing features:
this cycle hardens what already existed.

### Added

- **Licences in the app.** "Licenses" in the About dialog and in Settings opens a
  selectable dialog with the project's MIT licence and the third-party notices,
  both read from assets packaged in the APK.
- `THIRD-PARTY-NOTICES.md` with the Apache-2.0 text, per-dependency attribution
  and the relevant upstream NOTICE content.
- Debug builds only: launcher label "Chaturbate Unofficial (Debug)" and a DEBUG
  badge on the icon, so a development build cannot be mistaken for a release.
- Regression tests for the navigation policy, the lockout clock, permission
  consent and dialog titles, updater behaviour and the packaged licence assets.

### Changed

- Auto-lock is measured with Android's monotonic elapsed time: changing the device
  date or time can neither skip nor stretch a re-lock.
- Changing the automatic-lock interval now asks for the PIN, like the other
  security settings.
- PIN throttling doubles from 30 seconds up to a one-hour ceiling instead of using
  a fixed ladder; it is never permanent, survives restarts and cannot be shortened
  by moving the wall clock.
- Update checks: a failed automatic check sleeps for one hour while manual checks
  stay available; a malformed API answer is a failure and an empty list is still
  "up to date"; release links are validated against the configured repository and
  fall back to the canonical tag page; HTTP errors show only GitHub's sanitised
  `message` (200 characters at most).
- Runtime permission requests: only camera and microphone are ever granted, each
  WebView request is answered exactly once, and the dialog title names what was
  asked for ("Allow camera?", "Allow microphone?", "Allow camera and
  microphone?").
- Updates are downloaded and installed in the browser by design; the app requests
  no install permission and contains no downloader of its own.
- Licensing documentation: `CONTRIBUTING.md` states inbound = outbound MIT
  licensing without a CLA or DCO, and `assets/LOGO-LICENSE.md` records that the
  logo was generated with OpenAI's ChatGPT Image Generation and limits CC BY 4.0
  to the rights the maintainer actually holds.
- Documentation: the leaving-the-app behaviour now states that Home ends the
  process, while the recents overview stops playback and only ends the process on
  Android versions that deliver `onUserLeaveHint` for it.

### Fixed

- The app no longer terminates when Android's runtime permission dialog opens.
  Approval, denial and cancellation (Back) all keep the process alive, and Home
  still ends it.
- The permission dialog claimed camera and microphone even when only one of them
  was requested.
- Updater: a cancelled check (screen closed, app locked) is no longer reported as
  a network failure.
- Updater: a release without `html_url`, or with a URL outside the configured
  repository, falls back to the canonical tag page instead of being dropped.

### Security

- **Fail-closed URL policy.** Navigation is parsed with `java.net.URI` and refused
  whenever another parser could read the result differently: backslashes,
  userinfo, whitespace and control characters, empty or bracketed hosts and
  out-of-range ports are blocked; IDN and homograph hosts never match the
  allowlist; ordinary `http` links are upgraded to `https`.
- HTML5 fullscreen is closed and pending camera/microphone requests are denied the
  moment the app locks, so nothing stays above the lock screen and no consent can
  be granted while locked.
- The PIN lockout is anchored to a monotonic clock plus a boot counter: after a
  reboot the wait restarts once at the current boot instead of trusting the wall
  clock, so a lockout can neither be skipped nor last forever.
- Keystore work (encrypted verifier load, PIN hash and encryption, biometric
  status) runs off the main thread; the verifier is cached per process and
  invalidated when the key is deleted.
- Release workflow: all actions pinned to full commit SHAs, `persist-credentials:
  false`, minimal permissions, signing material written to `$RUNNER_TEMP` with
  `600` permissions and always removed, and publishing fails closed unless the
  certificate SHA-256, application ID, version and non-debuggable state match.
- `.gitignore` covers the local development proxy configuration, local APK
  artefacts and common secret material.

### Verified on the emulator

- First-time camera/microphone request: approval, system denial and cancellation;
  the process survives every path and Home still ends it.
- App lock: PIN creation, wrong-PIN feedback, unlock, 30-second auto-lock (8 s
  stays open, 36 s locks), cold start shows the lock before any page content,
  changing the interval and disabling the lock require the PIN.
- Recents overview: playback stops, the process stays; documented as a platform
  limitation because Android 17 does not deliver `onUserLeaveHint` for it.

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

[Unreleased]: https://github.com/electiveDev/chaturbate-android/compare/v0.4.2-alpha...HEAD
[0.4.2-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.4.2-alpha
[0.4.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.4.1-alpha
[0.4.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.4.0-alpha
[0.3.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.3.1-alpha
[0.3.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.3.0-alpha
[0.2.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.2.1-alpha
[0.2.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.2.0-alpha
[0.1.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.1.1-alpha
[0.1.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.1.0-alpha
