package com.pluginisland.bridge

/** Stable notification IDs keyed by package name + logical card ID. */
object NotificationIds {
    const val TEST_CARD_ID = 1

    fun forCard(packageName: String, islandId: String): Int {
        val input = "$packageName:$islandId"
        var hash = 0x811C9DC5.toInt() // FNV-1a 32-bit offset basis
        for (ch in input) {
            hash = hash xor ch.code
            hash *= 16777619
        }
        val positive = hash and 0x7FFFFFFF
        return 10_000 + (positive % 1_000_000)
    }
}
