# ColorOS Island

A community, source-available bridge that brings **exteraGram / AyuGram** download,
upload and incoming-message notifications to the **ColorOS 16+ Live Island**
(Fluid Cloud) and **Android 16+ Live Updates** on **ColorOS 16+ / OxygenOS 16+**.

This repository contains both parts of the project, the full Android source code,
the CI workflow, and documentation for the exact APK distributed in Releases.

| Component | Path | Version |
| --- | --- | --- |
| exteraGram / AyuGram plugin — **ColorOS Download Island** | `plugin/live_download_island.plugin` | 4.12.5 |
| Android companion app — **ColorOS Island** | `bridge/` | 1.6.1 |
| GitHub Actions workflow | `.github/workflows/build.yml` | — |

Tested on a OnePlus CPH2747 running Android 17 (OxygenOS / ColorOS 17.0.1).
Designed for **ColorOS 16+** and Android 16+.

---

## Why is a companion APK needed?

Android 16 only promotes an ongoing notification to a Live Update when the posting
app holds `POST_PROMOTED_NOTIFICATIONS` and uses the promoted-notification APIs.
Stock exteraGram and AyuGram do not request that permission in their manifests.
A `.plugin` runs inside the Telegram client and cannot add a manifest permission
to it, so the plugin alone cannot create a genuine system Live Update.

The solution is intentionally simple and transparent:

1. The plugin posts a normal notification carrying a small **Bridge Contract v1**
   payload in `Notification.extras`.
2. **ColorOS Island** listens for that notification, copies the supplied title,
   subtitle, chip, progress and actions, and posts its own ongoing notification
   with `POST_PROMOTED_NOTIFICATIONS`.
3. ColorOS 16+ promotes that notification into the Live Island / Fluid Cloud.

**ColorOS Island** uses **no root, no Shizuku, no ADB, no custom IPC and no
`INTERNET` permission**. Everything it does is built from the public Android
notification APIs.

---

## Features

### Plugin — ColorOS Download Island (`live_download_island.plugin` 4.12.5)

- Active **download and upload** progress cards in the ColorOS 16+ island with the
  Material 3 `ProgressStyle` bar and state colors (download, upload, paused, done).
- **Pause / Resume** and **Cancel** actions, including uploads where only Cancel is
  valid.
- **Incoming message** cards built from Telegram's real notification (title, text,
  avatar, chat intent and actions are preserved by the bridge).
- Filtering: minimum file size, skip `.tgs` / `.webp` / `.vtt` cache files, muted
  chats ignored, optional private-chats-only mode.
- Display controls: file name, extension in body, file count, bytes, percent,
  speed, ETA, and chip text mode (percent, speed, transferred, files).
- Configurable update interval, inactivity timeout, completion auto-hide and
  incoming timeout.
- UI and settings localized in **English, Ukrainian and Russian** (auto-detected).
- The **Usage** page is always the first row in plugin settings and includes a
  one-tap **Download APK** link to GitHub Releases.

### Companion app — ColorOS Island (`bridge/` 1.6.1)

- Kotlin + Jetpack Compose Material 3 UI with dark and light themes.
- Permission checklist for notifications, notification access, Live Updates and
  battery optimization, plus a one-tap **Test Card** and local diagnostics log.
- Forwards every contract string and action verbatim; borrows the source app's
  notification icon and launcher/avatar icon.
- Stable notification IDs per card (`packageName:island.id`) and clean
  cancellation when the source card disappears.
- Optional verbatim mirror for legacy progress notifications (off by default).
- In-app **Usage** screen with a clickable GitHub Releases APK download link and
  source link.
- Localized in English, Ukrainian and Russian.
- `minSdk 36`, `targetSdk 36`, `compileSdk 36`; built for ColorOS 16+.

---

## Requirements

- **ColorOS 16+** (or OxygenOS 16+) with Live Island / Fluid Cloud, and Android 16+
  with Live Updates support. Tested on ColorOS 17.0.1.
- exteraGram or AyuGram for the Telegram plugin.
- No root, Shizuku, ADB or Xposed module is required.

---

## Install

1. Download the latest signed
   `coloros-island-bridge-<version>.apk` and
   `live_download_island.plugin` from
   [GitHub Releases](https://github.com/RoToR003/coloros-island/releases/latest).
   Every push also uploads source-built APKs as GitHub Actions artifacts.
2. Install the APK and open **ColorOS Island** (works on ColorOS 16+). Grant the
   four status cards:
   - **Notification permission** — allows the app to post cards.
   - **Notification access** — lets the listener read Bridge Contract notifications
     from allowed apps.
   - **Live Updates / Promoted notifications** — opens the system screen where
     ColorOS Island receives permission for promoted ongoing notifications.
   - **Background work / Battery optimization** — tap **Allow in background** so the
     listener keeps working reliably.
3. Install/import `live_download_island.plugin` in your exteraGram or AyuGram plugin
   manager (or place it in the client's plugins folder) and enable it. The **Usage**
   row at the very top of the plugin settings opens GitHub Releases to download the
   latest ColorOS Island APK.
4. In the plugin settings, use **Test** or in the app tap **Test Card (5 sec)**. If
   a promoted island capsule appears on ColorOS 16+ with **Pause** and **Cancel**,
   both parts are connected. Start a real download or upload in Telegram to verify
   normal work.

Detailed component notes: [`docs/PLUGIN.md`](docs/PLUGIN.md) and
[`docs/BRIDGE_CONTRACT.md`](docs/BRIDGE_CONTRACT.md).

---

## Permissions and privacy

The ColorOS Island APK declares only:

| Permission / manifest entry | Why it is needed |
| --- | --- |
| `POST_NOTIFICATIONS` | Runtime permission to post Live Update cards. |
| `POST_PROMOTED_NOTIFICATIONS` | Allows promoted ongoing Live Updates on Android 16+ and ColorOS 16+. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | System-bound listener that receives notifications from allowed apps. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Lets the user exempt ColorOS Island from battery optimization. |
| `<queries>` for `com.radolyn.ayugram` and `com.exteragram.messenger` | Load the source app's own notification and launcher icon. |

It deliberately does **not** declare:

- `INTERNET` — the APK has no network permission, so it cannot upload data.
- Location, contacts, camera, microphone, storage, SMS, accessibility or account
  permissions.
- Root, Shizuku or ADB integration.

`android:allowBackup="false"` is set. The diagnostics log stores at most 60 recent
listener decisions in the app's private preferences on the device and can be cleared
from the app. Nothing is collected, tracked or sent anywhere.

See [`SECURITY.md`](SECURITY.md) for the full security and transparency notes.

---

## Build from source

Requirements: JDK 17 or newer (CI uses JDK 21) and Android SDK Platform 36. The
Gradle wrapper is included.

```bash
git clone https://github.com/RoToR003/coloros-island.git
cd coloros-island/bridge
export ANDROID_HOME=/path/to/android-sdk
sh ./gradlew testDebugUnitTest assembleDebug
```

On shared storage where execute bits are unavailable, use `sh ./gradlew`. On a
normal filesystem `./gradlew` works as well.

Build outputs:

- `bridge/app/build/outputs/apk/debug/app-debug.apk`
- `bridge/app/build/outputs/apk/release/app-release.apk` (signed when a signing
  config exists, otherwise unsigned)

### Release signing

Release APKs are signed with a dedicated project keystore that is **not** committed
to this repository. The keystore and its passwords are stored only as encrypted
GitHub Actions repository secrets:

| Secret | Purpose |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded release keystore (`.jks`). |
| `KEYSTORE_PASSWORD` | Keystore password. |
| `KEY_ALIAS` | Key alias. |
| `KEY_PASSWORD` | Key password. |

To build a signed release locally, put `release.jks` and `keystore.properties` in
`bridge/` (both are git-ignored):

```properties
storeFile=release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

Then run:

```bash
cd bridge
sh ./gradlew assembleRelease
```

Debug APKs are signed with the standard Android debug key and are only meant for
testing.

---

## CI, artifacts and releases

`.github/workflows/build.yml` runs on pushes to `main`, pull requests, `v*` tags and
manual dispatch. It:

1. Runs the JVM unit tests (`testDebugUnitTest`).
2. Builds debug and release APKs (`assembleDebug assembleRelease`).
3. Uploads the debug APK, release APK and plugin as workflow artifacts
   (`coloros-island-debug-apk`, `coloros-island-release-apk`,
   `coloros-download-island-plugin`).
4. On a `v*` tag, publishes a GitHub Release containing the signed APK
   (`coloros-island-bridge-<version>.apk`), the plugin and `SHA256SUMS.txt`.

The workflow uses the upstream GitHub-hosted runner and the exact source committed
to the repository; no prebuilt binaries are downloaded from third parties.

---

## Repository layout

```text
coloros-island/
├── .github/workflows/build.yml    CI build, artifacts and release publishing
├── bridge/                        ColorOS Island Android app (Kotlin / Compose)
│   ├── app/src/main/java/com/pluginisland/bridge/
│   ├── app/src/main/res/
│   ├── app/src/test/java/com/pluginisland/bridge/
│   └── gradlew, gradle/, build.gradle.kts, settings.gradle.kts
├── docs/
│   ├── BRIDGE_CONTRACT.md         Notification.extras contract and examples
│   └── PLUGIN.md                  ColorOS Download Island guide and settings
├── plugin/
│   └── live_download_island.plugin
├── LICENSE
├── SECURITY.md
└── README.md
```

---

## License

MIT — see [`LICENSE`](LICENSE).

This is an independent community project. It is not affiliated with or endorsed by
Telegram, exteraGram, AyuGram, OnePlus, OPPO or ColorOS. All product names and
trademarks belong to their respective owners.
