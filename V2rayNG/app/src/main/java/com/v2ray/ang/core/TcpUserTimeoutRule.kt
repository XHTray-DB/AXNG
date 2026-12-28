package com.v2ray.ang.core

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.enums.NetworkType

/**
 * Where the tcpUserTimeout of a profile counts. It goes to the outbound's sockopt, in milliseconds, and Xray sets it on
 * TCP sockets alone, so it is shown, written and shared only where the outbound connects over TCP. For an Aether
 * profile it is the one of its freedom exit-node.
 */
object TcpUserTimeoutRule {

    /** False for UDP-only protocols (WireGuard, Hysteria2) and for mKCP; true elsewhere (Aether: its exit-node). */
    fun applies(configType: EConfigType, network: String?): Boolean = when (configType) {
        EConfigType.WIREGUARD, EConfigType.HYSTERIA2 -> false
        EConfigType.VMESS, EConfigType.VLESS, EConfigType.SHADOWSOCKS, EConfigType.TROJAN ->
            NetworkType.fromString(network?.trim()) != NetworkType.KCP

        else -> true
    }

    /** The value of [profile] where it counts: whole milliseconds above 0, else null. */
    fun valueOf(profile: ProfileItem): Int? =
        profile.tcpUserTimeout?.takeIf { it > 0 && applies(profile.configType, profile.network) }

    /** A tcpUserTimeout as a link or a field holds it: a whole number above 0, else null. */
    fun parse(text: String?): Int? = text?.trim()?.toIntOrNull()?.takeIf { it > 0 }
}
