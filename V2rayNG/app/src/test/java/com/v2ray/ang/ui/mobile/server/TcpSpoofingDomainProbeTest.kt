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

    @Test
    fun selectedAddressUsesFastestEligibleAddressAndFallsBackToFirstAttempt() {
        val results = listOf(
            TcpSpoofingProbeResult("auth.vercel.com", "2001:db8::9", 4),
            TcpSpoofingProbeResult("auth.vercel.com", "203.0.113.9", null),
            TcpSpoofingProbeResult("static.cloudflareinsights.com", "203.0.113.4", null),
        )

        assertEquals("203.0.113.9", TcpSpoofingDomainProbe.selectAddress(results, ipv4Only = true)?.address)
        assertEquals("2001:db8::9", TcpSpoofingDomainProbe.selectAddress(results, ipv4Only = false)?.address)
    }

    @Test
    fun selectedAddressKeepsFirstIpWhenEveryProbeFails() {
        val selection = TcpSpoofingDomainProbe.selectAddress(
            listOf(
                TcpSpoofingProbeResult("auth.vercel.com", "2001:db8::9", null),
                TcpSpoofingProbeResult("auth.vercel.com", "203.0.113.9", null),
            ),
            ipv4Only = false,
        )

        assertEquals("2001:db8::9", selection?.address)
        assertEquals(true, selection?.usedFallback)
    }

    @Test
    fun selectedAddressKeepsTheFirstDomainWhenDnsReturnsNoIp() {
        val results = listOf(
            TcpSpoofingProbeResult("auth.vercel.com", null, null),
            TcpSpoofingProbeResult("static.cloudflareinsights.com", null, null),
        )

        assertEquals("auth.vercel.com", TcpSpoofingDomainProbe.selectAddress(results, ipv4Only = false)?.address)
    }

    @Test
    fun decoyProbePreservesTheRequestedFourDomainsAndSkipsHexTargets() {
        assertEquals(
            listOf("chatgpt.com", "grok.com", "hcapcha.com", "linkedin.com"),
            TcpSpoofingDomainProbe.decoyDomains(
                "Decoy222.clienthello.auto.chatgpt.com|grok.com|hcapcha.com|linkedin.com",
            ),
        )
        assertEquals(
            listOf("chatgpt.com", "grok.com"),
            TcpSpoofingDomainProbe.decoyDomains(
                "Decoy222.hostname.auto.chatgpt.com||Decoy222.strict.fullhello.auto.grok.com;ttl.auto",
            ),
        )
        assertEquals(emptyList<String>(), TcpSpoofingDomainProbe.decoyDomains("Decoy222.hex.auto.160301000100"))
    }
}
