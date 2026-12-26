package com.v2ray.ang.ui.main

import com.v2ray.ang.ui.mobile.main.component.MainConnectionEngine
import com.v2ray.ang.ui.mobile.main.component.mainConnectionEngineFromPreference
import com.v2ray.ang.ui.mobile.main.component.mainConnectionEngineIsActive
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
}
