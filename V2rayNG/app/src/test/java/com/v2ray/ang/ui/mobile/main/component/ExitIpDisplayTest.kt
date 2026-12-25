package com.v2ray.ang.ui.mobile.main.component

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ExitIpDisplayTest {
    @Test
    fun disconnectedNeverShowsTheSelectedServerAddressAsAnExitIp() {
        assertEquals("", exitIpForDisplay(isRunning = false, candidate = "198.51.100.24"))
        assertEquals("", exitIpForDisplay(isRunning = false, candidate = "proxy.example.net"))
    }

    @Test
    fun connectedShowsOnlyAValidReportedIp() {
        assertEquals("203.0.113.7", exitIpForDisplay(isRunning = true, candidate = "203.0.113.7"))
        assertEquals("2001:4860:4860::8888", exitIpForDisplay(isRunning = true, candidate = " 2001:4860:4860::8888 "))
        assertEquals("", exitIpForDisplay(isRunning = true, candidate = null))
        assertEquals("", exitIpForDisplay(isRunning = true, candidate = "proxy.example.net"))
        assertEquals("", exitIpForDisplay(isRunning = true, candidate = "not-an-ip"))
    }
}
