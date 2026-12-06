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
2. decodes the keystore from repository secrets,
3. builds the APK with R8,
4. verifies the signature with `apksigner`,
5. writes `<apk>.sha256`,
6. creates a GitHub release with both files attached.

It fails closed if a signing secret is missing — never publish an unsigned or debug-signed APK as a release.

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
