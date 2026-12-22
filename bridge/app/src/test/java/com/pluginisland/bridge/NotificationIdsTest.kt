package com.pluginisland.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationIdsTest {
    @Test
    fun idsAreStablePositiveAndUniquePerCard() {
        val a = NotificationIds.forCard("com.radolyn.ayugram", "active_transfer")
        val aAgain = NotificationIds.forCard("com.radolyn.ayugram", "active_transfer")
        val b = NotificationIds.forCard("com.exteragram.messenger", "active_transfer")
        val c = NotificationIds.forCard("com.radolyn.ayugram", "upload")

        assertEquals(a, aAgain)
        assertTrue(a >= 10_000)
        assertTrue(a != NotificationIds.TEST_CARD_ID)
        assertNotEquals(a, b)
        assertNotEquals(a, c)
    }
}
