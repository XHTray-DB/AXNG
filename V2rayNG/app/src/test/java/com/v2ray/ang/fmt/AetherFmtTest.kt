package com.v2ray.ang.fmt

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.util.JsonUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class AetherFmtTest {

    @Test
    fun parseFlatQueryAetherLinkIntoRuntimeConfig() {
        val uri = "aether://aether.example.com:1701?protocol=masque&scan=balanced&ip=v4&transport=h3&sni=www.example.com&opener=stun&fingerprint=semi-python&psiphon=chain&psiphon_mode=auto&region=NL#Flat%20Aether"
        val profile = AetherFmt.parse(uri)

        assertNotNull(profile)
        profile!!
        assertEquals(EConfigType.AETHER, profile.configType)
        assertEquals("Flat Aether", profile.remarks)
        val config = JsonUtil.parseString(profile.aetherConfig)
        assertNotNull(config)
        config!!
        assertEquals("masque", config["protocol"].asString)
        assertEquals("balanced", config["scan"].asString)
        assertEquals("v4", config["ip"].asString)
        assertEquals("h3", config["transport"].asString)
        assertEquals("www.example.com", config["masqueSni"].asString)
        assertEquals("stun", config["opener"].asString)
        assertEquals("semi-python", config["fingerprint"].asString)
        assertEquals("chain", config["psiphon"].asString)
        assertEquals("auto", config["psiphonMode"].asString)
        assertEquals("NL", config["psiphonRegion"].asString)
        assertEquals("aether.example.com", config["address"].asString)
        assertEquals("1701", config["port"].asString)
        assertEquals("127.0.0.1", profile.server)
        assertEquals("10819", profile.serverPort)
        assertEquals(
            AetherTcpProbeEndpoint("aether.example.com", 1701),
            AetherFmt.resolveTcpProbeEndpoint(profile.aetherConfig),
        )
    }

    @Test
    fun aetherEndpointRequiresACompleteValidAddressAndPort() {
        assertNull(AetherFmt.resolveTcpProbeEndpoint("""{"protocol":"masque","address":"peer.test"}"""))
        assertNull(AetherFmt.resolveTcpProbeEndpoint("""{"protocol":"masque","address":"peer.test","port":"70000"}"""))
        assertNull(AetherFmt.resolveTcpProbeEndpoint("""{"protocol":"masque","address":"peer test","port":"443"}"""))
    }

    @Test
    fun chainedAetherProtocolsUseTheOuterPeerInsteadOfAddressAndPort() {
        val endpoint = AetherFmt.resolveTcpProbeEndpoint(
            """{"protocol":"gool","address":"local.invalid","port":"10819","wiwOuter":"198.51.100.7:443","wiwInner":"192.0.2.10:1701"}""",
        )
        assertEquals(AetherTcpProbeEndpoint("198.51.100.7", 443), endpoint)
        assertNull(
            AetherFmt.resolveTcpProbeEndpoint(
                """{"protocol":"mim","address":"peer.invalid","port":"443","wiwOuter":"peer.test:nope"}""",
            ),
        )
    }

    @Test
    fun parseJsonConfigAetherLinkRemainsSupported() {
        val json = """{"protocol":"masque","address":"json.example.com","port":"443"}"""
        val encoded = URLEncoder.encode(json, StandardCharsets.UTF_8.name())
        val profile = AetherFmt.parse("aether://127.0.0.1:1080?c=$encoded#Json")

        assertNotNull(profile)
        profile!!
        assertEquals(EConfigType.AETHER, profile.configType)
        assertEquals(json, profile.aetherConfig)
    }

    @Test
    fun parseFlatQueryAetherWithQueryAddress() {
        val profile: ProfileItem? = AetherFmt.parse(
            "aether://?protocol=masque&address=peer.example.com&port=443&transport=h2"
        )

        assertNotNull(profile)
        val config = JsonUtil.parseString(profile!!.aetherConfig)
        assertEquals("peer.example.com", config?.get("address")?.asString)
        assertEquals("443", config?.get("port")?.asString)
    }
}
