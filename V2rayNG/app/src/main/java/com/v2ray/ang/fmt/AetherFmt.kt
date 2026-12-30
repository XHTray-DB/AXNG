package com.v2ray.ang.fmt

import com.v2ray.ang.AppConfig
import com.google.gson.JsonObject
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.nullIfBlank
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.Utils
import java.net.URI

data class AetherTcpProbeEndpoint(val address: String, val port: Int) {
    fun displayValue(): String {
        val displayAddress = if (address.contains(':') && !address.startsWith('[')) "[$address]" else address
        return "$displayAddress:$port"
    }
}

object AetherFmt : FmtBase() {
    /** Resolve the remote socket peer without confusing it with Aether's local proxy listener. */
    fun resolveTcpProbeEndpoint(rawConfig: String?): AetherTcpProbeEndpoint? {
        val config = JsonUtil.parseString(rawConfig) ?: return null
        val protocol = config.get("protocol")
            ?.takeIf { it.isJsonPrimitive }
            ?.asString
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (protocol in CHAINED_PROTOCOLS) {
            return parseWiwOuter(config.get("wiwOuter")?.takeIf { it.isJsonPrimitive }?.asString)
        }

        val address = config.get("address")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString
            ?.trim()
            ?: return null
        val port = config.get("port")
            ?.takeIf { it.isJsonPrimitive }
            ?.asString
            ?.toIntOrNull()
            ?: return null
        return endpoint(address, port)
    }

    private fun parseWiwOuter(raw: String?): AetherTcpProbeEndpoint? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isWhitespace) } ?: return null
        val host: String
        val portText: String
        if (value.startsWith('[')) {
            val closingBracket = value.indexOf(']')
            if (closingBracket <= 1 || value.getOrNull(closingBracket + 1) != ':') return null
            host = value.substring(1, closingBracket)
            portText = value.substring(closingBracket + 2)
        } else {
            val separator = value.lastIndexOf(':')
            if (separator <= 0) return null
            host = value.substring(0, separator)
            portText = value.substring(separator + 1)
        }
        val port = portText.toIntOrNull() ?: return null
        return endpoint(host, port)
    }

    private fun endpoint(rawAddress: String, port: Int): AetherTcpProbeEndpoint? {
        val address = rawAddress.trim().removePrefix("[").removeSuffix("]")
        if (address.isBlank() || address.any(Char::isWhitespace) || address.any { it in "/?#@[]" }) return null
        if (port !in 1..65535) return null
        return AetherTcpProbeEndpoint(address, port)
    }

    fun parse(str: String): ProfileItem? {
        val config = ProfileItem.create(EConfigType.AETHER)
        val uri = URI(Utils.fixIllegalUrl(str))
        if (uri.rawQuery.isNullOrEmpty()) return null
        val queryParam = getQueryParam(uri)
        val json = queryParam["c"]?.nullIfBlank()
            ?.takeIf { JsonUtil.parseString(it) != null }
            ?: flatQueryConfig(uri, queryParam)
            ?: return null
        config.aetherConfig = json
        config.finalMask = queryParam["fm"]?.nullIfBlank()
        config.dialMode = queryParam["dialMode"]?.nullIfBlank()
        config.tcpUserTimeout = com.v2ray.ang.core.TcpUserTimeoutRule.parse(queryParam["tut"])
        config.coreExtra = queryParam["ce"]?.nullIfBlank()
        config.remarks = Utils.decodeURIComponent(uri.fragment.orEmpty()).let { it.ifEmpty { "Aether" } }
        config.server = "127.0.0.1"
        config.serverPort = AppConfig.AETHER_PORT.toString()
        return config
    }

    private val CHAINED_PROTOCOLS = setOf("mim", "gool", "gool-classic")

    private fun flatQueryConfig(uri: URI, query: Map<String, String>): String? {
        val json = JsonObject()
        val directKeys = listOf(
            "protocol", "transport", "scan", "ip", "fingerprint", "fragment", "fragmentSize",
            "fragmentDelay", "ech", "echDns", "echDomain", "noize", "opener", "psiphon",
            "handshakeVia", "psiphonMode", "psiphonCdnIps", "psiphonCdnSni", "psiphonCdnSets",
            "psiphonRegion", "tor", "torBridges", "torRelays", "torBridgeLines", "wiwOuter",
            "wiwInner", "nat64", "dns", "exitLoc", "extra", "address", "port",
        )
        directKeys.forEach { key -> query[key]?.nullIfBlank()?.let { json.addProperty(key, it) } }

        fun firstValue(vararg keys: String): String? =
            keys.firstNotNullOfOrNull { query[it]?.nullIfBlank() }

        firstValue("masqueSni", "sni")?.let { json.addProperty("masqueSni", it) }
        firstValue("psiphonMode", "psiphon_mode")?.let { json.addProperty("psiphonMode", it) }
        firstValue("psiphonCdnIps", "psiphon_cdn_ips")?.let { json.addProperty("psiphonCdnIps", it) }
        firstValue("psiphonCdnSni", "psiphon_cdn_sni")?.let { json.addProperty("psiphonCdnSni", it) }
        firstValue("psiphonCdnSets", "psiphon_cdn_sets")?.let { json.addProperty("psiphonCdnSets", it) }
        firstValue("psiphonRegion", "psiphon_region", "region")?.let { json.addProperty("psiphonRegion", it) }

        if (!json.has("address")) uri.host?.let { json.addProperty("address", it) }
        if (!json.has("port") && uri.port > 0) json.addProperty("port", uri.port.toString())
        return json.takeIf { it.size() > 0 }?.toString()
    }

    fun toUri(config: ProfileItem): String {
        val dicQuery = HashMap<String, String>()
        dicQuery["c"] = config.aetherConfig?.nullIfBlank() ?: "{}"
        config.finalMask?.nullIfBlank()?.let { dicQuery["fm"] = it }
        config.dialMode?.nullIfBlank()?.let { dicQuery["dialMode"] = it }
        com.v2ray.ang.core.TcpUserTimeoutRule.valueOf(config)?.let { dicQuery["tut"] = it.toString() }
        config.coreExtra?.nullIfBlank()?.let { dicQuery["ce"] = it }
        return toUri(config, "", dicQuery)
    }
}
