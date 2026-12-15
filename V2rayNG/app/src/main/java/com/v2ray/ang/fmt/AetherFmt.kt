package com.v2ray.ang.fmt

import com.v2ray.ang.AppConfig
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
        val json = queryParam["c"]?.nullIfBlank() ?: return null
        if (JsonUtil.parseString(json) == null) return null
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
