package com.v2ray.ang.firevpn

/** FireVPN needs Android VPN mode; it cannot run in proxy-only mode. */
internal fun fireVpnConnectionAllowed(isVpnMode: Boolean): Boolean = isVpnMode
