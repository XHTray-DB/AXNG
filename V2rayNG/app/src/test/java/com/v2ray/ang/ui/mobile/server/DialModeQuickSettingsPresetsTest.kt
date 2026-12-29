package com.v2ray.ang.ui.mobile.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DialModeQuickSettingsPresetsTest {
    @Test
    fun exposesTheRequestedCategoryLabelsInOrder() {
        assertEquals(
            listOf("SniSpoofing", "TCPSpoofing", "TTL.Auto", "TLH"),
            DialModeQuickSettingsPresets.categories,
        )
    }

    @Test
    fun sniPresetsCoverEveryAutomaticTtlMethodStrictModeAndRequestedDomain() {
        val values = DialModeQuickSettingsPresets.sniSpoofing.map { it.value }.toSet()
        val methods = listOf("clienthello", "fullhello", "hellostart", "hostname")
        val drops = listOf("auto")

        assertEquals(32, values.size)
        for (strict in listOf(false, true)) {
            for (method in methods) {
                for (drop in drops) {
                    for (domain in DialModeQuickSettingsPresets.domains) {
                        val strictPart = if (strict) "strict." else ""
                        assertTrue("Decoy222.$strictPart$method.$drop.$domain" in values)
                    }
                }
            }
        }
        assertEquals(
            listOf("chatgpt.com", "grok.com", "hcapcha.com", "linkedin.com"),
            DialModeQuickSettingsPresets.domains,
        )
    }

    @Test
    fun tcpSpoofingUsesOnlyTheFourRequestedDomains() {
        assertEquals(
            setOf(
                "TCP-Spoofing.chatgpt.com",
                "TCP-Spoofing.grok.com",
                "TCP-Spoofing.hcapcha.com",
                "TCP-Spoofing.linkedin.com",
            ),
            DialModeQuickSettingsPresets.tcpSpoofing.map { it.value }.toSet(),
        )
        assertFalse(DialModeQuickSettingsPresets.all.any { "auth.vercel.com" in it.value })
    }

    @Test
    fun ttlAutoAndTlhIncludeCoreFamilyForms() {
        assertEquals(listOf("ttl.auto", "ttl4.auto", "ttl6.auto"), DialModeQuickSettingsPresets.ttlAuto.map { it.value })
        assertEquals(
            listOf("oob.0", "oob.0,0", "oob4.0", "oob4.0,0", "oob6.0", "oob6.0,0"),
            DialModeQuickSettingsPresets.tlh.map { it.value },
        )
    }

    @Test
    fun recognizesAllTtlAutoFamiliesWhenRestoringTheCategory() {
        for (value in listOf("ttl.auto", "ttl4.auto", "ttl6.auto")) {
            assertEquals(DialModeQuickSettingsPresets.TTL_AUTO, DialModeQuickSettingsPresets.categoryFor(value))
        }
    }
}
