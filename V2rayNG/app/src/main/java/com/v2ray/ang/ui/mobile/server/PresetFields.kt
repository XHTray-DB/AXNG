package com.v2ray.ang.ui.mobile.server

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.ui.mobile.compose.FormDropdownField
import com.v2ray.ang.ui.mobile.compose.FormTextField
import com.v2ray.ang.ui.mobile.compose.SettingsSwitchItem

/** DialModes the core understands as written; picking one fills the field, which stays hand-editable. */
private val DIAL_MODE_PRESETS = DialModeQuickSettingsPresets.all.map { it.value }

private val NOISE_ITEMS = List(24) { """{"rand":"1200-1230","delay":"10"}""" }.joinToString(",")

/** finalMask presets: name to the JSON a pick puts in the field. */
private val FINAL_MASK_PRESETS = listOf(
    "tlshello-0-len (0-104-1-0-0-114-1-1-11)" to
        """{"tcp":[{"type":"fragment","settings":{"packets":"tlshello","lengths":["0","104","1"],"delays":["0"],"maxSplit":"0"}},{"type":"fragment","settings":{"packets":"1-1","lengths":["114","1"],"delays":["1"],"maxSplit":"11"}}]}""",
    "tlshello (6-98-1-0-0-114-1-1-11)" to
        """{"tcp":[{"type":"fragment","settings":{"packets":"tlshello","lengths":["6","98","1"],"delays":["0"],"maxSplit":"0"}},{"type":"fragment","settings":{"packets":"1-1","lengths":["114","1"],"delays":["1"],"maxSplit":"11"}}]}""",
    "udp-noise (rnd-24-1200-1230)" to
        """{"udp":[{"type":"noise","settings":{"reset":"28","noise":[$NOISE_ITEMS]}}]}""",
    "merge" to
        """{"tcp":[{"type":"merge","settings":{"times":100,"delayMs":30,"maxBytes":16384}}]}""",
)

/** dialMode goes to streamSettings.sockopt.dialMode; Xray reads it exactly as written. */
@Composable
internal fun DialModeField(
    value: String,
    label: String = stringResource(R.string.server_lab_dial_mode),
    onValueChange: (String) -> Unit,
) {
    FormDropdownField(
        label, value, DIAL_MODE_PRESETS, onValueChange,
        editable = true,
        supportingText = when {
            value.contains("TCP-Spoofing") -> "TCP-Spoofing needs root mode (raw socket), Linux/Android, IPv4 only"
            else -> value.ifBlank { "default" }
        }
    )
}

/** Category-specific builders; the editable raw Decoy value is intentionally absent elsewhere. */
@Composable
internal fun QuickDialModeField(
    profile: ProfileItem,
    value: String,
    category: String?,
    onCategoryChange: (String?) -> Unit,
    onValueChange: (String) -> Unit,
    tcpProbePort: Int = 443,
    canResolveAddress: Boolean = true,
    onAddressResolved: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val noneCategoryLabel = stringResource(R.string.quick_settings_dial_mode_none)
    val categoryOptions = DialModeQuickSettingsPresets.categories.map { categoryOption ->
        if (categoryOption == DialModeQuickSettingsPresets.NONE) noneCategoryLabel else categoryOption
    }
    val selectedCategory = if (category == DialModeQuickSettingsPresets.NONE) noneCategoryLabel else category.orEmpty()
    var capabilitySnapshot by remember(context) {
        mutableStateOf(DialModeCapabilityCache.cached(context))
    }
    LaunchedEffect(context) {
        if (capabilitySnapshot == null) {
            capabilitySnapshot = DialModeCapabilityCache.getOrDetect(context)
        }
    }

    val initialDecoy = DialModeQuickSettingsPresets.decoyParts(value)
        ?: DecoyDialModeParts(strict = false, method = "", drop = "auto", target = "chatgpt.com")
    var decoy by remember(profile, category) { mutableStateOf(initialDecoy) }
    var hexInput by remember(profile, category) {
        mutableStateOf(initialDecoy.target.takeIf { initialDecoy.method == "hex" } ?: "160301000100")
    }

    val initialTtl = DialModeQuickSettingsPresets.listParts(value, "ttl")
        ?: DialModeListParts(family = "", values = "auto")
    val initialOob = DialModeQuickSettingsPresets.listParts(value, "oob")
    var ttlFamily by remember(profile, category) { mutableStateOf(initialTtl.family) }
    var ttlValues by remember(profile, category) { mutableStateOf(initialTtl.values) }
    var ttlIpv6Values by remember(profile, category) {
        mutableStateOf(initialTtl.ipv6Values ?: initialTtl.values)
    }
    var oobFamily by remember(profile, category) { mutableStateOf(initialOob?.family ?: "") }
    var oobValues by remember(profile, category) { mutableStateOf(initialOob?.values ?: "0") }
    var oobIpv6Values by remember(profile, category) {
        mutableStateOf(initialOob?.ipv6Values ?: initialOob?.values ?: "0")
    }
    var includeOob by remember(profile, category) { mutableStateOf(initialOob != null) }

    var tcpDomain by remember(profile, category) {
        mutableStateOf(DialModeQuickSettingsPresets.tcpDomainOption(value))
    }
    var tcpAutoTtl by remember(profile, category) {
        mutableStateOf(DialModeQuickSettingsPresets.tcpAutoTtlEnabled(value) ?: true)
    }
    var domainProbeResults by remember(profile, category) {
        mutableStateOf(emptyList<TcpSpoofingProbeResult>())
    }
    var domainProbeStatus by remember(profile, category) { mutableStateOf("") }
    var isResolvingDomains by remember(profile, category) { mutableStateOf(false) }

    LaunchedEffect(profile, category, value, tcpDomain, tcpProbePort, canResolveAddress) {
        val isTcpSpoofing = category == DialModeQuickSettingsPresets.TCP_SPOOFING
        val isSniSpoofing = category == DialModeQuickSettingsPresets.SNI_SPOOFING
        if (!isTcpSpoofing && !isSniSpoofing) return@LaunchedEffect
        if (!canResolveAddress) {
            domainProbeResults = emptyList()
            domainProbeStatus = "This Custom JSON endpoint is not supported for automatic address updates."
            return@LaunchedEffect
        }

        val domains = if (isTcpSpoofing) {
            DialModeQuickSettingsPresets.tcpDomainsForOption(tcpDomain)
        } else {
            TcpSpoofingDomainProbe.decoyDomains(value)
        }
        if (domains.isEmpty()) {
            domainProbeResults = emptyList()
            domainProbeStatus = if (isTcpSpoofing) {
                "Choose a TCP-Spoofing hostname to resolve and test."
            } else {
                "This Decoy method has no hostname to resolve."
            }
            return@LaunchedEffect
        }

        isResolvingDomains = true
        domainProbeResults = emptyList()
        domainProbeStatus = "Resolving DNS and testing TCP/TLS latency on port $tcpProbePort…"
        try {
            val results = TcpSpoofingDomainProbe.resolveAndProbe(domains, tcpProbePort)
            domainProbeResults = results
            val selected = TcpSpoofingDomainProbe.selectAddress(results, ipv4Only = false)
            if (selected != null) {
                onAddressResolved(selected.address)
                val latency = selected.result.latencyMillis?.let { " ($it ms)" }.orEmpty()
                domainProbeStatus = when {
                    selected.result.ip == null -> "DNS returned no IP; keeping ${selected.address} as the profile address."
                    selected.usedFallback -> "All eligible TCP/TLS probes failed; keeping the first attempted address ${selected.address}."
                    else -> "Fastest IP ${selected.address}$latency will be saved as the profile address."
                }
            } else {
                domainProbeStatus = "No address was returned; the existing profile address is unchanged."
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            val fallbackDomain = domains.first()
            onAddressResolved(fallbackDomain)
            domainProbeStatus = "DNS or TCP/TLS testing failed; keeping $fallbackDomain as the profile address."
        } finally {
            isResolvingDomains = false
        }
    }

    fun emitTtl() {
        val oob = if (includeOob) {
            DialModeListParts(oobFamily, oobValues, oobIpv6Values.takeIf { oobFamily == "46s" })
        } else {
            null
        }
        DialModeQuickSettingsPresets.buildTtl(
            ttlFamily,
            ttlValues,
            oob,
            ttlIpv6Values.takeIf { ttlFamily == "46s" },
        )?.let(onValueChange)
    }

    fun emitOob() {
        DialModeQuickSettingsPresets.buildOob(
            oobFamily,
            oobValues,
            oobIpv6Values.takeIf { oobFamily == "46s" },
        )?.let(onValueChange)
    }

    Column {
        FormDropdownField(
            label = "DialMode category",
            value = selectedCategory,
            options = categoryOptions,
            onValueChange = { selected ->
                onCategoryChange(if (selected == noneCategoryLabel) DialModeQuickSettingsPresets.NONE else selected)
            },
            placeholder = "Choose a category",
        )
        DialModeCapabilitySummary(capabilitySnapshot)

        when (category) {
            DialModeQuickSettingsPresets.SNI_SPOOFING -> {
                FormDropdownField(
                    label = "Decoy method",
                    value = DialModeQuickSettingsPresets.methodLabel(decoy.method),
                    options = DialModeQuickSettingsPresets.methodOptions.map { it.first },
                    onValueChange = { selected ->
                        val nextMethod = DialModeQuickSettingsPresets.methodValue(selected)
                        val updated = decoy.copy(
                            method = nextMethod,
                            target = if (nextMethod == "hex") hexInput
                            else if (decoy.method == "hex") DialModeQuickSettingsPresets.domains.first()
                            else decoy.target,
                        )
                        decoy = updated
                        DialModeQuickSettingsPresets.buildDecoy(updated)?.let(onValueChange)
                    },
                )
                SettingsSwitchItem(
                    title = "Strict Decoy",
                    summary = "Close the connection if the configured Decoy cannot be sent",
                    checked = decoy.strict,
                    onCheckedChange = { enabled ->
                        val updated = decoy.copy(strict = enabled)
                        decoy = updated
                        DialModeQuickSettingsPresets.buildDecoy(
                            if (updated.method == "hex") updated.copy(target = hexInput) else updated
                        )?.let(onValueChange)
                    },
                )
                FormDropdownField(
                    label = "Decoy drop mode",
                    value = decoy.drop,
                    options = DialModeQuickSettingsPresets.dropModes,
                    onValueChange = { selected ->
                        val updated = decoy.copy(drop = selected)
                        decoy = updated
                        DialModeQuickSettingsPresets.buildDecoy(
                            if (updated.method == "hex") updated.copy(target = hexInput) else updated
                        )?.let(onValueChange)
                    },
                    supportingText = "auto, auto-ipopt, ipopt, md5, or TTL 1–255",
                )
                if (decoy.method == "hex") {
                    val validHex = DialModeQuickSettingsPresets.buildDecoy(decoy.copy(target = hexInput)) != null
                    FormTextField(
                        label = "Decoy hex bytes",
                        value = hexInput,
                        onValueChange = { updated ->
                            hexInput = updated
                            DialModeQuickSettingsPresets.buildDecoy(decoy.copy(target = updated))?.let(onValueChange)
                        },
                        keyboardType = KeyboardType.Ascii,
                        isError = !validHex,
                        supportingText = if (validHex) "Even-length hex, at least 6 bytes" else "Enter at least 6 bytes as even-length hexadecimal",
                    )
                } else {
                    FormDropdownField(
                        label = "Decoy domain",
                        value = DialModeQuickSettingsPresets.domainOption(decoy.target),
                        options = DialModeQuickSettingsPresets.domainOptions,
                        onValueChange = { selected ->
                            val updated = decoy.copy(target = DialModeQuickSettingsPresets.domainValue(selected))
                            decoy = updated
                            DialModeQuickSettingsPresets.buildDecoy(updated)?.let(onValueChange)
                        },
                        placeholder = "Choose one domain or all four",
                    )
                }
                DialModeProbeSummary(domainProbeStatus, isResolvingDomains, domainProbeResults, ipv4Only = false)
            }

            DialModeQuickSettingsPresets.TCP_SPOOFING -> {
                SettingsSwitchItem(
                    title = stringResource(R.string.quick_settings_tcp_auto_ttl_title),
                    summary = stringResource(R.string.quick_settings_tcp_auto_ttl_summary),
                    checked = tcpAutoTtl,
                    onCheckedChange = { enabled ->
                        tcpAutoTtl = enabled
                        onValueChange(DialModeQuickSettingsPresets.tcpValue(tcpDomain, enabled))
                    },
                )
                FormDropdownField(
                    label = "TCP-Spoofing hostname",
                    value = tcpDomain,
                    options = DialModeQuickSettingsPresets.tcpDomainOptions,
                    onValueChange = { selected ->
                        tcpDomain = selected
                        onValueChange(DialModeQuickSettingsPresets.tcpValue(selected, tcpAutoTtl))
                    },
                    supportingText = "Shows IPv4/IPv6 addresses; the fastest available IP is saved. The hostname stays in DialMode.",
                )
                DialModeProbeSummary(domainProbeStatus, isResolvingDomains, domainProbeResults, ipv4Only = false)
            }

            DialModeQuickSettingsPresets.TTL_AUTO -> {
                FormDropdownField(
                    label = "TTL family filter",
                    value = DialModeQuickSettingsPresets.familyOption(ttlFamily),
                    options = DialModeQuickSettingsPresets.familyOptions,
                    onValueChange = { selected ->
                        val nextFamily = DialModeQuickSettingsPresets.familyValue(selected)
                        if (nextFamily == "46s" && ttlFamily != "46s") ttlIpv6Values = ttlValues
                        ttlFamily = nextFamily
                        emitTtl()
                    },
                )
                val ttlValid = DialModeQuickSettingsPresets.buildTtl(
                    ttlFamily,
                    ttlValues,
                    ipv6Values = ttlIpv6Values.takeIf { ttlFamily == "46s" },
                ) != null
                FormTextField(
                    label = if (ttlFamily == "46s") "TTL IPv4 values / alternatives" else "TTL values / alternatives",
                    value = ttlValues,
                    onValueChange = { updated ->
                        ttlValues = updated
                        emitTtl()
                    },
                    keyboardType = KeyboardType.Ascii,
                    isError = !ttlValid,
                    supportingText = if (ttlValid) "1–255, auto, or _; use commas for writes and || for alternatives" else "Use 1–255, auto, or _; separate alternatives with ||",
                )
                if (ttlFamily == "46s") {
                    FormTextField(
                        label = "TTL IPv6 values / alternatives",
                        value = ttlIpv6Values,
                        onValueChange = { updated ->
                            ttlIpv6Values = updated
                            emitTtl()
                        },
                        keyboardType = KeyboardType.Ascii,
                        isError = !ttlValid,
                        supportingText = if (ttlValid) "Same number of alternatives as IPv4; 1–255, auto, or _" else "Match the IPv4 alternative count; use 1–255, auto, or _",
                    )
                }
                SettingsSwitchItem(
                    title = "Combine with TLH (OOB)",
                    summary = "Apply a TTL and an out-of-band byte sequence in each selected alternative",
                    checked = includeOob,
                    onCheckedChange = { enabled ->
                        includeOob = enabled
                        emitTtl()
                    },
                )
                if (includeOob) {
                    FormDropdownField(
                        label = "TLH family filter",
                        value = DialModeQuickSettingsPresets.familyOption(oobFamily),
                        options = DialModeQuickSettingsPresets.familyOptions,
                        onValueChange = { selected ->
                            val nextFamily = DialModeQuickSettingsPresets.familyValue(selected)
                            if (nextFamily == "46s" && oobFamily != "46s") oobIpv6Values = oobValues
                            oobFamily = nextFamily
                            emitTtl()
                        },
                    )
                    val oobValid = DialModeQuickSettingsPresets.buildOob(
                        oobFamily,
                        oobValues,
                        oobIpv6Values.takeIf { oobFamily == "46s" },
                    ) != null
                    FormTextField(
                        label = if (oobFamily == "46s") "TLH IPv4 bytes / alternatives" else "TLH bytes / alternatives",
                        value = oobValues,
                        onValueChange = { updated ->
                            oobValues = updated
                            emitTtl()
                        },
                        keyboardType = KeyboardType.Ascii,
                        isError = !oobValid,
                        supportingText = if (oobValid) "0–255 or _; use commas for writes and || for alternatives" else "Use 0–255 or _; separate alternatives with ||",
                    )
                    if (oobFamily == "46s") {
                        FormTextField(
                            label = "TLH IPv6 bytes / alternatives",
                            value = oobIpv6Values,
                            onValueChange = { updated ->
                                oobIpv6Values = updated
                                emitTtl()
                            },
                            keyboardType = KeyboardType.Ascii,
                            isError = !oobValid,
                            supportingText = if (oobValid) "Same number of alternatives as IPv4; 0–255 or _" else "Match the IPv4 alternative count; use 0–255 or _",
                        )
                    }
                }
            }

            DialModeQuickSettingsPresets.TLH -> {
                FormDropdownField(
                    label = "TLH family filter",
                    value = DialModeQuickSettingsPresets.familyOption(oobFamily),
                    options = DialModeQuickSettingsPresets.familyOptions,
                    onValueChange = { selected ->
                        val nextFamily = DialModeQuickSettingsPresets.familyValue(selected)
                        if (nextFamily == "46s" && oobFamily != "46s") oobIpv6Values = oobValues
                        oobFamily = nextFamily
                        emitOob()
                    },
                )
                val oobValid = DialModeQuickSettingsPresets.buildOob(
                    oobFamily,
                    oobValues,
                    oobIpv6Values.takeIf { oobFamily == "46s" },
                ) != null
                FormTextField(
                    label = if (oobFamily == "46s") "TLH IPv4 bytes / alternatives" else "TLH bytes / alternatives",
                    value = oobValues,
                    onValueChange = { updated ->
                        oobValues = updated
                        emitOob()
                    },
                    keyboardType = KeyboardType.Ascii,
                    isError = !oobValid,
                    supportingText = if (oobValid) "0–255 or _; use commas for writes and || for alternatives" else "Use 0–255 or _; separate alternatives with ||",
                )
                if (oobFamily == "46s") {
                    FormTextField(
                        label = "TLH IPv6 bytes / alternatives",
                        value = oobIpv6Values,
                        onValueChange = { updated ->
                            oobIpv6Values = updated
                            emitOob()
                        },
                        keyboardType = KeyboardType.Ascii,
                        isError = !oobValid,
                        supportingText = if (oobValid) "Same number of alternatives as IPv4; 0–255 or _" else "Match the IPv4 alternative count; use 0–255 or _",
                    )
                }
            }
        }
        if (DialModeQuickSettingsPresets.showRawField(category)) {
            DialModeField(
                value = value,
                label = "DialMode (raw)",
                onValueChange = { raw ->
                    DialModeQuickSettingsPresets.decoyParts(raw)?.let { parsed ->
                        decoy = parsed
                        if (parsed.method == "hex") hexInput = parsed.target
                    }
                    onValueChange(raw)
                },
            )
        }
    }
}

@Composable
private fun DialModeCapabilitySummary(snapshot: DialModeCapabilitySnapshot?) {
    Text(
        text = "Device capability checks (cached for this app install)",
        style = MaterialTheme.typography.labelMedium,
    )
    if (snapshot == null) {
        Text("Checking network, root, and helper prerequisites…", style = MaterialTheme.typography.bodySmall)
        return
    }

    DialModeCapabilityRow(
        "SniSpoofing / Decoy",
        snapshot.standardTcpModesAvailable,
        if (snapshot.internetPermission) "Android TCP; no root required" else "Internet permission unavailable",
    )
    DialModeCapabilityRow(
        "TCPSpoofing",
        snapshot.tcpSpoofingAvailable,
        if (snapshot.internetPermission) "Standalone mode uses Decoy's ordinary TCP socket; no root/raw socket" else "Internet permission unavailable",
    )
    DialModeCapabilityRow(
        "TCPSpoofing + TTL/OOB",
        snapshot.tcpSpoofingCombinedAvailable,
        when {
            !snapshot.internetPermission -> "Internet permission unavailable"
            !snapshot.rootGranted -> "Root access not granted for the legacy raw path"
            !snapshot.tcpSpoofingHelperInstalled -> "TCP-Spoofing helper missing or not executable"
            else -> "Root and helper detected for the legacy raw path"
        },
    )
    DialModeCapabilityRow(
        "TTL.Auto",
        snapshot.standardTcpModesAvailable,
        if (snapshot.internetPermission) "Android TCP; no root required" else "Internet permission unavailable",
    )
    DialModeCapabilityRow(
        "TLH / OOB",
        snapshot.standardTcpModesAvailable,
        if (snapshot.internetPermission) "Android TCP; no root required" else "Internet permission unavailable",
    )
    Text(
        "Decoy methods: clienthello, fullhello, hellostart, hostname, and hex; drop modes: auto, auto-ipopt, ipopt, md5, and TTL 1–255. Combining TCP-Spoofing with TTL/OOB retains the legacy raw path and can require root/helper access.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun DialModeCapabilityRow(label: String, available: Boolean, detail: String) {
    Text(
        text = "${if (available) "✓" else "✕"} $label — $detail",
        color = if (available) Color(0xFF2E7D32) else Color(0xFFC62828),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun DialModeProbeSummary(
    status: String,
    isResolving: Boolean,
    results: List<TcpSpoofingProbeResult>,
    ipv4Only: Boolean,
) {
    Text(
        text = if (isResolving) "Resolving DNS and testing TCP/TLS latency…" else status,
        style = MaterialTheme.typography.bodySmall,
    )
    results.forEach { result ->
        val address = result.ip ?: "No DNS address"
        val latency = result.latencyMillis?.let { "$it ms" }
            ?: if (result.ip == null) "no IPs" else "unreachable"
        val family = result.ip?.let {
            when {
                ':' in it && ipv4Only -> "IPv6 (not eligible)"
                ':' in it -> "IPv6"
                else -> "IPv4"
            }
        }
        Text(
            text = "${result.domain} · $address${family?.let { " · $it" }.orEmpty()} · $latency",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** finalMask raw JSON, or one of the presets by name. */
@Composable
internal fun FinalMaskField(
    value: String,
    label: String = stringResource(R.string.server_lab_final_mask),
    onValueChange: (String) -> Unit,
) {
    FormDropdownField(
        label, value, FINAL_MASK_PRESETS.map { it.first },
        { picked -> onValueChange(FINAL_MASK_PRESETS.firstOrNull { it.first == picked }?.second ?: picked) },
        editable = true,
        supportingText = FINAL_MASK_PRESETS.firstOrNull { it.second == value }?.first
            ?: if (value.isBlank()) "default" else null
    )
}

/** Outbound targetStrategy values the core accepts; AsIs (the default) is not written to the config. */
private val TARGET_STRATEGY_OPTIONS = listOf(
    "AsIs", "UseIP", "UseIPv4", "UseIPv6", "UseIPv4v6", "UseIPv6v4",
    "ForceIP", "ForceIPv4", "ForceIPv6", "ForceIPv4v6", "ForceIPv6v4",
)

@Composable
internal fun TargetStrategyField(value: String, onValueChange: (String) -> Unit) {
    FormDropdownField(
        stringResource(R.string.server_lab_target_strategy), value.ifBlank { "AsIs" }, TARGET_STRATEGY_OPTIONS,
        onValueChange,
        supportingText = value.ifBlank { "default" }
    )
}

/** TLS 1.2 cipher suites, colon separated; TLS 1.3 suites are not configurable. */
private val CIPHER_SUITE_PRESETS = listOf(
    "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256:TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256:" +
        "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384:TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384:" +
        "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256:TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
    "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256:TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256:" +
        "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256:TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
    "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256:TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
)

@Composable
internal fun CipherSuitesField(value: String, onValueChange: (String) -> Unit) {
    FormDropdownField(
        stringResource(R.string.server_lab_cipher_suites), value, CIPHER_SUITE_PRESETS, onValueChange,
        editable = true,
        supportingText = value.ifBlank { "default" }
    )
}

private val CURVE_PREFERENCE_PRESETS = listOf(
    "X25519MLKEM768:X25519:P-256:P-384",
    "X25519:P-256:P-384",
    "X25519MLKEM768:X25519",
    "X25519",
    "P-256:P-384",
)

@Composable
internal fun CurvePreferencesField(value: String, onValueChange: (String) -> Unit) {
    FormDropdownField(
        stringResource(R.string.server_lab_curve_preferences), value, CURVE_PREFERENCE_PRESETS, onValueChange,
        editable = true,
        supportingText = value.ifBlank { "default" }
    )
}
