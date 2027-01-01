package com.v2ray.ang.firevpn

import java.util.Locale

/** The FireVPN path is either a device-wide Android VPN tunnel or a local SOCKS proxy only. */
internal enum class FireVpnConnectionMode(val storedValue: String) {
    VPN_TUNNEL("vpn"),
    PROXY_ONLY("proxy");

    companion object {
        fun fromStoredValue(value: String?): FireVpnConnectionMode =
            entries.firstOrNull { it.storedValue == value } ?: VPN_TUNNEL
    }
}

internal fun FireVpnConnectionMode.requiresAndroidVpnPermission(): Boolean =
    this == FireVpnConnectionMode.VPN_TUNNEL

internal fun FireVpnConnectionMode.establishesAndroidVpnInterface(): Boolean =
    this == FireVpnConnectionMode.VPN_TUNNEL

internal fun fireVpnProxyListenerIsLoopback(listen: String): Boolean {
    val address = listen.trim()
    val host = if (address.startsWith("[")) {
        address.substringAfter('[').substringBefore(']')
    } else {
        address.substringBeforeLast(':', address)
    }
    return host.trim().lowercase(Locale.ROOT) in setOf("127.0.0.1", "localhost", "::1", "0:0:0:0:0:0:0:1")
}

/** LAN listeners require credentials always, and Android 17's local-network permission on API 37+. */
internal fun fireVpnProxyLanSharingAllowed(
    listen: String,
    username: String,
    hasPassword: Boolean,
    apiLevel: Int,
    localNetworkPermissionGranted: Boolean,
): Boolean = fireVpnProxyListenerIsLoopback(listen) ||
    (username.isNotBlank() && hasPassword && (apiLevel < 37 || localNetworkPermissionGranted))
