# WebView vs. GeckoView

Decision record. The comparison is about what this app needs: a media-heavy, JavaScript-heavy single site, long-term maintenance by a small community, and no engine development.

## Why the engine choice matters

The app contains no player of its own. Playback, chat and the UI come from the site, which assumes a Chromium-class engine. The engine therefore decides compatibility more than any app code does.

## Comparison

| Criterion | Android WebView (Chromium) | GeckoView |
|---|---|---|
| Engine updates | Shipped and updated by Google through Play Store / system, independent of the app | Bundled in the APK; the app must ship a new build for every engine fix |
| APK size impact | ~0 MB, engine is part of the OS | Tens of megabytes per ABI for a full Gecko runtime |
| HLS | MediaSource available; the site's hls.js path works. `canPlayType('application/vnd.apple.mpegurl')` reported non-empty on the test build | MSE support exists but is not the primary target of most web players |
| WebRTC | `RTCPeerConnection` present; `getUserMedia` available on secure origins (measured) | Supported, but mobile integration and permission plumbing differ from Chromium |
| HTML5 fullscreen | `WebChromeClient.onShowCustomView` works; needs a host view | Supported through its own fullscreen delegate |
| Picture-in-Picture | Host activity behaviour, engine-agnostic | Same |
| Ecosystem/maintenance | Zero engine maintenance by this project; security patches flow from Google | Engine updates, build size and NSS/Gecko security triage become this project's problem |
| Privacy | Data in app sandbox; Google updates engine but adds no app telemetry | No Google component in the engine, but the app still talks to the same site |
| Risk | Engine behaviour can change with WebView updates; device WebView may be outdated | Large, complex dependency; less common for Android single-site wrappers |
| Build complexity | Low: one AndroidX dependency | Higher: ABI splits, engine artefacts, larger CI |

## Measured evidence (Android 17 emulator, System WebView 145.0.0.0)

`WebEngineCapabilitiesTest` on a secure origin reported:

```json
{"video":true,"nativeHls":true,"mediaSource":true,"hlsJsMse":true,
 "webRtc":true,"mediaDevices":true,"legacyGetUserMedia":true,
 "mediaRecorder":true,"webGl":true,"indexedDb":true,
 "localStorage":true,"webSockets":true}
```

A local H.264/AAC fixture played with decoded audio frames (`audioBytes > 0`), and cookies plus `localStorage` survived WebView recreation. That is the exact capability set the site's player and chat need.

## Decision

**Use Android WebView.**

Reasons, in order:

1. **Compatibility follows the installed Chromium**, which is what the site is built and tested against.
2. **Zero engine maintenance and a ~2 MB APK.** Bundling an engine would multiply the size and make this project responsible for engine security releases.
3. **Engine updates arrive without an app release**, which matters for a small community project.
4. **Sandbox and permissions** are already integrated with Android; the app adds no bridge and no file access.

## Accepted trade-offs

- The engine's version depends on the device; Settings shows it so bug reports are actionable.
- WebView updates can change behaviour between releases; `docs/TESTING.md` defines the regression checks.
- Users on devices with an ancient, never-updated WebView get a worse experience. The app does not bundle a fallback engine.
- Chromium-specific behaviours (for example PiP rendering, fullscreen hand-off) are tested against the system engine only.

## When to revisit

Revisit if the site's player stops working in current WebView builds, or if a future requirement (for example an extension model or bundled engine version pinning) outweighs the size and maintenance cost. The browser layer is isolated behind `BrowserController`, so an engine swap would not touch the UI or settings layers.
