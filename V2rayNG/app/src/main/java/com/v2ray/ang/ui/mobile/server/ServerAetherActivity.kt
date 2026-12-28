package com.v2ray.ang.ui.mobile.server

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import com.v2ray.ang.core.AetherKeysRunner
import com.v2ray.ang.core.AetherRunner
import com.v2ray.ang.core.AetherTls
import com.v2ray.ang.core.AetherScanRunner
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.ui.mobile.compose.FormDropdownField
import com.v2ray.ang.ui.mobile.compose.FormTextField
import com.v2ray.ang.ui.mobile.compose.NavigationBarsSpacer
import com.v2ray.ang.ui.mobile.compose.SettingsSwitchItem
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
        fun v(key: String, def: String = ""): String =
            init?.get(key)?.takeIf { it.isJsonPrimitive }?.asString ?: def

        var protocol by rememberSaveable { mutableStateOf(v("protocol", "wg")) }
        var transport by rememberSaveable { mutableStateOf(v("transport", "h3")) }
        var fingerprint by rememberSaveable { mutableStateOf(v("fingerprint")) }
        var masqueSni by rememberSaveable { mutableStateOf(v("masqueSni")) }
        var fragment by rememberSaveable { mutableStateOf(v("fragment") == "true") }
        var fragmentSize by rememberSaveable { mutableStateOf(v("fragmentSize")) }
        var fragmentDelay by rememberSaveable { mutableStateOf(v("fragmentDelay")) }
        var ech by rememberSaveable { mutableStateOf(v("ech") == "true") }
        var echDns by rememberSaveable { mutableStateOf(v("echDns")) }
        var echDomain by rememberSaveable { mutableStateOf(v("echDomain")) }
        var scan by rememberSaveable { mutableStateOf(v("scan", "balanced")) }
        var noize by rememberSaveable { mutableStateOf(v("noize", "auto")) }
        var opener by rememberSaveable { mutableStateOf(v("opener", "auto")) }
        var psiphon by rememberSaveable { mutableStateOf(v("psiphon", "off")) }
        var handshakeVia by rememberSaveable { mutableStateOf(v("handshakeVia")) }
        var psiphonMode by rememberSaveable { mutableStateOf(v("psiphonMode", "auto")) }
        var psiphonCdnIps by rememberSaveable { mutableStateOf(v("psiphonCdnIps")) }
        var psiphonCdnSni by rememberSaveable { mutableStateOf(v("psiphonCdnSni")) }
        var psiphonCdnSets by rememberSaveable { mutableStateOf(v("psiphonCdnSets")) }
        var psiphonRegion by rememberSaveable { mutableStateOf(v("psiphonRegion")) }
        var tor by rememberSaveable { mutableStateOf(v("tor", "off")) }
        var torBridges by rememberSaveable { mutableStateOf(v("torBridges", "auto")) }
        var torRelays by rememberSaveable { mutableStateOf(v("torRelays", "auto")) }
        var torBridgeLines by rememberSaveable { mutableStateOf(v("torBridgeLines")) }
        var wiwOuter by rememberSaveable { mutableStateOf(v("wiwOuter")) }
        var wiwInner by rememberSaveable { mutableStateOf(v("wiwInner")) }
        var nat64 by rememberSaveable { mutableStateOf(v("nat64")) }
        var peerAddress by rememberSaveable { mutableStateOf(v("address")) }
        var peerPort by rememberSaveable { mutableStateOf(v("port")) }
        var ip by rememberSaveable { mutableStateOf(v("ip", "v4")) }
        var dns by rememberSaveable { mutableStateOf(v("dns")) }
        var exitLoc by rememberSaveable { mutableStateOf(v("exitLoc")) }
        var extra by rememberSaveable { mutableStateOf(v("extra")) }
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

        val overMasque = protocol == "masque" || protocol == "mim" || protocol == "gool"
        val masqueOverH2 = overMasque && transport == "h2"
        val twoHops = protocol == "gool" || protocol == "gool-classic" || protocol == "mim"
        val showsPsiphon = psiphon != "off" || (overMasque && !masqueOverH2 && handshakeVia.isNotBlank())

        fun toJson(): JsonObject = JsonObject().apply {
            addProperty("protocol", protocol)
            addProperty("transport", transport)
            addProperty("masqueSni", masqueSni.trim())
            addProperty("fingerprint", fingerprint)
            addProperty("fragment", fragment)
            addProperty("fragmentSize", fragmentSize.trim())
            addProperty("fragmentDelay", fragmentDelay.trim())
            addProperty("ech", ech)
            addProperty("echDns", echDns.trim())
            addProperty("echDomain", echDomain.trim())
            addProperty("scan", scan)
            addProperty("noize", noize)
            addProperty("opener", opener)
            addProperty("psiphon", psiphon)
            addProperty("handshakeVia", handshakeVia.trim())
            addProperty("psiphonMode", psiphonMode)
            addProperty("psiphonCdnIps", psiphonCdnIps.trim())
            addProperty("psiphonCdnSni", psiphonCdnSni.trim())
            addProperty("psiphonCdnSets", psiphonCdnSets)
            addProperty("psiphonRegion", psiphonRegion.trim())
            addProperty("tor", tor)
            addProperty("torBridges", torBridges)
            addProperty("torRelays", torRelays)
            addProperty("torBridgeLines", torBridgeLines.trim())
            addProperty("wiwOuter", wiwOuter.trim())
            addProperty("wiwInner", wiwInner.trim())
            addProperty("nat64", nat64.trim())
            addProperty("address", peerAddress.trim())
            addProperty("port", peerPort.trim())
            addProperty("ip", ip)
            addProperty("dns", dns.trim())
            addProperty("exitLoc", exitLoc.trim())
            addProperty("extra", extra.trim())
        }

        ServerEditorScaffold(
            title = "AXNG Tunnel",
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

            if (overMasque) {
                ChoiceField("Transport", transport, TRANSPORTS) { transport = it }
                ChoiceField("TLS fingerprint (MASQUE)", fingerprint, AetherTls.CHOICES) { fingerprint = it }
                FormTextField(
                    "MASQUE server name (SNI)", masqueSni, { masqueSni = it },
                    placeholder = "auto",
                    supportingText = "One name to always send, or a comma list to pick from. Blank: the core's own choice."
                )
                if (masqueOverH2) {
                    SettingsSwitchItem(
                        title = "Fragment ClientHello",
                        summary = "Sends the ClientHello of the MASQUE handshake and of the WARP API calls in pieces",
                        checked = fragment,
                        onCheckedChange = { fragment = it }
                    )
                    if (fragment) {
                        FormTextField(
                            "Fragment size (bytes)", fragmentSize, { fragmentSize = it },
                            placeholder = "8-16"
                        )
                        FormTextField(
                            "Fragment delay (ms)", fragmentDelay, { fragmentDelay = it },
                            placeholder = "2-10"
                        )
                    }
                }
                SettingsSwitchItem(
                    title = "Encrypted Client Hello",
                    summary = "Hides the server name of the MASQUE handshakes with the key of the ECH domain",
                    checked = ech,
                    onCheckedChange = { ech = it }
                )
                if (ech) {
                    FormTextField(
                        "ECH resolver (DNS)", echDns, { echDns = it },
                        placeholder = AetherKeysRunner.ECH_DNS
                    )
                    FormTextField(
                        "ECH domain", echDomain, { echDomain = it },
                        placeholder = AetherKeysRunner.ECH_DOMAIN
                    )
                }
            }

            ChoiceField(stringResource(R.string.server_lab_aether_scan), scan, SCAN_MODES) { scan = it }
            if (!masqueOverH2) {
                ChoiceField(stringResource(R.string.server_lab_aether_noize), noize, OBFUSCATION) { noize = it }
            }
            if (overMasque && !masqueOverH2) {
                ChoiceField(
                    "Opener", opener, OPENERS,
                    supportingText = "What goes ahead of every HTTP/3 handshake"
                ) { opener = it }
            }
            FormDropdownField(
                "exit-node",
                uiState.aetherExitNode.ifBlank { FREEDOM },
                listOf(FREEDOM) + exitNodes,
                { uiState.aetherExitNode = if (it == FREEDOM) "" else it }
            )
            FinalMaskField(uiState.finalMask, stringResource(R.string.aether_lab_exit_final_mask)) { uiState.finalMask = it }
            DialModeField(uiState.dialMode, stringResource(R.string.aether_lab_exit_dial_mode)) { uiState.dialMode = it }

            ChoiceField(stringResource(R.string.server_lab_aether_psiphon), psiphon, RELAY_MODES) { psiphon = it }
            if (overMasque && !masqueOverH2) {
                FormTextField(
                    "Handshake via", handshakeVia, { handshakeVia = it },
                    placeholder = "off",
                    supportingText = "Make the HTTP/3 handshake through Psiphon in a region such as DE, or through a socks5:// or http:// helper, then move the connection over to this line"
                )
            }
            if (showsPsiphon) {
                ChoiceField("Psiphon mode", psiphonMode, PSIPHON_MODES) { psiphonMode = it }
                if (psiphonMode != "direct") {
                    FormTextField(
                        "Psiphon CDN addresses", psiphonCdnIps, { psiphonCdnIps = it },
                        placeholder = "comma or space separated",
                        supportingText = "Edges to try for fronting. Blank: the list built into Psiphon"
                    )
                    if (psiphonCdnIps.isNotBlank()) {
                        FormTextField(
                            "Psiphon CDN server names", psiphonCdnSni, { psiphonCdnSni = it },
                            placeholder = "comma or space separated"
                        )
                    }
                    val chosen = psiphonCdnSets.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    Text(
                        "Psiphon CDN lists (none ticked: all)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    AetherRunner.PSIPHON_CDN_SETS.forEach { name ->
                        val toggle = {
                            psiphonCdnSets = AetherRunner.PSIPHON_CDN_SETS
                                .filter { (it in chosen) != (it == name) }.joinToString(",")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { toggle() }.padding(horizontal = 16.dp)
                        ) {
                            Checkbox(checked = name in chosen, onCheckedChange = { toggle() })
                            Text(name)
                        }
                    }
                }
                if (psiphon != "off") {
                    FormTextField(
                        "Psiphon exit country", psiphonRegion, { psiphonRegion = it },
                        placeholder = "any",
                        supportingText = "A country code such as DE"
                    )
                }
            }

            ChoiceField(stringResource(R.string.server_lab_aether_tor), tor, RELAY_MODES) { tor = it }
            if (tor != "off") {
                ChoiceField(
                    "Tor bridges", torBridges, TOR_BRIDGES,
                    supportingText = "Automatic tries Tor plainly, then fetched bridges where it is blocked"
                ) { torBridges = it }
                if (torBridges == "auto" || torBridges == "first") {
                    ChoiceField("Tor relays as bridges", torRelays, TOR_RELAYS) { torRelays = it }
                }
                if (torBridges == "own") {
                    FormTextField(
                        "Tor bridge lines", torBridgeLines, { torBridgeLines = it },
                        maxLines = 8,
                        placeholder = "obfs4 1.2.3.4:443 FINGERPRINT cert=\u2026 iat-mode=0",
                        supportingText = "One bridge line per line, as in torrc"
                    )
                }
            }

            if (twoHops) {
                FormTextField(
                    "Outer hop", wiwOuter, { wiwOuter = it },
                    placeholder = "ip:port",
                    supportingText = "Blank: scan for it"
                )
                FormTextField(
                    "Inner hop", wiwInner, { wiwInner = it },
                    placeholder = "ip:port",
                    supportingText = if (protocol == "gool") "The WireGuard endpoint dialled inside the tunnel. Blank: the one the key names" else "Blank: scan for it"
                )
                if (protocol == "gool") {
                    FormTextField(
                        "NAT64", nat64, { nat64 = it },
                        placeholder = "auto",
                        supportingText = "How the WireGuard hop is reached: auto, a country such as NL, or a list such as NL,GB"
                    )
                }
            } else {
                FormTextField(
                    stringResource(R.string.server_lab_address), peerAddress, { peerAddress = it },
                    placeholder = "ip"
                )
                FormTextField(
                    stringResource(R.string.server_lab_port), peerPort, { peerPort = it },
                    keyboardType = KeyboardType.Number
                )
            }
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
                    "DNS inside the tunnel", dns, { dns = it },
                    placeholder = "1.1.1.1,1.0.0.1"
                )
                FormTextField(
                    "Exit country rule", exitLoc, { exitLoc = it },
                    placeholder = "off",
                    supportingText = "!IR,RU refuses those countries; DE,SE allows only those"
                )
                FormTextField(
                    stringResource(R.string.aether_lab_exit_tcp_user_timeout),
                    uiState.tcpUserTimeout,
                    { uiState.tcpUserTimeout = it },
                    keyboardType = KeyboardType.Number
                )
                FormTextField(
                    stringResource(R.string.server_lab_aether_extra), extra, { extra = it }
                )
                CoreExtraFields(uiState.coreExtra) { uiState.coreExtra = it }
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
                            val outerHost = if (':' in found.address) "[${found.address}]" else found.address
                            val outer = "$outerHost:${found.port}"
                            if (twoHops) {
                                wiwOuter = outer
                                found.inner?.let { wiwInner = it }
                            } else {
                                peerAddress = found.address
                                peerPort = found.port
                            }
                            addLog("Endpoint $outer filled in; save the profile to keep it.")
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
                "axng-tunnel " + AetherRunner.flags(toJson()).joinToString(" "),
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
        supportingText: String? = null,
        onPick: (String) -> Unit
    ) {
        FormDropdownField(
            label,
            choices.firstOrNull { it.first == value }?.second ?: value,
            choices.map { it.second },
            { picked -> onPick(choices.firstOrNull { it.second == picked }?.first ?: picked) },
            supportingText = supportingText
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
        val TRANSPORTS = listOf(
            "h3" to "HTTP/3 (QUIC)",
            "h2" to "HTTP/2 (TCP)",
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
        val OPENERS = listOf(
            "auto" to "Automatic",
            "stun" to "STUN",
            "quic-v2" to "QUIC v2",
            "off" to "Off",
        )
        val RELAY_MODES = listOf(
            "off" to "Off",
            "chain" to "Chain",
            "reverse" to "Reverse",
            "only" to "Only",
        )
        val PSIPHON_MODES = listOf(
            "auto" to "Automatic",
            "cdn" to "CDN fronting only",
            "direct" to "Direct (no fronting)",
        )
        val TOR_BRIDGES = listOf(
            "auto" to "Automatic",
            "first" to "Bridges first",
            "never" to "Never",
            "own" to "My own bridge lines",
        )
        val TOR_RELAYS = listOf(
            "auto" to "Automatic",
            "only" to "Relays only",
            "off" to "Off",
        )
        val IP_VERSIONS = listOf(
            "v4" to "IPv4",
            "v6" to "IPv6",
            "both" to "IPv4 + IPv6",
        )
    }
}
