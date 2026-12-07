# Release process

## Versioning

Semantic Versioning. `versionName` in `app/build.gradle.kts` is the source of truth; the tag is `v` + `versionName`.

| Change | Version |
|---|---|
| Bug fixes, site compatibility | patch |
| New features, no breaking behaviour | minor |
| Removal of supported Android versions, data format changes | major |

Pre-release suffixes (`-alpha`, `-beta`, `-rc.1`) mark pre-1.0 builds. The updater only offers pre-releases to builds that are themselves pre-releases.

## Signed release

1. Ensure `keystore.properties` points at the maintainer keystore (see [BUILD.md](BUILD.md)).
2. Update `CHANGELOG.md` and bump `versionCode` + `versionName`.
3. `./gradlew clean assembleRelease`
4. Verify:

   ```bash
   apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   sha256sum app/build/outputs/apk/release/app-release.apk
   ```

5. Install on a physical device and walk the regression checklist in [TESTING.md](TESTING.md).

## Tagging

```bash
git tag -a v0.1.0-alpha -m "0.1.0-alpha"
git push origin v0.1.0-alpha
```

The `release` workflow:

1. checks that the tag equals `v` + `versionName`,
2. requires all four signing secrets and decodes the keystore into `$RUNNER_TEMP` with restrictive permissions,
3. builds the APK with R8,
4. verifies the signing certificate SHA-256 fingerprint, application ID, `versionName`, `versionCode` and that the APK is not debuggable,
5. writes `<apk>.sha256` and verifies it immediately with `sha256sum -c`,
6. creates a GitHub release with both files attached,
7. always removes `keystore.properties` and the temporary keystore, including when the build or release step fails.

All third-party actions are pinned to full commit SHAs with a version comment. Checkout steps use `persist-credentials: false`; the release job receives only `contents: write`, the other workflows only the permissions they need.

It fails closed if a signing secret is missing, if the tag and version differ, or if the certificate does not match the expected release identity. Never publish an unsigned or debug-signed APK as a release.

Expected release identity:

| Property | Value |
|---|---|
| Application ID | `io.github.electivedev.chaturbateandroid` |
| Signing certificate SHA-256 | `cf5b1a0e4fa5d930c3760791f61b2526376e8043fea6835e3d04119438cbb67f` |

The certificate is public information, not a secret. Changing it requires an explicit signing-identity migration; the workflow must not be weakened to accept a different certificate.

## Repository protection (deferred)

The repository remains private. No repository-level protection settings, environments or signing secrets were changed as part of the workflow hardening. Enable the following before the repository becomes public or before the first published release.

| Setting | Recommendation | Availability |
|---|---|---|
| Actions policy | Restrict allowed actions to GitHub-owned and verified actions; require full-SHA pinning. | Repository/organization setting; availability can depend on policy or plan; verify. |
| Default workflow token | Keep the default `GITHUB_TOKEN` permissions read-only. | Already configured. |
| Branch protection / ruleset for `main` | Require pull requests, passing CI and no force pushes. | Private repositories on the free plan do not expose branch protection through the API; use a public repository or a paid plan. |
| Tag ruleset for `v*` | Restrict tag creation and updates to maintainers. | Plan-dependent, similar to branch protection; verify in repository settings. |
| Protected `release` environment | Require reviewers and restrict deployment to `v*` tags; scope signing secrets to that environment. | Protected environments with required reviewers may require a paid plan for private repositories; verify before relying on it. |
| Secret scanning and push protection | Enable for the repository. | Free for public repositories; private repositories require GitHub Secret Protection. |
| Code scanning / CodeQL | Keep the existing workflow; it activates when the repository is public. | Free for public repositories; private repositories require GitHub Code Security. |
| Dependency review | Enable the existing pull-request check. | Free for public repositories; private repositories require GitHub Advanced Security. |
| Dependabot alerts and security updates | Enable alerts and automated security updates. | Available for this repository; no workflow changes required. |
| Signing secrets | Configure the four secrets below only after explicit authorization; scope them to the protected release environment. | Do not upload them while the repository is private and unprotected. |

None of these settings replace the workflow checks: signing material is still handled only inside the ephemeral runner, and the release fails closed on an unexpected certificate or APK identity.

## Secrets

| Secret | Purpose |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | base64 of the release keystore |
| `SIGNING_STORE_PASSWORD` | keystore password |
| `SIGNING_KEY_ALIAS` | key alias |
| `SIGNING_KEY_PASSWORD` | key password |

Rotate by generating a new key only if you accept that installed users must uninstall/reinstall. Android does not allow key rotation for sideloaded apps without changing the application id.

## Public release gate

The repository stays private until the maintainer explicitly approves a public release, the physical-device checklist passes, and the legal notes in [LEGAL.md](LEGAL.md) have been reviewed. Flipping visibility is a manual, deliberate action; no workflow does it.
