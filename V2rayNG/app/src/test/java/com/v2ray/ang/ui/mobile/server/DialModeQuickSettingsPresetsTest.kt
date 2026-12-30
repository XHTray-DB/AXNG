package com.v2ray.ang.ui.mobile.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DialModeQuickSettingsPresetsTest {
    @Test
    fun exposesTheRequestedCategoryLabelsInOrderAndShowsRawOnlyForDecoy() {
        assertEquals(
            listOf("none", "SniSpoofing", "TCPSpoofing", "TTL.Auto", "TLH"),
            DialModeQuickSettingsPresets.categories,
        )
        assertTrue(DialModeQuickSettingsPresets.showRawField(DialModeQuickSettingsPresets.SNI_SPOOFING))
        assertFalse(DialModeQuickSettingsPresets.showRawField(DialModeQuickSettingsPresets.TCP_SPOOFING))
        assertFalse(DialModeQuickSettingsPresets.showRawField(DialModeQuickSettingsPresets.TTL_AUTO))
        assertFalse(DialModeQuickSettingsPresets.showRawField(DialModeQuickSettingsPresets.TLH))
        assertFalse(DialModeQuickSettingsPresets.showRawField(null))
        assertEquals(DialModeQuickSettingsPresets.NONE, DialModeQuickSettingsPresets.categoryFor(""))
        assertEquals("", DialModeQuickSettingsPresets.defaultValue(DialModeQuickSettingsPresets.NONE))
    }

    @Test
    fun exposesEveryDecoyMethodStrictFlagDropModeAndRequiredDomain() {
        assertEquals(
            listOf(
                "clienthello (default)" to "",
                "clienthello (explicit)" to "clienthello",
                "fullhello" to "fullhello",
                "hellostart" to "hellostart",
                "hostname" to "hostname",
                "hex" to "hex",
            ),
            DialModeQuickSettingsPresets.methodOptions,
        )
        assertEquals(
            listOf("auto", "auto-ipopt", "ipopt", "md5") + (1..255).map(Int::toString),
            DialModeQuickSettingsPresets.dropModes,
        )
        assertEquals(
            listOf("chatgpt.com", "grok.com", "hcapcha.com", "linkedin.com"),
            DialModeQuickSettingsPresets.domains,
        )
        assertEquals(
            "chatgpt.com|grok.com|hcapcha.com|linkedin.com",
            DialModeQuickSettingsPresets.domainValue(DialModeQuickSettingsPresets.domainOptions.last()),
        )
        assertEquals(
            "Decoy222.clienthello.auto.chatgpt.com|grok.com|hcapcha.com|linkedin.com",
            DialModeQuickSettingsPresets.defaultValue(DialModeQuickSettingsPresets.SNI_SPOOFING),
        )
        assertEquals(
            "TCP-Spoofing.auth.vercel.com;ttl.auto",
            DialModeQuickSettingsPresets.defaultValue(DialModeQuickSettingsPresets.TCP_SPOOFING),
        )
        assertTrue(DialModeQuickSettingsPresets.sniSpoofing.any { it.value.contains("hostname.auto.") })
        assertTrue(DialModeQuickSettingsPresets.sniSpoofing.any { it.value.contains("hex.auto.160301000100") })
        assertTrue(DialModeQuickSettingsPresets.sniSpoofing.any {
            it.value == "Decoy222.strict.fullhello.auto.chatgpt.com|grok.com|hcapcha.com|linkedin.com"
        })

        val targets = DialModeQuickSettingsPresets.domains +
            DialModeQuickSettingsPresets.domainValue(DialModeQuickSettingsPresets.domainOptions.last())
        for ((_, method) in DialModeQuickSettingsPresets.methodOptions) {
            for (strict in listOf(false, true)) {
                for (drop in DialModeQuickSettingsPresets.dropModes) {
                    val methodTargetPairs = if (method == "hex") {
                        listOf("160301000100")
                    } else {
                        targets
                    }
                    for (target in methodTargetPairs) {
                        val parts = DecoyDialModeParts(strict, method, drop, target)
                        val encoded = DialModeQuickSettingsPresets.buildDecoy(parts)
                        assertTrue(encoded != null, "Could not encode $parts")
                        assertEquals(parts, DialModeQuickSettingsPresets.decoyParts(encoded!!))
                    }
                }
            }
        }
    }

    @Test
    fun validatesHexDecoyBytesAndSupportsDefaultAndExplicitClienthelloForms() {
        assertEquals(
            "Decoy222.auto.chatgpt.com",
            DialModeQuickSettingsPresets.buildDecoy(DecoyDialModeParts(false, "", "auto", "chatgpt.com")),
        )
        assertEquals(
            "Decoy222.clienthello.auto.chatgpt.com",
            DialModeQuickSettingsPresets.buildDecoy(DecoyDialModeParts(false, "clienthello", "auto", "chatgpt.com")),
        )
        assertNull(DialModeQuickSettingsPresets.buildDecoy(DecoyDialModeParts(false, "hex", "auto", "1603010001")))
        assertNull(DialModeQuickSettingsPresets.buildDecoy(DecoyDialModeParts(false, "hex", "auto", "16030100010")))
        assertNull(DialModeQuickSettingsPresets.buildDecoy(DecoyDialModeParts(false, "hex", "auto", "1603010001zz")))
        assertTrue(DialModeQuickSettingsPresets.buildDecoy(DecoyDialModeParts(false, "hex", "auto", "160301000100")) != null)
    }

    @Test
    fun tcpSpoofingUsesTheFiveSelectedDomainsInOrderAndCanRandomizeAcrossAllFive() {
        assertEquals(
            listOf(
                "auth.vercel.com",
                "static.cloudflareinsights.com",
                "security.vercel.com",
                "newassets.hcaptcha.com",
                "hcaptcha.com",
            ),
            DialModeQuickSettingsPresets.tcpDomains,
        )
        assertEquals(
            DialModeQuickSettingsPresets.tcpDomains.map { "TCP-Spoofing.$it;ttl.auto" },
            DialModeQuickSettingsPresets.tcpSpoofing.map { it.value },
        )
        val option = DialModeQuickSettingsPresets.tcpDomainOptions.last()
        assertEquals(
            "TCP-Spoofing.auth.vercel.com;ttl.auto||TCP-Spoofing.static.cloudflareinsights.com;ttl.auto||" +
                "TCP-Spoofing.security.vercel.com;ttl.auto||TCP-Spoofing.newassets.hcaptcha.com;ttl.auto||TCP-Spoofing.hcaptcha.com;ttl.auto",
            DialModeQuickSettingsPresets.tcpValue(option),
        )
        assertEquals(DialModeQuickSettingsPresets.tcpDomains, DialModeQuickSettingsPresets.tcpDomainsForOption(option))
        assertEquals(listOf("auth.vercel.com"), DialModeQuickSettingsPresets.tcpDomainsForOption("auth.vercel.com"))
        assertEquals(option, DialModeQuickSettingsPresets.tcpDomainOption(DialModeQuickSettingsPresets.tcpValue(option)))
        assertTrue(DialModeQuickSettingsPresets.tcpAutoTtlEnabled(DialModeQuickSettingsPresets.tcpValue(option)) == true)
        assertTrue(DialModeQuickSettingsPresets.tcpAutoTtlEnabled(DialModeQuickSettingsPresets.tcpValue(option, false)) == false)
        assertEquals("TCP-Spoofing.hcaptcha.com", DialModeQuickSettingsPresets.tcpValue("hcaptcha.com", false))
        assertEquals(
            listOf("chatgpt.com", "grok.com", "hcapcha.com", "linkedin.com"),
            DialModeQuickSettingsPresets.domains,
        )
    }

    @Test
    fun ttlAndTlhCoverEveryFamilyFilterListValueAndAlternativeForm() {
        assertTrue("IPv4 + IPv6 (separate lists)" in DialModeQuickSettingsPresets.familyOptions)
        assertEquals("ttl.auto", DialModeQuickSettingsPresets.buildTtl("", "auto"))
        assertEquals("ttl4.auto", DialModeQuickSettingsPresets.buildTtl("4", "auto"))
        assertEquals("ttl6.auto", DialModeQuickSettingsPresets.buildTtl("6", "auto"))
        assertEquals("ttl4.1;ttl6.2", DialModeQuickSettingsPresets.buildTtl("46s", "1", ipv6Values = "2"))
        assertEquals(
            "ttl4.1;ttl6.2||ttl4.3;ttl6.4",
            DialModeQuickSettingsPresets.buildTtl("46s", "1||3", ipv6Values = "2||4"),
        )
        assertEquals("ttl.1,10,255,_", DialModeQuickSettingsPresets.buildTtl("", "1,10,255,_"))
        assertEquals("ttl4.1,2||ttl4.auto", DialModeQuickSettingsPresets.buildTtl("4", "1,2||auto"))
        assertEquals("ttl4.auto;ttl6.auto", DialModeQuickSettingsPresets.buildTtl("46", "auto"))
        assertEquals("oob.0,255,_", DialModeQuickSettingsPresets.buildOob("", "0,255,_"))
        assertEquals("oob6.0,1||oob6.2", DialModeQuickSettingsPresets.buildOob("6", "0,1||2"))
        assertEquals("oob4.1;oob6.2", DialModeQuickSettingsPresets.buildOob("46s", "1", ipv6Values = "2"))
        assertEquals(
            "oob4.1;oob6.2||oob4.3;oob6.4",
            DialModeQuickSettingsPresets.buildOob("46s", "1||3", ipv6Values = "2||4"),
        )
        assertEquals("oob4.0;oob6.0", DialModeQuickSettingsPresets.buildOob("46", "0"))
        assertNull(DialModeQuickSettingsPresets.buildTtl("", "0"))
        assertNull(DialModeQuickSettingsPresets.buildTtl("", "256"))
        assertNull(DialModeQuickSettingsPresets.buildOob("", "-1"))
        assertNull(DialModeQuickSettingsPresets.buildOob("", "256"))
        assertNull(DialModeQuickSettingsPresets.buildOob("", "0||"))
        assertNull(DialModeQuickSettingsPresets.buildTtl("46s", "1||3", ipv6Values = "2"))
        assertNull(DialModeQuickSettingsPresets.buildOob("46s", "1", ipv6Values = "2||4"))
    }

    @Test
    fun ttlAndTlhCanBeCombinedAndAlternativeFamiliesAreRestored() {
        assertEquals(
            "ttl4.auto;oob6.0||ttl4.auto;oob6.1,2",
            DialModeQuickSettingsPresets.buildTtl("4", "auto", DialModeListParts("6", "0||1,2")),
        )
        assertEquals(
            "ttl4.auto;ttl6.auto;oob4.0;oob6.0",
            DialModeQuickSettingsPresets.buildTtl("46", "auto", DialModeListParts("46", "0")),
        )
        assertEquals(
            "ttl4.1;ttl6.2;oob4.7;oob6.8",
            DialModeQuickSettingsPresets.buildTtl(
                "46s",
                "1",
                DialModeListParts("46s", "7", "8"),
                ipv6Values = "2",
            ),
        )
        assertEquals(DialModeListParts("46", "auto"), DialModeQuickSettingsPresets.listParts("ttl4.auto;ttl6.auto", "ttl"))
        assertEquals(
            DialModeListParts("46s", "1||3", "2||4"),
            DialModeQuickSettingsPresets.listParts("ttl4.1;ttl6.2||ttl4.3;ttl6.4", "ttl"),
        )
        assertEquals(
            DialModeListParts("46s", "1", "2"),
            DialModeQuickSettingsPresets.listParts("oob4.1;oob6.2", "oob"),
        )
        assertNull(DialModeQuickSettingsPresets.listParts("ttl4.1||ttl6.2", "ttl"))
        assertEquals(DialModeQuickSettingsPresets.TTL_AUTO, DialModeQuickSettingsPresets.categoryFor("oob4.0;ttl6.auto"))
        assertEquals(DialModeQuickSettingsPresets.TLH, DialModeQuickSettingsPresets.categoryFor("oob.0||"))
        assertEquals(DialModeQuickSettingsPresets.TTL_AUTO, DialModeQuickSettingsPresets.categoryFor("ttl4.auto||oob6.0"))
        assertEquals(DialModeQuickSettingsPresets.SNI_SPOOFING, DialModeQuickSettingsPresets.categoryFor("Decoy222.auto.chatgpt.com"))
    }
}
