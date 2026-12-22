# ColorOS Island — Android source

This is the source of the **ColorOS Island** companion app
(package `com.pluginisland.bridge`, version 1.7.1-beta, beta). It listens for Bridge Contract v1
notifications and posts promoted Live Update cards in the **ColorOS 16+ Live Island**
(Fluid Cloud) and Android 16+ Live Updates.

See the [root README](../README.md) for installation, permissions, signing and CI
details, and [`docs/BRIDGE_CONTRACT.md`](../docs/BRIDGE_CONTRACT.md) for the
notification extras contract. Its exported `BridgeVersionReceiver` answers the
plugin update check with only the app version name/code and nonce. Latest APK:
<https://github.com/RoToR003/coloros-island/releases>.

## Quick build

```bash
export ANDROID_HOME=/path/to/android-sdk
sh ./gradlew testDebugUnitTest assembleDebug
```

Use `./gradlew` instead of `sh ./gradlew` on filesystems that preserve execute
bits. A signed release build requires `keystore.properties` and a keystore in this
directory; both are ignored by Git.
