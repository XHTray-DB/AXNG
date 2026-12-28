package com.v2ray.ang.core

import com.google.gson.JsonParser
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CustomProfileConfigOverlayTest {
    @Test
    fun profileOptionsOverlayPrimaryProxyAndPreserveCustomSockoptAndTlsFields() {
        val config = JsonParser.parseString(
            """{"remarks":"keep","outbounds":[{"tag":"proxy","protocol":"vless","streamSettings":{"network":"tcp","sockopt":{"mark":7,"tcpKeepAliveIdle":60},"tlsSettings":{"serverName":"example.test","cipherSuites":"old"}}},{"tag":"direct","protocol":"freedom"}],"customRoot":{"keep":true}}""",
        ).asJsonObject
        val profile = ProfileItem(
            configType = EConfigType.CUSTOM,
            dialMode = "ttl.auto",
            tcpUserTimeout = 7000,
            finalMask = """{"tcp":[{"type":"header","settings":{"value":"mask"}}]}""",
            cipherSuites = "TLS_AES_128_GCM_SHA256, TLS_CHACHA20_POLY1305_SHA256",
        )

        CustomProfileConfigOverlay.applyProfileOptions(config, profile)

        val proxy = config.getAsJsonArray("outbounds")[0].asJsonObject
        val stream = proxy.getAsJsonObject("streamSettings")
        val sockopt = stream.getAsJsonObject("sockopt")
        assertEquals(7, sockopt.get("mark").asInt)
        assertEquals(60, sockopt.get("tcpKeepAliveIdle").asInt)
        assertEquals("ttl.auto", sockopt.get("dialMode").asString)
        assertEquals(7000, sockopt.get("tcpUserTimeout").asInt)
        assertEquals("example.test", stream.getAsJsonObject("tlsSettings").get("serverName").asString)
        assertEquals(
            "TLS_AES_128_GCM_SHA256:TLS_CHACHA20_POLY1305_SHA256",
            stream.getAsJsonObject("tlsSettings").get("cipherSuites").asString,
        )
        assertEquals("mask", stream.getAsJsonObject("finalmask").getAsJsonArray("tcp")[0]
            .asJsonObject.getAsJsonObject("settings").get("value").asString)
        assertFalse(config.getAsJsonArray("outbounds")[1].asJsonObject.has("streamSettings"))
        assertTrue(config.getAsJsonObject("customRoot").get("keep").asBoolean)
    }

    @Test
    fun customVlessUsesGlobalMuxUnlessProfileOverrideDisablesIt() {
        val enabledConfig = JsonParser.parseString(
            """{"outbounds":[{"protocol":"vless","streamSettings":{"network":"tcp"},"settings":{"address":"keep"}}]}""",
        ).asJsonObject
        val inheritedProfile = ProfileItem.create(EConfigType.CUSTOM).apply {
            muxMaxInnerConns = 16
            muxXudpMaxInnerConns = 4
            muxXudpProxyUDP443 = "allow"
        }

        CustomProfileConfigOverlay.applyProfileOptions(enabledConfig, inheritedProfile, globalMuxEnabled = true)

        val enabledSettings = enabledConfig.getAsJsonArray("outbounds")[0].asJsonObject.getAsJsonObject("settings")
        assertEquals(16, enabledSettings.getAsJsonObject("multiplex").get("maxInnerConns").asInt)
        assertEquals(4, enabledSettings.getAsJsonObject("multiplex").get("xudpMaxInnerConns").asInt)
        assertEquals("keep", enabledSettings.get("address").asString)

        val disabledConfig = JsonParser.parseString(
            """{"outbounds":[{"protocol":"vless","streamSettings":{"network":"tcp"},"settings":{"multiplex":{"enabled":true}}}]}""",
        ).asJsonObject
        CustomProfileConfigOverlay.applyProfileOptions(
            disabledConfig,
            inheritedProfile.copy(muxEnabled = false),
            globalMuxEnabled = true,
        )

        assertFalse(disabledConfig.getAsJsonArray("outbounds")[0].asJsonObject
            .getAsJsonObject("settings").has("multiplex"))
    }

    @Test
    fun customJsonMuxIsPreservedWhenGlobalMuxIsOffAndNoProfileOverrideExists() {
        val config = JsonParser.parseString(
            """{"outbounds":[{"protocol":"vmess","settings":{"multiplex":{"customField":"keep"}}}]}""",
        ).asJsonObject

        CustomProfileConfigOverlay.applyProfileOptions(
            config,
            ProfileItem.create(EConfigType.CUSTOM),
            globalMuxEnabled = false,
        )

        val mux = config.getAsJsonArray("outbounds")[0].asJsonObject
            .getAsJsonObject("settings").getAsJsonObject("multiplex")
        assertEquals("keep", mux.get("customField").asString)
    }

    @Test
    fun customXdriveKeepsMandatoryMuxAndUnsupportedProtocolIsNotOverlaid() {
        val xdriveConfig = JsonParser.parseString(
            """{"outbounds":[{"protocol":"vless","streamSettings":{"network":"xdrive"},"settings":{}}]}""",
        ).asJsonObject
        val disabledProfile = ProfileItem.create(EConfigType.CUSTOM).apply {
            muxEnabled = false
            muxMaxInnerConns = 16
            muxXudpMaxInnerConns = 4
            muxXudpProxyUDP443 = "allow"
        }

        CustomProfileConfigOverlay.applyProfileOptions(xdriveConfig, disabledProfile)

        assertEquals(16, xdriveConfig.getAsJsonArray("outbounds")[0].asJsonObject
            .getAsJsonObject("settings").getAsJsonObject("multiplex").get("maxInnerConns").asInt)

        val unsupportedConfig = JsonParser.parseString(
            """{"outbounds":[{"protocol":"trojan","settings":{"multiplex":{"custom":true}}}]}""",
        ).asJsonObject
        CustomProfileConfigOverlay.applyProfileOptions(
            unsupportedConfig,
            ProfileItem.create(EConfigType.CUSTOM).apply { muxEnabled = true },
            globalMuxEnabled = true,
        )

        assertTrue(unsupportedConfig.getAsJsonArray("outbounds")[0].asJsonObject
            .getAsJsonObject("settings").getAsJsonObject("multiplex").get("custom").asBoolean)
    }

    @Test
    fun speedtestRemovesAppInjectedTunRoutingDnsAndMultiplexButKeepsCustomOutbounds() {
        val config = JsonParser.parseString(
            """{"inbounds":[{"tag":"tun","protocol":"tun"}],"routing":{"rules":[]},"dns":{},"fakedns":{},"stats":{},"policy":{},"outbounds":[{"protocol":"vmess","settings":{"multiplex":{"enabled":true},"address":"keep"}}],"customRoot":"keep"}""",
        ).asJsonObject

        CustomProfileConfigOverlay.prepareForSpeedtest(config)

        listOf("inbounds", "routing", "dns", "fakedns", "stats", "policy").forEach { key ->
            assertFalse(config.has(key), "expected $key to be omitted from a latency-test config")
        }
        val settings = config.getAsJsonArray("outbounds")[0].asJsonObject.getAsJsonObject("settings")
        assertFalse(settings.has("multiplex"))
        assertEquals("keep", settings.get("address").asString)
        assertEquals("keep", config.get("customRoot").asString)
    }

    @Test
    fun speedtestDialsFirstProxyRatherThanLeadingDirectOutbound() {
        val config = JsonParser.parseString(
            """{"outbounds":[{"tag":"direct","protocol":"freedom"},{"tag":"proxy","protocol":"vless"},{"tag":"other","protocol":"trojan"}]}""",
        ).asJsonObject

        CustomProfileConfigOverlay.prepareForSpeedtest(config)

        val outbounds = config.getAsJsonArray("outbounds")
        assertEquals(listOf("proxy", "direct", "other"), outbounds.map { it.asJsonObject.get("tag").asString })
    }

    @Test
    fun speedtestRetainsRequiredXdriveMultiplexing() {
        val config = JsonParser.parseString(
            """{"outbounds":[{"protocol":"vless","streamSettings":{"network":"xdrive"},"settings":{"multiplex":{"enabled":true}}}]}""",
        ).asJsonObject

        CustomProfileConfigOverlay.prepareForSpeedtest(config)

        assertTrue(config.getAsJsonArray("outbounds")[0].asJsonObject.getAsJsonObject("settings").has("multiplex"))
    }
}
