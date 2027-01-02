package com.v2ray.ang.core

import com.google.gson.JsonParser
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AetherScanRunnerTest {
    @Test
    fun endpointParserAcceptsFreshSelectionMessages() {
        assertEquals(
            AetherScanRunner.Endpoint("1.2.3.4", "2408"),
            AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 1.2.3.4:2408 (rtt 35ms)"),
        )
        assertEquals(
            AetherScanRunner.Endpoint("2606:4700:100::1", "443"),
            AetherScanRunner.parseEndpointLine("[+] selected MASQUE gateway [2606:4700:100::1]:443 (rtt 42ms)"),
        )
        assertEquals(
            AetherScanRunner.Endpoint("1.1.1.1", "443", "[2606:4700::1]:8443"),
            AetherScanRunner.parseEndpointLine("[+] using cloudflare edge 1.1.1.1:443 (outer) and [2606:4700::1]:8443 (inner)"),
        )
        assertEquals(
            AetherScanRunner.Endpoint("1.1.1.1", "443", "[2606:4700::1]:8443"),
            AetherScanRunner.parseEndpointLine("[+] masque-in-masque ready: 1.1.1.1:443 (outer) and [2606:4700::1]:8443 (inner)"),
        )
        assertEquals(
            AetherScanRunner.Endpoint("2606:4700:100::1", "443", "[2606:4700::1]:8443"),
            AetherScanRunner.parseEndpointLine("[+] using cloudflare edge [2606:4700:100::1]:443 (outer) and [2606:4700::1]:8443 (inner)"),
        )
    }

    @Test
    fun endpointParserRejectsCachedGatewayNoticesAndMalformedLines() {
        assertNull(AetherScanRunner.parseEndpointLine("[+] cached gateway 1.2.3.4:2408 still works; skipping scan"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 999.2.3.4:2408"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected MASQUE gateway [1:2:3:4:5:6:7::8]:443"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 1.2.3.4:0"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 1.2.3.4:65536"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 1.2.3.4:123456 (rtt 20ms)"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 1.2.3.4:12345suffix"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected WireGuard endpoint 1.2.3.4:2408 (cached gateway)"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] endpoint 1.2.3.4:2408"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] using cloudflare edge 1.2.3.4:443", "mim"))
        assertNull(AetherScanRunner.parseEndpointLine("[+] selected MASQUE gateway 1.2.3.4:443 (rtt 20ms)", "gool"))
    }

    @Test
    fun scanArgsAlwaysReplaceQuickReconnectWithFreshScanMode() {
        val result = AetherScanRunner.freshScanArgs(
            listOf(
                "--scan", "balanced", "--quick-reconnect", "--psiphon-only", "--psiphon-region", "US",
                "--psiphon-config", "/private/psiphon.json", "--tor-dir", "/private/tor",
                "--tor-pt-dir", "/private/pt", "--native-lib-dir", "/private/lib",
                "--tor-bridge", "obfs4 1.2.3.4:443", "--config", "aether.toml",
            ),
        )
        assertEquals(listOf("--scan", "balanced", "--config", "aether.toml", "--no-quick-reconnect"), result)
    }

    @Test
    fun scannerFlagsIgnoreCustomEndpointAndProtocolOverrides() {
        val config = JsonParser.parseString(
            """{"protocol":"mim","extra":"--protocol wg --mim-outer 1.2.3.4:443 --mim-inner 5.6.7.8:443 --peer 9.9.9.9:443"}""",
        ).asJsonObject
        val args = AetherRunner.flags(config, "aether.toml", includeExtra = false)
        val protocolIndex = args.indexOf("--protocol")

        assertEquals("mim", args[protocolIndex + 1])
        assertFalse(args.contains("--mim-outer"))
        assertFalse(args.contains("--mim-inner"))
        assertFalse(args.contains("--peer"))
    }

    @Test
    fun manualPeerParserRejectsInvalidIpAndPortValues() {
        assertNull(AetherRunner.endpoint("999.1.2.3:443"))
        assertNull(AetherRunner.endpoint("1.2.3.4:0"))
        assertNull(AetherRunner.endpoint("1.2.3.4:65536"))
        assertNull(AetherRunner.endpoint("[1:2:3:4:5:6:7::8]:443"))
        assertEquals("[2606:4700::1]:443", AetherRunner.endpoint("[2606:4700::1]:443"))
    }

    @Test
    fun configuredAetherPeersUseRemoteAddressAndKeepIpv6Formatting() {
        val profile = aetherProfile(
            """{"protocol":"gool","wiwOuter":"192.0.2.1:443","wiwInner":"[2606:4700::1]:8443"}""",
        )

        assertEquals(
            listOf(
                AetherRunner.ConfiguredEndpoint("192.0.2.1", 443),
                AetherRunner.ConfiguredEndpoint("2606:4700::1", 8443),
            ),
            AetherRunner.configuredEndpoints(profile),
        )
        assertEquals("192.0.2.1:443 → [2606:4700::1]:8443", AetherRunner.configuredEndpointText(profile))
        assertEquals(AetherRunner.ConfiguredEndpoint("192.0.2.1", 443), AetherRunner.tcpingEndpoint(profile))
    }

    @Test
    fun configuredAetherPeerNeverFallsBackToTheLocalSocksListener() {
        val profile = aetherProfile("").apply {
            server = "127.0.0.1"
            serverPort = "10819"
        }

        assertEquals(emptyList<AetherRunner.ConfiguredEndpoint>(), AetherRunner.configuredEndpoints(profile))
        assertNull(AetherRunner.configuredEndpointText(profile))
        assertNull(AetherRunner.tcpingEndpoint(profile))

        profile.aetherConfig = "{malformed"
        assertEquals(emptyList<AetherRunner.ConfiguredEndpoint>(), AetherRunner.configuredEndpoints(profile))
        assertNull(AetherRunner.configuredEndpointText(profile))
        assertNull(AetherRunner.tcpingEndpoint(profile))
    }

    @Test
    fun invalidConfiguredAetherPeersAreNotDisplayedOrProbed() {
        val profile = aetherProfile("""{"protocol":"wg","address":"999.1.2.3","port":"65536"}""")

        assertEquals(emptyList<AetherRunner.ConfiguredEndpoint>(), AetherRunner.configuredEndpoints(profile))
        assertNull(AetherRunner.configuredEndpointText(profile))
        assertNull(AetherRunner.tcpingEndpoint(profile))
    }

    private fun aetherProfile(config: String) = ProfileItem(configType = EConfigType.AETHER).apply { aetherConfig = config }

    @Test
    fun commandBuilderRejectsInvalidFixedPeer() {
        val invalid = JsonParser.parseString("""{"protocol":"wg","address":"999.1.2.3","port":"443"}""").asJsonObject
        val valid = JsonParser.parseString("""{"protocol":"wg","address":"1.2.3.4","port":"443"}""").asJsonObject
        assertEquals(false, AetherRunner.flags(invalid).contains("--peer"))
        assertEquals(true, AetherRunner.flags(valid).contains("--peer"))
    }
}
