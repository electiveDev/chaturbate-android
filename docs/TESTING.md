# Testing

## Environment used for 0.2.1-alpha

| Item | Value |
|---|---|
| Emulator | Pixel 10a device profile, 1080×2424, 4 GB RAM |
| OS | Android 17 (API 37), Google APIs image |
| WebView | System WebView 145.0.0.0 (Chromium) |
| JDK / Gradle / AGP | Temurin 21.0.12 / 9.6.1 / 9.5.3 |
| Host | Windows 11, WHPX acceleration |

The emulator is not a substitute for a phone: no real camera, no sustained thermal load, no mobile radio, and no account.

## Automated results

```text
:app:testDebugUnitTest        35 tests, 0 failures
:app:lintDebug                BUILD SUCCESSFUL (0 errors)
:app:connectedDebugAndroidTest 3 tests, 0 failures
```

Instrumentation tests:

| Test | What it proves |
|---|---|
| `WebEngineCapabilitiesTest` | MediaSource, H.264/AAC via MSE, native HLS `canPlayType`, WebRTC, `getUserMedia` on a secure origin, WebSocket, WebGL, IndexedDB, DOM storage |
| `MediaPlaybackFixtureTest` | A local H.264/AAC clip actually decodes and plays: `currentTime` advances, `videoWidth` 320, decoded audio bytes > 0, no media error |
| `SessionPersistenceFixtureTest` | Cookie and `localStorage` values survive destroying and recreating the WebView |

Fixtures are served through `WebViewAssetLoader` under `https://appassets.androidplatform.net/`; the test clip lives in `app/src/debug/assets` and is excluded from release builds. No test contacts chaturbate.com.

## Manual checks performed on the emulator

| Check | Result |
|---|---|
| First-run disclaimer, accept, Exit button | Pass |
| Site loads, Cloudflare challenge resolves, page renders | Pass |
| Title and back availability update | Pass |
| Rotate portrait → landscape → portrait, page preserved | Pass |
| Immersive fullscreen, exit affordance, bars hidden/restored | Pass |
| Home/Recents: task removed, process ends, no background playback | Pass |
| Unsupported-browser notice hidden (stock UA: display:block/371 px, cleaned UA: display:none/0 px) | Pass |
| Start page switch to followed cams persists across restart and is requested | Pass |
| Airplane mode → reload → classified offline error → retry after reconnect | Pass |
| Delete browsing data → site asks for age confirmation again | Pass |
| Dark mode via system setting (app chrome follows, site untouched) | Pass |
| Release APK installs, launches and loads the site (production configuration) | Pass |
| `apksigner verify` on the release APK | Pass |
| Launcher icon: adaptive foreground on the brand background, uncropped under circular and rounded-square masks; legacy square and round fallbacks | Pass |
| Splash screen: badge centred on the brand background, no cropping under the Android 12+ circular mask, light and dark theme | Pass |
| About dialog: badge rendered at 72 dp, no stretching, legible in light and dark theme | Pass |
| Home/Recents quit regression with the new icon resources | Pass |

The site's own age-verification dialog appeared during testing. It is **not an app bug** and was not bypassed.

## Measurements

| Metric | Emulator result | Interpretation |
|---|---|---|
| Cold start (`am start -W`, release) | 509 ms warm / 689 ms cold | Emulator CPU; a modern phone should be comparable or faster |
| Release APK size | 2,267,755 bytes (~2.2 MB) | No bundled engine, no native libraries; ~184 KB of it is the launcher, splash and About artwork |
| App process PSS (release, page loaded) | ~87 MB | Excludes the WebView renderer |
| WebView renderer PSS | ~186 MB | Chromium content process, mostly shared library pages |
| Crashes during the test session | 0 | |

Battery and thermal behaviour were **not measured**; emulator battery statistics are synthetic. Measure on a phone with `dumpsys batterystats` over a 30-minute playback session.

## Reproducing

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

For a manual pass: install the release APK, accept the disclaimer, load the site, then walk the table above. Rotate, toggle fullscreen, press Home, toggle airplane mode, clear data and switch the system theme.

## Regression checklist for future releases

1. Site loads and the first screen renders (no blank page, no console-blocking error)
2. Video plays with sound on a real account, in normal and fullscreen mode
3. Chat sends and receives a message
4. Sign-in persists after force-stop and after reboot
5. Home/Recents quit the app; back exits fullscreen before navigating history
6. Offline error appears and retry recovers
7. "Delete browsing data" signs the user out
8. Update check finds a newer published release and the link opens GitHub
9. Lint, unit tests and instrumentation tests pass
10. Release APK verifies and its SHA-256 matches the published checksum
