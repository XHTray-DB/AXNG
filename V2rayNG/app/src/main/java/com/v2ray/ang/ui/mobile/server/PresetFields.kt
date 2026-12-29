package com.v2ray.ang.ui.mobile.server

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.v2ray.ang.R
import com.v2ray.ang.ui.mobile.compose.FormDropdownField

/** dialModes the core understands as written; picking one fills the field, which stays hand-editable. */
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
            value.startsWith("TCP-Spoofing") -> "TCP-Spoofing needs root mode (raw socket), IPv4 only"
            else -> value.ifBlank { "default" }
        }
    )
}

/** Category presets plus the original editable DialMode field for advanced/custom values. */
@Composable
internal fun QuickDialModeField(
    value: String,
    category: String?,
    onCategoryChange: (String?) -> Unit,
    onValueChange: (String) -> Unit,
) {
    Column {
        FormDropdownField(
            label = "DialMode category",
            value = category.orEmpty(),
            options = DialModeQuickSettingsPresets.categories,
            onValueChange = onCategoryChange,
            placeholder = "Choose a category",
        )
        category?.let { selectedCategory ->
            val presets = DialModeQuickSettingsPresets.forCategory(selectedCategory)
            FormDropdownField(
                label = selectedCategory,
                value = presets.firstOrNull { it.value == value }?.label.orEmpty(),
                options = presets.map { it.label },
                onValueChange = { selectedLabel ->
                    presets.firstOrNull { it.label == selectedLabel }?.let { onValueChange(it.value) }
                },
                placeholder = "Choose a mode",
            )
        }
        DialModeField(value = value, label = "DialMode (raw)", onValueChange = onValueChange)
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
