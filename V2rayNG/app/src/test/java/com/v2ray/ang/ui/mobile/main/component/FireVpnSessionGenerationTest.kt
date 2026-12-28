package com.v2ray.ang.ui.mobile.main.component

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnSessionGenerationTest {
    @Test
    fun resultAppliesOnlyToTheSameAddressAndGeneration() {
        assertTrue(fireVpnSessionResultIsCurrent("127.0.0.1:1080", 7, "127.0.0.1:1080", 7))
        assertFalse(fireVpnSessionResultIsCurrent("127.0.0.1:1080", 7, "127.0.0.1:1081", 7))
        assertFalse(fireVpnSessionResultIsCurrent("127.0.0.1:1080", 7, "127.0.0.1:1080", 8))
    }
}
