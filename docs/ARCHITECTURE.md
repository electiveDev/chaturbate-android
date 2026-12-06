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
  └─ Compose UI
        ├─ DisclaimerScreen     first-run notice (unofficial, 18+)
        ├─ BrowserScreen        top bar, WebView, error overlay, fullscreen
        ├─ SettingsScreen       theme, data deletion, updates, about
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

## Fullscreen, back, leaving the app

- **Immersive mode** is a Compose-level state: toolbar hidden, system bars hidden, a close affordance appears; back exits it.
- **HTML5 fullscreen** is intercepted in `WebChromeClient` and the page's own view is attached to a `FrameLayout` above the Compose tree, so the video surface keeps playing. Back or the page callback removes it.
- **Leaving** with Home or Recents calls `finishAndRemoveTask()` and ends the process in `onDestroy`, so playback stops and no small-window or background session remains. Opening an external browser does not trigger this.
- **Predictive back** is enabled in the manifest. A single `BackHandler` prioritises video fullscreen → immersive → WebView history; when it is disabled the system performs the predictive exit animation.

## Capture permissions

`WebChromeClient.onPermissionRequest` accepts requests only from the allowed origin, turns them into a Compose dialog, and requests the matching Android runtime permissions. The page is granted only if the user allows the app dialog and Android grants the permission; every path answers the page (grant or deny), so a request cannot hang.

## Update check

`GET https://api.github.com/repos/<owner>/<repo>/releases?per_page=30` with `HttpURLConnection`, no token, no third-party stack. Releases are parsed defensively (`org.json`), drafts skipped, pre-releases only considered when the running version itself is a pre-release, and versions compared with a spec-correct SemVer implementation. The check runs at most once per 24 h and can be disabled; failures are silent in the background and visible when started from Settings.

## Data deletion

`BrowserDataCleaner` uses only public APIs: `CookieManager.removeAllCookies` + `flush`, `WebStorage.deleteAllData`, `WebViewDatabase.clearFormData`/`clearHttpAuthUsernamePassword`, and `WebView.clearCache/clearHistory/clearFormData/clearSslPreferences`. Service workers, IndexedDB and CacheStorage live in the WebView profile without a public delete API before Android 14; the settings screen links to system app-storage settings for a complete wipe.

## Testability

- Pure logic (URL policy, error classification, SemVer, release selection, update check) has JVM unit tests; JSON parsing uses the real `org.json` implementation in tests.
- Instrumentation tests use local fixtures served by `WebViewAssetLoader` under an `https` origin, so media and storage APIs behave like on the real site without network or accounts.
- No test depends on chaturbate.com being reachable, which keeps CI deterministic.
