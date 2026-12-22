package com.pluginisland.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenericMirrorTest {

    @Test
    fun copiesLegacyFieldsVerbatim() {
        val input = GenericMirrorInput(
            title = "Grid-Legends-@JoJaGame",
            text = "4.6 MB/s",
            progress = 46,
            max = 100,
            indeterminate = false,
            ongoing = true,
            hasProgress = true,
        )
        val contract = GenericMirror.toContract(
            packageName = "com.legacy.app",
            sourceId = "42",
            input = input,
            fallbackTitle = "Legacy App",
        )
        assertNotNull(contract)
        contract!!
        assertEquals("Grid-Legends-@JoJaGame", contract.title)
        assertEquals("4.6 MB/s", contract.subtitle)
        assertEquals(46, contract.progress)
        assertEquals(100, contract.max)
        assertEquals("46%", contract.chip)
        assertEquals(IslandMode.PROGRESS, contract.mode)
        assertTrue(contract.keepActions)
        assertTrue(contract.ongoing)
        assertEquals("legacy:42", contract.id)
    }

    @Test
    fun mapsIndeterminateProgress() {
        val input = GenericMirrorInput(
            title = "Syncing",
            text = "Working",
            progress = 0,
            max = 0,
            indeterminate = true,
            ongoing = true,
            hasProgress = true,
        )
        val contract = GenericMirror.toContract("com.legacy.app", "7", input, "Legacy")!!
        assertEquals(IslandMode.INDETERMINATE, contract.mode)
        assertEquals("", contract.chip)
        assertEquals("Working", contract.subtitle)
    }

    @Test
    fun makesLegacyProgressCardsOngoingSoTheyCanBePromoted() {
        val input = GenericMirrorInput("Sync", "50%", 50, 100, false, false, true)
        val contract = GenericMirror.toContract("com.legacy.app", "9", input, "Legacy")!!
        assertTrue(contract.ongoing)
        assertEquals(IslandMode.PROGRESS, contract.mode)
    }

    @Test
    fun usesFallbackTitleOnlyWhenTitleIsMissing() {
        val emptyTitle = GenericMirrorInput("", "Some text", 10, 100, false, true, true)
        assertEquals(
            "Legacy App",
            GenericMirror.toContract("pkg", "1", emptyTitle, "Legacy App")!!.title,
        )
        val withTitle = emptyTitle.copy(title = "Exact Title")
        assertEquals(
            "Exact Title",
            GenericMirror.toContract("pkg", "1", withTitle, "Legacy App")!!.title,
        )
    }

    @Test
    fun ignoresNonProgressNotifications() {
        val input = GenericMirrorInput("Chat", "Hello", 0, 0, false, false, false)
        assertNull(GenericMirror.toContract("pkg", "1", input, "App"))
        assertFalse(GenericMirror.isProgressNotification(0, 0, false))
        assertTrue(GenericMirror.isProgressNotification(5, 0, false))
        assertTrue(GenericMirror.isProgressNotification(0, 100, false))
        assertTrue(GenericMirror.isProgressNotification(0, 0, true))
    }
}
