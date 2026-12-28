package com.v2ray.ang.ui.mobile.main.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.firevpn.FireVpnBackupInspection
import com.v2ray.ang.firevpn.FireVpnDashboardApi
import com.v2ray.ang.firevpn.FireVpnDnsResult
import com.v2ray.ang.firevpn.FireVpnLogEntry
import com.v2ray.ang.firevpn.FireVpnUsageDay
import com.v2ray.ang.firevpn.redactFireVpnLogMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun FireVpnSettingsSection(
    address: String,
    snapshot: com.v2ray.ang.firevpn.FireVpnDashboardSnapshot?,
    isBusy: Boolean,
    isConnected: Boolean,
    onBack: () -> Unit,
    onSave: (Map<List<String>, Any?>) -> Unit,
    onReset: () -> Unit,
    onUsage: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = snapshot?.settings
    var dnsResults by remember { mutableStateOf<List<FireVpnDnsResult>>(emptyList()) }
    var dnsTesting by remember { mutableStateOf(false) }
    var dnsError by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    var pendingWarpMode by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FireVpnNativeHeader("Settings", onBack)
        if (settings == null) {
            FireVpnNativeCard {
                Text("Settings are not available yet.", style = MaterialTheme.typography.titleMedium)
                Text("Start the FireVPN service to read and apply these options.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }

        FireVpnNativeCard {
            Text("Connection", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            FireVpnNativeChoice(
                title = "Account switch threshold",
                value = settings.accountThresholdPercent,
                options = listOf(50 to "50%", 75 to "75%", 90 to "90%", 95 to "95%", 100 to "100%"),
                enabled = !isBusy,
                onSelect = { onSave(mapOf(listOf("accounts", "switch_threshold_percent") to it)) },
            )
            FireVpnNativeChoice(
                title = "Transport",
                value = settings.transport,
                options = listOf("h1" to "HTTP/1.1", "h2" to "HTTP/2", "h3" to "HTTP/3"),
                enabled = !isBusy,
                onSelect = { onSave(mapOf(listOf("proxy", "transport") to it)) },
            )
            FireVpnNativeChoice(
                title = "IP version",
                value = settings.ipVersion,
                options = listOf("auto" to "Automatic", "dual" to "Dual stack", "ipv6_first" to "IPv6 first", "ipv4" to "IPv4 only", "ipv6" to "IPv6 only"),
                enabled = !isBusy,
                onSelect = { onSave(mapOf(listOf("proxy", "ip_version") to it)) },
            )
            FireVpnNativeInput(
                title = "VPN interface MTU",
                value = settings.tunMtu.takeIf { it > 0 }?.toString().orEmpty(),
                hint = "Leave empty for the system default (Android: 1500). Valid range: 1280–9000.",
                keyboardType = KeyboardType.Number,
                enabled = !isBusy,
                onSave = { text ->
                    val mtu = text.trim().toIntOrNull() ?: 0
                    if (text.isBlank() || mtu in 1280..9000) onSave(mapOf(listOf("tun", "mtu") to mtu))
                },
            )
        }

        FireVpnLocalProxyCard(settings, isBusy, isConnected, onSave)

        FireVpnNativeCard {
            Text("Routing", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            FireVpnNativeSwitch("Enable routing rules", "Rules can send selected destinations directly or block them.", settings.routingEnabled, !isBusy) {
                onSave(mapOf(listOf("routing", "enabled") to it))
            }
            FireVpnNativeChoice(
                title = "Region",
                value = settings.routingRegion,
                options = listOf("ir" to "Iran", "cn" to "China", "ru" to "Russia", "af" to "Afghanistan", "tr" to "Turkey", "id" to "Indonesia", "br" to "Brazil", "" to "None"),
                enabled = settings.routingEnabled && !isBusy,
                onSelect = { onSave(mapOf(listOf("routing", "region") to it)) },
            )
            val blockAds = settings.routingBlockRules.any { it.equals("geosite:category-ads-all", ignoreCase = true) }
            FireVpnNativeSwitch("Block ads", "Uses the supported geosite ads rule.", blockAds, settings.routingEnabled && !isBusy) { enabled ->
                val rules = settings.routingBlockRules.filterNot { it.equals("geosite:category-ads-all", ignoreCase = true) }.toMutableList()
                if (enabled) rules.add("geosite:category-ads-all")
                onSave(mapOf(listOf("routing", "block") to rules))
            }
            FireVpnNativeSwitch("Resolve routing names", "Resolve domains when evaluating routing rules.", settings.routingResolveDomains, !isBusy) {
                onSave(mapOf(listOf("routing", "resolve_domains") to it))
            }
            FireVpnNativeRules("Always use the proxy", settings.routingProxyRules, !isBusy) {
                onSave(mapOf(listOf("routing", "proxy") to it))
            }
            FireVpnNativeRules("Direct rules", settings.routingDirectRules, !isBusy) {
                onSave(mapOf(listOf("routing", "direct") to it))
            }
            FireVpnNativeRules("Block rules", settings.routingBlockRules, !isBusy) {
                onSave(mapOf(listOf("routing", "block") to it))
            }
            if (settings.warpAvailable) {
                Text("WARP routes", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                val services = listOf("telegram" to "Telegram", "instagram" to "Instagram", "whatsapp" to "WhatsApp", "youtube" to "YouTube")
                services.forEach { (id, label) ->
                    FireVpnNativeSwitch("$label through WARP", "Route this service through WARP.", id in settings.routingWarpServices, settings.routingEnabled && !isBusy) { selected ->
                        val known = services.map { it.first }.toSet()
                        val updated = settings.routingWarpServices.filterNot(known::contains) + services.map { it.first }.filter { service ->
                            if (service == id) selected else service in settings.routingWarpServices
                        }
                        onSave(mapOf(listOf("routing", "warp_services") to updated))
                    }
                }
                FireVpnNativeRules("WARP site rules", settings.routingWarpRules, settings.routingEnabled && !isBusy) {
                    onSave(mapOf(listOf("routing", "warp") to it))
                }
                FireVpnNativeSwitch("Include other ports", "Also route supported connections outside the default service ports.", settings.routingWarpOtherPorts, settings.routingEnabled && !isBusy) {
                    onSave(mapOf(listOf("routing", "warp_other_ports") to it))
                }
            }
        }

        FireVpnBypassAppsCard(isConnected)
        FireVpnRoutingManagementSection(address, settings, isBusy, onSave)

        FireVpnNativeCard {
            Text("DNS", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            val presets = listOf(
                "system" to emptyList(),
                "auto" to listOf("https://1.1.1.1/dns-query", "https://8.8.8.8/dns-query", "https://9.9.9.9/dns-query"),
                "cloudflare" to listOf("https://1.1.1.1/dns-query", "https://1.0.0.1/dns-query"),
                "google" to listOf("https://8.8.8.8/dns-query", "https://8.8.4.4/dns-query"),
                "quad9" to listOf("https://9.9.9.9/dns-query", "https://149.112.112.112/dns-query"),
                "cloudflare_dot" to listOf("tls://1.1.1.1", "tls://1.0.0.1"),
            )
            val matchedPreset = presets.firstOrNull { it.second == settings.dnsServers }?.first ?: "custom"
            val dnsOptions = listOf("system" to "System", "auto" to "Automatic", "cloudflare" to "Cloudflare", "google" to "Google", "quad9" to "Quad9", "cloudflare_dot" to "Cloudflare · DNS over TLS", "custom" to "Custom")
            FireVpnNativeChoice("DNS servers", matchedPreset, dnsOptions, !isBusy) { selected ->
                presets.firstOrNull { it.first == selected }?.let { (_, servers) ->
                    onSave(mapOf(listOf("dns", "servers") to servers))
                }
            }
            if (matchedPreset == "custom") {
                FireVpnNativeInput(
                    title = "Custom DNS servers",
                    value = settings.dnsServers.joinToString("\n"),
                    hint = "One URL or server address per line.",
                    multiline = true,
                    enabled = !isBusy,
                    onSave = { text -> onSave(mapOf(listOf("dns", "servers") to text.lines().map(String::trim).filter(String::isNotEmpty))) },
                )
            }
            FireVpnNativeSwitch("Fallback to system DNS", "Use the system resolver if every configured server fails.", settings.dnsFallbackToSystem, !isBusy) {
                onSave(mapOf(listOf("dns", "fallback_to_system") to it))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        if (address.isBlank() || dnsTesting) return@OutlinedButton
                        dnsTesting = true
                        dnsError = ""
                        scope.launch {
                            try {
                                dnsResults = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).testDns(settings.dnsServers) }
                            } catch (exception: Exception) {
                                dnsError = exception.message ?: "DNS test failed"
                            } finally {
                                dnsTesting = false
                            }
                        }
                    },
                    enabled = !isBusy && !dnsTesting,
                ) { Text(if (dnsTesting) "Testing…" else "Test DNS") }
                if (dnsTesting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            if (dnsError.isNotBlank()) Text(dnsError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            dnsResults.forEach { result ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(result.host, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            result.filtered -> "Filtered"
                            result.error.isNotBlank() -> "Unavailable"
                            else -> "${result.elapsedMillis} ms"
                        },
                        color = if (result.filtered || result.error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (dnsResults.isNotEmpty()) Text("Address details are hidden.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        FireVpnNativeCard {
            Text("Network options", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            FireVpnNativeSwitch("Shared recovery relay", "Allow the shared relay pool when direct access is blocked.", settings.sharedRelayEnabled, !isBusy) {
                onSave(mapOf(listOf("network", "shared_relay_enabled") to it))
            }
            FireVpnNativeInput("Personal relay URL", settings.apiRelay, "Optional HTTPS relay address.", enabled = !isBusy) { text ->
                onSave(mapOf(listOf("network", "api_relay") to text.trim()))
            }
            FireVpnNativeSwitch("Use personal relay", "A configured personal relay takes priority over the shared pool.", settings.apiRelayEnabled, !isBusy && settings.apiRelay.isNotBlank()) {
                onSave(mapOf(listOf("network", "api_relay_enabled") to it))
            }
            FireVpnNativeSwitch("Use upstream proxy", "The saved password is never displayed; test results omit credentials.", settings.upstreamProxyEnabled, !isBusy && settings.upstreamProxyAddress.isNotBlank()) {
                onSave(mapOf(listOf("network", "upstream_proxy_enabled") to it))
            }
            FireVpnNativeInput("Upstream proxy address", settings.upstreamProxyAddress, "host:port or a supported proxy URL.", enabled = !isBusy) { text ->
                onSave(mapOf(listOf("network", "upstream_proxy") to text.trim()))
            }
            if (settings.upstreamProxyHasLogin) Text("A login is saved for this proxy.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FireVpnNativeChoice(
                "TLS fragmentation",
                settings.helloSplit.ifBlank { "auto" },
                listOf("off" to "Off", "auto" to "Automatic", "first-byte" to "First byte", "sni" to "SNI", "record" to "TLS record"),
                !isBusy,
                ) { onSave(mapOf(listOf("network", "hello_split") to it)) }
        }

        FireVpnNetworkDiagnosticsSection(address, settings, isBusy, onSave)

        FireVpnNativeCard {
            Text("WARP", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            if (!settings.warpAvailable) {
                Text("WARP is not included in this build.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val mode = when {
                    settings.warpOnly -> "only"
                    !settings.warpEnabled -> "off"
                    settings.warpAlways -> "always"
                    else -> "auto"
                }
                FireVpnNativeChoice("Mode", mode, listOf("auto" to "Automatic fallback", "always" to "Always", "only" to "WARP only", "off" to "Off"), !isBusy) { selected ->
                    if (selected == "only") pendingWarpMode = selected
                    else onSave(mapOf(
                        listOf("network", "warp_enabled") to (selected != "off"),
                        listOf("network", "warp_always") to (selected == "always"),
                        listOf("network", "warp_only") to false,
                    ))
                }
                FireVpnNativeChoice("WARP transport", settings.warpTransport, listOf("" to "HTTP/2", "h3" to "HTTP/3"), !isBusy) {
                    onSave(mapOf(listOf("network", "warp_transport") to it))
                }
                FireVpnNativeChoice("WARP IP version", settings.warpIp, listOf("" to "Automatic", "v4" to "IPv4", "v6" to "IPv6", "both" to "Dual stack"), !isBusy) {
                    onSave(mapOf(listOf("network", "warp_ip") to it))
                }
                FireVpnNativeChoice("WARP scan", settings.warpScan, listOf("" to "Turbo", "balanced" to "Balanced", "thorough" to "Thorough", "verified" to "Verified", "ironclad" to "Ironclad"), !isBusy) {
                    onSave(mapOf(listOf("network", "warp_scan") to it))
                }
                FireVpnNativeChoice("TLS fingerprint", settings.warpFingerprint, listOf("" to "Default", "chrome" to "Chrome", "firefox" to "Firefox"), !isBusy) {
                    onSave(mapOf(listOf("network", "warp_fingerprint") to it))
                }
                val warpWayOptions = buildList {
                    add("" to "Automatic")
                    settings.warpWays.forEach { way ->
                        if (way != "plain" || settings.warpWay == "plain") add(way to warpWayLabel(way))
                    }
                    if (settings.warpWay.isNotBlank() && none { it.first == settings.warpWay }) {
                        add(settings.warpWay to warpWayLabel(settings.warpWay))
                    }
                }
                if (settings.warpWays.size > 1 || settings.warpWay.isNotBlank()) {
                    FireVpnNativeChoice("WARP connection mode", settings.warpWay, warpWayOptions, !isBusy) {
                        onSave(mapOf(listOf("network", "warp_way") to it))
                    }
                }
                if (settings.warpTransport == "h3") {
                    FireVpnNativeChoice("Handshake noise", settings.warpNoize, listOf("" to "Firewall", "off" to "Off", "light" to "Light", "balanced" to "Balanced", "gfw" to "GFW", "aggressive" to "Aggressive"), !isBusy) {
                        onSave(mapOf(listOf("network", "warp_noize") to it))
                    }
                }
                FireVpnNativeInput("WARP SNI", settings.warpSni, "Leave empty for automatic.", enabled = !isBusy) { onSave(mapOf(listOf("network", "warp_sni") to it.trim())) }
                FireVpnNativeInput("WARP endpoint", settings.warpEndpoint, "Optional IP:port gateway.", enabled = !isBusy) { onSave(mapOf(listOf("network", "warp_endpoint") to it.trim())) }
                FireVpnNativeInput("WARP MTU", settings.warpMtu.takeIf { it > 0 }?.toString().orEmpty(), "Leave empty for the core default (576–1500).", keyboardType = KeyboardType.Number, enabled = !isBusy) { text ->
                    val mtu = text.trim().toIntOrNull() ?: 0
                    if (text.isBlank() || mtu in 576..1500) onSave(mapOf(listOf("network", "warp_mtu") to mtu))
                }
            }
        }

        FireVpnWarpDiagnosticsSection(address, settings.warpAvailable, isBusy)

        FireVpnNativeCard {
            Text("Logs and data", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            FireVpnNativeSwitch("Verbose logging", "May include connection destinations. Keep disabled unless troubleshooting.", settings.verboseLogs, !isBusy) {
                onSave(mapOf(listOf("logging", "verbose") to it))
            }
            OutlinedButton(onClick = onUsage, modifier = Modifier.fillMaxWidth()) { Text("Data usage") }
            OutlinedButton(onClick = { confirmReset = true }, enabled = !isBusy, modifier = Modifier.fillMaxWidth()) {
                Text("Reset connection settings")
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset connection settings?") },
            text = { Text("This restores connection-related defaults. Accounts, server selection, routing region and rules remain unchanged.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; onReset() }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
    if (pendingWarpMode != null) {
        AlertDialog(
            onDismissRequest = { pendingWarpMode = null },
            title = { Text("Use WARP only?") },
            text = { Text("This sends the connection through WARP alone and does not use the selected service route. Continue only if this is intended.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingWarpMode = null
                    onSave(mapOf(listOf("network", "warp_enabled") to true, listOf("network", "warp_always") to false, listOf("network", "warp_only") to true))
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { pendingWarpMode = null }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun FireVpnLogsSection(
    modifier: Modifier = Modifier,
    address: String,
    verbose: Boolean,
    onVerboseChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val entries = remember { mutableStateListOf<FireVpnLogEntry>() }
    var after by remember { mutableLongStateOf(0) }
    var minimumLevel by remember { mutableStateOf("DEBUG") }
    var textFilter by remember { mutableStateOf("") }
    var follow by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val levels = listOf("DEBUG", "INFO", "WARN", "ERROR")

    LaunchedEffect(address) {
        while (isActive) {
            try {
                val more = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).loadLogs(after) }
                if (more.isNotEmpty()) {
                    entries.addAll(more)
                    after = maxOf(after, more.last().id)
                    if (entries.size > 2_000) entries.removeRange(0, entries.size - 2_000)
                }
                error = ""
            } catch (exception: Exception) {
                error = exception.message ?: "Logs are temporarily unavailable"
            }
            delay(1_000)
        }
    }

    val visible = entries.filter { entry ->
        val levelIndex = levels.indexOf(entry.level).let { if (it < 0) 1 else it }
        val minimumIndex = levels.indexOf(minimumLevel).coerceAtLeast(0)
        levelIndex >= minimumIndex && entry.message.contains(textFilter.trim(), ignoreCase = true)
    }
    LaunchedEffect(visible.size, follow) {
        if (follow && visible.isNotEmpty()) listState.animateScrollToItem(visible.lastIndex)
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FireVpnNativeHeader("Logs", onBack)
        FireVpnNativeChoice("Minimum level", minimumLevel, levels.map { it to if (it == "DEBUG") "All" else it }, true) { minimumLevel = it }
        OutlinedTextField(
            value = textFilter,
            onValueChange = { textFilter = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Filter text") },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Auto-follow", Modifier.weight(1f))
            Switch(checked = follow, onCheckedChange = { follow = it })
            Text("Verbose", Modifier.padding(start = 8.dp))
            Switch(checked = verbose, onCheckedChange = onVerboseChange)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                manager.setPrimaryClip(ClipData.newPlainText("FireVPN logs", visible.joinToString("\n") { formatFireVpnLog(it) }))
                Toast.makeText(context, "Filtered log lines copied", Toast.LENGTH_SHORT).show()
            }, enabled = visible.isNotEmpty()) { Text("Copy visible") }
            OutlinedButton(onClick = { entries.clear() }) { Text("Clear here") }
            if (error.isNotBlank()) Text("Retrying…", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterVertically))
        }
        Text("Clearing only hides the current lines; newer lines will still appear. Destinations and account identifiers are redacted.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (entries.isEmpty()) {
            FireVpnNativeCard(Modifier.weight(1f)) {
                Text(if (error.isNotBlank()) "Waiting for the local log service…" else "No log lines yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visible, key = { it.id }) { entry ->
                    Text(
                        formatFireVpnLog(entry),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        color = when (entry.level) {
                            "ERROR" -> MaterialTheme.colorScheme.error
                            "WARN" -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FireVpnUsageSection(address: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var days by remember { mutableStateOf<List<FireVpnUsageDay>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(address) {
        busy = true
        try {
            days = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).loadUsage() }
        } catch (exception: Exception) {
            error = exception.message ?: "Usage data could not be loaded"
        } finally {
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FireVpnNativeHeader("Data usage", onBack)
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        val totalVpn = days.sumOf { it.vpnUploadBytes + it.vpnDownloadBytes }
        val totalDirect = days.sumOf { it.directUploadBytes + it.directDownloadBytes }
        FireVpnNativeCard {
            Text("Since last reset", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            FireVpnNativeDetail("Through VPN", formatFireVpnBytes(totalVpn))
            FireVpnNativeDetail("Direct routing", formatFireVpnBytes(totalDirect))
            Text("Usage is counted by day. Apps bypassed from the tunnel are not included.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        days.forEach { day ->
            FireVpnNativeCard {
                Text(day.date, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                FireVpnNativeDetail("VPN · ↓ / ↑", "${formatFireVpnBytes(day.vpnDownloadBytes)} / ${formatFireVpnBytes(day.vpnUploadBytes)}")
                FireVpnNativeDetail("Direct · ↓ / ↑", "${formatFireVpnBytes(day.directDownloadBytes)} / ${formatFireVpnBytes(day.directUploadBytes)}")
            }
        }
        OutlinedButton(onClick = { confirmClear = true }, enabled = !busy && days.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Reset usage data") }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Reset usage data?") },
            text = { Text("This deletes the recorded daily totals. New usage will start counting from zero.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).clearUsage() }
                            days = emptyList()
                        } catch (exception: Exception) {
                            error = exception.message ?: "Usage data could not be reset"
                        } finally {
                            busy = false
                        }
                    }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun FireVpnHelpSection(onBack: () -> Unit, onOpenLicenses: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FireVpnNativeHeader("Help & About", onBack)
        FireVpnNativeCard {
            Text("Add and connect an account", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            Text("1. On Home, choose FireVPN in the engine selector below the shared Connect button.")
            Text("2. Open Accounts and tap Add account. Sign-in and verification stay inside AXNG.")
            Text("3. Return to Home, choose Recommended, Fastest, or a location under Servers, then use the shared Connect button.")
            Text("4. To switch back to Xray, disconnect FireVPN first and then select Xray.")
        }
        FireVpnNativeCard {
            Text("Troubleshooting", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            Text("If an account needs attention, open Accounts and complete sign-in again. If a location does not connect, try Fastest or Recommended.")
            Text("The Quick Settings tile follows the active VPN engine. Only one engine can run at a time.")
            Text("Logs provides filters, follow, copy and local clearing. Verbose logging can include destinations.")
        }
        FireVpnNativeCard {
            Text("Open-source notices", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            Text("AXNG includes third-party open-source components. Required license terms and attributions are available in Open Source Licenses.")
            OutlinedButton(onClick = onOpenLicenses, modifier = Modifier.fillMaxWidth()) {
                Text("View licenses and attributions")
            }
        }
    }
}

@Composable
internal fun FireVpnBackupControls(address: String, onImported: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var importData by remember { mutableStateOf<ByteArray?>(null) }
    var inspection by remember { mutableStateOf<FireVpnBackupInspection?>(null) }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) {
            busy = true
            error = ""
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).exportAccountBackup() }
                    withContext(Dispatchers.IO) {
                        (context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Unable to write the backup file")).use { it.write(bytes) }
                    }
                    status = "Backup saved"
                } catch (exception: Exception) {
                    error = exception.message ?: "Backup could not be saved"
                } finally {
                    busy = false
                }
            }
        }
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            error = ""
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        (context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Unable to read the selected file")).use { it.readBytes() }
                    }
                    require(bytes.isNotEmpty() && bytes.size <= 50 * 1024 * 1024) { "Choose a non-empty backup file smaller than 50 MB" }
                    val info = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).inspectAccountBackup(bytes) }
                    importData = bytes
                    inspection = info
                } catch (exception: Exception) {
                    error = exception.message ?: "Backup could not be inspected"
                } finally {
                    busy = false
                }
            }
        }
    }

    FireVpnNativeCard {
        Text("Account backup", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text("Backup files can contain saved sign-in information. Store them in a private location.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { createDocument.launch("axng-account-backup.zip") }, enabled = !busy && address.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Export") }
            OutlinedButton(onClick = { openDocument.launch(arrayOf("*/*")) }, enabled = !busy && address.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Import") }
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }

    val summary = inspection
    if (summary != null && importData != null) {
        AlertDialog(
            onDismissRequest = { inspection = null; importData = null },
            title = { Text("Import account backup?") },
            text = { Text("The backup contains ${summary.accountCount} account(s); ${summary.existingCount} match accounts on this device and will update their sign-in data. Settings are not imported.") },
            confirmButton = {
                TextButton(onClick = {
                    val bytes = importData ?: return@TextButton
                    inspection = null
                    busy = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).importAccountBackup(bytes) }
                            importData = null
                            status = "Imported ${result.added} new; updated ${result.updated} existing"
                            onImported()
                        } catch (exception: Exception) {
                            error = exception.message ?: "Backup could not be imported"
                        } finally {
                            busy = false
                        }
                    }
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { inspection = null; importData = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FireVpnNativeHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onBack) { Text("‹ Back") }
        Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun FireVpnNativeCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun <T> FireVpnNativeChoice(
    title: String,
    value: T,
    options: List<Pair<T, String>>,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        androidx.compose.foundation.layout.Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
                Text(options.firstOrNull { it.first == value }?.second ?: value.toString(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (key, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(key) })
                }
            }
        }
    }
}

@Composable
private fun FireVpnNativeSwitch(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FireVpnNativeInput(
    title: String,
    value: String,
    hint: String,
    multiline: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    onSave: (String) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(title) },
            supportingText = if (hint.isNotBlank()) ({ Text(hint) }) else null,
            minLines = if (multiline) 3 else 1,
            maxLines = if (multiline) 6 else 1,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        )
        OutlinedButton(onClick = { onSave(text) }, enabled = enabled && text != value, modifier = Modifier.align(Alignment.End)) { Text("Save") }
    }
}

@Composable
private fun FireVpnNativeRules(title: String, rules: List<String>, enabled: Boolean, onSave: (List<String>) -> Unit) {
    FireVpnNativeInput(title, rules.joinToString("\n"), "One rule per line.", multiline = true, enabled = enabled) { text ->
        onSave(text.lines().map(String::trim).filter(String::isNotEmpty))
    }
}

@Composable
private fun FireVpnNativeDetail(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatFireVpnLog(entry: FireVpnLogEntry): String {
    val time = entry.atMillis?.let { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)) }.orEmpty()
    val redacted = redactFireVpnLogMessage(entry.message)
    return "$time ${entry.level.padEnd(5)} $redacted"
}

private fun formatFireVpnBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

private fun warpWayLabel(way: String): String = when (way) {
    "sni" -> "Off"
    "plain" -> "Off (www.cloudflare.com)"
    "fragment" -> "On"
    "fragment-fine" -> "Fine (slow)"
    else -> way
}
