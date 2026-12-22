package com.pluginisland.bridge

/**
 * Universal Bridge Contract v1.
 *
 * Every key is stored as a standard entry in the source notification's
 * `Notification.extras` bundle. This file contains only pure Kotlin parsing
 * logic so it can be unit-tested on the JVM.
 */
enum class IslandMode(val wireValue: String) {
    PROGRESS("progress"),
    INDETERMINATE("indeterminate"),
    TIMER("timer"),
    STATUS("status"),
    DONE("done"),
    CANCEL("cancel");

    companion object {
        fun fromWire(raw: String?): IslandMode? =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() }
    }
}

data class IslandContract(
    val id: String,
    val mode: IslandMode,
    val title: String,
    val subtitle: String,
    val chip: String,
    val progress: Int,
    val max: Int,
    val color: Int,
    val ongoing: Boolean,
    val autoHideMs: Long,
    val keepActions: Boolean,
    val sourceLabel: String,
) {
    /** Progress normalized to 0..100 for Notification.ProgressStyle. */
    val normalizedProgress: Int
        get() {
            if (max <= 0) return 0
            return ((progress.toLong() * 100L) / max.toLong()).toInt().coerceIn(0, 100)
        }

    companion object {
        const val CONTRACT_VERSION = 1
        const val DEFAULT_MAX = 100
        val DEFAULT_COLOR: Int = 0xFF2AABEE.toInt()

        const val KEY_VERSION = "island.contract_version"
        const val KEY_ID = "island.id"
        const val KEY_MODE = "island.mode"
        const val KEY_TITLE = "island.title"
        const val KEY_SUBTITLE = "island.subtitle"
        const val KEY_CHIP = "island.chip"
        const val KEY_PROGRESS = "island.progress"
        const val KEY_MAX = "island.max"
        const val KEY_COLOR = "island.color"
        const val KEY_ONGOING = "island.ongoing"
        const val KEY_AUTO_HIDE_MS = "island.auto_hide_ms"
        const val KEY_KEEP_ACTIONS = "island.keep_actions"
        const val KEY_SOURCE_LABEL = "island.source_label"

        val ALL_KEYS: List<String> = listOf(
            KEY_VERSION, KEY_ID, KEY_MODE, KEY_TITLE, KEY_SUBTITLE, KEY_CHIP,
            KEY_PROGRESS, KEY_MAX, KEY_COLOR, KEY_ONGOING, KEY_AUTO_HIDE_MS,
            KEY_KEEP_ACTIONS, KEY_SOURCE_LABEL,
        )

        /**
         * Parses a Bridge Contract v1 payload from a generic key/value map
         * (typically built from a [android.os.Bundle]). Returns null when the
         * notification is not a valid v1 contract payload.
         */
        fun fromMap(map: Map<String, Any?>): IslandContract? {
            val version = map.intOr(KEY_VERSION, 0)
            if (version != CONTRACT_VERSION) return null

            val id = map.stringOrNull(KEY_ID)?.trim().orEmpty()
            if (id.isEmpty()) return null

            val mode = IslandMode.fromWire(map.stringOrNull(KEY_MODE)) ?: return null

            val max = map.intOr(KEY_MAX, DEFAULT_MAX).coerceAtLeast(1)
            val progress = map.intOr(KEY_PROGRESS, 0).coerceIn(0, max)
            val colorValue = map.intOr(KEY_COLOR, DEFAULT_COLOR)
            val color = if (colorValue == 0) DEFAULT_COLOR else colorValue
            val activeDefault = mode == IslandMode.PROGRESS ||
                mode == IslandMode.INDETERMINATE ||
                mode == IslandMode.TIMER

            return IslandContract(
                id = id,
                mode = mode,
                title = map.stringOrNull(KEY_TITLE).orEmpty(),
                subtitle = map.stringOrNull(KEY_SUBTITLE).orEmpty(),
                chip = map.stringOrNull(KEY_CHIP).orEmpty(),
                progress = progress,
                max = max,
                color = color,
                ongoing = map.boolOr(KEY_ONGOING, activeDefault),
                autoHideMs = map.longOr(KEY_AUTO_HIDE_MS, 0L).coerceAtLeast(0L),
                keepActions = map.boolOr(KEY_KEEP_ACTIONS, false),
                sourceLabel = map.stringOrNull(KEY_SOURCE_LABEL).orEmpty(),
            )
        }
    }
}

private fun Map<String, Any?>.stringOrNull(key: String): String? =
    when (val value = this[key]) {
        null -> null
        is CharSequence -> value.toString()
        else -> value.toString()
    }

private fun Map<String, Any?>.intOr(key: String, default: Int): Int =
    when (val value = this[key]) {
        null -> default
        is Number -> value.toInt()
        is Boolean -> if (value) 1 else 0
        is String -> value.trim().toIntOrNull() ?: default
        else -> default
    }

private fun Map<String, Any?>.longOr(key: String, default: Long): Long =
    when (val value = this[key]) {
        null -> default
        is Number -> value.toLong()
        is Boolean -> if (value) 1L else 0L
        is String -> value.trim().toLongOrNull() ?: default
        else -> default
    }

private fun Map<String, Any?>.boolOr(key: String, default: Boolean): Boolean =
    when (val value = this[key]) {
        null -> default
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> when (value.trim().lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> default
        }
        else -> default
    }
