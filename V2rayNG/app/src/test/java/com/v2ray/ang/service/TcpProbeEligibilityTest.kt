package com.v2ray.ang.service

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TcpProbeEligibilityTest {
    @Test
    fun customJsonTcpOutboundIsEligibleWhenSelectedEndpointMatchesProfile() {
        assertTrue(
            isTcpProbeTargetSupported(
                ProfileItem(
                    configType = EConfigType.CUSTOM,
                    server = "custom.example.test",
                    serverPort = "443",
                ),
                customJson(
                    """
                    {"outbounds":[
                      {"protocol":"freedom","settings":{}},
                      {"protocol":"vless","settings":{"address":"custom.example.test","port":443},
                       "streamSettings":{"network":"tcp","tlsSettings":{"alpn":["h2","http/1.1"]}}}
                    ]}
                    """.trimIndent(),
                ),
            ),
        )
    }

    @Test
    fun customJsonTargetRejectsMissingRawConfigBadEndpointAndProfileEndpointMismatch() {
        assertFalse(isTcpProbeTargetSupported(ProfileItem(configType = EConfigType.CUSTOM, server = null, serverPort = "443")))
        assertFalse(isTcpProbeTargetSupported(ProfileItem(configType = EConfigType.CUSTOM, server = "host.test", serverPort = "70000")))
        assertFalse(
            isTcpProbeTargetSupported(
                ProfileItem(configType = EConfigType.CUSTOM, server = "host.test", serverPort = "443"),
            ),
        )
        assertFalse(
            isTcpProbeTargetSupported(
                ProfileItem(configType = EConfigType.CUSTOM, server = "other.test", serverPort = "443"),
                customJson("""{"outbounds":[{"protocol":"vless","settings":{"address":"host.test","port":443}}]}"""),
            ),
        )
    }

    @Test
    fun customJsonUdpOnlyAndQuicH3OutboundsAreExcluded() {
        assertFalse(customTargetIsEligible("hysteria2", "udp.example.test", 443))
        assertFalse(customTargetIsEligible("hysteria", "udp.example.test", 443))
        assertFalse(customTargetIsEligible("wireguard", "udp.example.test", 443, peerEndpoint = "udp.example.test:443"))
        assertFalse(customTargetIsEligible("masque", "udp.example.test", 443))
        assertFalse(customTargetIsEligible("vless", "udp.example.test", 443, network = "quic"))
        assertFalse(customTargetIsEligible("vless", "udp.example.test", 443, network = "h3"))
        assertFalse(customTargetIsEligible("vless", "udp.example.test", 443, alpn = "h3,h3-29"))
    }

    @Test
    fun customJsonRecognizesOtherTcpCapableOutbounds() {
        assertTrue(customTargetIsEligible("vmess", "tcp.example.test", 8443))
        assertTrue(customTargetIsEligible("trojan", "tcp.example.test", 8443, network = "grpc"))
    }

    @Test
    fun unsupportedComplexAndUdpProfileTypesRemainExcluded() {
        assertFalse(isTcpProbeTargetSupported(ProfileItem(configType = EConfigType.HYSTERIA2, server = "host.test", serverPort = "443")))
        assertFalse(isTcpProbeTargetSupported(ProfileItem(configType = EConfigType.WIREGUARD, server = "host.test", serverPort = "443")))
    }

    @Test
    fun aetherUsesItsConfiguredRemotePeerAndRejectsMissingEndpoints() {
        val profile = ProfileItem(
            configType = EConfigType.AETHER,
            server = "127.0.0.1",
            serverPort = "10819",
            aetherConfig = """{"protocol":"masque","address":"162.159.199.2","port":"1701"}""",
        )
        assertTrue(isTcpProbeTargetSupported(profile))
        assertEquals(TcpProbeTarget("162.159.199.2", 1701), resolveTcpProbeTarget(profile))
        assertFalse(
            isTcpProbeTargetSupported(
                profile.copy(aetherConfig = """{"protocol":"masque","address":"162.159.199.2"}"""),
            ),
        )
    }

    private fun customTargetIsEligible(
        protocol: String,
        host: String,
        port: Int,
        network: String? = null,
        alpn: String? = null,
        peerEndpoint: String? = null,
    ): Boolean {
        val profile = ProfileItem(configType = EConfigType.CUSTOM, server = host, serverPort = port.toString())
        val settings = if (protocol.equals("wireguard", ignoreCase = true)) {
            "\"peers\":[{\"endpoint\":\"${peerEndpoint ?: "$host:$port"}\"}]"
        } else {
            "\"address\":\"$host\",\"port\":$port"
        }
        val streamSettings = buildList {
            network?.let { add("\"network\":\"$it\"") }
            alpn?.let { add("\"tlsSettings\":{\"alpn\":[${it.split(',').joinToString(",") { value -> "\"$value\"" }}]}") }
        }.joinToString(",").takeIf { it.isNotEmpty() }?.let { ",\"streamSettings\":{$it}" }.orEmpty()
        val raw = """{"outbounds":[{"protocol":"$protocol","settings":{$settings}$streamSettings}]}"""
        return isTcpProbeTargetSupported(profile, raw)
    }

    private fun customJson(value: String): String = value
}
