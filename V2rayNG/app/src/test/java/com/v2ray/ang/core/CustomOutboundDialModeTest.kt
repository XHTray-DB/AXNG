package com.v2ray.ang.core

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CustomOutboundDialModeTest {
    private val rawOutbound = """{"tag":"proxy","protocol":"vless","settings":{"address":"example.test","port":443,"id":"test"},"streamSettings":{"network":"tcp","sockopt":{"mark":7,"dialMode":"oob.0"}}}"""

    @Test
    fun profileDialModeIsAppliedToGeneratedCustomJsonOutbound() {
        val profile = ProfileItem.create(EConfigType.CUSTOM_OUTBOUND).apply {
            dialMode = "ttl.auto"
        }

        val outbound = requireNotNull(CoreConfigManager.buildCustomOutboundFromJson(rawOutbound, profile))
        val sockopt = requireNotNull(outbound.streamSettings?.sockopt)

        assertEquals("ttl.auto", sockopt.dialMode)
        assertEquals(7, sockopt.mark)
    }

    @Test
    fun blankProfileDialModePreservesRawCustomJsonSocketOptions() {
        val profile = ProfileItem.create(EConfigType.CUSTOM_OUTBOUND).apply {
            dialMode = "  "
        }

        val outbound = requireNotNull(CoreConfigManager.buildCustomOutboundFromJson(rawOutbound, profile))
        val sockopt = requireNotNull(outbound.streamSettings?.sockopt)

        assertEquals("oob.0", sockopt.dialMode)
        assertEquals(7, sockopt.mark)
    }
}
