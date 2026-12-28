package com.v2ray.ang.ui.main

import com.v2ray.ang.ui.mobile.main.component.MainConnectionEngine
import com.v2ray.ang.ui.mobile.main.component.MainConnectOrbState
import com.v2ray.ang.ui.mobile.main.component.MainHomeSpeedRates
import com.v2ray.ang.ui.mobile.main.component.fireVpnConnectionLabel
import com.v2ray.ang.ui.mobile.main.component.mainConnectionEngineFromPreference
import com.v2ray.ang.ui.mobile.main.component.mainConnectionEngineIsActive
import com.v2ray.ang.ui.mobile.main.component.mainConnectOrbState
import com.v2ray.ang.ui.mobile.main.component.mainHomeSpeedRates
import com.v2ray.ang.ui.mobile.main.component.mainConnectionStatusText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MainConnectionEngineTest {
    @Test
    fun missingOrUnknownPreferenceDefaultsToXray() {
        assertEquals(MainConnectionEngine.XRAY, mainConnectionEngineFromPreference(null))
        assertEquals(MainConnectionEngine.XRAY, mainConnectionEngineFromPreference("unexpected"))
    }

    @Test
    fun fireVpnPreferenceSelectsFireVpnCaseInsensitively() {
        assertEquals(MainConnectionEngine.FIREVPN, mainConnectionEngineFromPreference("firevpn"))
        assertEquals(MainConnectionEngine.FIREVPN, mainConnectionEngineFromPreference("FIREVPN"))
    }

    @Test
    fun eachEngineUsesItsOwnRunningStateForTheSharedControl() {
        assertTrue(mainConnectionEngineIsActive(MainConnectionEngine.XRAY, xrayRunning = true, fireVpnState = "stopped"))
        assertFalse(mainConnectionEngineIsActive(MainConnectionEngine.XRAY, xrayRunning = false, fireVpnState = "connected"))
        assertTrue(mainConnectionEngineIsActive(MainConnectionEngine.FIREVPN, xrayRunning = false, fireVpnState = "connected"))
        assertFalse(mainConnectionEngineIsActive(MainConnectionEngine.FIREVPN, xrayRunning = true, fireVpnState = "ready"))
    }

    @Test
    fun homeSpeedCardsUseOnlyTheRatesFromTheActiveEngine() {
        assertEquals(
            MainHomeSpeedRates(120L, 340L),
            mainHomeSpeedRates(MainConnectionEngine.XRAY, 120L, 340L, 900L, 800L),
        )
        assertEquals(
            MainHomeSpeedRates(900L, 800L),
            mainHomeSpeedRates(MainConnectionEngine.FIREVPN, 120L, 340L, 900L, 800L),
        )
        assertEquals(
            MainHomeSpeedRates(0L, 0L),
            mainHomeSpeedRates(null, 120L, 340L, 900L, 800L),
        )
    }

    @Test
    fun fireVpnTransitionsRemainVisibleWhenXrayIsSelected() {
        assertEquals("FireVPN is connecting…", mainConnectionStatusText(false, "starting", MainConnectionEngine.XRAY, "Xray idle"))
        assertEquals("FireVPN is connecting…", mainConnectionStatusText(false, "connecting", MainConnectionEngine.XRAY, "Xray idle"))
        assertEquals("FireVPN is ready to connect.", mainConnectionStatusText(false, "ready", MainConnectionEngine.XRAY, "Xray idle"))
        assertEquals("FireVPN needs attention. Open its tab for details.", mainConnectionStatusText(false, "error", MainConnectionEngine.XRAY, "Xray idle"))
    }

    @Test
    fun sharedHomeStatusReportsTheActuallyRunningEngineDuringHandoff() {
        assertEquals("FireVPN is active; tap to switch to Xray.", mainConnectionStatusText(false, "connected", MainConnectionEngine.XRAY, "Xray idle"))
        assertEquals("Xray is active; tap to switch to FireVPN.", mainConnectionStatusText(true, "starting", MainConnectionEngine.FIREVPN, "Xray connected"))
    }

    @Test
    fun fireVpnConnectionCardUsesPreciseTransitionLabels() {
        assertEquals("Connecting…", fireVpnConnectionLabel("starting"))
        assertEquals("Connecting…", fireVpnConnectionLabel("connecting"))
        assertEquals("Disconnecting…", fireVpnConnectionLabel("stopping"))
        assertEquals("Connected", fireVpnConnectionLabel("connected"))
        assertEquals("Ready", fireVpnConnectionLabel("ready"))
        assertEquals("Needs attention", fireVpnConnectionLabel("error"))
        assertEquals("Not connected", fireVpnConnectionLabel("stopped"))
    }

    @Test
    fun xrayOrbStaysYellowUntilTheCurrentTunnelPingReturns() {
        assertEquals(
            MainConnectOrbState.CONNECTING,
            mainConnectOrbState(null, xrayStartPending = true, fireVpnStartPending = false,
                fireVpnConnectRequested = false, fireVpnStopPending = false,
                xrayPingReturned = false, fireVpnPingReturned = false),
        )
        assertEquals(
            MainConnectOrbState.CONNECTING,
            mainConnectOrbState(MainConnectionEngine.XRAY, xrayStartPending = false,
                fireVpnStartPending = false, fireVpnConnectRequested = false,
                fireVpnStopPending = false, xrayPingReturned = false, fireVpnPingReturned = false),
        )
        assertEquals(
            MainConnectOrbState.CONNECTED,
            mainConnectOrbState(MainConnectionEngine.XRAY, xrayStartPending = false,
                fireVpnStartPending = false, fireVpnConnectRequested = false,
                fireVpnStopPending = false, xrayPingReturned = true, fireVpnPingReturned = false),
        )
    }

    @Test
    fun fireVpnOrbStaysYellowUntilItsConnectionTestReturns() {
        assertEquals(
            MainConnectOrbState.CONNECTING,
            mainConnectOrbState(null, xrayStartPending = false, fireVpnStartPending = false,
                fireVpnConnectRequested = true, fireVpnStopPending = false,
                xrayPingReturned = false, fireVpnPingReturned = false),
        )
        assertEquals(
            MainConnectOrbState.CONNECTING,
            mainConnectOrbState(MainConnectionEngine.FIREVPN, xrayStartPending = false,
                fireVpnStartPending = true, fireVpnConnectRequested = false,
                fireVpnStopPending = false, xrayPingReturned = false, fireVpnPingReturned = false),
        )
        assertEquals(
            MainConnectOrbState.CONNECTING,
            mainConnectOrbState(MainConnectionEngine.FIREVPN, xrayStartPending = false,
                fireVpnStartPending = false, fireVpnConnectRequested = false,
                fireVpnStopPending = false, xrayPingReturned = false, fireVpnPingReturned = false),
        )
        assertEquals(
            MainConnectOrbState.CONNECTED,
            mainConnectOrbState(MainConnectionEngine.FIREVPN, xrayStartPending = false,
                fireVpnStartPending = false, fireVpnConnectRequested = false,
                fireVpnStopPending = false, xrayPingReturned = false, fireVpnPingReturned = true),
        )
    }

    @Test
    fun disconnectedOrbDoesNotReuseEitherEnginesPreviousPing() {
        assertEquals(
            MainConnectOrbState.DISCONNECTED,
            mainConnectOrbState(null, xrayStartPending = false, fireVpnStartPending = false,
                fireVpnConnectRequested = false, fireVpnStopPending = false,
                xrayPingReturned = true, fireVpnPingReturned = true),
        )
    }
}
