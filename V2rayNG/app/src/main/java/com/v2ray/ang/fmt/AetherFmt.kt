package com.v2ray.ang.fmt

import com.v2ray.ang.AppConfig
import com.google.gson.JsonObject
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.nullIfBlank
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.Utils
import java.net.URI

object AetherFmt : FmtBase() {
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
