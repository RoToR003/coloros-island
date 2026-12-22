package com.pluginisland.bridge

import android.os.Bundle

/** Reads Bridge Contract v1 keys from a notification extras bundle. */
fun islandContractFromBundle(bundle: Bundle?): IslandContract? {
    if (bundle == null) return null
    val map = HashMap<String, Any?>(IslandContract.ALL_KEYS.size)
    for (key in IslandContract.ALL_KEYS) {
        if (bundle.containsKey(key)) {
            @Suppress("DEPRECATION")
            map[key] = bundle.get(key)
        }
    }
    return IslandContract.fromMap(map)
}
