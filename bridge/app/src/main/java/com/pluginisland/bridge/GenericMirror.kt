package com.pluginisland.bridge

/** Verbatim fields read from a legacy progress notification. */
data class GenericMirrorInput(
    val title: String,
    val text: String,
    val progress: Int,
    val max: Int,
    val indeterminate: Boolean,
    val ongoing: Boolean,
    val hasProgress: Boolean,
)

/**
 * Converts a legacy progress notification into a contract payload without
 * rewriting any text. Title, text, progress and max are copied as-is; the
 * only derived value is the optional short status chip percentage.
 */
object GenericMirror {
    fun isProgressNotification(progress: Int, max: Int, indeterminate: Boolean): Boolean =
        max > 0 || indeterminate || progress > 0

    fun toContract(
        packageName: String,
        sourceId: String,
        input: GenericMirrorInput,
        fallbackTitle: String,
        color: Int = IslandContract.DEFAULT_COLOR,
    ): IslandContract? {
        if (!input.hasProgress) return null

        val max = if (input.max > 0) input.max else 100
        val progress = input.progress.coerceIn(0, max)
        val indeterminate = input.indeterminate || input.max <= 0
        val mode = if (indeterminate) IslandMode.INDETERMINATE else IslandMode.PROGRESS
        val percent = if (max > 0) ((progress.toLong() * 100L) / max.toLong()).toInt() else 0
        val chip = if (indeterminate) "" else "$percent%"

        return IslandContract(
            id = "legacy:$sourceId",
            mode = mode,
            title = input.title.ifEmpty { fallbackTitle },
            subtitle = input.text,
            chip = chip,
            progress = progress,
            max = max,
            color = color,
            // Promoted Live Updates require FLAG_ONGOING_EVENT. Many legacy
            // progress notifications forget setOngoing(true), yet ColorOS
            // will only show the mirrored progress card in Fluid Cloud when
            // the bridge card itself is ongoing.
            ongoing = true,
            autoHideMs = 0L,
            keepActions = true,
            sourceLabel = fallbackTitle,
        )
    }
}
