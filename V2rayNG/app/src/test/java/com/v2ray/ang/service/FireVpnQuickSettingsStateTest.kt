package com.v2ray.ang.service

import com.v2ray.ang.firevpn.FireVpnVpnService
import com.v2ray.ang.firevpn.fireVpnActionStopsService
import com.v2ray.ang.firevpn.fireVpnNotificationShouldBeVisible
import com.v2ray.ang.firevpn.fireVpnShouldClearNotificationAfterDestroy
import com.v2ray.ang.firevpn.fireVpnShutdownCanReleaseEngineLock
import com.v2ray.ang.firevpn.fireVpnStopCanFinalize
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnQuickSettingsStateTest {
    @Test
    fun connectedFireVpnIsVisiblyActiveAndClickDisconnectsItRegardlessOfSelection() {
        assertTrue(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_CONNECTED, xrayRunning = false))
        listOf(false, true).forEach { selected ->
            assertEquals(
                FireVpnQuickTileAction.STOP_FIREVPN,
                fireVpnQuickTileAction(FireVpnVpnService.STATE_CONNECTED, xrayRunning = false, fireVpnSelected = selected),
            )
        }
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
    fun staleStopCannotFinalizeAfterANewerServiceCommand() {
        assertFalse(fireVpnStopCanFinalize(commandStartId = 4, latestStartId = 5))
        assertTrue(fireVpnStopCanFinalize(commandStartId = 5, latestStartId = 5))
    }

    @Test
    fun engineLockIsReleasedOnlyAfterCleanupAndShutdownAreConfirmed() {
        assertFalse(fireVpnShutdownCanReleaseEngineLock(engineStopped = false, cleanupComplete = true))
        assertFalse(fireVpnShutdownCanReleaseEngineLock(engineStopped = true, cleanupComplete = false))
        assertTrue(fireVpnShutdownCanReleaseEngineLock(engineStopped = true, cleanupComplete = true))
    }

    @Test
    fun serviceDestroyOnlyClearsNotificationAfterConfirmedShutdown() {
        assertFalse(fireVpnShouldClearNotificationAfterDestroy(engineStopped = false, cleanupComplete = true))
        assertFalse(fireVpnShouldClearNotificationAfterDestroy(engineStopped = true, cleanupComplete = false))
        assertTrue(fireVpnShouldClearNotificationAfterDestroy(engineStopped = true, cleanupComplete = true))
    }

    @Test
    fun connectingAndStoppingStatesRemainVisiblyActiveAndIgnoreDuplicateClicks() {
        listOf(FireVpnVpnService.STATE_CONNECTING, FireVpnVpnService.STATE_STOPPING)
            .forEach { state ->
                assertTrue(fireVpnQuickTileIsActive(state, xrayRunning = false))
                assertEquals(
                    FireVpnQuickTileAction.NONE,
                    fireVpnQuickTileAction(state, xrayRunning = false, fireVpnSelected = true),
                )
            }
    }

    @Test
    fun startingFireVpnIsNotMarkedActiveAndIgnoresDuplicateClicks() {
        assertFalse(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_STARTING, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.NONE,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STARTING, xrayRunning = false, fireVpnSelected = true),
        )
    }

    @Test
    fun readyFireVpnFollowsTheSelectedEngine() {
        assertFalse(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_READY, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.CONNECT_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_READY, xrayRunning = false, fireVpnSelected = true),
        )
        assertEquals(
            FireVpnQuickTileAction.STOP_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_READY, xrayRunning = false, fireVpnSelected = false),
        )
    }

    @Test
    fun stoppedTileStartsTheSelectedEngineAndStopsAnyCurrentlyRunningEngineFirst() {
        assertFalse(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_STOPPED, xrayRunning = false))
        assertEquals(
            FireVpnQuickTileAction.CONNECT_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STOPPED, xrayRunning = false, fireVpnSelected = true),
        )
        assertEquals(
            FireVpnQuickTileAction.START_XRAY,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STOPPED, xrayRunning = false, fireVpnSelected = false),
        )
        assertTrue(fireVpnQuickTileIsActive(FireVpnVpnService.STATE_STOPPED, xrayRunning = true))
        assertEquals(
            FireVpnQuickTileAction.STOP_XRAY,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_STOPPED, xrayRunning = true, fireVpnSelected = true),
        )
    }

    @Test
    fun failedFireVpnCanRetryOnlyWhenSelectedAndXrayIsStoppedFirst() {
        assertEquals(
            FireVpnQuickTileAction.CONNECT_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_ERROR, xrayRunning = false, fireVpnSelected = true),
        )
        assertEquals(
            FireVpnQuickTileAction.STOP_FIREVPN,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_ERROR, xrayRunning = false, fireVpnSelected = false),
        )
        assertEquals(
            FireVpnQuickTileAction.STOP_XRAY,
            fireVpnQuickTileAction(FireVpnVpnService.STATE_READY, xrayRunning = true, fireVpnSelected = true),
        )
    }
}
