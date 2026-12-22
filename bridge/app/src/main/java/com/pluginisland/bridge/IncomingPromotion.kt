package com.pluginisland.bridge

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Pure rules for promoting Telegram's real message notification into an island card. */
object IncomingPromotion {
    const val CONTRACT_ID = "incoming_message"
    const val DEFAULT_CHIP_CHARS = 18

    /**
     * A real Telegram notification posted this recently BEFORE the arm is
     * considered to belong to that arm. Anything older is a different, stale
     * message and must never be shown as the "new" one.
     */
    const val SOURCE_FRESH_WINDOW_MS = 2500L

    /**
     * How long an arm waits for Telegram's real notification. Telegram delays
     * its own notification by up to ~3 s, so the wait must be longer than that.
     */
    const val PENDING_WAIT_MS = 6000L

    /** Default island lifetime when the plugin has not told us its timeout yet. */
    const val DEFAULT_TIMEOUT_MS = 5000L

    /** Direct mode: a notification posted/updated this recently is a live message. */
    const val DIRECT_FRESH_WINDOW_MS = 10_000L

    private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** Formats a message timestamp as a short `HH:mm:ss` label in the local timezone. */
    fun formatClockTime(
        epochMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = CLOCK_FORMAT.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    fun isFreshSource(ageMs: Long): Boolean = ageMs in 0..SOURCE_FRESH_WINDOW_MS

    fun isIncomingContract(contract: IslandContract): Boolean =
        contract.mode == IslandMode.STATUS && contract.id == CONTRACT_ID

    fun shouldTreatAsMessageNotification(
        isGroupSummary: Boolean,
        isMessageCategory: Boolean,
        hasTitle: Boolean,
        hasProgressMax: Boolean,
        hasMessages: Boolean,
    ): Boolean =
        !isGroupSummary &&
            !hasProgressMax &&
            hasTitle &&
            (isMessageCategory || hasMessages)

    fun shortenChip(text: String, maxLen: Int = DEFAULT_CHIP_CHARS): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.length <= maxLen) return clean
        return clean.take((maxLen - 1).coerceAtLeast(1)).trimEnd() + "…"
    }

    fun buildCardContract(
        arm: IslandContract,
        title: String,
        body: String,
        fallbackTitle: String,
    ): IslandContract {
        val finalTitle = title.trim()
            .ifEmpty { fallbackTitle.trim() }
            .ifEmpty { arm.title.trim() }
        val finalBody = body.trim().ifEmpty { arm.subtitle.trim() }
        val chip = shortenChip(finalTitle).ifEmpty { arm.chip }
        return arm.copy(
            id = CONTRACT_ID,
            mode = IslandMode.STATUS,
            title = finalTitle,
            subtitle = finalBody,
            chip = chip,
            ongoing = true,
            keepActions = true,
        )
    }
}
