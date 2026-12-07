# Building

## Prerequisites

- JDK 17+ (CI uses Temurin 21)
- Android SDK with **platform 37.1** (Android 17 minor release) and build-tools 36
- Android Studio (current stable) or the command line
- Gradle is not required: the wrapper pins Gradle 9.6.1

Android 17 is API level 37. Compose 1.13 requires compiling against 37.1, which is why the build sets `compileSdk = 37` plus `compileSdkMinor = 1`. AGP downloads the platform automatically if the SDK licences are accepted.

## First build

```bash
git clone https://github.com/electiveDev/chaturbate-android.git
cd chaturbate-android
echo "sdk.dir=$ANDROID_HOME" > local.properties   # or use ANDROID_HOME
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties`, keystores and `keystore.properties` are ignored by Git.

## Tests and checks

```bash
./gradlew :app:testDebugUnitTest        # 54 JVM tests
./gradlew :app:lintDebug                # Android Lint (fails on errors)
./gradlew :app:connectedDebugAndroidTest # 20 instrumentation tests, needs a device
```

Instrumentation tests need a device or emulator with API 28+; they run against local fixtures and do not touch the network. The app-lock tests exercise the real Android Keystore, so they only run on a device.

## Release signing

Signing material never enters the repository:

1. Create a keystore outside the project:

   ```bash
   keytool -genkeypair -v -keystore ~/keys/chaturbate-android.jks \
     -alias chaturbate-android -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Create `keystore.properties` in the project root (git-ignored):

   ```properties
   storeFile=/absolute/path/to/chaturbate-android.jks
   storePassword=…
   keyAlias=chaturbate-android
   keyPassword=…
   ```

3. `./gradlew assembleRelease` produces `app/build/outputs/apk/release/app-release.apk`.

Without `keystore.properties` the release variant builds unsigned; CI treats that as an error.

Back up the keystore and passwords offline. Losing them means you cannot ship updates for an installed app.

## CI secrets

Repository *Settings → Secrets and variables → Actions*:

| Secret | Content |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | `base64 -w0 release.jks` |
| `SIGNING_STORE_PASSWORD` | keystore password |
| `SIGNING_KEY_ALIAS` | key alias |
| `SIGNING_KEY_PASSWORD` | key password |

The release workflow writes a temporary `keystore.properties`, verifies the tag against `versionName`, builds, checks the signature, publishes SHA-256 checksums and attaches the APK to the GitHub release.

## Code scanning and dependency review

The CodeQL and dependency-review workflows only run when the repository is public or when
GitHub Advanced Security is available. On a private repository without GHAS, GitHub refuses
code scanning uploads, so both jobs are guarded by the repository visibility and activate
automatically after the repository is made public. Dependabot works in both cases.

## Versioning

`versionCode` and `versionName` live in `app/build.gradle.kts`. Tags are `v` + `versionName` (for example `v0.1.0-alpha`). The release workflow fails if they differ.

## Troubleshooting

- **`compileSdk 37.1` missing** — run `sdkmanager "platforms;android-37.1"` or let AGP download it.
- **`validateSigningRelease` fails with an invalid path** — use forward slashes in `keystore.properties`.
- **Instrumentation tests find no asset** — fixtures live in `app/src/debug/assets`, which is debug-only; release APKs must not contain them.
- **Lint fails on a new dependency** — fix the finding rather than raising `abortOnError`.
