# Architecture

## Shape of the app

One Gradle module (`:app`), Kotlin, Compose, no backend. The app is a browser shell; the website does the work.

```text
MainActivity
  ├─ AppSettings (SharedPreferences, Compose state)
  ├─ BrowserController ──► WebView (one instance, recreated on renderer crash)
  │     ├─ SitePolicy          navigation allowlist (pure, unit-tested)
  │     ├─ LoadErrorClassifier WebView error → user-facing kind (pure, unit-tested)
  │     ├─ FullscreenVideoHost native overlay for HTML5 fullscreen video
  │     └─ BrowserState        Compose-observable UI state
  ├─ MessageBus                 one-shot notices → snackbar
  ├─ AppLock (process singleton)
  │     ├─ LockController         locked state, foreground/background timing
  │     ├─ AppLockStore           PIN verifier, mode, interval, failure counters
  │     ├─ PinHasher / PinPolicy  PBKDF2-HMAC-SHA256, digits-only rules (pure)
  │     ├─ LockoutPolicy          growing delays (pure)
  │     ├─ KeystoreVault          AES-256-GCM key that never leaves the keystore
  │     └─ BiometricUnlock        BiometricPrompt + auth-bound, enrol-invalidated key
  └─ Compose UI
        ├─ DisclaimerScreen     first-run notice (unofficial, 18+)
        ├─ security/LockScreen  PIN pad, biometric prompt, recovery notice
        ├─ BrowserScreen        top bar, WebView, error overlay, video fullscreen
        ├─ SettingsScreen       theme, data deletion, updates, about
        │     └─ security/SecuritySettings  app lock, interval, PIN change
        └─ components/Dialogs   update, about, page permission
UpdateChecker (public GitHub API) ──► ReleaseParser / SemVer (pure, unit-tested)
BrowserDataCleaner (public WebView APIs)
NetworkMonitor (ConnectivityManager)
```

## State and lifecycle

- The activity handles `orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode|density|navigation` itself, so rotation does not recreate the activity or reload the page.
- `BrowserState` holds title, URL, progress, history availability, error, pending capture request and a generation counter. Compose observes it directly.
- The WebView is created inside an `AndroidView` keyed by `state.generation`. On `onRenderProcessGone` the controller destroys the broken WebView, increments the generation and the UI builds a fresh one; the last URL is restored.
- `onSaveInstanceState` stores the current URL only. After process death the page reloads; cookies, DOM storage and the sign-in session survive because they live in the WebView profile.
- `onPause` pauses the WebView. Leaving with Home or Recents finishes the task and ends the process, so nothing keeps playing in the background.

## Navigation policy

`SitePolicy.decide(url)` returns one of three outcomes:

| Input | Outcome |
|---|---|
| `https://chaturbate.com/…`, `https://<sub>.chaturbate.com/…` | load in-app |
| `http://chaturbate.com/…` | rewritten to `https` |
| any other `https`/`http` host | system browser |
| `javascript:`, `intent:`, `file:`, `content:`, `data:`, `mailto:`, malformed | refused |

Only main-frame navigations are intercepted; iframes and media sub-resources load normally. Sub-frame navigations never leave the app. External URLs are opened with a plain `ACTION_VIEW` intent, and the update dialog accepts only `https://github.com/` URLs.

## WebView configuration

Chosen for compatibility with a media-heavy site, within hardening limits:

- JavaScript and DOM storage on (required by the site); no JavaScript interface is ever added
- `mediaPlaybackRequiresUserGesture = false` so playback can start immediately
- `allowFileAccess`, `allowContentAccess`, form-data saving and geolocation off
- mixed content never allowed; cleartext blocked at the manifest level
- single window mode; `window.open` targets the same WebView
- Safe Browsing hit → `backToSafety`; SSL errors → `cancel()`
- user agent: only the WebView markers (`; wv`, `Version/4.0`) are removed and the real Chromium version is kept; the site otherwise shows its unsupported-browser notice (measured: `display:block` → `display:none`)
- third-party cookies accepted so embedded payment/verification flows work; that is a deliberate compatibility trade-off documented in [LEGAL.md](LEGAL.md) and [SECURITY.md](../SECURITY.md)

## App lock

The lock is a process singleton (`security/AppLock`), created by the first activity and reused for the lifetime of the process. That is what makes the rules hold:

- **Cold start** calls `onProcessStart()` once per process and locks whenever a lock is configured. The site is not composed at all in that state, so nothing can flash before authentication.
- **Rotation** never reaches `onBackground()` (the activity reports `isChangingConfigurations`), and `onStart` with no recorded background time cannot lock or unlock anything. An unlocked app stays unlocked only inside the same process.
- **Leaving** records the time in `onStop`. With "immediately" the app locks at once; with an interval it locks on the next `onStart` if enough time passed (`LockTiming`, pure and unit-tested). Opening an external app counts as leaving, the site page stays composed but hidden behind the opaque lock surface.
- **Authentication**: PIN entry is verified off the main thread against the stored verifier; failures are counted persistently (`LockoutPolicy`). Biometric unlock uses `BiometricPrompt` with a `CryptoObject` from a keystore key that requires `BIOMETRIC_STRONG` per use and is invalidated when the enrolment changes.
- **Recovery** is the only path without authentication: it deletes the lock, all settings, cookies and DOM storage, ends the task and the process.
- **Privacy while locked**: an opaque full-screen surface, `WebView.onPause()` + `pauseTimers()`, and a `pause()` call on the page's existing video elements. With the lock enabled the recent-apps snapshot is suppressed.

## Fullscreen, back, leaving the app

- **Video fullscreen** is the site's own HTML5 fullscreen, intercepted in `WebChromeClient`: the page's view is attached to a `FrameLayout` above the Compose tree, so the video surface keeps playing. Back or the page callback removes it. The app-level immersive mode was removed in 0.3.0-alpha; the menu now offers only data deletion, settings and about.
- **Leaving** with Home or Recents calls `finishAndRemoveTask()` and ends the process in `onDestroy`, so playback stops and no small-window or background session remains. Opening an external browser does not trigger this.
- **Predictive back** is enabled in the manifest. A single `BackHandler` prioritises video fullscreen, then WebView history; when it is disabled the system performs the predictive exit animation.

## Capture permissions

`WebChromeClient.onPermissionRequest` accepts requests only from the allowed origin, turns them into a Compose dialog, and requests the matching Android runtime permissions. The page is granted only if the user allows the app dialog and Android grants the permission; every path answers the page (grant or deny), so a request cannot hang.

## Update check

`GET https://api.github.com/repos/<owner>/<repo>/releases?per_page=30` with `HttpURLConnection`, no token, no third-party stack. Releases are parsed defensively (`org.json`), drafts skipped, pre-releases only considered when the running version itself is a pre-release, and versions compared with a spec-correct SemVer implementation. The check runs at most once per 24 h and can be disabled. A failed automatic
check stores a one-hour cool-down, so a broken network is not retried on every
unlock; a manual check ignores it. Failures are silent in the background and
visible when started from Settings. A response that is not a JSON array, or an
array without a single usable release, counts as a failure instead of "up to
date". Release links are only kept when the API's `html_url` points at this
repository on github.com; otherwise the canonical tag page is built from the
configured repository.

Updates are installed through the browser: the app opens the release page, the
user downloads the APK there, and Android's package installer verifies the
signing certificate against the installed app. The app itself never downloads
or installs packages and declares no install permission, so it contains no APK
signature verification of its own; that check belongs to the platform.

## Data deletion

`BrowserDataCleaner` uses only public APIs: `CookieManager.removeAllCookies` + `flush`, `WebStorage.deleteAllData`, `WebViewDatabase.clearFormData`/`clearHttpAuthUsernamePassword`, and `WebView.clearCache/clearHistory/clearFormData/clearSslPreferences`. Service workers, IndexedDB and CacheStorage live in the WebView profile without a public delete API before Android 14; the settings screen links to system app-storage settings for a complete wipe.

## Testability

- Pure logic (URL policy, error classification, SemVer, release selection, update check) has JVM unit tests; JSON parsing uses the real `org.json` implementation in tests.
- Instrumentation tests use local fixtures served by `WebViewAssetLoader` under an `https` origin, so media and storage APIs behave like on the real site without network or accounts.
- No test depends on the live site being reachable, which keeps CI deterministic.
