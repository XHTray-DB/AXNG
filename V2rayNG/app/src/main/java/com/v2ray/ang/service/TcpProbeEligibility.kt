package com.v2ray.ang.service

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.dto.V2rayConfig
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.isComplexType
import com.v2ray.ang.util.JsonUtil

internal fun isTcpProbeTargetSupported(profile: ProfileItem, rawCustomConfig: String? = null): Boolean {
    val customOutbound = if (profile.configType == EConfigType.CUSTOM) {
        val rawConfig = rawCustomConfig?.takeIf { it.isNotBlank() } ?: return false
        val outbound = runCatching {
            JsonUtil.fromJson(rawConfig, V2rayConfig::class.java)?.getProxyOutbound()
        }.getOrNull() ?: return false

        val protocol = EConfigType.entries.firstOrNull { it.name.equals(outbound.protocol, ignoreCase = true) }
            ?: return false
        if (protocol in UDP_ONLY_PROTOCOLS) return false

        val stream = outbound.streamSettings
        val network = stream?.network?.trim()?.lowercase()
        if (network != null && network in UDP_ONLY_NETWORKS) return false
        if (listOfNotNull(stream?.tlsSettings?.alpn, stream?.realitySettings?.alpn)
                .flatten()
                .any { it.trim().startsWith("h3", ignoreCase = true) }
        ) return false

        // CustomFmt obtains the profile endpoint from this same selected outbound.
        if (profile.server?.trim() != outbound.getServerAddress()?.trim() ||
            profile.serverPort?.toIntOrNull() != outbound.getServerPort()
        ) return false
        outbound
    } else {
        null
    }

    val typeSupported = customOutbound != null ||
        (profile.configType != EConfigType.CUSTOM &&
            !profile.configType.isComplexType() &&
            profile.configType !in UDP_ONLY_PROTOCOLS)
    if (!typeSupported) return false
    if (profile.alpn?.split(',')?.all { it.trim().startsWith("h3") } == true) return false
    val host = profile.server?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    if (host.any(Char::isWhitespace)) return false
    val port = profile.serverPort?.toIntOrNull() ?: return false
    return port in 1..65535
}

private val UDP_ONLY_PROTOCOLS = setOf(
    EConfigType.HYSTERIA,
    EConfigType.HYSTERIA2,
    EConfigType.WIREGUARD,
    EConfigType.MASQUE,
)

private val UDP_ONLY_NETWORKS = setOf("kcp", "quic", "h3", "http3", "udp")
