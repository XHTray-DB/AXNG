package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettingsManagerTest {
    @Test
    fun blankDelayUrlFallsBackToDefault() {
        val fallback = "https://probe.example/"

        assertEquals(fallback, SettingsManager.resolveDelayTestUrl(null, fallback))
        assertEquals(fallback, SettingsManager.resolveDelayTestUrl("", fallback))
        assertEquals(fallback, SettingsManager.resolveDelayTestUrl("   ", fallback))
    }

    @Test
    fun configuredDelayUrlIsTrimmedAndPreserved() {
        assertEquals(
            "https://custom.example/check",
            SettingsManager.resolveDelayTestUrl("  https://custom.example/check  ", "fallback")
        )
    }
}
