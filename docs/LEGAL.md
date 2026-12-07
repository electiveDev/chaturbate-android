# Legal notes

Not legal advice. This is a summary of what was checked while building the app, written for maintainers who plan to publish it. Consult a lawyer for your jurisdiction before a public release.

## Unofficial status and trademarks

- The app is an independent third-party client. It is **not affiliated with, endorsed by, authorized by, or connected to** Chaturbate or its operator. This is stated in the README, in the app's first-run notice, in the About dialog and in the app lock screen's surrounding text.
- The name "Chaturbate" is used descriptively (nominative use) to say which website the app opens. All trademarks remain with their owners.
- The app ships its own independently generated logo (`assets/logo.png`, see `assets/LOGO-LICENSE.md`) and contains no official logo, wordmark, screenshot or promotional material of the site.
- Do not rename the project or app in a way that implies official status, and do not use the site's branding in store listings.
- User-facing text refers to the site by name only and avoids unnecessary links and domain strings; technically required URLs, the navigation allowlist and the security checks stay in the source code and are documented where needed.
- None of this guarantees protection against DMCA notices or trademark claims. It lowers the obvious risks (no copied artwork, no implied endorsement) and nothing more; a lawyer still has to assess a public release.

## Website terms of service

Reviewed on 2026-12-06 (`https://chaturbate.com/terms/`). Relevant points, quoted or paraphrased:

- Access is granted as a "limited, non-exclusive, revocable license to access and use the Platform for your own personal enjoyment."
- Automated collection is prohibited: users "may not use any automated means to scrape, download or otherwise collect any data or content from the Platform including, without limitation, robots/bots, crawlers, or data mining tools."
- Content may not be downloaded, reproduced, sold, rented, performed or linked except as expressly permitted by the rights holder or the platform rules.

Implications for this app:

- It is a **user agent**, comparable to a mobile browser: it renders pages for a signed-in human and does not crawl, scrape, download, extract or republish content. It does not call private APIs or reuse site assets.
- It must never add automation (bulk actions, bots, data extraction), and pull requests that do are out of scope.
- The app does not circumvent authentication, age verification, geo-restrictions, paywalls or DRM.
- The project's own MIT licence covers the app code only, not the site, its content or its marks.

A WebView client still is not a browser the site officially supports; site operators can change terms or technical measures at any time. Public distribution may therefore carry trademark or contractual risk that only the maintainer can accept.

## Age verification and adult content

- The site requires users to confirm they are of legal age; in some regions (for example Germany at the time of writing) it requires third-party age verification.
- The app shows its own one-time notice and then hands the flow to the site. It does not attempt to detect, bypass or weaken age verification, and it must not.
- Distribution must not target minors. Recommended: state the 18+ requirement prominently in the README and in the release notes.

## Distribution channels

- Google Play's policy prohibits apps whose primary purpose is adult sexual content. Sideloading via GitHub Releases is the realistic channel; Play distribution of this app is not planned.
- F-Droid and similar catalogues apply their own content policies; check before submitting.
- GitHub's acceptable-use policies apply to the repository and release assets. Do not attach site content, performer images or screenshots containing explicit material to issues, releases or the repository.

## Privacy and data protection

- The app collects nothing itself. There is no analytics, no crash reporting, no advertising SDK and no backend.
- Session cookies and local storage stay in the app-private WebView profile. Backups are disabled so they cannot be extracted via ADB backup.
- The only self-initiated network request is an optional update check to `api.github.com`; it sends no user data beyond a normal HTTPS request.
- The website's own privacy policy governs data the site collects after the page loads. The app cannot change that; users should read it.

## No circumvention

This project explicitly does not implement or accept:

- age-verification, login, paywall or geo-restriction bypass
- ad-blocking that alters the site's business model
- DRM circumvention
- scraping, automation, bots or private API use
- injected userscripts or modified responses

## Release checklist (legal)

- [ ] README and in-app notice state the unofficial status and 18+ requirement
- [ ] No official logos or site assets in the repository or APK
- [ ] No telemetry or new permissions
- [ ] Terms of service re-read before a public release; changes noted in the changelog
- [ ] Distribution channel's content policy checked
- [ ] Maintainer accepts trademark/contractual risk in writing
