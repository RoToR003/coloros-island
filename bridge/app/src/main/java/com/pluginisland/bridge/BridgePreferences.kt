package com.pluginisland.bridge

import android.content.Context

class BridgePreferences(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun snapshot(): BridgeSettings = BridgeSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        allowAyugram = prefs.getBoolean(KEY_ALLOW_AYUGRAM, true),
        allowExteragram = prefs.getBoolean(KEY_ALLOW_EXTERAGRAM, true),
        allowAnyContract = prefs.getBoolean(KEY_ALLOW_ANY_CONTRACT, true),
        mirrorGeneric = prefs.getBoolean(KEY_MIRROR_GENERIC, false),
        incomingDirect = prefs.getBoolean(KEY_INCOMING_DIRECT, true),
    )

    fun setEnabled(value: Boolean) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()
    fun setAllowAyugram(value: Boolean) = prefs.edit().putBoolean(KEY_ALLOW_AYUGRAM, value).apply()
    fun setAllowExteragram(value: Boolean) = prefs.edit().putBoolean(KEY_ALLOW_EXTERAGRAM, value).apply()
    fun setAllowAnyContract(value: Boolean) = prefs.edit().putBoolean(KEY_ALLOW_ANY_CONTRACT, value).apply()
    fun setMirrorGeneric(value: Boolean) = prefs.edit().putBoolean(KEY_MIRROR_GENERIC, value).apply()

    private companion object {
        const val PREFS_NAME = "island_bridge_prefs"
        const val KEY_ENABLED = "enabled"
        const val KEY_ALLOW_AYUGRAM = "allow_ayugram"
        const val KEY_ALLOW_EXTERAGRAM = "allow_exteragram"
        const val KEY_ALLOW_ANY_CONTRACT = "allow_any_contract"
        const val KEY_MIRROR_GENERIC = "mirror_generic"
        const val KEY_INCOMING_DIRECT = "incoming_direct"
    }
}
