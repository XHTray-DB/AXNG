package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.enums.NetworkType
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.ui.mobile.compose.SettingsSwitchItem
import com.v2ray.ang.ui.mobile.server.CipherSuitesField
import com.v2ray.ang.ui.mobile.server.CdnScannerSupport
import com.v2ray.ang.ui.mobile.server.DialModeQuickSettingsPresets
import com.v2ray.ang.ui.mobile.server.FinalMaskField
import com.v2ray.ang.ui.mobile.server.QuickDialModeField
import com.v2ray.ang.util.JsonUtil

@Composable
fun MainQuickSettingsDialog(
    profile: ProfileItem,
    initialCustomRawConfig: String? = null,
    onDismiss: () -> Unit,
    onSave: (ProfileItem, String?) -> Unit,
) {
    var dialMode by remember(profile) { mutableStateOf(profile.dialMode.orEmpty()) }
    var dialModeCategory by remember(profile) {
        mutableStateOf(DialModeQuickSettingsPresets.categoryFor(profile.dialMode.orEmpty()))
    }
    val globalMuxEnabled = remember(profile) {
        MmkvManager.decodeSettingsBool(AppConfig.PREF_MUX_ENABLED, false)
    }
    val isXdrive = profile.network.equals(NetworkType.XDRIVE.type, ignoreCase = true)
    val isXhttp = profile.network.equals(NetworkType.XHTTP.type, ignoreCase = true)
    val muxControlEnabled = profile.configType == EConfigType.VMESS ||
        profile.configType == EConfigType.VLESS || profile.configType == EConfigType.CUSTOM
    var muxEnabled by remember(profile, globalMuxEnabled) {
        mutableStateOf(
            when {
                isXdrive -> true
                isXhttp -> false
                !muxControlEnabled -> false
                else -> profile.muxEnabled ?: globalMuxEnabled
            }
        )
    }
    var finalMask by remember(profile) { mutableStateOf(profile.finalMask.orEmpty()) }
    var cipherSuites by remember(profile) { mutableStateOf(profile.cipherSuites.orEmpty()) }
    var profileAddress by remember(profile) { mutableStateOf(profile.server.orEmpty()) }
    var customRawConfig by remember(profile, initialCustomRawConfig) {
        mutableStateOf(initialCustomRawConfig)
    }
    val customTarget = remember(profile, initialCustomRawConfig) {
        if (profile.configType == EConfigType.CUSTOM) {
            initialCustomRawConfig?.let(CdnScannerSupport::inspectCustomConfig)
        } else {
            null
        }
    }
    val canResolveAddress = profile.configType != EConfigType.CUSTOM ||
        customTarget is CdnScannerSupport.CustomTargetResult.Supported
    val tcpProbePort = (customTarget as? CdnScannerSupport.CustomTargetResult.Supported)
        ?.target?.port ?: profile.serverPort?.toIntOrNull()?.takeIf { it in 1..65_535 } ?: 443
    var invalidFinalMask by remember(profile) { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.main_quick_settings)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(scrollState),
            ) {
                QuickDialModeField(
                    profile = profile,
                    value = dialMode,
                    category = dialModeCategory,
                    onCategoryChange = { selected ->
                        if (selected != dialModeCategory) {
                            dialModeCategory = selected
                            dialMode = DialModeQuickSettingsPresets.defaultValue(selected)
                        }
                    },
                    onValueChange = { updated ->
                        dialMode = updated
                        DialModeQuickSettingsPresets.categoryFor(updated)?.let { dialModeCategory = it }
                    },
                    tcpProbePort = tcpProbePort,
                    canResolveAddress = canResolveAddress,
                    onAddressResolved = { address ->
                        profileAddress = address
                        if (profile.configType == EConfigType.CUSTOM) {
                            customRawConfig?.let { raw ->
                                CdnScannerSupport.replacePrimaryTarget(raw, address)
                                    ?.let { customRawConfig = it }
                            }
                        }
                    },
                )
                if (dialModeCategory == DialModeQuickSettingsPresets.TCP_SPOOFING ||
                    dialModeCategory == DialModeQuickSettingsPresets.SNI_SPOOFING
                ) {
                    Text(
                        text = "Profile address: ${profileAddress.ifBlank { "not set" }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                SettingsSwitchItem(
                    title = stringResource(R.string.server_lab_mux_enabled),
                    summary = stringResource(R.string.server_lab_summary_mux_enabled),
                    checked = muxEnabled,
                    onCheckedChange = { muxEnabled = it },
                    enabled = muxControlEnabled && !isXhttp && !isXdrive,
                )
                FinalMaskField(value = finalMask, onValueChange = {
                    finalMask = it
                    invalidFinalMask = false
                })
                if (invalidFinalMask) {
                    Text(
                        text = stringResource(R.string.main_invalid_final_mask),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                CipherSuitesField(value = cipherSuites, onValueChange = { cipherSuites = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (finalMask.isNotBlank() && JsonUtil.parseString(finalMask) == null) {
                    invalidFinalMask = true
                } else {
                    onSave(
                        profile.copy(
                            server = profileAddress.takeIf(String::isNotBlank) ?: profile.server,
                            muxEnabled = if (muxControlEnabled && !isXhttp && !isXdrive) {
                                muxEnabled
                            } else {
                                profile.muxEnabled
                            },
                            dialMode = dialMode.takeIf(String::isNotBlank),
                            finalMask = finalMask.takeIf(String::isNotBlank),
                            cipherSuites = cipherSuites.takeIf(String::isNotBlank),
                        ),
                        customRawConfig.takeIf { it != initialCustomRawConfig },
                    )
                }
            }) {
                Text(stringResource(R.string.acc_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
