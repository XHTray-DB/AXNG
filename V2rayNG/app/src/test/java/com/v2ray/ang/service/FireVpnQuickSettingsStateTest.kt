package com.v2ray.ang.service

import com.v2ray.ang.firevpn.FireVpnVpnService
import com.v2ray.ang.firevpn.fireVpnActionStopsService
import com.v2ray.ang.firevpn.fireVpnNotificationShouldBeVisible
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnQuickSettingsStateTest {
    @Test
    fun connectedFireVpnIsVisiblyActiveAndClickDisconnectsIt() {
        assertTrue(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_CONNECTED, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.STOP_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_CONNECTED, xrayRunning = false),
        )
    }

    @Test
    fun disconnectAndStopActionsUseFullShutdownAndStoppedStateRemovesNotification() {
        assertTrue(fireVpnActionStopsService(FireVpnVpnService.ACTION_DISCONNECT))
        assertTrue(fireVpnActionStopsService(FireVpnVpnService.ACTION_STOP))
        assertFalse(fireVpnActionStopsService(FireVpnVpnService.ACTION_CONNECT))
        assertFalse(fireVpnNotificationShouldBeVisible(FireVpnVpnService.STATE_STOPPED))
        assertTrue(fireVpnNotificationShouldBeVisible(FireVpnVpnService.STATE_READY))
        assertTrue(fireVpnNotificationShouldBeVisible(FireVpnVpnService.STATE_CONNECTED))
    }

    @Test
    fun connectingAndStoppingStatesRemainVisiblyActiveAndIgnoreDuplicateClicks() {
        listOf(FireVpnVpnService.STATE_CONNECTING, FireVpnVpnService.STATE_STOPPING)
            .forEach { state ->
                assertTrue(fireVpnQuickTileIsActive(state, xrayRunning = false))
                assertEquals(FireVpnQuickTileAction.NONE, fireVpnQuickTileAction(state, xrayRunning = false))
            }
    }

    @Test
    fun startingFireVpnIsNotMarkedActiveAndIgnoresDuplicateClicks() {
        assertFalse(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_STARTING, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.NONE,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STARTING, xrayRunning = false),
        )
    }

    @Test
    fun readyFireVpnCanConnectWithoutRunningXray() {
        assertFalse(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_READY, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.CONNECT_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_READY, xrayRunning = false),
        )
    }

    @Test
    fun stoppedTilePreservesXrayToggleBehavior() {
        assertTrue(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_STOPPED, xrayRunning = true))
        assertEquals(
            FireVpnQuickTileAction.STOP_XRAY,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STOPPED, xrayRunning = true),
        )
        assertFalse(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_STOPPED, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.START_XRAY,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STOPPED, xrayRunning = false),
        )
    }

    @Test
    fun failedFireVpnStateCanRetryButXrayAlwaysGetsStoppedFirst() {
        assertEquals(
            FireVpnQuickTileAction.CONNECT_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_ERROR, xrayRunning = false),
        )
        assertEquals(
            FireVpnQuickTileAction.STOP_XRAY,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_READY, xrayRunning = true),
        )
    }
}
