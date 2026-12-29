package com.v2ray.ang.ui.mobile.server

internal data class DialModeQuickPreset(
    val label: String,
    val value: String,
)

/** Curated DialMode values supported by the Xray core bundled by the build workflow. */
internal object DialModeQuickSettingsPresets {
    const val SNI_SPOOFING = "SniSpoofing"
    const val TCP_SPOOFING = "TCPSpoofing"
    const val TTL_AUTO = "TTL.Auto"
    const val TLH = "TLH"

    val categories = listOf(SNI_SPOOFING, TCP_SPOOFING, TTL_AUTO, TLH)
    val domains = listOf("chatgpt.com", "grok.com", "hcapcha.com", "linkedin.com")

    private val sniMethods = listOf("clienthello", "fullhello", "hellostart", "hostname")
    private val automaticTtlDrops = listOf("auto")

    val sniSpoofing: List<DialModeQuickPreset> = buildList {
        for (strict in listOf(false, true)) {
            for (method in sniMethods) {
                for (drop in automaticTtlDrops) {
                    for (domain in domains) {
                        val strictPart = if (strict) "strict." else ""
                        val value = "Decoy222.$strictPart$method.$drop.$domain"
                        add(DialModeQuickPreset(value, value))
                    }
                }
            }
        }
    }

    val tcpSpoofing: List<DialModeQuickPreset> = domains.map { domain ->
        val value = "TCP-Spoofing.$domain"
        DialModeQuickPreset(value, value)
    }

    val ttlAuto: List<DialModeQuickPreset> = listOf("ttl.auto", "ttl4.auto", "ttl6.auto").map { value ->
        DialModeQuickPreset(value, value)
    }

    val tlh: List<DialModeQuickPreset> = listOf(
        "oob.0",
        "oob.0,0",
        "oob4.0",
        "oob4.0,0",
        "oob6.0",
        "oob6.0,0",
    ).map { value -> DialModeQuickPreset(value, value) }

    val all: List<DialModeQuickPreset> = sniSpoofing + tcpSpoofing + ttlAuto + tlh

    fun forCategory(category: String): List<DialModeQuickPreset> = when (category) {
        SNI_SPOOFING -> sniSpoofing
        TCP_SPOOFING -> tcpSpoofing
        TTL_AUTO -> ttlAuto
        TLH -> tlh
        else -> emptyList()
    }

    fun categoryFor(value: String): String? = when {
        value.startsWith("Decoy222.") -> SNI_SPOOFING
        value.startsWith("TCP-Spoofing.") -> TCP_SPOOFING
        value.startsWith("ttl.") || value.startsWith("ttl4.") || value.startsWith("ttl6.") -> TTL_AUTO
        value.startsWith("oob") -> TLH
        else -> null
    }
}
