# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Planned

- Physical-device verification of sign-in, live playback, chat and PiP
- Download handling decision and tablet/foldable layout
- Accessibility sweep (TalkBack labels, large font, high contrast)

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

- Single-site Android WebView shell for chaturbate.com with native Compose chrome
- Hardened WebView configuration: no JavaScript bridge, no file/content access, mixed content blocked, Safe Browsing, TLS failures cancelled
- Navigation policy: in-app only for chaturbate.com and subdomains, external links to the system browser, non-HTTP(S) schemes refused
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

[Unreleased]: https://github.com/electiveDev/chaturbate-android/compare/v0.2.0-alpha...HEAD
[0.2.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.2.0-alpha
[0.1.1-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.1.1-alpha
[0.1.0-alpha]: https://github.com/electiveDev/chaturbate-android/releases/tag/v0.1.0-alpha
