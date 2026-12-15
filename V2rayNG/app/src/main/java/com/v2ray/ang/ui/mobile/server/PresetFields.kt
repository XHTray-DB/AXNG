package com.v2ray.ang.ui.mobile.server

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.v2ray.ang.R
import com.v2ray.ang.ui.mobile.compose.FormDropdownField

/** dialModes the core understands as written; picking one fills the field, which stays hand-editable. */
private val DIAL_MODE_PRESETS = listOf(
    "oob.0",
    "oob.0,0",
    "ttl.10",
    "Decoy222.auto.chatgpt.com",
)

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
        supportingText = value.ifBlank { "default" }
    )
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
