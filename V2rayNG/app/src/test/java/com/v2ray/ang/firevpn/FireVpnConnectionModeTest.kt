package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnConnectionModeTest {
    @Test
    fun storedModesChooseTheExpectedConnectionPath() {
        assertEquals(FireVpnConnectionMode.VPN_TUNNEL, FireVpnConnectionMode.fromStoredValue("vpn"))
        assertEquals(FireVpnConnectionMode.PROXY_ONLY, FireVpnConnectionMode.fromStoredValue("proxy"))
        assertEquals(FireVpnConnectionMode.VPN_TUNNEL, FireVpnConnectionMode.fromStoredValue("unknown"))
        assertTrue(FireVpnConnectionMode.VPN_TUNNEL.requiresAndroidVpnPermission())
        assertTrue(FireVpnConnectionMode.VPN_TUNNEL.establishesAndroidVpnInterface())
        assertFalse(FireVpnConnectionMode.PROXY_ONLY.requiresAndroidVpnPermission())
        assertFalse(FireVpnConnectionMode.PROXY_ONLY.establishesAndroidVpnInterface())
    }

    @Test
    fun lanListenerRequiresCredentialsAndApi37LocalNetworkPermission() {
        assertTrue(fireVpnProxyListenerIsLoopback("127.0.0.1:10810"))
        assertTrue(fireVpnProxyListenerIsLoopback("[::1]:10810"))
        assertFalse(fireVpnProxyListenerIsLoopback("0.0.0.0:10810"))
        assertFalse(fireVpnProxyListenerIsLoopback("192.168.1.5:10810"))

        assertFalse(fireVpnProxyLanSharingAllowed("0.0.0.0:10810", "", false, 37, true))
        assertTrue(fireVpnProxyLanSharingAllowed("0.0.0.0:10810", "axng", true, 36, false))
        assertFalse(fireVpnProxyLanSharingAllowed("0.0.0.0:10810", "axng", true, 37, false))
        assertTrue(fireVpnProxyLanSharingAllowed("0.0.0.0:10810", "axng", true, 37, true))
        assertTrue(fireVpnProxyLanSharingAllowed("127.0.0.1:10810", "", false, 37, false))
    }

    @Test
    fun onlyAnEnabledActiveReadyAccountCountsAsReady() {
        val ready = account(active = true, enabled = true, status = "ready")
        assertTrue(fireVpnHasActiveReadyAccount(listOf(ready)))
        assertFalse(fireVpnHasActiveReadyAccount(listOf(account(active = false, enabled = true, status = "ready"))))
        assertFalse(fireVpnHasActiveReadyAccount(listOf(account(active = true, enabled = false, status = "ready"))))
        assertFalse(fireVpnHasActiveReadyAccount(listOf(account(active = true, enabled = true, status = "reauth_required"))))
        assertFalse(fireVpnHasActiveReadyAccount(emptyList()))
    }

    private fun account(active: Boolean, enabled: Boolean, status: String) = FireVpnAccount(
        id = "test-account",
        email = "test@example.invalid",
        name = "Test account",
        enabled = enabled,
        active = active,
        status = status,
        reasonCode = "",
        quotaUnlimited = false,
        quotaLimitBytes = 0L,
        quotaRemainingBytes = 0L,
        quotaResetAtMillis = null,
    )
}
