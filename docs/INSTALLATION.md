# Installing CB View

CB View is distributed as a signed APK on the
[Releases page](https://github.com/electiveDev/chaturbate-android/releases). Every
release ships two files:

- `chaturbate-android-<version>-universal.apk` — the app
- `chaturbate-android-<version>-universal.apk.sha256` — the checksum for that exact file

The file names come from the repository name; the app itself is called CB View.

## Requirements

- Android 9 (API 28) or newer
- A current Android System WebView; the version in use is shown in the app's Settings
- A few megabytes of free space

## 1. Download both files

Put the APK and the `.sha256` file in the same folder. Do not rename the APK: the
checksum file refers to it by name.

## 2. Check the checksum

On Linux:

```bash
sha256sum -c chaturbate-android-<version>-universal.apk.sha256
```

On macOS:

```bash
shasum -a 256 -c chaturbate-android-<version>-universal.apk.sha256
```

On Windows PowerShell:

```powershell
$expected = (Get-Content .\chaturbate-android-<version>-universal.apk.sha256).Split()[0]
(Get-FileHash .\chaturbate-android-<version>-universal.apk -Algorithm SHA256).Hash -eq $expected
```

A result of `OK` or `True` means the file is intact and matches the published release.
If it does not match, download the APK again and do not install it.

## 3. Install on the phone

Copy the APK to the phone, tap it in the file manager and allow installs from that
source when Android asks. Android may warn that the app comes from outside Google
Play; that is expected, because CB View is not distributed there.

## 4. Install over USB (optional)

With the phone connected and USB debugging enabled:

```bash
adb install -r chaturbate-android-<version>-universal.apk
```

## Updates

New releases install over the old version and keep your settings and session, as long
as the signing key stays the same. The app can check for updates in Settings, but the
download and installation happen in your browser and Android's package installer.

## Troubleshooting

- **"App not installed"** — an older build signed with a different key is probably still
  installed. Uninstalling it deletes the app's settings and session.
- **Install blocked** — allow installs from the file manager or browser you used, then
  try again.
- **Page will not load** — update Android System WebView in the Play Store and check
  that the phone has a working connection.

Removing the app, or clearing its storage in Android settings, deletes the PIN, the
settings and the signed-in session. What the app can and cannot delete from the web
engine is listed in [LIMITATIONS.md](LIMITATIONS.md).
