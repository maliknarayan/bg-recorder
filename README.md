# bg-recorder

Minimal Android app that records video from the back camera in a foreground service, in fixed segments, to local storage only.

Built for personal use on a single device. Not on any app store.

## What it does

- Records 10-minute HD segments back to back until stopped.
- Live elapsed timer and segment count on the main screen, and in the notification.
- Recordings screen: every clip with date, duration and size; tap to play in-app, long-press to delete.
- Files land in the app's private external directory: `Android/data/com.bgrecorder.app/files/Movies/Recordings/`.
- Stops itself when free space drops below 400 MB, rather than writing a segment it cannot finish.
- Persistent notification while recording, with a Stop action and a running clock.
- Biometric / device-credential prompt whenever the app is locked, when the device has one configured. The app re-locks every time the task leaves the foreground, and the unlocked flag lives in memory only, so process death re-locks it. The recordings list and player refuse to render while locked and bounce back to the prompt.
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

These are real and unfixed. Nothing here has been run on a device.

- No wakelock. Behaviour with the screen off over long periods is untested.
- No retention policy. HD video runs roughly 0.5–1 GB per hour; the app stops at 400 MB free, but old clips are never deleted for you.
- Recording is still segmented. Rollover reuses the bound camera so the gap is small, but it is not one continuous file.
- No export to the gallery. Clips play inside the app only, and uninstalling deletes them.
- A clip whose duration reads `00:00:00` is marked "Incomplete" in the list — the segment was cut off before its mp4 trailer was written (battery pull, force stop). It cannot be recovered.
- `isMinifyEnabled = false` — no shrinking or obfuscation, since there are no ProGuard rules and CameraX would need keep rules.
- Playback controls use the platform `MediaController` over a `FLAG_SECURE` window. Untested on a device.
