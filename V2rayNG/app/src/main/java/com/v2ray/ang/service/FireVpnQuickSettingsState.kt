package com.v2ray.ang.service

import com.v2ray.ang.firevpn.FireVpnVpnService

internal enum class FireVpnQuickTileAction {
    STOP_FIREVPN,
    CONNECT_FIREVPN,
    STOP_XRAY,
    START_XRAY,
    NONE,
}

internal fun fireVpnQuickTileIsActive(fireVpnState: String, xrayRunning: Boolean): Boolean =
    xrayRunning || fireVpnState == FireVpnVpnService.STATE_CONNECTED ||
        fireVpnState == FireVpnVpnService.STATE_CONNECTING ||
        fireVpnState == FireVpnVpnService.STATE_STOPPING

internal fun fireVpnQuickTileAction(
    fireVpnState: String,
    xrayRunning: Boolean,
    fireVpnSelected: Boolean,
): FireVpnQuickTileAction = when {
    fireVpnState == FireVpnVpnService.STATE_CONNECTED -> FireVpnQuickTileAction.STOP_FIREVPN
    fireVpnState == FireVpnVpnService.STATE_CONNECTING ||
        fireVpnState == FireVpnVpnService.STATE_STARTING ||
        fireVpnState == FireVpnVpnService.STATE_STOPPING -> FireVpnQuickTileAction.NONE
    xrayRunning -> FireVpnQuickTileAction.STOP_XRAY
    fireVpnState != FireVpnVpnService.STATE_STOPPED && fireVpnSelected -> FireVpnQuickTileAction.CONNECT_FIREVPN
    fireVpnState != FireVpnVpnService.STATE_STOPPED -> FireVpnQuickTileAction.STOP_FIREVPN
    fireVpnSelected -> FireVpnQuickTileAction.CONNECT_FIREVPN
    else -> FireVpnQuickTileAction.START_XRAY
}
