package com.v2ray.ang.ui.mobile.server

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DialModeCapabilityCacheTest {
    @Test
    fun standaloneTcpSpoofingAndOrdinaryFamiliesNeedInternetPermissionOnly() {
        val available = DialModeCapabilitySnapshot(
            internetPermission = true,
            rootGranted = false,
            tcpSpoofingHelperInstalled = false,
        )
        assertTrue(available.standardTcpModesAvailable)
        assertTrue(available.tcpSpoofingAvailable)
        assertFalse(available.tcpSpoofingCombinedAvailable)

        val noNetwork = available.copy(internetPermission = false)
        assertFalse(noNetwork.standardTcpModesAvailable)
        assertFalse(noNetwork.tcpSpoofingAvailable)
    }

    @Test
    fun explicitTcpSpoofingWithTtlOrOobNeedsRootAndTheHelper() {
        assertFalse(
            DialModeCapabilitySnapshot(true, rootGranted = false, tcpSpoofingHelperInstalled = true)
                .tcpSpoofingCombinedAvailable,
        )
        assertFalse(
            DialModeCapabilitySnapshot(true, rootGranted = true, tcpSpoofingHelperInstalled = false)
                .tcpSpoofingCombinedAvailable,
        )
        assertTrue(
            DialModeCapabilitySnapshot(true, rootGranted = true, tcpSpoofingHelperInstalled = true)
                .tcpSpoofingCombinedAvailable,
        )
    }
}
