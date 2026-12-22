# Security and transparency

**ColorOS Island** exists to make the bridge between Telegram plugins and the
**ColorOS 16+ Live Island** (Fluid Cloud) / Android 16+ Live Updates easy to inspect,
rebuild and verify.

## Design choices

- **No root, no Shizuku, no ADB.** The ColorOS Island companion app uses public
  notification APIs only.
- **No network permission.** The ColorOS Island manifest does not request `INTERNET`.
  It cannot upload notification content, diagnostics or device identifiers.
- **Full source code.** Both the plugin (`plugin/live_download_island.plugin`,
  ColorOS Download Island) and the companion app (`bridge/`, ColorOS Island) are in
  this repository.
- **Reproducible CI build.** GitHub Actions builds the APK from the committed
  source on every push and attaches the release APK, the plugin and
  `SHA256SUMS.txt` on version tags.
- **No third-party binaries.** The Gradle build uses the Android Gradle Plugin,
  Kotlin and AndroidX dependencies declared in `bridge/gradle/libs.versions.toml`;
  the workflow uses standard GitHub-maintained actions.
- **Backups disabled.** `android:allowBackup="false"` keeps app preferences out of
  Android cloud backups.

## Permissions explained

| Permission | Scope and reason |
| --- | --- |
| `POST_NOTIFICATIONS` | Runtime permission; required to post the island cards on ColorOS 16+. |
| `POST_PROMOTED_NOTIFICATIONS` | Android 16+ / ColorOS 16+ permission/app-op for promoted ongoing Live Updates. ColorOS Island is the app that holds it; the plugin cannot add it to Telegram. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Required on a `NotificationListenerService`. ColorOS Island reads notifications posted by allowed packages, looking for `island.*` extras, and optionally mirrors generic progress notifications if the user turns that option on. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Shows the system prompt to exempt ColorOS Island from battery optimization so the listener keeps working. |
| `<queries>` | Scoped package visibility for `com.radolyn.ayugram` and `com.exteragram.messenger` so ColorOS Island can load their own notification/launcher icons. |

## What data is processed

- **Notification content** from allowed packages (AyuGram, exteraGram and, when
  enabled, any app using Bridge Contract v1) is read in memory to build the
  promoted card. It is not stored outside the notification itself.
- **Incoming message content** is taken from Telegram's own notification and used
  only for the island card and its actions.
- **Diagnostics** are a rolling log of at most 60 listener decisions (short
  timestamps, package names, IDs, short title snippets and error messages) stored
  in the app's private `SharedPreferences`. The log never leaves the device and can
  be cleared from the ColorOS Island UI.
- **Preferences** are stored locally in private `SharedPreferences` (master
  switch, package filters, mirror option and incoming mode).
- **The plugin** posts notification extras to the Android notification service.
  It does not send data over the network.

## What ColorOS Island does not do

- It does not read SMS, OTP codes, contacts, accounts, files or clipboard.
- It does not use accessibility services, device administrator privileges, root,
  Shizuku or ADB.
- It does not include analytics, ads, telemetry or update checks.
- It does not modify Telegram's own notifications except cancelling the plugin's
  source contract notification after promoting it. For incoming messages, the real
  Telegram notification is left untouched.

## Release signing

Release APKs are signed with a dedicated keystore that is not published in the
repository. The keystore and passwords are stored as encrypted GitHub Actions
secrets and used only during tagged CI builds. Debug APKs use the standard Android
debug key and are for testing only. Check the release `SHA256SUMS.txt` and compare
the SHA-256 of your downloaded APK before installing it from a mirror.

## Reporting

Please report security or privacy issues using GitHub's private vulnerability
reporting / Security tab for this repository, or open an issue if the report does
not contain sensitive details.
