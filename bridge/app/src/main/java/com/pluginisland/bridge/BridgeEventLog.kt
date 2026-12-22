package com.pluginisland.bridge

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small rolling log of listener decisions shown in the app's diagnostics
 * section. It never leaves the device and uses the bridge's private prefs.
 */
object BridgeEventLog {
    private const val PREFS = "bridge_event_log"
    private const val KEY = "events"
    private const val MAX_LINES = 60
    private val lock = Any()

    fun append(context: Context, message: String) {
        synchronized(lock) {
            runCatching {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                val lines = prefs.getString(KEY, "").orEmpty()
                    .lineSequence()
                    .filter { it.isNotBlank() }
                    .toMutableList()
                lines += "$stamp $message"
                while (lines.size > MAX_LINES) lines.removeAt(0)
                prefs.edit().putString(KEY, lines.joinToString("\n")).apply()
            }
        }
    }

    fun read(context: Context): String = synchronized(lock) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, "").orEmpty()
        }.getOrDefault("")
    }

    fun clear(context: Context) {
        synchronized(lock) {
            runCatching {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY).apply()
            }
        }
    }
}
