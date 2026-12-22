package com.pluginisland.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeContractTest {

    private fun validMap(): MutableMap<String, Any?> = mutableMapOf(
        IslandContract.KEY_VERSION to 1,
        IslandContract.KEY_ID to "active_transfer",
        IslandContract.KEY_MODE to "progress",
        IslandContract.KEY_TITLE to "Grid-Legends-@JoJaGame",
        IslandContract.KEY_SUBTITLE to "ZIP • 20% • 1.2 MB/s • 43m 16s left",
        IslandContract.KEY_CHIP to "20%",
        IslandContract.KEY_PROGRESS to 20,
        IslandContract.KEY_MAX to 100,
        IslandContract.KEY_COLOR to 0xFF2AABEE.toInt(),
        IslandContract.KEY_ONGOING to true,
        IslandContract.KEY_AUTO_HIDE_MS to 0L,
        IslandContract.KEY_KEEP_ACTIONS to true,
        IslandContract.KEY_SOURCE_LABEL to "AyuGram",
    )

    @Test
    fun parsesContractAndKeepsTextVerbatim() {
        val contract = IslandContract.fromMap(validMap())
        assertNotNull(contract)
        contract!!
        assertEquals("active_transfer", contract.id)
        assertEquals(IslandMode.PROGRESS, contract.mode)
        assertEquals("Grid-Legends-@JoJaGame", contract.title)
        assertEquals("ZIP • 20% • 1.2 MB/s • 43m 16s left", contract.subtitle)
        assertEquals("20%", contract.chip)
        assertEquals(20, contract.progress)
        assertEquals(100, contract.max)
        assertEquals(0xFF2AABEE.toInt(), contract.color)
        assertTrue(contract.ongoing)
        assertEquals(0L, contract.autoHideMs)
        assertTrue(contract.keepActions)
        assertEquals("AyuGram", contract.sourceLabel)
    }

    @Test
    fun speedTextIsNotParsedOrRewritten() {
        val map = validMap()
        map[IslandContract.KEY_SUBTITLE] = "4.6 MB/s"
        val contract = IslandContract.fromMap(map)!!
        assertEquals("4.6 MB/s", contract.subtitle)
        assertEquals(20, contract.progress)
    }

    @Test
    fun parsesAllModes() {
        for (mode in listOf("progress", "indeterminate", "timer", "status", "done", "cancel")) {
            val map = validMap().apply { put(IslandContract.KEY_MODE, mode) }
            val contract = IslandContract.fromMap(map)
            assertNotNull("mode $mode should parse", contract)
            assertEquals(mode, contract!!.mode.wireValue)
        }
    }

    @Test
    fun rejectInvalidVersionIdOrMode() {
        assertNull(IslandContract.fromMap(validMap().apply { remove(IslandContract.KEY_VERSION) }))
        assertNull(IslandContract.fromMap(validMap().apply { put(IslandContract.KEY_VERSION, 2) }))
        assertNull(IslandContract.fromMap(validMap().apply { put(IslandContract.KEY_ID, "  ") }))
        assertNull(IslandContract.fromMap(validMap().apply { put(IslandContract.KEY_MODE, "bogus") }))
        assertNull(IslandContract.fromMap(emptyMap()))
    }

    @Test
    fun appliesDefaultsAndClampsValues() {
        val minimal = mapOf(
            IslandContract.KEY_VERSION to 1,
            IslandContract.KEY_ID to "card",
            IslandContract.KEY_MODE to "progress",
            IslandContract.KEY_PROGRESS to 150,
        )
        val contract = IslandContract.fromMap(minimal)!!
        assertEquals(100, contract.max)
        assertEquals(100, contract.progress)
        assertEquals(IslandContract.DEFAULT_COLOR, contract.color)
        assertTrue(contract.ongoing)
        assertFalse(contract.keepActions)
        assertEquals(0L, contract.autoHideMs)

        val negative = IslandContract.fromMap(
            minimal + (IslandContract.KEY_PROGRESS to -5),
        )!!
        assertEquals(0, negative.progress)
    }

    @Test
    fun customMaxIsNormalizedForProgressStyle() {
        val map = validMap().apply {
            put(IslandContract.KEY_MAX, 200)
            put(IslandContract.KEY_PROGRESS, 50)
        }
        val contract = IslandContract.fromMap(map)!!
        assertEquals(25, contract.normalizedProgress)
    }

    @Test
    fun doneDefaultsToNotOngoing() {
        val map = validMap().apply {
            put(IslandContract.KEY_MODE, "done")
            put(IslandContract.KEY_PROGRESS, 100)
            remove(IslandContract.KEY_ONGOING)
        }
        val contract = IslandContract.fromMap(map)!!
        assertFalse(contract.ongoing)
        assertEquals(100, contract.normalizedProgress)
    }

    @Test
    fun acceptsMixedNumberTypesFromBundle() {
        val map = validMap().apply {
            put(IslandContract.KEY_VERSION, 1)
            put(IslandContract.KEY_PROGRESS, 75L)
            put(IslandContract.KEY_AUTO_HIDE_MS, 500)
            put(IslandContract.KEY_ONGOING, true)
        }
        val contract = IslandContract.fromMap(map)!!
        assertEquals(75, contract.progress)
        assertEquals(500L, contract.autoHideMs)
        assertTrue(contract.ongoing)
    }
}
