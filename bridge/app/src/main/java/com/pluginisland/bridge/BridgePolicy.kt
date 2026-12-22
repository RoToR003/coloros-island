package com.pluginisland.bridge

/** Immutable snapshot of the user's bridge preferences. */
data class BridgeSettings(
    val enabled: Boolean = true,
    val allowAyugram: Boolean = true,
    val allowExteragram: Boolean = true,
    val allowAnyContract: Boolean = true,
    val mirrorGeneric: Boolean = false,
    /** Promote Telegram clients' real message notifications without waiting for a plugin arm. */
    val incomingDirect: Boolean = true,
)

/** Pure filtering rules shared by the listener and unit tests. */
object BridgePolicy {
    const val AYUGRAM_PACKAGE = "com.radolyn.ayugram"
    const val EXTERAGRAM_PACKAGE = "com.exteragram.messenger"

    fun isTelegramClient(packageName: String): Boolean =
        packageName == AYUGRAM_PACKAGE || packageName == EXTERAGRAM_PACKAGE

    fun shouldAcceptContract(
        packageName: String,
        ownPackageName: String,
        settings: BridgeSettings,
    ): Boolean {
        if (!settings.enabled) return false
        if (packageName == ownPackageName) return false
        return when (packageName) {
            AYUGRAM_PACKAGE -> settings.allowAyugram
            EXTERAGRAM_PACKAGE -> settings.allowExteragram
            else -> settings.allowAnyContract
        }
    }

    fun shouldMirrorGeneric(
        packageName: String,
        ownPackageName: String,
        settings: BridgeSettings,
    ): Boolean {
        if (!settings.enabled) return false
        if (packageName == ownPackageName) return false
        return settings.mirrorGeneric
    }
}
