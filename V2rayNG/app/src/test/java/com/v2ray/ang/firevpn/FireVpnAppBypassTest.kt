package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FireVpnAppBypassTest {
    @Test
    fun keepsValidDistinctPackagesAndNeverIncludesTheVpnAppItself() {
        assertEquals(
            listOf("com.example.browser", "org.chat.app"),
            fireVpnBypassPackageNames(
                listOf(" com.example.browser ", "org.chat.app", "com.example.browser", "", "invalid/name", "com.axng.app"),
                ownPackageName = "com.axng.app",
            ),
        )
    }
}
