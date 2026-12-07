# Contributing

Thanks for helping. This project stays small on purpose: a single-site, hardened browser shell with no automation and no backend.

## Getting set up

1. JDK 17 or newer (21 is used in CI)
2. Android SDK with platform 37.1 and build-tools 36
3. `./gradlew assembleDebug` and install `app/build/outputs/apk/debug/app-debug.apk`

Details: [docs/BUILD.md](docs/BUILD.md).

## Before you open a pull request

- `./gradlew :app:testDebugUnitTest :app:lintDebug assembleDebug` passes locally
- Instrumentation tests pass on a device/emulator: `./gradlew :app:connectedDebugAndroidTest`
- New behaviour is covered by a unit test or an instrumentation test (fixtures preferred over live-site tests)
- No new dependency without a short justification in the pull request
- No new permissions; if you believe one is needed, explain the threat model first

## Project scope

Accepted:

- Fixes for site compatibility in the WebView shell (audio focus, fullscreen edge cases, insets)
- Accessibility, localisation, theme and layout improvements
- Reliability: renderer recovery, lifecycle, error classification
- Security hardening and documentation

Not accepted:

- Scraping, crawling, API reverse engineering, bots or automation of the site
- Ad-blocking, paywall/age-verification/geo-restriction bypass, DRM circumvention
- Injecting userscripts or rewriting responses
- Telemetry, analytics, crash reporting SDKs or advertising
- Bundling the site's assets, logos or trademarks
- Anything that violates the site's terms or applicable law

## Licensing of contributions

The project is MIT licensed (see `LICENSE`). By submitting a pull request, patch or
other contribution, you agree that it is licensed under the MIT License on the same
terms as the project (inbound = outbound). You keep the copyright in your contribution;
no copyright assignment, CLA or DCO sign-off is required.

## Code style

- Kotlin, 4-space indentation, official Kotlin style, trailing commas where already used
- Compose for UI; no XML layouts
- Keep logic out of composables where it can be tested: pure functions in `web/` and `update/`
- User-visible strings in `res/values/strings.xml`; no hardcoded English in Kotlin
- Comments explain behaviour and constraints, not history

## Commit messages

Conventional Commits, imperative mood, one logical change per commit:

```
feat(web): recover from a crashed renderer
fix(ui): keep the toolbar out of the navigation bar inset
docs: document the WebView decision
```

## Pull requests

Use the template. Describe what changed, how you verified it, and what remains untested. Screenshots or screen recordings help for UI changes. Maintainers may ask for a narrower diff; small, focused changes are merged faster.

## Security issues

Never report vulnerabilities in a public issue. See [SECURITY.md](SECURITY.md).
