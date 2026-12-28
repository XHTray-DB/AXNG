package com.v2ray.ang.firevpn

internal fun fireVpnActionStopsService(action: String?): Boolean =
    action == FireVpnVpnService.ACTION_STOP || action == FireVpnVpnService.ACTION_DISCONNECT

internal fun fireVpnNotificationShouldBeVisible(state: String): Boolean =
    state != FireVpnVpnService.STATE_STOPPED

internal fun fireVpnShouldClearNotificationAfterDestroy(engineStopped: Boolean, cleanupComplete: Boolean): Boolean =
    fireVpnShutdownCanReleaseEngineLock(engineStopped, cleanupComplete)

internal fun fireVpnStopCanFinalize(commandStartId: Int, latestStartId: Int): Boolean =
    commandStartId == latestStartId

internal fun fireVpnShutdownCanReleaseEngineLock(engineStopped: Boolean, cleanupComplete: Boolean): Boolean =
    engineStopped && cleanupComplete
