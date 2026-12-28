package com.v2ray.ang.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.V2rayConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IranDirectRoutingTest {
    @Test
    fun unifiedRoutingKeepsDnsFirstAndAddsIndependentIranDomainAndIpRules() {
        val dnsRule = V2rayConfig.RoutingBean.RulesBean(
            outboundTag = AppConfig.TAG_PROXY,
            inboundTag = listOf(AppConfig.TAG_DNS),
        )
        val userRule = V2rayConfig.RoutingBean.RulesBean(
            outboundTag = AppConfig.TAG_PROXY,
            domain = listOf("example.org"),
        )
        val config = V2rayConfig(
            log = V2rayConfig.LogBean(),
            inbounds = arrayListOf(),
            outbounds = arrayListOf(V2rayConfig.OutboundBean(tag = AppConfig.TAG_PROXY, protocol = "vmess")),
            routing = V2rayConfig.RoutingBean(
                domainStrategy = "AsIs",
                rules = arrayListOf(userRule, dnsRule),
            ),
        )

        IranDirectRouting.apply(config)
        val domainRule = config.routing.rules[1]
        val ipRule = config.routing.rules[2]
        assertEquals(listOf(dnsRule, domainRule, ipRule, userRule), config.routing.rules)
        assertEquals(AppConfig.TAG_DIRECT, domainRule.outboundTag)
        assertEquals(listOf("geosite:ir", "ext:iran.dat:ir"), IranDirectRouting.iranDomains)
        assertEquals(IranDirectRouting.iranDomains, domainRule.domain)
        assertTrue(domainRule.ip.isNullOrEmpty())
        assertEquals(AppConfig.TAG_DIRECT, ipRule.outboundTag)
        assertEquals(listOf("geoip:ir", "geoip:private"), IranDirectRouting.iranIps)
        assertEquals(IranDirectRouting.iranIps, ipRule.ip)
        assertTrue(ipRule.domain.isNullOrEmpty())
        assertEquals(1, config.outbounds.count { it.tag == AppConfig.TAG_DIRECT && it.protocol == "freedom" })

        IranDirectRouting.apply(config)
        assertEquals(listOf(dnsRule, domainRule, ipRule, userRule), config.routing.rules)
        assertEquals(1, config.outbounds.count { it.tag == AppConfig.TAG_DIRECT && it.protocol == "freedom" })
    }

    @Test
    fun existingNonFreedomDirectTagDoesNotReceiveIranRules() {
        val conflictingDirect = V2rayConfig.OutboundBean(tag = AppConfig.TAG_DIRECT, protocol = "blackhole")
        val config = V2rayConfig(
            log = V2rayConfig.LogBean(),
            inbounds = arrayListOf(),
            outbounds = arrayListOf(
                V2rayConfig.OutboundBean(tag = AppConfig.TAG_PROXY, protocol = "vmess"),
                conflictingDirect,
            ),
            routing = V2rayConfig.RoutingBean(domainStrategy = "AsIs", rules = arrayListOf()),
        )

        IranDirectRouting.apply(config)

        assertEquals("blackhole", conflictingDirect.protocol)
        assertEquals("iran-direct", config.routing.rules.first().outboundTag)
        assertTrue(config.outbounds.any { it.tag == "iran-direct" && it.protocol == "freedom" })
        assertTrue(config.routing.rules.all { it.outboundTag == "iran-direct" })
    }

    @Test
    fun legacyCombinedIranRuleIsReplacedByIndependentMatches() {
        val legacyRule = V2rayConfig.RoutingBean.RulesBean(
            outboundTag = AppConfig.TAG_DIRECT,
            domain = IranDirectRouting.iranDomains,
            ip = IranDirectRouting.iranIps,
        )
        val config = V2rayConfig(
            log = V2rayConfig.LogBean(),
            inbounds = arrayListOf(),
            outbounds = arrayListOf(V2rayConfig.OutboundBean(tag = AppConfig.TAG_DIRECT, protocol = "freedom")),
            routing = V2rayConfig.RoutingBean(domainStrategy = "AsIs", rules = arrayListOf(legacyRule)),
        )

        IranDirectRouting.apply(config)

        assertEquals(2, config.routing.rules.size)
        assertEquals(IranDirectRouting.iranDomains, config.routing.rules[0].domain)
        assertTrue(config.routing.rules[0].ip.isNullOrEmpty())
        assertEquals(IranDirectRouting.iranIps, config.routing.rules[1].ip)
        assertTrue(config.routing.rules[1].domain.isNullOrEmpty())
    }

    @Test
    fun customJsonRoutingKeepsDnsAndUserRulesAndAddsSeparateIranRulesOnce() {
        val dnsRule = JsonObject().apply {
            addProperty("type", "field")
            addProperty("port", "53")
            add("inboundTag", JsonArray().apply { add(AppConfig.TAG_DNS) })
        }
        val userRule = JsonObject().apply {
            addProperty("type", "field")
            addProperty("outboundTag", AppConfig.TAG_PROXY)
            add("domain", JsonArray().apply { add("example.org") })
        }
        val config = JsonParser.parseString(
            """{"outbounds":[{"tag":"proxy","protocol":"vmess"}],"routing":{"domainStrategy":"AsIs","note":"keep","rules":[${userRule},${dnsRule}]}}""",
        ).asJsonObject

        IranDirectRouting.applyCustomConfig(config)
        val routing = config.getAsJsonObject("routing")
        val rules = routing.getAsJsonArray("rules")
        assertEquals(4, rules.size())
        assertEquals(dnsRule, rules[0])
        val domainRule = rules[1].asJsonObject
        val ipRule = rules[2].asJsonObject
        assertEquals(AppConfig.TAG_DIRECT, domainRule.get("outboundTag").asString)
        assertEquals(IranDirectRouting.iranDomains, domainRule.getAsJsonArray("domain").map { it.asString })
        assertTrue(!domainRule.has("ip") || domainRule.get("ip").isJsonNull)
        assertEquals(IranDirectRouting.iranIps, ipRule.getAsJsonArray("ip").map { it.asString })
        assertTrue(!ipRule.has("domain") || ipRule.get("domain").isJsonNull)
        assertEquals(userRule, rules[3])
        assertEquals("keep", routing.get("note").asString)
        val outbounds = config.getAsJsonArray("outbounds")
        assertEquals(1, outbounds.count {
            it.asJsonObject.get("tag")?.asString == AppConfig.TAG_DIRECT &&
                it.asJsonObject.get("protocol")?.asString == "freedom"
        })

        IranDirectRouting.applyCustomConfig(config)
        assertEquals(4, routing.getAsJsonArray("rules").size())
        assertEquals(1, outbounds.count {
            it.asJsonObject.get("tag")?.asString == AppConfig.TAG_DIRECT &&
                it.asJsonObject.get("protocol")?.asString == "freedom"
        })
    }

    @Test
    fun customConfigWithConflictingDirectTagGetsASeparateFreedomOutbound() {
        val config = JsonParser.parseString(
            """{"outbounds":[{"tag":"direct","protocol":"blackhole"}],"routing":{"rules":[]}}""",
        ).asJsonObject

        IranDirectRouting.applyCustomConfig(config)

        assertEquals("blackhole", config.getAsJsonArray("outbounds")[0].asJsonObject.get("protocol").asString)
        val rules = config.getAsJsonObject("routing").getAsJsonArray("rules")
        assertEquals("iran-direct", rules[0].asJsonObject.get("outboundTag").asString)
        assertTrue(config.getAsJsonArray("outbounds").any {
            it.asJsonObject.get("tag")?.asString == "iran-direct" &&
                it.asJsonObject.get("protocol")?.asString == "freedom"
        })
    }
}
