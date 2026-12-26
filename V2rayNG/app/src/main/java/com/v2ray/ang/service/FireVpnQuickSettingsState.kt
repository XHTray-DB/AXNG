package com.v2ray.ang.service

import com.v2ray.ang.firevpn.FireVpnVpnService

internal enum class FireVpnQuickTileAction {
    DISCONNECT_FIREVPN,
    CONNECT_FIREVPN,
    STOP_XRAY,
    START_XRAY,
    NONE,
}

internal fun fireVpnQuickTileIsActive(fireVpnState: String, xrayRunning: Boolean): Boolean =
    xrayRunning || fireVpnState == FireVpnVpnService.STATE_CONNECTED ||
        fireVpnState == FireVpnVpnService.STATE_CONNECTING ||
        fireVpnState == FireVpnVpnService.STATE_STOPPING

internal fun fireVpnQuickTileAction(fireVpnState: String, xrayRunning: Boolean): FireVpnQuickTileAction = when {
    fireVpnState == FireVpnVpnService.STATE_CONNECTED -> FireVpnQuickTileAction.DISCONNECT_FIREVPN
    fireVpnState == FireVpnVpnService.STATE_CONNECTING ||
        fireVpnState == FireVpnVpnService.STATE_STARTING ||
        fireVpnState == FireVpnVpnService.STATE_STOPPING -> FireVpnQuickTileAction.NONE
    xrayRunning -> FireVpnQuickTileAction.STOP_XRAY
    fireVpnState != FireVpnVpnService.STATE_STOPPED -> FireVpnQuickTileAction.CONNECT_FIREVPN
    else -> FireVpnQuickTileAction.START_XRAY
}
