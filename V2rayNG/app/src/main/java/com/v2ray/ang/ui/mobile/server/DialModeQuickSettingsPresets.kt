package com.v2ray.ang.ui.mobile.server

internal data class DialModeQuickPreset(
    val label: String,
    val value: String,
)

internal data class DecoyDialModeParts(
    val strict: Boolean,
    val method: String,
    val drop: String,
    val target: String,
)

internal data class DialModeListParts(
    val family: String,
    val values: String,
    val ipv6Values: String? = null,
)

/** Structured inputs for every DialMode family supported by the Xray core bundled by CI. */
internal object DialModeQuickSettingsPresets {
    const val NONE = "none"
    const val SNI_SPOOFING = "SniSpoofing"
    const val TCP_SPOOFING = "TCPSpoofing"
    const val TTL_AUTO = "TTL.Auto"
    const val TLH = "TLH"

    private const val ALL_DOMAINS_OPTION = "All four domains (random per dial)"
    private const val ALL_DOMAINS_VALUE = "chatgpt.com|grok.com|hcapcha.com|linkedin.com"
    private const val ALL_TCP_DOMAINS_OPTION = "All five domains (random alternative per dial)"

    val categories = listOf(NONE, SNI_SPOOFING, TCP_SPOOFING, TTL_AUTO, TLH)
    val domains = listOf("chatgpt.com", "grok.com", "hcapcha.com", "linkedin.com")
    val domainOptions = domains + ALL_DOMAINS_OPTION
    val tcpDomains = listOf(
        "auth.vercel.com",
        "static.cloudflareinsights.com",
        "security.vercel.com",
        "newassets.hcaptcha.com",
        "hcaptcha.com",
    )
    val tcpDomainOptions = tcpDomains + ALL_TCP_DOMAINS_OPTION
    val methodOptions = listOf(
        "clienthello (default)" to "",
        "clienthello (explicit)" to "clienthello",
        "fullhello" to "fullhello",
        "hellostart" to "hellostart",
        "hostname" to "hostname",
        "hex" to "hex",
    )
    val dropModes = listOf("auto", "auto-ipopt", "ipopt", "md5") + (1..255).map(Int::toString)
    val familyOptions = listOf(
        "Any IP family", "IPv4 only", "IPv6 only", "IPv4 + IPv6 (same list)", "IPv4 + IPv6 (separate lists)"
    )

    private val exampleSniMethods = listOf("clienthello", "fullhello", "hellostart", "hostname", "hex")
    val sniSpoofing: List<DialModeQuickPreset> = buildList {
        for (strict in listOf(false, true)) {
            for (method in exampleSniMethods) {
                val targets = if (method == "hex") {
                    listOf("160301000100")
                } else {
                    domains + ALL_DOMAINS_VALUE
                }
                for (domain in targets) {
                    val strictPart = if (strict) "strict." else ""
                    val value = "Decoy222.$strictPart$method.auto.$domain"
                    add(DialModeQuickPreset(value, value))
                }
            }
        }
    }

    val tcpSpoofing: List<DialModeQuickPreset> = tcpDomains.map { domain ->
        val value = tcpValue(domain)
        DialModeQuickPreset(value, value)
    }

    val ttlAuto: List<DialModeQuickPreset> = listOf("ttl.auto", "ttl4.auto", "ttl6.auto").map { value ->
        DialModeQuickPreset(value, value)
    }

    val tlh: List<DialModeQuickPreset> = listOf("oob.0", "oob4.0", "oob6.0").map { value ->
        DialModeQuickPreset(value, value)
    }

    /** Suggestions for the editable single-profile DialMode input; Quick Settings uses builders below. */
    val all: List<DialModeQuickPreset> = sniSpoofing + tcpSpoofing + ttlAuto + tlh

    fun showRawField(category: String?): Boolean = category == SNI_SPOOFING

    fun defaultValue(category: String?): String = when (category) {
        SNI_SPOOFING -> "Decoy222.clienthello.auto.$ALL_DOMAINS_VALUE"
        TCP_SPOOFING -> tcpValue(tcpDomains.first())
        TTL_AUTO -> "ttl.auto"
        TLH -> "oob.0"
        else -> ""
    }

    fun methodLabel(method: String): String = methodOptions.firstOrNull { it.second == method }?.first
        ?: methodOptions.first().first

    fun methodValue(label: String): String = methodOptions.firstOrNull { it.first == label }?.second
        ?: methodOptions.first().second

    fun domainValue(option: String): String = if (option == ALL_DOMAINS_OPTION) ALL_DOMAINS_VALUE else option

    fun domainOption(value: String): String = when (value) {
        ALL_DOMAINS_VALUE -> ALL_DOMAINS_OPTION
        in domains -> value
        else -> ""
    }

    fun tcpValue(option: String, useAutoTtl: Boolean = true): String = if (option == ALL_TCP_DOMAINS_OPTION) {
        tcpDomains.joinToString("||") { tcpMode(it, useAutoTtl) }
    } else {
        tcpMode(option, useAutoTtl)
    }

    private fun tcpMode(domain: String, useAutoTtl: Boolean): String =
        "TCP-Spoofing.$domain" + if (useAutoTtl) ";ttl.auto" else ""

    fun tcpDomainsForOption(option: String): List<String> = when {
        option == ALL_TCP_DOMAINS_OPTION -> tcpDomains
        option in tcpDomains -> listOf(option)
        else -> emptyList()
    }

    fun tcpDomainOption(value: String): String {
        if (value.isBlank()) return tcpDomains.first()
        val alternatives = value.split("||")
        val domains = alternatives.mapNotNull { alternative ->
            alternative.split(';')
                .firstOrNull { it.startsWith("TCP-Spoofing.") }
                ?.removePrefix("TCP-Spoofing.")
        }
        if (domains == tcpDomains) return ALL_TCP_DOMAINS_OPTION
        return domains.firstOrNull()?.takeIf { it in tcpDomains } ?: tcpDomains.first()
    }

    fun tcpAutoTtlEnabled(value: String): Boolean? {
        val alternatives = value.split("||")
            .filter { alternative -> alternative.split(';').any { it.startsWith("TCP-Spoofing.") } }
        if (alternatives.isEmpty()) return null
        return alternatives.all { alternative -> "ttl.auto" in alternative.split(';') }
    }

    fun decoyParts(value: String): DecoyDialModeParts? {
        val decoy = value.split("||")
            .asSequence()
            .flatMap { it.split(";").asSequence() }
            .firstOrNull { it.startsWith("Decoy222.") }
            ?: return null
        var rest = decoy.removePrefix("Decoy222.")
        val strict = rest.startsWith("strict.")
        if (strict) rest = rest.removePrefix("strict.")
        val method = methodOptions.map { it.second }.filter(String::isNotEmpty)
            .firstOrNull { rest.startsWith("$it.") }
            ?.also { rest = rest.removePrefix("$it.") }
            ?: ""
        val firstDot = rest.indexOf('.')
        if (firstDot <= 0 || firstDot == rest.lastIndex) return null
        val drop = rest.substring(0, firstDot)
        val target = rest.substring(firstDot + 1)
        if (drop !in dropModes || target.isBlank()) return null
        return DecoyDialModeParts(strict = strict, method = method, drop = drop, target = target)
    }

    fun buildDecoy(parts: DecoyDialModeParts): String? {
        if (parts.method !in methodOptions.map { it.second } || parts.drop !in dropModes || parts.target.isBlank()) {
            return null
        }
        if (parts.method == "hex" && (parts.target.length < 12 || parts.target.length % 2 != 0 || !parts.target.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' })) {
            return null
        }
        val strict = if (parts.strict) "strict." else ""
        val method = if (parts.method.isBlank()) "" else "${parts.method}."
        return "Decoy222.$strict$method${parts.drop}.${parts.target}"
    }

    fun listParts(value: String, name: String): DialModeListParts? {
        val alternatives = value.split("||").map { alternative ->
            alternative.split(';').mapNotNull { option ->
                val dot = option.indexOf('.')
                if (dot < 0) return@mapNotNull null
                val head = option.substring(0, dot)
                val suffix = when {
                    head == name -> ""
                    head == "${name}4" -> "4"
                    head == "${name}6" -> "6"
                    else -> return@mapNotNull null
                }
                suffix to option.substring(dot + 1)
            }
        }
        val firstAlternative = alternatives.firstOrNull { it.isNotEmpty() } ?: return null
        val families = firstAlternative.map { it.first }.toSet()
        if (alternatives.any { it.isEmpty() }) return null
        if (alternatives.any { it.map { part -> part.first }.toSet() != families }) return null
        if ("4" in families && "6" in families && "" !in families) {
            val pairs = alternatives.mapNotNull { optionParts ->
                val ipv4 = optionParts.firstOrNull { it.first == "4" }?.second
                val ipv6 = optionParts.firstOrNull { it.first == "6" }?.second
                if (ipv4 == null || ipv6 == null) null else ipv4 to ipv6
            }
            if (pairs.isEmpty()) return null
            val ipv4Values = pairs.joinToString("||") { it.first }
            val ipv6Values = pairs.joinToString("||") { it.second }
            val family = if (pairs.all { it.first == it.second }) "46" else "46s"
            return DialModeListParts(family, ipv4Values, ipv6Values.takeIf { family == "46s" })
        }
        val family = firstAlternative.first().first
        val values = alternatives.mapNotNull { optionParts ->
            optionParts.firstOrNull { it.first == family }?.second
        }.distinct().joinToString("||")
        if (values.isBlank()) return null
        return DialModeListParts(family, values)
    }

    fun familyOption(family: String): String = when (family) {
        "4" -> "IPv4 only"
        "6" -> "IPv6 only"
        "46" -> "IPv4 + IPv6 (same list)"
        "46s" -> "IPv4 + IPv6 (separate lists)"
        else -> "Any IP family"
    }

    fun familyValue(option: String): String = when (option) {
        "IPv4 only" -> "4"
        "IPv6 only" -> "6"
        "IPv4 + IPv6 (same list)" -> "46"
        "IPv4 + IPv6 (separate lists)" -> "46s"
        else -> ""
    }

    fun buildTtl(
        family: String,
        values: String,
        oob: DialModeListParts? = null,
        ipv6Values: String? = null,
    ): String? {
        val ttlGroups = normalizeListGroups(values, minimum = 1, allowAuto = true) ?: return null
        val ttl6Groups = if (family == "46s") {
            normalizeListGroups(ipv6Values ?: values, minimum = 1, allowAuto = true) ?: return null
        } else {
            null
        }
        val ttlModes = familyModeGroups("ttl", family, ttlGroups, ttl6Groups) ?: return null
        val oobModes = oob?.let { parts ->
            val oobGroups = normalizeListGroups(parts.values, minimum = 0, allowAuto = false) ?: return null
            val oob6Groups = if (parts.family == "46s") {
                normalizeListGroups(parts.ipv6Values ?: parts.values, minimum = 0, allowAuto = false) ?: return null
            } else {
                null
            }
            familyModeGroups("oob", parts.family, oobGroups, oob6Groups) ?: return null
        }
        return if (oob == null) {
            ttlModes.joinToString("||")
        } else {
            ttlModes.flatMap { ttlMode -> oobModes!!.map { oobMode -> "$ttlMode;$oobMode" } }.joinToString("||")
        }
    }

    fun buildOob(family: String, values: String, ipv6Values: String? = null): String? {
        val groups = normalizeListGroups(values, minimum = 0, allowAuto = false) ?: return null
        val ipv6Groups = if (family == "46s") {
            normalizeListGroups(ipv6Values ?: values, minimum = 0, allowAuto = false) ?: return null
        } else {
            null
        }
        return familyModeGroups("oob", family, groups, ipv6Groups)?.joinToString("||")
    }

    fun categoryFor(value: String): String? {
        val entries = value.split("||").flatMap { it.split(';') }
        return when {
            entries.any { it.startsWith("Decoy222.") } -> SNI_SPOOFING
            entries.any { it.startsWith("TCP-Spoofing.") } -> TCP_SPOOFING
            entries.any { it.startsWith("ttl.") || it.startsWith("ttl4.") || it.startsWith("ttl6.") } -> TTL_AUTO
            entries.any { it.startsWith("oob.") || it.startsWith("oob4.") || it.startsWith("oob6.") } -> TLH
            value.isBlank() -> NONE
            else -> null
        }
    }

    private fun normalizeListGroups(input: String, minimum: Int, allowAuto: Boolean): List<String>? {
        if (input.isBlank()) return null
        val groups = input.split("||")
        if (groups.any(String::isBlank)) return null
        val normalized = groups.map { group ->
            val values = group.split(',').map(String::trim)
            if (values.isEmpty() || values.any(String::isEmpty)) return null
            for (value in values) {
                if (value == "_" || (allowAuto && value == "auto")) continue
                val number = value.toIntOrNull() ?: return null
                if (number !in minimum..255) return null
            }
            values.joinToString(",")
        }
        return normalized
    }

    private fun familyModeGroups(
        name: String,
        family: String,
        groups: List<String>,
        ipv6Groups: List<String>? = null,
    ): List<String>? {
        return when (family) {
            "46" -> groups.map { "${name}4.$it;${name}6.$it" }
            "46s" -> {
                val other = ipv6Groups ?: return null
                if (groups.size != other.size) return null
                groups.zip(other).map { (ipv4, ipv6) -> "${name}4.$ipv4;${name}6.$ipv6" }
            }
            else -> groups.map { "$name$family.$it" }
        }
    }
}
