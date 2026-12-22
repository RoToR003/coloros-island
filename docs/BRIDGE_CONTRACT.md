# Bridge Contract v1

Bridge Contract v1 is the small, dependency-free interface between a plugin/app and
the companion **ColorOS Island** app. It uses only standard Android notification
extras, so any plugin or app can drive the **ColorOS 16+ Live Island** (Fluid Cloud)
and Android 16+ Live Updates without root, Shizuku, a socket or a shared library.

- App: **ColorOS Island** 1.7.1-beta (beta, `com.pluginisland.bridge`)
- Source: <https://github.com/RoToR003/coloros-island>
- Releases / APK: <https://github.com/RoToR003/coloros-island/releases>
- Update manifest: <https://raw.githubusercontent.com/RoToR003/coloros-island/main/version.json>

## Extras

Put these entries into the source notification's `Notification.extras` bundle:

| Key | Type | Required | Purpose |
| --- | --- | --- | --- |
| `island.contract_version` | `int` | yes | Must be `1`. |
| `island.id` | `String` | yes | Stable logical card ID. The bridge derives a stable notification ID from `packageName + ":" + island.id`. |
| `island.mode` | `String` | yes | `progress`, `indeterminate`, `timer`, `status`, `done` or `cancel`. |
| `island.title` | `String` | recommended | Primary heading, rendered verbatim. |
| `island.subtitle` | `String` | optional | Secondary line, rendered verbatim. |
| `island.chip` | `String` | optional | Short critical text for the status bar / pill. |
| `island.progress` | `int` | optional | Current progress, clamped to `0..max`. Ignored for `indeterminate`, `status`, `timer` and `cancel`. |
| `island.max` | `int` | optional | Maximum progress, default `100` (minimum `1`). |
| `island.color` | `int` | optional | ARGB accent color, default `0xFF2AABEE`. |
| `island.ongoing` | `boolean` | optional | Ongoing flag; defaults to `true` for `progress`, `indeterminate` and `timer`, otherwise `false`. |
| `island.auto_hide_ms` | `long` | optional | Auto-hide delay after completion / inactivity. `0` means source-managed. |
| `island.keep_actions` | `boolean` | optional | When `true`, up to 3 source `Notification.Action` entries are forwarded verbatim, reusing their original `PendingIntent`s. |
| `island.source_label` | `String` | optional | Short source app label, e.g. `Telegram`. |

Every value is parsed defensively; strings, numbers and booleans may be supplied
using standard Android `Bundle` putters.

## Modes

- **`progress`** — `Notification.ProgressStyle` card with one full-length segment
  tinted by `island.color` and a thin vertical line tracker. `island.progress` and
  `island.max` determine the percentage.
- **`indeterminate`** — indeterminate `ProgressStyle` card.
- **`timer`** — chronometer card (`setUsesChronometer(true)`).
- **`status`** — ongoing status card without a progress bar. The incoming-message
  path uses `BigTextStyle` under the hood so ColorOS promotes it while preserving
  the message text.
- **`done`** — completed `ProgressStyle` card at 100%; the bridge also sets
  `setAutoCancel(true)`.
- **`cancel`** — immediately removes the matching bridge card. The source
  notification is cancelled as well to avoid leaving an empty contract card.

## Rules

- **No duplicate cards.** After promoting a Bridge Contract v1 notification, the
  bridge cancels that source notification (unless it is the real Telegram message
  used by the incoming-message path) and ignores only the resulting removal event.
  The promoted card remains as the single visible card.
- **Cancellation.** Removing the source notification, sending a contract with
  `island.mode = "cancel"`, or sending `island.auto_hide_ms > 0` on a non-incoming
  card all remove the matching bridge card. Incoming cards are timed by the bridge
  listener and plugin timer because ColorOS does not promote notifications with a
  system auto-timeout for that case.
- **Multiple cards.** Cards are keyed by `packageName + ":" + island.id`; each card
  gets its own stable notification ID. Updating an existing key updates the same
  bridge card.
- **Actions.** With `island.keep_actions = true`, up to three source actions are
  copied with their original icons, titles and `PendingIntent`s. For incoming
  message cards, a RemoteInput action is replaced by the message's content intent
  so ColorOS keeps a visible Reply button instead of stripping an inline reply box.
- **Own package ignored.** The bridge never processes its own notifications.
- **Source identity.** The promoted card borrows the source notification's small
  icon (or the source app's notification icon) and the source app's launcher icon
  as its large icon. Incoming messages use the sender/chat avatar from Telegram's
  `MessagingStyle` person icon when present.
- **Package filtering.** Contracts are accepted from AyuGram
  (`com.radolyn.ayugram`), exteraGram (`com.exteragram.messenger`) and, when
  **Allow any app using Bridge Contract v1** is enabled (default), from any other
  app. The master **Enable Bridge** switch disables all forwarding.
- **Optional legacy mirror.** **Mirror generic progress notifications** is off by
  default. When enabled, notifications with real progress (`EXTRA_PROGRESS_MAX`,
  `EXTRA_PROGRESS` or `EXTRA_PROGRESS_INDETERMINATE`) are copied verbatim as
  progress cards: title, text, progress, content intent and source actions are not
  rewritten. Notifications already marked as promoted (including music, browser
  and charging cards) are skipped to avoid duplicate Fluid Cloud entries.

## Incoming messages

Incoming message promotion is intentionally based on Telegram's **real**
notification, not on a reconstructed notification:

1. If the plugin's arm contract (`island.id = "incoming_message"`,
   `island.mode = "status"`) arrives first, it carries the user's timeout and is
   removed. The bridge either promotes a fresh real Telegram message notification
   that arrived within the previous 2.5 s or waits up to 6 s for one to appear.
2. If the real Telegram message notification arrives directly, the bridge
   promotes it immediately (freshness window 10 s) and remembers its signature so
   the same message is not promoted twice.
3. Title, body, timestamp, avatar, content intent and actions all come from
   Telegram's notification. Muted chats, foreground messages and messages for
   which Telegram did not post a notification therefore never produce a card.

The bridge does not cancel Telegram's original notification for incoming messages:
Telegram treats a listener cancellation as a user dismissal, so the message would
disappear from the shade. The bridge card times out independently.

## Minimal Python example (exteraGram / AyuGram)

```python
from android.app import Notification, NotificationManager
from android.os import Bundle

extras = Bundle()
extras.putInt("island.contract_version", 1)
extras.putString("island.id", "active_transfer")
extras.putString("island.mode", "progress")
extras.putString("island.title", "Downloading video")
extras.putString("island.subtitle", "45% • 12.4 MB of 27.5 MB")
extras.putString("island.chip", "45%")
extras.putInt("island.progress", 45)
extras.putInt("island.max", 100)
extras.putInt("island.color", 0xFF2AABEE)
extras.putBoolean("island.ongoing", True)
extras.putLong("island.auto_hide_ms", 0)
extras.putBoolean("island.keep_actions", True)
extras.putString("island.source_label", "Telegram")

builder = Notification.Builder(context, "your_channel_id")
builder.setSmallIcon(your_icon)
builder.setOngoing(True)
builder.addExtras(extras)
notification_manager.notify(your_id, builder.build())
```

For a cancel, send `island.contract_version = 1`, `island.id = "active_transfer"`
and `island.mode = "cancel"`.

## Version query (for plugin update checks)

The app exports `BridgeVersionReceiver` for the plugin's user-initiated update
check. This is separate from the notification contract and exposes only the app
version name, version code and nonce:

- Request action: `com.pluginisland.bridge.ACTION_VERSION_REQUEST`, sent to
  package `com.pluginisland.bridge`, with string extras `reply_package` (the
  requester package) and `nonce`.
- Reply action: `com.pluginisland.bridge.ACTION_VERSION_REPLY`, sent only to the
  `reply_package` package, with string extra `version_name`, int extra
  `version_code` and the same string extra `nonce`. The plugin ignores replies
  with a mismatched nonce and falls back to `PackageManager` if no reply arrives.

The plugin compares the installed plugin/app versions against `version.json`
fields `plugin_version` and `bridge_version`. Update links in the manifest are
restricted to `https://github.com/RoToR003/coloros-island/`.

## API compatibility

The bridge uses `Notification.ProgressStyle` and `Segment`, `setColor`,
`setShortCriticalText`, `setTimeoutAfter`, `setRequestPromotedOngoing(true)` when
available at runtime (API 36.1+), and the API 36.0
`android.requestPromotedOngoing` extras fallback. No hidden or reflection-only
system APIs are required beyond the optional method-presence check.
