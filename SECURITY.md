# Security policy

## Supported versions

| Version | Supported |
|---|---|
| 0.1.x - 0.2.x (alpha) | Security fixes only, best effort |
| 0.3.x (alpha) | Yes |
| 1.0.x and later | Yes |

Only the latest release of each supported line receives fixes.

## Reporting a vulnerability

**Do not open a public issue for security problems.**

Use GitHub's private vulnerability reporting for this repository:
*Security → Report a vulnerability* (or the *Report a vulnerability* button under the Security tab).

Private vulnerability reporting requires the repository to be public or to have GitHub
Advanced Security. While the repository is still private during staging, contact the
maintainer through their GitHub profile instead of opening a public issue. Never post
exploit details publicly.

Please include the affected version, Android version, reproduction steps and impact. You can expect an initial response within seven days. Confirmed issues are fixed in a private branch, released with an advisory, and credited unless you prefer otherwise.

There is no bug bounty.

## Scope

In scope:

- The app's own code: navigation policy, intent handling, data deletion, update check, session handling, exported components
- Reading local files, escaping the WebView sandbox, or injecting JavaScript from page content
- Leaks of browsing data or settings beyond the app sandbox
- Denial of service through crafted page content

Out of scope:

- Vulnerabilities in Android WebView/Chromium itself — report those to Google or the Chromium project
- Vulnerabilities in the website or its third-party services
- Age verification, geo-restriction or paywall bypass (the app deliberately does none of these)
- Missing hardening that cannot be exploited, or issues requiring a rooted/compromised device
- Social engineering

## Hardening in place

- No `addJavascriptInterface`, no injected scripts, no response modification
- Main-frame navigation restricted to the site's domain and its subdomains (`web/SitePolicy.kt`); other hosts leave the app via a validated `https` intent; `intent:`, `file:`, `content:`, `data:` and similar schemes are refused
- TLS errors cancel the request; no custom `TrustManager`, no cleartext traffic, no user-CA trust
- `allowFileAccess`, `allowContentAccess` and geolocation disabled; mixed content blocked
- Safe Browsing errors return to safety
- No backups (`allowBackup=false`), so the session store cannot be extracted through ADB backup
- Release builds are minified/shrunk; the update check accepts only GitHub release URLs for navigation
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`; `CAMERA`/`RECORD_AUDIO` are runtime-only and only requested when the page asks to capture

## App lock

- The PIN is never stored: the app keeps a PBKDF2-HMAC-SHA256 verifier (120,000 iterations, 256-bit, random 16-byte salt) and encrypts that verifier with an AES-256-GCM key that never leaves the Android Keystore.
- PINs are compared in constant time and never logged; the numeric keypad is drawn in-app, so no third-party keyboard receives the digits.
- Failed attempts are counted persistently: after four free attempts the wait grows from 30 seconds to 15 minutes and survives restarts.
- Biometric unlock uses a keystore key that requires a fresh `BIOMETRIC_STRONG` authentication and is invalidated when biometric data changes; a changed enrolment forces the PIN and a new setup instead of silently unlocking.
- The keystore key uses randomised AES-GCM encryption, so the IV always comes from the keystore and is never reused across enrolments; the app stores only the IV and the sealed random token, never the plaintext.
- Diagnostics for the biometric flow exist in debug builds only and log stage names, exception classes and `BiometricPrompt` error codes; no PIN, token, IV or ciphertext is written to logcat, and release builds log nothing.
- Enabling, changing or disabling the lock always requires the current PIN.
- Recovery is deliberate and destructive: the only way past a forgotten PIN is deleting all app data, settings and the browse session.
- While locked, the page is covered by an opaque surface, its media is paused and its timers are paused. No site content is composed at all before the first unlock of a process.
- With the lock enabled the recent-apps snapshot is suppressed (Android 13+ switch, `FLAG_SECURE` below that).

## Known security-relevant limitations

- WebView profile data (service workers, IndexedDB) has no public delete API before Android 14; the app offers a shortcut to system app-storage settings
- Session cookies are as safe as the device lock; a compromised or rooted device can read app data
- The embedded site is outside this project's control and can change at any time
