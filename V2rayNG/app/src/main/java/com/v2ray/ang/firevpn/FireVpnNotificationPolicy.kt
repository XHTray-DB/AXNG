package com.v2ray.ang.firevpn

internal fun fireVpnActionStopsService(action: String?): Boolean =
    action == FireVpnVpnService.ACTION_STOP || action == FireVpnVpnService.ACTION_DISCONNECT

internal fun fireVpnNotificationShouldBeVisible(state: String): Boolean =
    state != FireVpnVpnService.STATE_STOPPED
