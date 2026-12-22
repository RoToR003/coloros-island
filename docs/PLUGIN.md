# ColorOS Download Island plugin

`plugin/live_download_island.plugin` is an exteraGram / AyuGram plugin that shows
Telegram downloads, uploads and incoming messages in the **ColorOS 16+ Live Island**
(Fluid Cloud) and Android 16+ Live Updates through the companion **ColorOS Island**
app.

- Plugin name: **ColorOS Download Island**
- Version: **4.13.1-beta** (beta)
- Settings icon reference: `ColorOsBridge/0`
- Works on: **ColorOS 16+** (and OxygenOS 16+) with the ColorOS Island app 1.7.1-beta (beta)
- Source: <https://github.com/RoToR003/coloros-island>
- Releases / APK download:
  <https://github.com/RoToR003/coloros-island/releases>
- Update manifest:
  <https://raw.githubusercontent.com/RoToR003/coloros-island/main/version.json>
- App package: `com.pluginisland.bridge`

## Setup

1. Download the latest signed ColorOS Island APK from
   [GitHub Releases](https://github.com/RoToR003/coloros-island/releases) and
   grant its four permission cards (see the [main README](../README.md#install)).
2. Install `live_download_island.plugin` in exteraGram / AyuGram.
3. Open the plugin settings. The **Usage** row at the very top has a
   **Download APK** link that opens GitHub Releases and a **Source code** link that
   opens this repository.
4. Use **Test → Test download / Test upload** in the plugin or **Test Card** in
   ColorOS Island to confirm the island works on ColorOS 16+.

## Settings

The UI and settings are localized in English, Ukrainian and Russian, with an
automatic language mode. The **Usage** row is always the first item in settings,
above the master switch and the other pages.

### Usage (top row)

- **Download APK** — opens GitHub Releases for the latest ColorOS Island APK.
- **Check for updates** — reads `version.json` in the background and compares
  both the installed plugin version and the installed ColorOS Island version with
  the latest published beta versions. If either differs (or the app is not
  installed), the page shows **Update plugin** and/or **Update bridge** rows with
  the exact version transition and a direct download link. While checking the
  row shows a progress label, and on failure it shows an error state and toast.
- Setup steps for ColorOS 16+, permissions, background work, client selection and
  Test page, with short one-line descriptions that fit narrow phone screens.
- Version (marked beta) and source code link.

### General

- **ColorOS Island** — master switch for all plugin notifications.
- **Language** — Auto / Ukrainian / Russian / English.

### Transfers

- Track downloads (default on) and uploads (default on).
- Skip cache files `.tgs`, `.webp`, `.vtt` (default on).
- Minimum file size in MB (default `5`; `0` includes every file).
- Update interval in ms (default `350`, range `150–2000`).
- Inactivity timeout in seconds (default `10`; `0` disables it).
- Auto-hide after completion in seconds (default `10`).

### Incoming

- Show incoming messages (default on).
- Timeout in seconds (default `10`, range `1–60`).
- Private chats only (default off) — skips groups and channels.
- Ignore muted chats (default on) — muted chats never appear in the island.

Incoming cards use Telegram's real notification data through the bridge, so
title, body, avatar, chat intent and actions match what Telegram posted. Media
messages can show their media label, and muted or suppressed notifications are
never recreated manually.

### Display

- File name (default on).
- Extension in body instead of the title (default on).
- File count (default on), bytes (default on), percent (default on), speed
  (default on), ETA (default on).
- Chip text mode: Percent (default), Speed, Transferred or Files.

### Buttons

- Pause / Resume button (default on; downloads only — Telegram cannot resume a
  paused upload).
- Cancel button (default on).
- `ProgressStyle` (default on, Android 16+).
- Suppress duplicate native notification (default on).

### Test

- Test download (5 seconds) and test upload (5 seconds).
- Hide now.
- Diagnostics summary with bridge/plugin state.

## Behaviour notes

- Transfer and incoming cards are shown on ColorOS 16+ whenever the plugin posts
  them; there is no foreground-only visibility filter.
- Progress titles truncate long names with `…` while preserving the extension.
- State accent colors: download `#2AABEE`, upload `#AF52DE`, paused `#FF9F0A`,
  done `#34C759`.
- Cancellation is sent through a short-lived silent control notification so the
  bridge reliably removes the island card even if Telegram removes the source
  progress notification quickly.
- The plugin only uses standard Android notification APIs and
  `Notification.extras`; it does not request root, Shizuku or ADB. Its only
  network request is the user-initiated `version.json` fetch for the update check;
  no notification content or device data is sent.
- The app version is read via a package-scoped version query broadcast answered
  by ColorOS Island (`ACTION_VERSION_REQUEST` / `ACTION_VERSION_REPLY`), with a
  `PackageManager` fallback if no reply arrives.
