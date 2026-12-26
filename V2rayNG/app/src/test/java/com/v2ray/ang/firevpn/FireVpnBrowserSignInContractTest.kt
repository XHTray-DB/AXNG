package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FireVpnBrowserSignInContractTest {
    @Test
    fun accountBridgeUsesWebChannelWithoutDomMutationOrBrowserHandoff() {
        val script = FireVpnFxaWebChannel.hookScript().lowercase()

        assertTrue(script.contains("webchannelmessagetochrome"))
        assertTrue(script.contains("webchannelmessagetocontent"))
        assertFalse(script.contains("textcontent"))
        assertFalse(script.contains("innerhtml"))
        assertFalse(script.contains("window.open"))
        assertFalse(script.contains("location.href"))
    }
}
