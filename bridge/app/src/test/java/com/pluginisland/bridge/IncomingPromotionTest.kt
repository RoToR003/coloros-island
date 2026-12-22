package com.pluginisland.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingPromotionTest {

    private fun armContract(): IslandContract = IslandContract(
        id = IncomingPromotion.CONTRACT_ID,
        mode = IslandMode.STATUS,
        title = "",
        subtitle = "",
        chip = "",
        progress = 0,
        max = 100,
        color = 0xFF2AABEE.toInt(),
        ongoing = true,
        autoHideMs = 5000L,
        keepActions = true,
        sourceLabel = "AyuGram",
    )

    @Test
    fun recognisesIncomingArmContract() {
        assertTrue(IncomingPromotion.isIncomingContract(armContract()))
        assertFalse(
            IncomingPromotion.isIncomingContract(
                armContract().copy(mode = IslandMode.PROGRESS),
            ),
        )
        assertFalse(
            IncomingPromotion.isIncomingContract(
                armContract().copy(id = "active_transfer"),
            ),
        )
    }

    @Test
    fun messageNotificationRulesAcceptMessagingStyleAndRejectSummariesProgress() {
        assertTrue(
            IncomingPromotion.shouldTreatAsMessageNotification(
                isGroupSummary = false,
                isMessageCategory = true,
                hasTitle = true,
                hasProgressMax = false,
                hasMessages = false,
            ),
        )
        assertTrue(
            IncomingPromotion.shouldTreatAsMessageNotification(
                isGroupSummary = false,
                isMessageCategory = false,
                hasTitle = true,
                hasProgressMax = false,
                hasMessages = true,
            ),
        )
        assertFalse(
            IncomingPromotion.shouldTreatAsMessageNotification(
                isGroupSummary = true,
                isMessageCategory = true,
                hasTitle = true,
                hasProgressMax = false,
                hasMessages = true,
            ),
        )
        assertFalse(
            IncomingPromotion.shouldTreatAsMessageNotification(
                isGroupSummary = false,
                isMessageCategory = false,
                hasTitle = true,
                hasProgressMax = false,
                hasMessages = false,
            ),
        )
        assertFalse(
            IncomingPromotion.shouldTreatAsMessageNotification(
                isGroupSummary = false,
                isMessageCategory = true,
                hasTitle = false,
                hasProgressMax = false,
                hasMessages = true,
            ),
        )
        assertFalse(
            IncomingPromotion.shouldTreatAsMessageNotification(
                isGroupSummary = false,
                isMessageCategory = true,
                hasTitle = true,
                hasProgressMax = true,
                hasMessages = true,
            ),
        )
    }

    @Test
    fun buildsCardFromRealNotificationContentAndArmTimeout() {
        val effective = IncomingPromotion.buildCardContract(
            arm = armContract(),
            title = "  -  ",
            body = "poo",
            fallbackTitle = "AyuGram",
        )
        assertEquals(IncomingPromotion.CONTRACT_ID, effective.id)
        assertEquals(IslandMode.STATUS, effective.mode)
        assertEquals("-", effective.title)
        assertEquals("poo", effective.subtitle)
        assertEquals("-", effective.chip)
        assertEquals(5000L, effective.autoHideMs)
        assertTrue(effective.ongoing)
        assertTrue(effective.keepActions)
    }

    @Test
    fun fallsBackToAppTitleAndShrinksLongChip() {
        val effective = IncomingPromotion.buildCardContract(
            arm = armContract().copy(autoHideMs = 1000L),
            title = "",
            body = "",
            fallbackTitle = "AyuGram",
        )
        assertEquals("AyuGram", effective.title)
        assertEquals("", effective.subtitle)
        assertEquals("AyuGram", effective.chip)
        assertEquals(1000L, effective.autoHideMs)

        val longTitle = "Very Long Chat Name With Many Words"
        val shortened = IncomingPromotion.buildCardContract(
            arm = armContract(),
            title = longTitle,
            body = "hello",
            fallbackTitle = "AyuGram",
        )
        assertEquals(longTitle, shortened.title)
        assertEquals(18, shortened.chip.length)
        assertEquals("Very Long Chat Na…", shortened.chip)
    }

    @Test
    fun formatsMessageClockAsHoursMinutesSeconds() {
        assertEquals(
            "22:13:20",
            IncomingPromotion.formatClockTime(1_700_000_000_000L, java.time.ZoneOffset.UTC),
        )
    }

    @Test
    fun shortenChipCollapsesWhitespace() {
        assertEquals("Saved Messages", IncomingPromotion.shortenChip("  Saved \n Messages  ", 30))
        assertEquals("12345678901234567…", IncomingPromotion.shortenChip("12345678901234567890"))
    }

    @Test
    fun staleNotificationsAreNeverTreatedAsTheNewMessage() {
        assertTrue(IncomingPromotion.isFreshSource(0L))
        assertTrue(IncomingPromotion.isFreshSource(IncomingPromotion.SOURCE_FRESH_WINDOW_MS))
        assertFalse(IncomingPromotion.isFreshSource(IncomingPromotion.SOURCE_FRESH_WINDOW_MS + 1))
        assertFalse(IncomingPromotion.isFreshSource(30_000L))
        assertFalse(IncomingPromotion.isFreshSource(-1L))
    }

    @Test
    fun armWaitsLongerThanTelegramsNotificationDelay() {
        assertTrue(IncomingPromotion.PENDING_WAIT_MS > 3_000L)
    }

    @Test
    fun directModeIsOnlyForTelegramClients() {
        assertTrue(BridgePolicy.isTelegramClient(BridgePolicy.AYUGRAM_PACKAGE))
        assertTrue(BridgePolicy.isTelegramClient(BridgePolicy.EXTERAGRAM_PACKAGE))
        assertFalse(BridgePolicy.isTelegramClient("com.whatsapp"))
        assertTrue(BridgeSettings().incomingDirect)
    }
}
