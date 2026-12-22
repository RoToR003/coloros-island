package com.pluginisland.bridge

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgePolicyTest {
    private val own = "com.pluginisland.bridge"
    private val defaults = BridgeSettings()

    @Test
    fun acceptsSupportedPackagesAndAnyContractByDefault() {
        assertTrue(BridgePolicy.shouldAcceptContract(BridgePolicy.AYUGRAM_PACKAGE, own, defaults))
        assertTrue(BridgePolicy.shouldAcceptContract(BridgePolicy.EXTERAGRAM_PACKAGE, own, defaults))
        assertTrue(BridgePolicy.shouldAcceptContract("org.example.future", own, defaults))
    }

    @Test
    fun neverProcessesOwnPackage() {
        assertFalse(BridgePolicy.shouldAcceptContract(own, own, defaults))
        assertFalse(BridgePolicy.shouldMirrorGeneric(own, own, defaults.copy(mirrorGeneric = true)))
    }

    @Test
    fun masterSwitchDisablesEverything() {
        val disabled = defaults.copy(enabled = false)
        assertFalse(BridgePolicy.shouldAcceptContract(BridgePolicy.AYUGRAM_PACKAGE, own, disabled))
        assertFalse(BridgePolicy.shouldAcceptContract("org.example.future", own, disabled))
        assertFalse(BridgePolicy.shouldMirrorGeneric("org.example.legacy", own, disabled.copy(mirrorGeneric = true)))
    }

    @Test
    fun packageTogglesGateKnownApps() {
        val onlyAny = defaults.copy(allowAyugram = false)
        assertFalse(BridgePolicy.shouldAcceptContract(BridgePolicy.AYUGRAM_PACKAGE, own, onlyAny))
        assertTrue(BridgePolicy.shouldAcceptContract(BridgePolicy.EXTERAGRAM_PACKAGE, own, onlyAny))

        val noExtera = defaults.copy(allowExteragram = false)
        assertFalse(BridgePolicy.shouldAcceptContract(BridgePolicy.EXTERAGRAM_PACKAGE, own, noExtera))
        assertTrue(BridgePolicy.shouldAcceptContract(BridgePolicy.AYUGRAM_PACKAGE, own, noExtera))
    }

    @Test
    fun anyContractToggleOnlyAffectsOtherPackages() {
        val noAny = defaults.copy(allowAnyContract = false)
        assertFalse(BridgePolicy.shouldAcceptContract("org.example.future", own, noAny))
        assertTrue(BridgePolicy.shouldAcceptContract(BridgePolicy.AYUGRAM_PACKAGE, own, noAny))
        assertTrue(BridgePolicy.shouldAcceptContract(BridgePolicy.EXTERAGRAM_PACKAGE, own, noAny))
    }

    @Test
    fun genericMirrorIsOffByDefault() {
        assertFalse(BridgePolicy.shouldMirrorGeneric("com.legacy.app", own, defaults))
        assertTrue(
            BridgePolicy.shouldMirrorGeneric(
                "com.legacy.app",
                own,
                defaults.copy(mirrorGeneric = true),
            ),
        )
    }
}
