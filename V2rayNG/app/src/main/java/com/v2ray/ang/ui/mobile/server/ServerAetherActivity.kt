package com.v2ray.ang.ui.mobile.server

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.gson.JsonObject
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.AetherRunner
import com.v2ray.ang.core.AetherScanRunner
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.ui.mobile.compose.FormDropdownField
import com.v2ray.ang.ui.mobile.compose.FormTextField
import com.v2ray.ang.ui.mobile.compose.NavigationBarsSpacer
import com.v2ray.ang.util.JsonUtil
import kotlinx.coroutines.launch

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
        var otherOpen by rememberSaveable { mutableStateOf(false) }
        var scanning by remember { mutableStateOf(false) }
        val log = remember { mutableStateListOf<String>() }
        fun addLog(line: String) {
            log.add(line)
            while (log.size > MAX_LOG_LINES) log.removeAt(0)
        }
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
            ChoiceField(stringResource(R.string.server_lab_aether_protocol), protocol, PROTOCOLS) { protocol = it }
            ChoiceField(stringResource(R.string.server_lab_aether_scan), scan, SCAN_MODES) { scan = it }
            ChoiceField(stringResource(R.string.server_lab_aether_noize), noize, OBFUSCATION) { noize = it }
            FormDropdownField(
                "exit-node",
                uiState.aetherExitNode.ifBlank { FREEDOM },
                listOf(FREEDOM) + exitNodes,
                { uiState.aetherExitNode = if (it == FREEDOM) "" else it }
            )
            FinalMaskField(uiState.finalMask, stringResource(R.string.aether_lab_exit_final_mask)) { uiState.finalMask = it }
            DialModeField(uiState.dialMode, stringResource(R.string.aether_lab_exit_dial_mode)) { uiState.dialMode = it }
            ChoiceField(stringResource(R.string.server_lab_aether_psiphon), psiphon, RELAY_MODES) { psiphon = it }
            ChoiceField(stringResource(R.string.server_lab_aether_tor), tor, RELAY_MODES) { tor = it }
            FormTextField(
                stringResource(R.string.server_lab_address), peerAddress, { peerAddress = it }
            )
            FormTextField(
                stringResource(R.string.server_lab_port), peerPort, { peerPort = it },
                keyboardType = KeyboardType.Number
            )
            ChoiceField(stringResource(R.string.server_lab_aether_ip), ip, IP_VERSIONS) { ip = it }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { otherOpen = !otherOpen }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text("Other settings", style = MaterialTheme.typography.titleMedium)
                Text(if (otherOpen) "\u25B4" else "\u25BE", style = MaterialTheme.typography.titleMedium)
            }
            if (otherOpen) {
                FormTextField(
                    stringResource(R.string.aether_lab_exit_tcp_user_timeout),
                    uiState.tcpUserTimeout,
                    { uiState.tcpUserTimeout = it },
                    keyboardType = KeyboardType.Number
                )
                FormTextField(
                    stringResource(R.string.server_lab_aether_extra), extra, { extra = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_core_extra), uiState.coreExtra, { uiState.coreExtra = it }
                )
            }

            Button(
                enabled = !scanning,
                onClick = {
                    scanning = true
                    log.clear()
                    val cfg = toJson()
                    lifecycleScope.launch {
                        val found = AetherScanRunner.scan(this@ServerAetherActivity, cfg) { line ->
                            runOnUiThread { addLog(line) }
                        }
                        if (found != null) {
                            peerAddress = found.address
                            peerPort = found.port
                            addLog("Endpoint ${found.address}:${found.port} filled in; save the profile to keep it.")
                        } else {
                            addLog("No endpoint found.")
                        }
                        scanning = false
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            ) { Text(if (scanning) "Scanning\u2026" else "Scan for an endpoint") }
            FormTextField(
                stringResource(R.string.server_lab_aether_command),
                "aether " + AetherRunner.flags(toJson()).joinToString(" "),
                { }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Text("Log", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("log", log.joinToString("\n")))
                }) { Text("Copy") }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Text(
                    log.joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp)
                )
            }
            NavigationBarsSpacer()
        }
    }

    /** A dropdown that shows a readable name but keeps the token the core and the stored config use. */
    @Composable
    private fun ChoiceField(
        label: String,
        value: String,
        choices: List<Pair<String, String>>,
        onPick: (String) -> Unit
    ) {
        FormDropdownField(
            label,
            choices.firstOrNull { it.first == value }?.second ?: value,
            choices.map { it.second },
            { picked -> onPick(choices.firstOrNull { it.second == picked }?.first ?: picked) }
        )
    }

    private companion object {
        const val FREEDOM = "freedom (default)"
        const val MAX_LOG_LINES = 300

        val PROTOCOLS = listOf(
            "wg" to "WireGuard",
            "masque" to "MASQUE",
            "gool" to "WireGuard over MASQUE",
            "mim" to "MASQUE-in-MASQUE",
            "gool-classic" to "WARP-in-WARP",
        )
        val SCAN_MODES = listOf(
            "turbo" to "Turbo",
            "balanced" to "Balanced",
            "thorough" to "Thorough",
            "verified" to "Verified",
            "ironclad" to "Ironclad",
        )
        val OBFUSCATION = listOf(
            "auto" to "Automatic",
            "off" to "Off",
            "light" to "Light",
            "firewall" to "Firewall",
            "balanced" to "Balanced",
            "gfw" to "GFW",
            "aggressive" to "Aggressive",
        )
        val RELAY_MODES = listOf(
            "off" to "Off",
            "chain" to "Chain",
            "reverse" to "Reverse",
            "only" to "Only",
        )
        val IP_VERSIONS = listOf(
            "v4" to "IPv4",
            "v6" to "IPv6",
            "both" to "IPv4 + IPv6",
        )
    }
}
