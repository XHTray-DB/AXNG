package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnDashboardApiTest {
    @Test
    fun accountLinkOpensTheAccountsViewOnTheLocalDashboard() {
        assertEquals(
            "http://127.0.0.1:10820/app/login/abcDEF_123#accounts",
            buildFireVpnAccountsUrl("127.0.0.1:10820", "/app/login/abcDEF_123"),
        )
    }

    @Test
    fun accountLinkRejectsNonLoopbackAddressesAndUnexpectedPaths() {
        assertFalse(isValidFireVpnDashboardAddress("10.0.2.2:10820"))
        assertFalse(isValidFireVpnDashboardAddress("127.0.0.1:70000"))
        assertThrows(IllegalArgumentException::class.java) {
            buildFireVpnAccountsUrl("example.com:10820", "/app/login/code")
        }
        assertThrows(IllegalArgumentException::class.java) {
            buildFireVpnAccountsUrl("127.0.0.1:10820", "/app/login/../settings")
        }
    }

    @Test
    fun locationSelectionMapsToTheUpstreamSupportedModes() {
        assertEquals(FireVpnSelectionMode.RECOMMENDED, fireVpnSelectionMode(""))
        assertEquals(FireVpnSelectionMode.FASTEST, fireVpnSelectionMode("fastest"))
        assertEquals(FireVpnSelectionMode.MANUAL, fireVpnSelectionMode("US"))
    }

    @Test
    fun anAccountThatNeedsReauthenticationIsNotTreatedAsReady() {
        val snapshot = FireVpnDashboardSnapshot(
            accountCount = 1,
            enabledAccountCount = 1,
            accountsNeedingSignIn = 1,
            accountStateCode = "no_usable_account",
            selectedCountry = "",
            selectedLocationName = "",
            locations = emptyList(),
        )
        assertTrue(snapshot.needsAccountAttention)
    }
}
