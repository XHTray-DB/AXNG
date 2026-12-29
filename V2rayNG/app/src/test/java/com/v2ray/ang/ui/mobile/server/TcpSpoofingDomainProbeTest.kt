package com.v2ray.ang.ui.mobile.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TcpSpoofingDomainProbeTest {
    @Test
    fun fastestChoosesTheLowestLatencyUsableIp() {
        val results = listOf(
            TcpSpoofingProbeResult("auth.vercel.com", "203.0.113.9", 84),
            TcpSpoofingProbeResult("auth.vercel.com", "2001:db8::9", 4),
            TcpSpoofingProbeResult("auth.vercel.com", "203.0.113.4", 31),
            TcpSpoofingProbeResult("static.cloudflareinsights.com", "203.0.113.7", null),
            TcpSpoofingProbeResult("security.vercel.com", null, null),
        )

        assertEquals(results[2], TcpSpoofingDomainProbe.fastest(results))
    }

    @Test
    fun fastestReturnsNullWhenNoAddressCompletesTheProbe() {
        assertNull(
            TcpSpoofingDomainProbe.fastest(
                listOf(
                    TcpSpoofingProbeResult("auth.vercel.com", "203.0.113.9", null),
                    TcpSpoofingProbeResult("security.vercel.com", "2001:db8::9", 4),
                    TcpSpoofingProbeResult("security.vercel.com", null, null),
                ),
            ),
        )
    }
}
