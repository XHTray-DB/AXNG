package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnDashboardContractsTest {
    @Test
    fun dashboardAddressAcceptsOnlyLoopbackWithValidPort() {
        assertTrue(isValidFireVpnDashboardAddress("127.0.0.1:1080"))
        assertTrue(isValidFireVpnDashboardAddress("127.0.0.1:65535"))
        assertFalse(isValidFireVpnDashboardAddress("0.0.0.0:1080"))
        assertFalse(isValidFireVpnDashboardAddress("192.168.1.2:1080"))
        assertFalse(isValidFireVpnDashboardAddress("127.0.0.1:0"))
        assertFalse(isValidFireVpnDashboardAddress("127.0.0.1:65536"))
    }

    @Test
    fun signInNavigationStaysOnHttpsAuthenticationOrigin() {
        assertTrue(isAllowedFireVpnLoginUrl("https://accounts.firefox.com/signin"))
        assertTrue(isAllowedFireVpnLoginUrl("https://accounts.firefox.com:443/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("http://accounts.firefox.com/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://example.com/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://accounts.firefox.com.evil.test/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://user@accounts.firefox.com/signin"))
    }

    @Test
    fun dashboardTimestampParserHandlesUtcAndOffsetTimestamps() {
        val utc = parseFireVpnTimestampMillis("2026-12-27T00:00:00Z")
        val offset = parseFireVpnTimestampMillis("2026-12-27T03:30:00+03:30")
        assertNotNull(utc)
        assertEquals(utc, offset)
        assertNull(parseFireVpnTimestampMillis("not-a-timestamp"))
    }
}
