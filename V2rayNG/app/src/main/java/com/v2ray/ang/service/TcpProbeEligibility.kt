package com.v2ray.ang.service

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.dto.V2rayConfig
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.isComplexType
import com.v2ray.ang.fmt.AetherFmt
import com.v2ray.ang.util.JsonUtil

data class TcpProbeTarget(val host: String, val port: Int)

internal fun resolveTcpProbeTarget(profile: ProfileItem, rawCustomConfig: String? = null): TcpProbeTarget? {
    if (profile.configType == EConfigType.AETHER) {
        return AetherFmt.resolveTcpProbeEndpoint(profile.aetherConfig)
            ?.let { TcpProbeTarget(it.address, it.port) }
    }

    val customOutbound = if (profile.configType == EConfigType.CUSTOM) {
        val rawConfig = rawCustomConfig?.takeIf { it.isNotBlank() } ?: return null
        val outbound = runCatching {
            JsonUtil.fromJson(rawConfig, V2rayConfig::class.java)?.getProxyOutbound()
        }.getOrNull() ?: return null

        val protocol = EConfigType.entries.firstOrNull { it.name.equals(outbound.protocol, ignoreCase = true) }
            ?: return null
        if (protocol in UDP_ONLY_PROTOCOLS) return null

        val stream = outbound.streamSettings
        val network = stream?.network?.trim()?.lowercase()
        if (network != null && network in UDP_ONLY_NETWORKS) return null
        if (listOfNotNull(stream?.tlsSettings?.alpn, stream?.realitySettings?.alpn)
                .flatten()
                .any { it.trim().startsWith("h3", ignoreCase = true) }
        ) return null

        // CustomFmt obtains the profile endpoint from this same selected outbound.
        if (profile.server?.trim() != outbound.getServerAddress()?.trim() ||
            profile.serverPort?.toIntOrNull() != outbound.getServerPort()
        ) return null
        outbound
    } else {
        null
    }

    val typeSupported = customOutbound != null ||
        (profile.configType != EConfigType.CUSTOM &&
            !profile.configType.isComplexType() &&
            profile.configType !in UDP_ONLY_PROTOCOLS)
    if (!typeSupported) return null
    if (profile.alpn?.split(',')?.all { it.trim().startsWith("h3") } == true) return null
    val host = profile.server?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isWhitespace) } ?: return null
    val port = profile.serverPort?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    return TcpProbeTarget(host, port)
}

internal fun isTcpProbeTargetSupported(profile: ProfileItem, rawCustomConfig: String? = null): Boolean =
    resolveTcpProbeTarget(profile, rawCustomConfig) != null

private val UDP_ONLY_PROTOCOLS = setOf(
    EConfigType.HYSTERIA,
    EConfigType.HYSTERIA2,
    EConfigType.WIREGUARD,
    EConfigType.MASQUE,
)

private val UDP_ONLY_NETWORKS = setOf("kcp", "quic", "h3", "http3", "udp")
