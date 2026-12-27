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
    fun signInNavigationAllowsThePinnedMozillaGoogleAndAppleHosts() {
        assertTrue(isAllowedFireVpnLoginUrl("https://accounts.firefox.com/signin"))
        assertTrue(isAllowedFireVpnLoginUrl("https://accounts.firefox.com:443/signin"))
        assertTrue(isAllowedFireVpnLoginUrl("https://accounts.firefox.com/post_verify/third_party_auth/callback"))
        assertTrue(isAllowedFireVpnLoginUrl("https://cdn.accounts.firefox.com/signin"))
        assertTrue(isAllowedFireVpnLoginUrl("https://accounts.mozilla.net/signin"))
        listOf(
            "accounts.google.com",
            "accounts.youtube.com",
            "apis.google.com",
            "play.google.com",
            "www.google.com",
            "ssl.gstatic.com",
            "www.gstatic.com",
            "fonts.gstatic.com",
            "fonts.googleapis.com",
            "lh3.googleusercontent.com",
            "appleid.apple.com",
            "appleid.cdn-apple.com",
            "idmsa.apple.com",
            "iforgot.apple.com",
            "www.apple.com",
        ).forEach { host ->
            assertTrue(isAllowedFireVpnLoginUrl("https://$host/auth/authorize"), host)
        }
        assertTrue(isAllowedFireVpnLoginUrl("https://appleid.apple.com:443/auth/authorize"))
        assertFalse(isAllowedFireVpnLoginUrl("http://accounts.firefox.com/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://example.com/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://accounts.firefox.com.evil.test/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://evil.firefox.com.example.test/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://appleid.apple.com.evil.test/auth/authorize"))
        assertFalse(isAllowedFireVpnLoginUrl("https://accounts.google.com.evil.test/auth/authorize"))
        assertFalse(isAllowedFireVpnLoginUrl("https://user@accounts.firefox.com/signin"))
        assertFalse(isAllowedFireVpnLoginUrl("https://accounts.google.com:444/auth/authorize"))
        assertFalse(isAllowedFireVpnLoginUrl("https://appleid.apple.com:444/auth/authorize"))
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
