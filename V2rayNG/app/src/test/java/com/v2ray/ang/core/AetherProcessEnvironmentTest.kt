package com.v2ray.ang.core

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AetherProcessEnvironmentTest {
    @Test
    fun tunnelEngineSupportsAndroidSevenAndLater() {
        assertNotNull(AetherProcessEnvironment.platformError(23, arrayOf("arm64-v8a")))
        for (apiLevel in 24..29) {
            assertNull(AetherProcessEnvironment.platformError(apiLevel, arrayOf("arm64-v8a")))
        }
    }

    @Test
    fun tunnelEngineIsLimitedToBuiltArchitectures() {
        assertNotNull(AetherProcessEnvironment.platformError(35, arrayOf("x86")))
        assertNull(AetherProcessEnvironment.platformError(35, arrayOf("x86", "x86_64")))
        assertNull(AetherProcessEnvironment.platformError(35, arrayOf("armeabi-v7a")))
    }
}
