package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnModePolicyTest {
    @Test
    fun fireVpnIsAllowedOnlyInVpnMode() {
        assertTrue(fireVpnConnectionAllowed(isVpnMode = true))
        assertFalse(fireVpnConnectionAllowed(isVpnMode = false))
    }
}
