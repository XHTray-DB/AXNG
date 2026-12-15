package com.v2ray.ang.ui.mobile.server

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.google.gson.JsonObject
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.AetherRunner
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.ui.mobile.compose.FormDropdownField
import com.v2ray.ang.ui.mobile.compose.FormTextField
import com.v2ray.ang.util.JsonUtil

class ServerAetherActivity : BaseServerActivity() {

    override val serverConfigType: EConfigType = EConfigType.AETHER

    @Composable
    override fun ScreenContent() {
        val uiState = rememberSaveable(saver = ServerUiState.Saver) {
            ServerUiState.from(initialConfig = initialConfig)
        }.apply { configType = EConfigType.AETHER }

        val init = remember { JsonUtil.parseString(initialConfig.aetherConfig) }
        fun v(key: String, def: String): String =
            init?.get(key)?.takeIf { it.isJsonPrimitive }?.asString ?: def

        var protocol by rememberSaveable { mutableStateOf(v("protocol", "wg")) }
        var scan by rememberSaveable { mutableStateOf(v("scan", "balanced")) }
        var noize by rememberSaveable { mutableStateOf(v("noize", "auto")) }
        var ip by rememberSaveable { mutableStateOf(v("ip", "v4")) }
        var tor by rememberSaveable { mutableStateOf(v("tor", "off")) }
        var psiphon by rememberSaveable { mutableStateOf(v("psiphon", "off")) }
        var peerAddress by rememberSaveable { mutableStateOf(v("address", "")) }
        var peerPort by rememberSaveable { mutableStateOf(v("port", "")) }
        var extra by rememberSaveable { mutableStateOf(v("extra", "")) }
        // Profiles whose outbound can be the exit-node Aether dials out through.
        val exitNodes = remember {
            SettingsManager.getProfileRemarks(
                setOf(
                    EConfigType.CUSTOM, EConfigType.AETHER, EConfigType.POLICYGROUP,
                    EConfigType.PROXYCHAIN, EConfigType.CUSTOM_OUTBOUND
                )
            )
        }

        fun toJson(): JsonObject = JsonObject().apply {
            addProperty("protocol", protocol)
            addProperty("scan", scan)
            addProperty("noize", noize)
            addProperty("ip", ip)
            addProperty("tor", tor)
            addProperty("psiphon", psiphon)
            addProperty("address", peerAddress.trim())
            addProperty("port", peerPort.trim())
            addProperty("extra", extra.trim())
        }

        ServerEditorScaffold(
            title = "AETHER",
            onSaveClick = {
                uiState.aetherConfig = toJson().toString()
                uiState.address = "127.0.0.1"
                uiState.port = AppConfig.AETHER_PORT.toString()
                saveServer(uiState)
            }
        ) {
            OutlinedButton(
                onClick = {
                    startActivity(
                        android.content.Intent(this@ServerAetherActivity, ServerAetherKeysActivity::class.java)
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            ) { Text("Get new WARP keys\u2026") }
            FormTextField(
                label = stringResource(R.string.server_lab_remarks),
                value = uiState.remarks,
                onValueChange = { uiState.remarks = it },
                isError = uiState.isRemarksError
            )
            FormDropdownField(
                stringResource(R.string.server_lab_aether_protocol), protocol,
                listOf("wg", "masque", "gool", "mim", "gool-classic"), { protocol = it }
            )
            FormDropdownField(
                stringResource(R.string.server_lab_aether_scan), scan,
                listOf("turbo", "balanced", "thorough", "verified", "ironclad"), { scan = it }
            )
            FormDropdownField(
                stringResource(R.string.server_lab_aether_noize), noize,
                listOf("auto", "off", "light", "firewall", "balanced", "gfw", "aggressive"), { noize = it }
            )
            FormDropdownField(
                stringResource(R.string.server_lab_aether_psiphon), psiphon,
                listOf("off", "chain", "reverse", "only"), { psiphon = it }
            )
            FormDropdownField(
                stringResource(R.string.server_lab_aether_tor), tor,
                listOf("off", "chain", "reverse", "only"), { tor = it }
            )
            FormTextField(
                stringResource(R.string.server_lab_address), peerAddress, { peerAddress = it }
            )
            FormTextField(
                stringResource(R.string.server_lab_port), peerPort, { peerPort = it },
                keyboardType = KeyboardType.Number
            )
            FormDropdownField(
                stringResource(R.string.server_lab_aether_ip), ip,
                listOf("v4", "v6", "both"), { ip = it }
            )
            FormTextField(
                stringResource(R.string.server_lab_aether_extra), extra, { extra = it }
            )
            FormDropdownField(
                "exit-node",
                uiState.aetherExitNode.ifBlank { FREEDOM },
                listOf(FREEDOM) + exitNodes,
                { uiState.aetherExitNode = if (it == FREEDOM) "" else it }
            )
            FinalMaskField(uiState.finalMask, stringResource(R.string.aether_lab_exit_final_mask)) { uiState.finalMask = it }
            DialModeField(uiState.dialMode, stringResource(R.string.aether_lab_exit_dial_mode)) { uiState.dialMode = it }
            FormTextField(
                stringResource(R.string.aether_lab_exit_tcp_user_timeout),
                uiState.tcpUserTimeout,
                { uiState.tcpUserTimeout = it },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
            )
            FormTextField(
                stringResource(R.string.server_lab_core_extra), uiState.coreExtra, { uiState.coreExtra = it }
            )
            FormTextField(
                stringResource(R.string.server_lab_aether_command),
                "aether " + AetherRunner.flags(toJson()).joinToString(" "),
                { }
            )
        }
    }

    private companion object {
        const val FREEDOM = "freedom (default)"
    }
}
