package com.v2ray.ang.firevpn

/** Return valid Android package names while excluding this app from its own VPN tunnel. */
internal fun fireVpnBypassPackageNames(candidates: Collection<String>, ownPackageName: String): List<String> =
    candidates.asSequence()
        .map(String::trim)
        .filter { it.isNotEmpty() && it != ownPackageName }
        .filter { Regex("^[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+$").matches(it) }
        .distinct()
        .toList()
