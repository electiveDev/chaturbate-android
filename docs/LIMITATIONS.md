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
- Immersive fullscreen, rotation without reload
- Offline error state and recovery
- Deleting browsing data and the resulting signed-out state
- Dark/light theme, edge-to-edge insets
- Release APK installation, launch and site load (production configuration)

## Not verified — needs a physical device and an account

- **Sign-in** with a real account (the persistence primitives are tested, the site's login flow is not)
- **Age verification** — performed by the user; the app does not and must not bypass it
- **Live stream playback with sound** — the codec path is proven by fixtures, the site's player is not
- **Chat send/receive**, moderation UI
- **Broadcaster camera/microphone flow** — the permission bridge exists and is unit-visible, but the site flow is untested
- **Predictive back animation** with gestural navigation
- **Battery and thermal behaviour** under sustained playback
- **Update check** against a real published release (logic is unit-tested with fixtures)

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
