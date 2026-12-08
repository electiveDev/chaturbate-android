# Testing

## Environment used for 0.4.0-alpha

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
:app:testDebugUnitTest          124 tests, 0 failures
:app:lintRelease                BUILD SUCCESSFUL (0 errors, 16 warnings)
:app:assembleRelease            BUILD SUCCESSFUL (R8 + resource shrinking)
:app:connectedDebugAndroidTest  29 tests, 0 failures
```

### 0.4.1-alpha validation

```text
:app:testDebugUnitTest          151 tests, 0 failures
:app:lintDebug                  16 warnings, 0 errors (unchanged baseline)
:app:assembleRelease            BUILD SUCCESSFUL, signed universal APK
:app:connectedDebugAndroidTest  31 tests, 30 passed, 1 flake (passed on rerun)
```

Device regression on the Pixel 10a API 37 emulator with the debug build:

- forgotten-PIN recovery, both branches: device credential (cancel, wrong PIN,
  correct PIN) and typed `DELETE`; cancel and failure left the PIN verifier, the
  settings and the cookies untouched, the correct credential wiped them and ended
  the process;
- settings-screen wipe: cookies deleted, start page reloaded, JavaScript timers
  firing again and script-driven navigation allowed afterwards;
- renderer crash: the WebView was recreated and reloaded through the validated-URL
  path, with a new renderer process and no crash;
- lockout: monotonic countdown, persistence across restarts and immunity to
  wall-clock changes re-verified;
- no `FATAL EXCEPTION` or `ANR` for the app or WebView in logcat; rotation kept the
  process and the page intact; Home still ends the process by design.

**Non-reproducible instrumentation failure.** On the first run after boot,
`WebEngineCapabilitiesTest.reportsMediaAndWebRtcCapabilities` failed once with
"WebView did not answer" (a 10 s timeout waiting for the capability probe). The
same class passed immediately when rerun against the unchanged build, and the
failure did not recur, so it is recorded as an environment flake of the
first-shot WebView start-up, not as a product defect. It is not suppressed: the
test still fails the suite if the WebView does not answer.

New in 0.4.0-alpha: regression tests for the fail-closed URL policy (backslashes,
userinfo, IDN, malformed authorities), the monotonic PIN lockout across restarts and
reboots, permission consent while locked, the three permission dialog titles, the
updater's cancellation, cool-down, release-URL and HTTP-error handling, and the
packaged license assets.

Added after the Sunfire review of 2026-12-08: the lockout clock ignores the wall clock
entirely and, when the boot identity is unknown, restarts the bounded wait on a
process-local monotonic anchor (`LockoutClockTest`: unknown boot with and without a
process anchor, elapsed going backwards, bounded result, reboot, re-anchor), and the
recovery gate (`RecoveryPolicyTest`: device credential required on secure devices,
exact `DELETE` confirmation otherwise, everything else cancels). The instrumentation
suite covers the same lockout cases through `AppLockStore` across process restarts,
including the unknown-boot path.

Also covered: the browsing-data wipe decision and fail-closed confirmation rule
(`BrowserDataWipeTest`: WebKit vs framework path selection, WebKit/cookie callback
timeouts, thrown exceptions, and the `removeAllCookies` `false`-means-none-removed
semantics). The recovery prompt uses `DEVICE_CREDENTIAL` only on API 30+ with no
custom negative button, because `PromptInfo.Builder.build()` rejects that combination.

Added with the hardening pass of 2026-12-08: the navigation gate that refuses every
frame while a wipe runs (`WipeQuiescenceTest`), the remembered-URL validation used
when a WebView is recreated after a renderer crash (`SitePolicyTest`: allowed URL,
cleartext upgrade, off-site host, blocked schemes, malformed authority, default
fallback), the migrated wall-clock lockout anchor failing closed on every boot
identity (`LockoutClockTest`), and the persisted legacy migration surviving a
process restart with the correct PIN still refused (`AppLockStoreTest`). The
quiescence itself cannot be asserted in a JVM test: it needs a live WebView, and
requests already in flight cannot be cancelled through public APIs
(docs/LIMITATIONS.md).

Instrumentation tests:

| Test | What it proves |
|---|---|
| `WebEngineCapabilitiesTest` | MediaSource, H.264/AAC via MSE, native HLS `canPlayType`, WebRTC, `getUserMedia` on a secure origin, WebSocket, WebGL, IndexedDB, DOM storage |
| `MediaPlaybackFixtureTest` | A local H.264/AAC clip actually decodes and plays: `currentTime` advances, `videoWidth` 320, decoded audio bytes > 0, no media error |
| `SessionPersistenceFixtureTest` | Cookie and `localStorage` values survive destroying and recreating the WebView |
| `AppLockStoreTest` | Real Keystore round trip: PIN stored hashed and verifies, wrong PIN rejected, 4-8 digits, PIN never appears in plaintext, mode/interval/failure counters survive a new instance |
| `LockControllerTest` | Cold start locks, unlock allows content, "immediately" locks on background, a 30 s interval locks only after the wait, rotation keeps the lock, disabling clears it |
| `LockMediaPauseTest` | A playing H.264 fixture is paused by the exact script the app runs when it locks |
| `BiometricKeyStoreTest` | The lock's keystore key contract: the keystore supplies a fresh 12-byte IV per encryption, a caller-provided IV is rejected with `InvalidAlgorithmParameterException`, a decrypt cipher initialises with the stored IV, and using the key without a fresh authentication fails |
| `PermissionDialogStringsTest` | The exact permission titles: "Allow camera?", "Allow microphone?", "Allow camera and microphone?" |

Unit tests additionally cover `BiometricDiagnostics` (single-line, length-capped,
secret-free exception descriptions and `BiometricPrompt` error-code names) next to
the existing URL policy, error mapping, version parsing, PIN policy and locking
tests.

Fixtures are served through `WebViewAssetLoader` under `https://appassets.androidplatform.net/`; the test clip lives in `app/src/debug/assets` and is excluded from release builds. No test contacts the live site.

## What is verified, and what still needs a phone

Moved here from the README so the user-facing page stays readable. The detailed
tables follow below.

**Verified on an Android 17 emulator (Pixel 10a profile, WebView 145):**

- Install, first-run disclaimer, launch (cold start ~0.7 s in the emulator)
- Site loads and renders; Cloudflare challenge passes; title and history update
- Native HTML5 video fullscreen and rotation without reload
- App lock: PIN creation and confirmation, wrong-PIN feedback, rate limiting with a growing delay, change and removal, automatic locking after 30 s, cold start, rotation, background return and the forgotten-PIN reset
- Recent-apps thumbnail hidden while the lock is enabled
- Offline detection and the classified error screen, then recovery via retry
- Deleting browsing data (cookies/session gone, site asks for age confirmation again)
- Dark and light theme, edge-to-edge insets
- Engine capabilities: MediaSource, H.264/AAC via MSE, native HLS `canPlayType`, WebRTC, WebSocket, WebGL, IndexedDB, DOM storage
- Real H.264/AAC decode from a local fixture, including decoded audio frames
- Cookie and `localStorage` persistence across WebView recreation
- Release APK installs, runs in its production configuration, and is `apksigner`-verified

**Requires manual verification on a physical device (account or hardware dependent):**

- Sign-in with a real account and session persistence across app restarts
- Biometric unlock with an enrolled fingerprint or face (the emulator has none)
- Live video playback being paused and resumed by the lock
- Age verification (performed by the user; the app does not bypass it)
- Live stream playback with sound, chat send/receive, broadcaster/camera flow
- Predictive-back animation on gestural navigation
- Battery and thermal behaviour under sustained playback
- Update check against a real published release

Biometric unlock and the update check against a published release have since been
exercised separately on a physical Pixel 10a and in an end-to-end update run; the
other items on the list are still open.

## Manual checks performed on the emulator

| Check | Result |
|---|---|
| First-run disclaimer, accept, Exit button | Pass |
| Site loads, Cloudflare challenge resolves, page renders | Pass |
| Title and back availability update | Pass |
| Rotate portrait → landscape → portrait, page preserved | Pass |
| Video fullscreen via `WebChromeClient` still present (code path unchanged) | Pass (unit-visible) |
| Overflow menu without a fullscreen entry | Pass |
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
| App lock: create PIN (4 digits), confirm, wrong PIN, unlock, change PIN, disable | Pass |
| Rate limiting: 5 wrong PINs → 30 s countdown, pad disabled, clears afterwards | Pass |
| Auto-lock: 30 s interval → still open after 8 s in the background, locked after 35 s | Pass |
| Cold start with lock enabled → lock screen before any site content; disabled → straight to the site | Pass |
| Rotation while locked → still locked, compact landscape layout keeps the whole keypad visible | Pass |
| Returning from another app with "immediately" → locked | Pass |
| Recent-apps card shows a blank thumbnail while the lock is enabled | Pass |
| Forgotten-PIN reset deletes the lock, settings and session, then ends the process | Pass |
| Biometrics with no enrolment → option disabled with an explanation, PIN still works | Pass |
| Biometrics with an enrolled emulator fingerprint: create PIN → confirm → prompt → `adb emu finger touch 1` → mode switches to "Biometrics with PIN fallback" | Pass |
| Lock now → prompt starts by itself → simulated finger → app unlocks (`authenticate:ok`) | Pass |
| Home and return, and a fresh process, both show the lock before any site content and start the prompt again | Pass |
| "Use PIN" on the prompt (`ERROR_NEGATIVE_BUTTON`) → PIN pad → correct PIN unlocks | Pass |

The site's own age-verification dialog appeared during testing. It is **not an app bug** and was not bypassed.

## Debug diagnostics for the biometric flow

Debug builds log one line per stage under the `BiometricDiag` tag, which is what
identified the 0.3.0-alpha failure as
`enroll:keystore-failed | InvalidAlgorithmParameterException: Caller-provided IV not permitted`:

```bash
adb logcat -s BiometricDiag:D
```

Typical successful run: `status:canAuthenticate | result=0`, `enroll:prompting`,
`prompt:started`, `enroll:sealed | ivBytes=12`, later `authenticate:prompting`,
`prompt:started`, `authenticate:ok`. Release builds contain no diagnostics and log
nothing; the stage and detail also appear in the error message in debug builds only.

## Measurements

| Metric | Emulator result | Interpretation |
|---|---|---|
| Cold start (`am start -W`, release) | 509 ms warm / 689 ms cold | Emulator CPU; a modern phone should be comparable or faster |
| Release APK size | 3,173,109 bytes (~3.0 MB) | No bundled engine, no native libraries; ~180 KB of it is the artwork and ~700 KB the biometric prompt library |
| App process PSS (release, page loaded) | ~87 MB | Excludes the WebView renderer |
| WebView renderer PSS | ~186 MB | Chromium content process, mostly shared library pages |
| Crashes during the test session | 0 | |

Battery and thermal behaviour were **not measured**; emulator battery statistics are synthetic. Measure on a phone with `dumpsys batterystats` over a 30-minute playback session.

## Reproducing

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

For a manual pass: install the release APK, accept the disclaimer, load the site, then walk the table above. Rotate, play a stream in fullscreen, press Home, toggle airplane mode, clear data, switch the system theme and configure the app lock.

## Regression checklist for future releases

1. Site loads and the first screen renders (no blank page, no console-blocking error)
2. Video plays with sound on a real account, in normal and fullscreen mode
2a. App lock: biometrics with an enrolled finger/face, and no playback continues behind the lock
3. Chat sends and receives a message
4. Sign-in persists after force-stop and after reboot
5. Home/Recents quit the app; back exits video fullscreen before navigating history
6. Offline error appears and retry recovers
7. "Delete browsing data" signs the user out
8. Update check finds a newer published release and the link opens GitHub
9. Lint, unit tests and instrumentation tests pass
10. Release APK verifies and its SHA-256 matches the published checksum
