package com.pluginisland.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Answers the plugin's update check with the installed ColorOS Island version.
 *
 * The request is an explicit package-scoped broadcast, and the reply is sent only
 * to the package named by [EXTRA_REPLY_PACKAGE]. No device or notification data
 * is exposed — only the app version name, version code and the request nonce.
 */
class BridgeVersionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_VERSION_REQUEST) return

        val replyPackage = intent.getStringExtra(EXTRA_REPLY_PACKAGE)
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= 255 && it != context.packageName }
            ?: return
        val nonce = intent.getStringExtra(EXTRA_NONCE) ?: ""

        val reply = Intent(ACTION_VERSION_REPLY).apply {
            setPackage(replyPackage)
            putExtra(EXTRA_VERSION_NAME, BuildConfig.VERSION_NAME)
            putExtra(EXTRA_VERSION_CODE, BuildConfig.VERSION_CODE)
            putExtra(EXTRA_NONCE, nonce)
        }
        try {
            context.sendBroadcast(reply)
        } catch (_: Exception) {
            // A missing or restricted requester simply gets no reply; the plugin
            // falls back to PackageManager.
        }
    }

    companion object {
        const val ACTION_VERSION_REQUEST = "com.pluginisland.bridge.ACTION_VERSION_REQUEST"
        const val ACTION_VERSION_REPLY = "com.pluginisland.bridge.ACTION_VERSION_REPLY"
        const val EXTRA_REPLY_PACKAGE = "reply_package"
        const val EXTRA_VERSION_NAME = "version_name"
        const val EXTRA_VERSION_CODE = "version_code"
        const val EXTRA_NONCE = "nonce"
    }
}
