package com.v2ray.ang.core

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class XraySchemaCompatibilityTest {
    private fun error(json: String): String? = legacyXrayOutboundSchemaError(
        JsonParser.parseString(json).asJsonArray,
    )

    @Test
    fun legacyVlessVnextIsRejectedWithoutAttemptingLossyConversion() {
        assertEquals(
            "Outbound 'proxy' uses legacy `settings.vnext`; Xray 26.12+ requires flat `settings.address`, `port`, and user fields. No automatic conversion was applied.",
            error("""[{"tag":"proxy","protocol":"vless","settings":{"vnext":[]}}]"""),
        )
    }

    @Test
    fun legacyServerArraysAndTopLevelMuxAreRejectedExplicitly() {
        assertEquals(
            "Outbound at index 0 uses legacy `settings.servers`; Xray 26.12+ requires flat `settings.address`, `port`, and credential fields. No automatic conversion was applied.",
            error("""[{"protocol":"socks","settings":{"servers":[]}}]"""),
        )
        assertEquals(
            "Outbound at index 0 uses legacy top-level `mux`; Xray 26.12+ requires `settings.multiplex`. No automatic conversion was applied.",
            error("""[{"protocol":"vless","mux":{"enabled":true},"settings":{}}]"""),
        )
    }

    @Test
    fun currentFlatOutboundWithNestedMultiplexIsAccepted() {
        assertNull(
            error("""[{"tag":"proxy","protocol":"vless","settings":{"address":"example.com","port":443,"multiplex":{"maxInnerConns":8}}}]"""),
        )
        assertNull(legacyXrayOutboundSchemaError(JsonArray()))
    }
}
