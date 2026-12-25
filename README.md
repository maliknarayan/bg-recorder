# bg-recorder

Minimal Android app that records video from the back camera in a foreground service, in fixed segments, to local storage only.

Built for personal use on a single device. Not on any app store.

## What it does

- Records 10-minute HD segments back to back until stopped.
- Files land in the app's private external directory: `Android/data/com.bgrecorder.app/files/Movies/Recordings/`.
- Persistent notification while recording, with a Stop action.
- Biometric / device-credential prompt on app launch, when the device has one configured.
- `FLAG_SECURE` on the activity — blocks screenshots and hides content from the recents thumbnail.

## Privacy posture

- **No `INTERNET` permission.** The app has no network path; recordings cannot leave the device through it.
- `allowBackup="false"` — recordings are excluded from cloud and adb backups.
- Storage is app-scoped, so uninstalling the app deletes every recording with it. There is no export to the gallery.

Recording people without their knowledge is regulated differently in each jurisdiction. That is on the operator, not the code.

## Requirements

- Android 8.0 (API 26) or newer.
- Camera and microphone permission; notification permission on Android 13+.

## Building the APK

The whole build runs in GitHub Actions. Nothing needs to be installed locally — no Android Studio, no JDK, no SDK.

### One-time: create the signing key

The release APK is signed with a key that must stay stable. Lose it and you can no longer update an installed copy — you would have to uninstall and lose the recordings on the device.

1. Actions tab → **Generate keystore** → *Run workflow*.
2. When it finishes, download the `keystore-bundle` artifact.
3. Settings → Secrets and variables → Actions → *New repository secret*, four times, using the file contents:

   | Secret | File in the artifact |
   |---|---|
   | `KEYSTORE_BASE64` | `KEYSTORE_BASE64.txt` |
   | `KEYSTORE_PASSWORD` | `KEYSTORE_PASSWORD.txt` |
   | `KEY_PASSWORD` | `KEY_PASSWORD.txt` |
   | `KEY_ALIAS` | `KEY_ALIAS.txt` |

4. Save `release.jks` and the passwords somewhere durable and private — a password manager, not this repo.
5. Delete the `keystore-bundle` artifact from the run page. It expires on its own after a day, but delete it anyway.

### Every build

Push to `main`, or Actions → **Build APK** → *Run workflow*.

The run fails loudly if the secrets are missing, verifies the signature after building, and uploads `app-release.apk` as an artifact. Download it, copy it to the phone, allow "install unknown apps" for whichever file manager opens it, tap to install.

## Known gaps

These are real and unfixed — the app works, but it has not been hardened or run on a device.

- `RecorderService` returns `START_STICKY`. If Android kills the service, it restarts in the background and `startForeground()` with a camera type throws `ForegroundServiceStartNotAllowedException` on Android 12+. Likely crash loop under memory pressure.
- No storage cap and no retention policy. HD video runs roughly 0.5–1 GB per hour and will fill the device until writes fail silently.
- Segment rollover unbinds and rebinds the camera, so roughly half a second is lost at each 10-minute boundary. Recording is segmented, not continuous.
- No wakelock. Behaviour with the screen off over long periods is untested.
- `isMinifyEnabled = false` — no shrinking or obfuscation, since there are no ProGuard rules and CameraX would need keep rules.
- Default launcher icon.
