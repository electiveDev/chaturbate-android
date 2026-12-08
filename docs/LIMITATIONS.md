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
- **No unauthenticated PIN recovery.** A forgotten PIN can only be reset by deleting all app data, which also signs the user out. The reset itself is gated: on a device with a screen lock the OS device credential is required (`BiometricPrompt` with `DEVICE_CREDENTIAL` only on API 30+ — a custom negative button is rejected whenever `DEVICE_CREDENTIAL` is allowed, so the system credential screen provides the cancel — and `KeyguardManager.createConfirmDeviceCredentialIntent` on API 28-29); on a device without one the user must type `DELETE`. Cancelling or a failed authentication touches nothing. Anything weaker would be a bypass.
- **API 28-32 uses `FLAG_SECURE`** to hide the recent-apps thumbnail, which also blocks screenshots while the app is open. Android 13+ uses the narrower per-activity switch.
- **Killing the process clears the lock state**, which is exactly why every cold start asks for authentication again. A remembered unlock only lives as long as the process.
- **The forgotten-PIN reset cannot verifiably remove the WebView's service workers — on any Android version.** The reset now uses `androidx.webkit`'s `WebStorageCompat.deleteBrowsingData` when the runtime WebView supports `DELETE_BROWSING_DATA` (webkit 1.13.0+; `androidx.webkit` 1.18.0 is already a release dependency, runtime-detected via `WebViewFeature.isFeatureSupported`), documented to cover network cache, cookies and any JavaScript-readable storage (localStorage/IndexedDB/CacheStorage), plus the framework calls (`CookieManager.removeAllCookies` + `flush`, `WebStorage.deleteAllData`, `WebViewDatabase` form data and HTTP-auth credentials, `WebView.clearCache/clearFormData/clearHistory/clearSslPreferences`) which also run as the fallback on WebViews without that feature. The wipe fails closed: it only proceeds when every issued callback fired within its timeout and nothing threw, otherwise the lock stays on and nothing is wiped. `removeAllCookies`'s callback value means "whether any cookies were removed", so `false` (none stored) is not a failure; a timeout or exception is. Residual gap: service workers are not named in the `deleteBrowsingData` documentation, and the framework SDK (verified against the public API surface of API 37: `WebView` exposes only `clearCache`/`clearFormData`/`clearHistory`/`clearSslPreferences`, `WebStorage` only DOM storage, `ServiceWorkerController` has no unregister API) has no delete API for them at all. They hold no session cookie and stay inside the app-private profile directory, so this is residual data, not an exposure to other apps; only the system app-storage screen deletes the whole WebView profile.

- **The wipe narrows the repopulation window; it cannot prove network quiescence.** Before deleting, `BrowserController.quiesceAndClearBrowsingData` stops loading, pauses the page and its timers, and refuses every navigation request (any frame) until the wipe ended. Requests already dispatched still run inside the WebView's network service, which no public API can abort, so a response that lands after `removeAllCookies`' callback fired can theoretically write a cookie or cache entry back into the profile even though the wipe reported success. The window is the duration of an in-flight response (seconds at most) and the result stays inside the app-private profile; closing it fully would require deleting the whole WebView profile through the system app-storage screen.
- **The legacy lockout migration is conservative, not exact.** A failure anchor written by a version that used the wall clock is turned into an unknown-boot monotonic anchor and persisted, so a migrated lockout is re-imposed in full after every process restart until the wait expires (it can never be skipped, shortened or made permanent). Within one process it counts down from the moment the process reconciled the anchor, so a restart restarts the wait in full rather than resuming the remaining part.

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
- **WebView profile cleanup**: the in-app "delete browsing data" uses `WebStorageCompat.deleteBrowsingData` when the WebView supports `DELETE_BROWSING_DATA` (network cache, cookies, JavaScript-readable storage) plus the framework calls (DOM storage, form data, HTTP auth, cache, history, SSL preferences); service workers have no public delete API on any Android version. The settings screen links to system app-storage settings for a full profile wipe.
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
