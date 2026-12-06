## What changed

<!-- One paragraph. Link the issue if there is one. -->

## Why

<!-- The problem this solves, and the trade-off you chose. -->

## How it was verified

<!-- Commands run, device/emulator used, tests added. "Not verified" is an acceptable answer. -->

- [ ] `./gradlew :app:testDebugUnitTest :app:lintDebug assembleDebug` passes
- [ ] Instrumentation tests pass (if the change touches the WebView or UI)
- [ ] New logic has a unit test; site-dependent behaviour is documented as manual

## Checklist

- [ ] No new permissions, telemetry, analytics or JavaScript bridges
- [ ] No scraping, automation, ad-blocking or bypass of age/geo/paywall restrictions
- [ ] User-visible strings are in `strings.xml`
- [ ] `CHANGELOG.md` updated for user-visible changes
- [ ] Documentation updated (`docs/`, `README.md`) where behaviour changed
- [ ] No credentials, keystores, development-only settings or personal data in the diff

## Screenshots / recordings

<!-- UI changes only. Do not attach explicit content. -->
