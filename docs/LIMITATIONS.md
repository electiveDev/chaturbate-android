# Known limitations

This list is deliberately blunt. If something is not verified, it says so.

## Verified by automated tests

- Navigation allowlist, URL upgrading, blocked schemes (unit tests)
- Error classification and HTTP status mapping (unit tests)
- SemVer ordering, release parsing and update selection (unit tests)
- WebView engine capabilities: MediaSource/H.264+AAC, WebRTC, WebSocket, WebGL, IndexedDB, DOM storage (instrumentation)
- H.264/AAC decode with audible frames from a local fixture (instrumentation)
- Cookie and DOM storage persistence across WebView recreation (instrumentation)

## Verified manually on an Android 17 emulator

- Site load and render, Cloudflare pass-through, title/history updates
- Native HTML5 video fullscreen, rotation without reload
- Offline error state and recovery
- Deleting browsing data and the resulting signed-out state
- Dark/light theme, edge-to-edge insets
- Release APK installation, launch and site load (production configuration)
- App lock: PIN creation, confirmation, change and removal, wrong-PIN feedback, persistent rate limiting, automatic locking, cold start, rotation, background return, forgotten-PIN reset
- Recent-apps thumbnail hidden while the lock is enabled
- Runtime camera/microphone dialog: approval, system denial and cancellation (Back) all keep the process alive; Home still ends it
- Leaving through Home ends the process; opening the recents overview stops playback but does not end it, because Android 17 does not deliver `onUserLeaveHint` for the overview

## Not verified — needs a physical device and an account

- **Sign-in** with a real account (the persistence primitives are tested, the site's login flow is not)
- **Age verification** — performed by the user; the app does not and must not bypass it
- **Live stream playback with sound** — the codec path is proven by fixtures, the site's player is not
- **Chat send/receive**, moderation UI
- **Broadcaster camera/microphone flow** — the permission bridge exists and is unit-visible, but the site flow is untested
- **Predictive back animation** with gestural navigation
- **Battery and thermal behaviour** under sustained playback
- **Update check** against a real published release (logic is unit-tested with fixtures);
  downloading and installing an update happens in the browser, not in the app
- **Biometric unlock** with a real fingerprint or face: enrolment, unlock, cold start and the PIN fallback work on an emulator with a simulated fingerprint, but a real sensor, vendor biometric UI and a second enrolled finger are still untested
- **Enrolment-change invalidation on hardware**: enrolling another fingerprint is expected to invalidate the keystore key (`setInvalidatedByBiometricEnrollment(true)`), which makes the app fall back to the PIN; the emulator refused a second enrolment, so this path is unverified
- **Video paused by the lock** on the live site; the mechanism is proven with a local H.264/AAC fixture

## App lock constraints

- **PIN only protects the app, not the session.** Someone with the device and no PIN still has every other app; the lock keeps the site session out of sight, it does not encrypt the WebView profile for other apps.
- **Biometrics require a strong (class 3) sensor.** Weak face unlock cannot unlock the app, because the keystore key used for the check requires `BIOMETRIC_STRONG`. PIN always works as the fallback.
- **No PIN recovery.** A forgotten PIN can only be reset by deleting all app data, which also signs the user out. Anything else would be a bypass.
- **API 28-32 uses `FLAG_SECURE`** to hide the recent-apps thumbnail, which also blocks screenshots while the app is open. Android 13+ uses the narrower per-activity switch.
- **Killing the process clears the lock state**, which is exactly why every cold start asks for authentication again. A remembered unlock only lives as long as the process.
- **The forgotten-PIN reset cannot remove the WebView's service workers or IndexedDB** on Android 13 and older; those are owned by the engine profile. It removes cookies, DOM storage, form data, cache and every app preference.

## Security tooling constraints

- **CodeQL code scanning is currently unavailable.** The workflow is kept in the
  repository but disabled at the GitHub level (`disabled_manually`). The pinned
  CodeQL action bundles CLI 2.27.6, whose Kotlin extractor supports Kotlin
  versions below 2.4.30; this project builds with Kotlin 2.5.0, so analysis
  aborts with "Kotlin version 2.5.0 is too recent. CodeQL currently supports
  versions below 2.4.30". `build-mode: none` is not a workaround: for
  `java-kotlin` it extracts Java only, and this repository has no Java sources.
  This means **no CodeQL results exist** for this codebase. It is explicitly
  not a pass with zero findings. Reactivate the workflow once a CodeQL
  release supports Kotlin 2.5.x, update the pinned action SHAs and confirm a
  completed manual-build analysis. Secret scanning, push protection and
  Dependabot remain active in the meantime.

## Engine and site constraints

- **No JavaScript bridge**: the app cannot read or control page state. That is a security decision; it also means no ad-blocking, no media-session integration and no in-app "now playing" controls.
- **Single window**: `window.open` targets the same WebView. Sites expecting popups may behave differently.
- **Geolocation denied**; **downloads not implemented** (no `DownloadListener`), so download links do nothing.
- **Cleartext blocked** and mixed content refused; a site feature that requires `http` will not work.
- **Third-party cookies enabled** for embedded verification/payment flows — a deliberate compatibility choice.
- **WebView profile cleanup**: service workers, IndexedDB and CacheStorage have no public delete API before Android 14. "Delete browsing data" clears cookies, cache, DOM storage and form data; the settings screen links to system app-storage settings for a full wipe.
- **Process death** reloads the page; only the URL is restored, not history or scroll position.
- **Renderer crash** shows an error and rebuilds the WebView; page state is lost.
- **No background playback**: Home/Recents quit the app by design. There is no Picture-in-Picture mode.
- **Landscape/tablet**: the site's own responsive layout applies; there is no app-level multi-column UI.
- **Followed-cams start page** requires a signed-in session; otherwise the site redirects to its sign-in page.
- **Site changes** are outside this project's control; compatibility can regress with a site deployment or a WebView update.

## Legal and policy constraints

- Google Play does not accept apps whose primary purpose is adult content. Distribution is therefore GitHub releases / sideloading; see [LEGAL.md](LEGAL.md).
- The app must not be presented as official and must not use the site's logos.
- The app does not bypass age verification, geo-restrictions, paywalls or DRM, and never will.
