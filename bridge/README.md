# Live Island Bridge — Android source

This is the source of the **Live Island Bridge** companion app (package
`com.pluginisland.bridge`, version 1.6.0). It listens for Bridge Contract v1
notifications and posts Android 16+ promoted Live Update cards.

See the [root README](../README.md) for installation, permissions, signing and CI
details, and [`docs/BRIDGE_CONTRACT.md`](../docs/BRIDGE_CONTRACT.md) for the
notification extras contract.

## Quick build

```bash
export ANDROID_HOME=/path/to/android-sdk
sh ./gradlew testDebugUnitTest assembleDebug
```

Use `./gradlew` instead of `sh ./gradlew` on filesystems that preserve execute
bits. A signed release build requires `keystore.properties` and a keystore in this
directory; both are ignored by Git.
