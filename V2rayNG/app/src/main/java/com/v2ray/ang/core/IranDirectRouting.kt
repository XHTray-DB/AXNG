package com.v2ray.ang.core

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.V2rayConfig

/** Installs Iran/LAN bypass rules without replacing user routing or DNS rules. */
internal object IranDirectRouting {
    internal val iranDomains = listOf("geosite:ir", "ext:iran.dat:ir")
    internal val iranIps = listOf("geoip:ir", "ext:${AppConfig.GEOIP_ONLY_CN_PRIVATE_DAT}:private")

    fun apply(config: V2rayConfig) {
        val directTag = ensureDirectOutbound(config)
        val ownedTags = setOf(AppConfig.TAG_DIRECT, directTag)
        val rules = config.routing.rules
        val dnsRules = rules.filter(::isDnsRule)
        val userRules = rules.filterNot { isDnsRule(it) || isIranDirectRule(it, ownedTags) }
        rules.clear()
        rules.addAll(dnsRules)
        rules.addAll(iranRules(directTag))
        rules.addAll(userRules)
    }

    /** Custom profiles bypass the unified builder, so inject the same rules into their raw JSON. */
    fun applyCustomConfig(config: JsonObject) {
        val outbounds = config.get("outbounds")
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?: JsonArray().also { config.add("outbounds", it) }
        val directTag = ensureDirectOutbound(outbounds)
        val ownedTags = setOf(AppConfig.TAG_DIRECT, directTag)

        val routing = config.get("routing")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: JsonObject().also { config.add("routing", it) }
        val rules = routing.get("rules")
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?: JsonArray().also { routing.add("rules", it) }
        val existingRules = rules.toList()
        val dnsRules = existingRules.filter(::isDnsRule)
        val userRules = existingRules.filterNot { isDnsRule(it) || isIranDirectRule(it, ownedTags) }
        while (rules.size() > 0) rules.remove(rules.size() - 1)
        dnsRules.forEach { rules.add(it) }
        iranRulesJson(directTag).forEach { rules.add(it) }
        userRules.forEach { rules.add(it) }
    }

    private fun ensureDirectOutbound(config: V2rayConfig): String {
        config.outbounds.firstOrNull {
            it.protocol.equals("freedom", ignoreCase = true) && it.tag.isNotBlank()
        }?.let { return it.tag }

        val usedTags = config.outbounds.map { it.tag }.toSet()
        val tag = uniqueDirectTag(usedTags)
        config.outbounds.add(
            V2rayConfig.OutboundBean(
                tag = tag,
                protocol = "freedom",
                settings = V2rayConfig.OutboundBean.OutSettingsBean(),
            ),
        )
        return tag
    }

    private fun ensureDirectOutbound(outbounds: JsonArray): String {
        outbounds.asSequence().mapNotNull { element ->
            val outbound = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val tag = outbound.string("tag")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            tag.takeIf { outbound.string("protocol").equals("freedom", ignoreCase = true) }
        }.firstOrNull()?.let { return it }

        val usedTags = outbounds.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.string("tag")
        }.toSet()
        val tag = uniqueDirectTag(usedTags)
        outbounds.add(
            JsonObject().apply {
                addProperty("tag", tag)
                addProperty("protocol", "freedom")
                add("settings", JsonObject())
            },
        )
        return tag
    }

    private fun uniqueDirectTag(usedTags: Set<String>): String {
        if (AppConfig.TAG_DIRECT !in usedTags) return AppConfig.TAG_DIRECT
        var suffix = 0
        while (true) {
            val tag = if (suffix == 0) "iran-direct" else "iran-direct-$suffix"
            if (tag !in usedTags) return tag
            suffix++
        }
    }

    private fun iranRules(directTag: String) = listOf(
        V2rayConfig.RoutingBean.RulesBean(outboundTag = directTag, domain = iranDomains),
        V2rayConfig.RoutingBean.RulesBean(outboundTag = directTag, ip = iranIps),
    )

    private fun iranRulesJson(directTag: String) = listOf(
        iranRuleJson(directTag, "domain", iranDomains),
        iranRuleJson(directTag, "ip", iranIps),
    )

    private fun iranRuleJson(directTag: String, matcher: String, values: List<String>) = JsonObject().apply {
        addProperty("type", "field")
        addProperty("outboundTag", directTag)
        add(matcher, JsonArray().apply { values.forEach { add(it) } })
    }

    private fun isIranDirectRule(
        rule: V2rayConfig.RoutingBean.RulesBean,
        directTags: Set<String>,
    ): Boolean =
        rule.type == "field" &&
            rule.outboundTag in directTags &&
            isIranMatcher(rule.domain, rule.ip) &&
            rule.inboundTag.isNullOrEmpty() &&
            rule.process.isNullOrEmpty() &&
            rule.port.isNullOrEmpty() &&
            rule.sourcePort.isNullOrEmpty() &&
            rule.network.isNullOrEmpty() &&
            rule.source.isNullOrEmpty() &&
            rule.user.isNullOrEmpty() &&
            rule.protocol.isNullOrEmpty() &&
            rule.attrs.isNullOrEmpty() &&
            rule.balancerTag.isNullOrEmpty() &&
            rule.domainMatcher.isNullOrEmpty()

    private fun isIranDirectRule(element: JsonElement, directTags: Set<String>): Boolean {
        val rule = element.takeIf { it.isJsonObject }?.asJsonObject ?: return false
        if (rule.string("type")?.let { it != "field" } == true) return false
        if (rule.string("outboundTag") !in directTags) return false
        if (!isIranMatcher(rule.stringArray("domain"), rule.stringArray("ip"))) return false
        return listOf("inboundTag", "process", "port", "sourcePort", "network", "source", "user", "protocol", "attrs", "balancerTag", "domainMatcher")
            .all { key -> rule.get(key).isNullOrJsonNullOrEmpty() }
    }

    private fun isIranMatcher(domain: List<String>?, ip: List<String>?): Boolean {
        val domains = domain.orEmpty().toSet()
        val ips = ip.orEmpty().toSet()
        val expectedDomains = iranDomains.toSet()
        val expectedIps = iranIps.toSet()
        return (domains == expectedDomains && ips.isEmpty()) ||
            (domains.isEmpty() && ips == expectedIps) ||
            (domains == expectedDomains && ips == expectedIps)
    }

    private fun isDnsRule(rule: V2rayConfig.RoutingBean.RulesBean): Boolean =
        rule.inboundTag.orEmpty().any { it == AppConfig.TAG_DNS || it == AppConfig.TAG_DOMESTIC_DNS } ||
            rule.port?.split(',')?.any { it.trim() == "53" } == true

    private fun isDnsRule(element: JsonElement): Boolean {
        val rule = element.takeIf { it.isJsonObject }?.asJsonObject ?: return false
        val inboundTags = rule.stringArray("inboundTag")
        return inboundTags.any { it == AppConfig.TAG_DNS || it == AppConfig.TAG_DOMESTIC_DNS } ||
            rule.string("port")?.split(',')?.any { it.trim() == "53" } == true
    }

    private fun JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString

    private fun JsonObject.stringArray(name: String): List<String> =
        get(name)?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { value ->
            value.takeIf { it.isJsonPrimitive }?.asString
        }.orEmpty()

    private fun JsonElement?.isNullOrJsonNullOrEmpty(): Boolean =
        this == null || this.isJsonNull || (this.isJsonArray && this.asJsonArray.size() == 0) ||
            (this.isJsonPrimitive && this.asJsonPrimitive.asString.isEmpty())
}
