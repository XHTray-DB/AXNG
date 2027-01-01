package com.v2ray.ang.ui.mobile.main.component

import android.Manifest
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.AppInfo
import com.v2ray.ang.firevpn.FireVpnDashboardApi
import com.v2ray.ang.firevpn.fireVpnProxyListenerIsLoopback
import com.v2ray.ang.firevpn.FireVpnDestinationTest
import com.v2ray.ang.firevpn.FireVpnNativeSettings
import com.v2ray.ang.firevpn.FireVpnRelayTest
import com.v2ray.ang.firevpn.FireVpnRoutingStatus
import com.v2ray.ang.firevpn.FireVpnUpstreamProxyTest
import com.v2ray.ang.firevpn.FireVpnWarpStatus
import com.v2ray.ang.firevpn.FireVpnWarpTest
import com.v2ray.ang.firevpn.fireVpnBypassPackageNames
import com.v2ray.ang.firevpn.redactFireVpnLogMessage
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.util.AppManagerUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun FireVpnLocalProxyCard(
    settings: FireVpnNativeSettings,
    isBusy: Boolean,
    isConnected: Boolean,
    onSave: (Map<List<String>, Any?>) -> Unit,
) {
    val context = LocalContext.current
    var portText by remember(settings.proxyListen) { mutableStateOf(fireVpnListenPort(settings.proxyListen).toString()) }
    var username by remember(settings.proxyUsername) { mutableStateOf(settings.proxyUsername) }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val shared = !fireVpnProxyListenerIsLoopback(settings.proxyListen)
    val hasCompleteLogin = settings.proxyUsername.isNotBlank() && settings.proxyHasPassword
    val localNetworkPermissionGranted = Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    var pendingSharedListener by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val shouldEnable = pendingSharedListener
        pendingSharedListener = false
        if (shouldEnable) {
            if (granted && hasCompleteLogin && !isBusy && !isConnected) {
                onSave(mapOf(listOf("proxy", "listen") to fireVpnFormatListen("0.0.0.0", fireVpnListenPort(settings.proxyListen))))
                message = "LAN sharing enabled with password protection."
            } else if (!granted) {
                message = "Local network access was not granted; the listener was not changed."
            } else if (!hasCompleteLogin) {
                message = "Save both a username and password before enabling LAN sharing."
            }
        }
    }
    val localIpv4 = remember(context, shared, settings.proxyListen) {
        if (shared) fireVpnLocalIpv4Address(context) else null
    }

    FireVpnAdvancedCard {
        Text("Local proxy", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text(
            "SOCKS5 access for apps on this phone or, with protected LAN sharing, other devices. This listener is independent of VPN-tunnel and proxy-only modes.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (isConnected) {
            Text("Disconnect FireVPN before changing its local listener or login.", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
        }
        FireVpnAdvancedInput(
            title = "Listen port",
            value = portText,
            hint = "1–65535; current default is 10810.",
            keyboardType = KeyboardType.Number,
            enabled = !isBusy && !isConnected,
            onValueChange = { portText = it },
            onSave = {
                val port = portText.trim().toIntOrNull()
                if (port == null || port !in 1..65535) {
                    message = "Enter a port from 1 to 65535."
                } else {
                    val host = fireVpnListenHost(settings.proxyListen)
                    onSave(mapOf(listOf("proxy", "listen") to fireVpnFormatListen(host, port)))
                    message = "Listen port updated."
                }
            },
        )
        FireVpnAdvancedChoice(
            title = "Listen scope",
            value = if (shared) "shared" else "device",
            options = listOf("device" to "This device only", "shared" to "All interfaces"),
            enabled = !isBusy && !isConnected,
            onSelect = { selection ->
                val port = fireVpnListenPort(settings.proxyListen)
                when {
                    selection == "shared" && !hasCompleteLogin -> {
                        message = "Save both a username and password before listening on all interfaces."
                    }
                    selection == "shared" && Build.VERSION.SDK_INT >= 37 && !localNetworkPermissionGranted -> {
                        pendingSharedListener = true
                        permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    }
                    else -> {
                        val host = if (selection == "shared") "0.0.0.0" else "127.0.0.1"
                        onSave(mapOf(listOf("proxy", "listen") to fireVpnFormatListen(host, port)))
                        message = if (selection == "shared") "LAN sharing enabled with password protection." else "Listener restricted to this device."
                    }
                }
            },
        )
        if (shared && !hasCompleteLogin) {
            Text(
                "Security: this listener is on all interfaces. Save both a username and password before connecting, or switch to This device only.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (shared && Build.VERSION.SDK_INT >= 37 && !localNetworkPermissionGranted) {
            Text(
                "Android local-network access is required before other devices can reach this proxy.",
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = {
                    pendingSharedListener = true
                    permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                },
                enabled = !isBusy && !isConnected && hasCompleteLogin,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Allow local-network access") }
        }
        if (shared && hasCompleteLogin && (Build.VERSION.SDK_INT < 37 || localNetworkPermissionGranted)) {
            Text(
                localIpv4?.let { "LAN SOCKS5 endpoint: $it:${fireVpnListenPort(settings.proxyListen)}" }
                    ?: "LAN SOCKS5 endpoint is unavailable until this phone joins a local network.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Use the endpoint with the saved proxy username and password. Only share it with devices you trust.",
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedTextField(
            value = username,
            onValueChange = { username = it; message = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Proxy username") },
            enabled = !isBusy && !isConnected,
            singleLine = true,
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; message = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (settings.proxyHasPassword) "New password (leave blank to keep current)" else "Proxy password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            enabled = !isBusy && !isConnected,
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    val cleanUser = username.trim()
                    val changes = when {
                        cleanUser.isBlank() && password.isBlank() -> mapOf(
                            listOf("proxy", "username") to "",
                            listOf("proxy", "password") to "",
                            listOf("proxy", "listen") to fireVpnFormatListen("127.0.0.1", fireVpnListenPort(settings.proxyListen)),
                        )
                        cleanUser.isBlank() -> null
                        password.isNotBlank() -> mapOf(
                            listOf("proxy", "username") to cleanUser,
                            listOf("proxy", "password") to password,
                        )
                        settings.proxyHasPassword -> mapOf(listOf("proxy", "username") to cleanUser)
                        else -> null
                    }
                    if (changes == null) {
                        message = "Enter both a username and password, or clear both fields to remove the login."
                    } else if (shared && (cleanUser.isBlank() || (!settings.proxyHasPassword && password.isBlank()))) {
                        message = "All-interface access requires both a username and password."
                    } else {
                        onSave(changes)
                        password = ""
                        message = if (cleanUser.isBlank()) "Proxy login cleared; listener restricted to this device." else "Proxy login saved."
                    }
                },
                enabled = !isBusy && !isConnected,
            ) { Text("Save login") }
            if (settings.proxyUsername.isNotBlank() || settings.proxyHasPassword) {
                TextButton(
                    onClick = {
                        onSave(
                            mapOf(
                                listOf("proxy", "username") to "",
                                listOf("proxy", "password") to "",
                                listOf("proxy", "listen") to fireVpnFormatListen("127.0.0.1", fireVpnListenPort(settings.proxyListen)),
                            ),
                        )
                        username = ""
                        password = ""
                        message = "Proxy login cleared; listener restricted to this device."
                    },
                    enabled = !isBusy && !isConnected,
                ) { Text("Clear login") }
            }
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun FireVpnBypassAppsCard(isConnected: Boolean) {
    val context = LocalContext.current
    var savedPackages by remember {
        mutableStateOf(MmkvManager.decodeSettingsStringSet(AppConfig.PREF_FIREVPN_BYPASS_APPS).orEmpty().toSet())
    }
    var open by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var draft by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    FireVpnAdvancedCard {
        Text("Apps outside FireVPN", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text(
            "Selected apps bypass the FireVPN tunnel. This list is separate from Xray app rules.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Text("${savedPackages.size} selected", style = MaterialTheme.typography.labelLarge)
        if (isConnected) Text("Disconnect FireVPN to change this list.", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
        OutlinedButton(
            onClick = {
                draft = savedPackages.toSet()
                query = ""
                error = ""
                open = true
            },
            enabled = !isConnected,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Choose apps") }
    }

    LaunchedEffect(open) {
        if (!open || apps.isNotEmpty()) return@LaunchedEffect
        loading = true
        error = ""
        try {
            apps = AppManagerUtil.loadNetworkAppList(context)
                .filter { it.packageName != context.packageName }
                .sortedBy { it.appName.lowercase(Locale.getDefault()) }
        } catch (_: Exception) {
            error = "Installed apps could not be loaded."
        } finally {
            loading = false
        }
    }

    if (open) {
        val filteredApps = apps.filter { app ->
            query.isBlank() || app.appName.contains(query, ignoreCase = true) || app.packageName.contains(query, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Apps outside FireVPN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Changes apply after reconnecting FireVPN.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Search installed apps") },
                        singleLine = true,
                    )
                    if (loading) CircularProgressIndicator()
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val checked = app.packageName in draft
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    draft = if (checked) draft - app.packageName else draft + app.packageName
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { selected ->
                                    draft = if (selected) draft + app.packageName else draft - app.packageName
                                })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, style = MaterialTheme.typography.bodyMedium)
                                    Text(app.packageName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleaned = fireVpnBypassPackageNames(draft, context.packageName).toSet()
                    if (MmkvManager.encodeSettings(AppConfig.PREF_FIREVPN_BYPASS_APPS, cleaned.toMutableSet())) {
                        savedPackages = cleaned
                        open = false
                        Toast.makeText(context, "FireVPN app list saved", Toast.LENGTH_SHORT).show()
                    } else {
                        error = "The app list could not be saved."
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun FireVpnRoutingManagementSection(
    address: String,
    settings: FireVpnNativeSettings,
    isBusy: Boolean,
    onSave: (Map<List<String>, Any?>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<FireVpnRoutingStatus?>(null) }
    var loading by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<FireVpnDestinationTest?>(null) }

    fun refreshRouting() {
        if (address.isBlank()) return
        loading = true
        error = ""
        scope.launch {
            try {
                status = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).loadRoutingStatus() }
            } catch (exception: Exception) {
                error = redactFireVpnLogMessage(exception.message ?: "Routing status is unavailable.")
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(address, settings.routingGeoSiteUrl, settings.routingGeoIpUrl, settings.routingUpdateInterval, settings.routingRegion) {
        refreshRouting()
    }

    FireVpnAdvancedCard {
        Text("Routing lists", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text("Manage region rules, downloadable list URLs, and destination tests.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (status != null) {
            val stateText = when {
                status!!.updating -> "Updating"
                status!!.active -> "Active"
                status!!.enabled -> "Enabled · waiting for lists"
                else -> "Disabled"
            }
            Text("Status: $stateText${status!!.region.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()}")
            if (status!!.summary.isNotBlank()) Text(redactFireVpnLogMessage(status!!.summary), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (status!!.source.isNotBlank()) Text("Source: ${redactFireVpnLogMessage(status!!.source)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text("Direct rules: ${status!!.directRules.size} · Region rules: ${status!!.regionRules.size} · Files: ${status!!.files.size}", style = MaterialTheme.typography.labelMedium)
            status!!.lastCheckMillis?.let { Text("Last checked: ${formatFireVpnLocalDate(it)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (status!!.lastError.isNotBlank()) Text("Last update: ${redactFireVpnLogMessage(status!!.lastError)}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (status!!.missingTags.isNotEmpty()) Text("Missing tags: ${status!!.missingTags.joinToString()}", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
            status!!.files.forEach { file ->
                Text("${file.name} · ${formatFireVpnBytes(file.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text("Loading routing status…")
            }
        }
        FireVpnAdvancedInput(
            title = "GeoSite list URL",
            value = settings.routingGeoSiteUrl,
            hint = "Optional HTTPS URL for GeoSite data.",
            enabled = !isBusy,
            onSave = { onSave(mapOf(listOf("routing", "geosite_url") to it.trim())) },
        )
        FireVpnAdvancedInput(
            title = "GeoIP list URL",
            value = settings.routingGeoIpUrl,
            hint = "Optional HTTPS URL for GeoIP data.",
            enabled = !isBusy,
            onSave = { onSave(mapOf(listOf("routing", "geoip_url") to it.trim())) },
        )
        FireVpnAdvancedInput(
            title = "List update interval",
            value = settings.routingUpdateInterval,
            hint = "Go duration, for example 240h.",
            enabled = !isBusy,
            onSave = { value ->
                val duration = value.trim()
                val validDuration = Regex("^(?:[0-9]+(?:\\.[0-9]+)?(?:ns|us|µs|μs|ms|s|m|h))+$").matches(duration) &&
                    duration.any { it in '1'..'9' }
                if (validDuration) {
                    onSave(mapOf(listOf("routing", "update_interval") to duration))
                } else {
                    error = "Enter a positive Go duration such as 240h, 1h30m, or 45s."
                }
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = ::refreshRouting, enabled = address.isNotBlank() && !loading && !updating && !isBusy) {
                Text(if (loading) "Refreshing…" else "Refresh status")
            }
            Button(
                onClick = {
                    updating = true
                    error = ""
                    scope.launch {
                        try {
                            status = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).updateRoutingLists() }
                        } catch (exception: Exception) {
                            error = redactFireVpnLogMessage(exception.message ?: "Routing list update failed.")
                        } finally {
                            updating = false
                        }
                    }
                },
                enabled = address.isNotBlank() && !isBusy && !loading && !updating,
            ) { Text(if (updating) "Updating…" else "Update lists") }
        }
        val currentStatus = status
        if (currentStatus?.regionRules?.isNotEmpty() == true) {
            OutlinedButton(
                onClick = { onSave(mapOf(listOf("routing", "direct") to currentStatus.regionRules)) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Restore region rules to Direct") }
        }
        Text("Test a destination", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        OutlinedTextField(
            value = target,
            onValueChange = { target = it; testResult = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Domain, IP, host:port, or URL") },
            singleLine = true,
            enabled = !isBusy && !testing,
        )
        OutlinedButton(
            onClick = {
                testing = true
                error = ""
                testResult = null
                scope.launch {
                    try {
                        testResult = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).testRoutingDestination(target) }
                    } catch (exception: Exception) {
                        error = redactFireVpnLogMessage(exception.message ?: "Destination test failed.")
                    } finally {
                        testing = false
                    }
                }
            },
            enabled = target.isNotBlank() && address.isNotBlank() && !isBusy && !testing,
        ) { Text(if (testing) "Testing destination…" else "Test route") }
        testResult?.let { result ->
            Text(
                "Route: ${redactFireVpnLogMessage(result.route.ifBlank { "Unknown" })} · Rule: ${redactFireVpnLogMessage(result.rule.ifBlank { "default" })}",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (result.portRefused) Text("The target refused the port.", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
            if (result.note.isNotBlank()) Text(redactFireVpnLogMessage(result.note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun FireVpnNetworkDiagnosticsSection(
    address: String,
    settings: FireVpnNativeSettings,
    isBusy: Boolean,
    onSave: (Map<List<String>, Any?>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var relayTest by remember { mutableStateOf<FireVpnRelayTest?>(null) }
    var relayTesting by remember { mutableStateOf(false) }
    var proxyTest by remember { mutableStateOf<FireVpnUpstreamProxyTest?>(null) }
    var proxyTesting by remember { mutableStateOf(false) }
    var username by remember(settings.upstreamProxyUsername) { mutableStateOf(settings.upstreamProxyUsername) }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    FireVpnAdvancedCard {
        Text("Relay and proxy tests", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text("Run diagnostics against the currently saved relay or upstream proxy configuration.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    relayTesting = true
                    error = ""
                    relayTest = null
                    scope.launch {
                        try {
                            relayTest = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).testSavedRelay() }
                        } catch (exception: Exception) {
                            error = redactFireVpnLogMessage(exception.message ?: "Relay test failed.")
                        } finally {
                            relayTesting = false
                        }
                    }
                },
                enabled = address.isNotBlank() && !isBusy && !relayTesting,
            ) { Text(if (relayTesting) "Testing relay…" else "Test relay") }
            if (relayTesting) CircularProgressIndicator()
        }
        relayTest?.let { result ->
            Text("${if (result.ok) "Relay reachable" else "Relay needs attention"} · ${result.totalMillis} ms", color = if (result.ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
            if (result.host.isNotBlank()) Text("${redactFireVpnLogMessage(result.host)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            result.steps.forEach { step ->
                Text(
                    "${step.stage.ifBlank { "Step" }} · ${step.status.ifBlank { step.code }} · ${step.elapsedMillis} ms${step.detail.takeIf(String::isNotBlank)?.let { " · ${redactFireVpnLogMessage(it)}" }.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (step.status.equals("error", true) || step.status.equals("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text("Upstream proxy login", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it; error = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            enabled = !isBusy,
            singleLine = true,
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; error = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (settings.upstreamProxyHasLogin) "New password (leave blank to keep current)" else "Password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            enabled = !isBusy,
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    val cleanUser = username.trim()
                    val changes = when {
                        cleanUser.isBlank() && password.isBlank() && settings.upstreamProxyHasLogin -> mapOf(
                            listOf("network", "upstream_proxy_username") to "",
                            listOf("network", "upstream_proxy_password") to "",
                        )
                        cleanUser.isBlank() -> null
                        password.isNotBlank() -> mapOf(
                            listOf("network", "upstream_proxy_username") to cleanUser,
                            listOf("network", "upstream_proxy_password") to password,
                        )
                        settings.upstreamProxyHasLogin -> mapOf(listOf("network", "upstream_proxy_username") to cleanUser)
                        else -> null
                    }
                    if (changes == null) error = "Enter both a username and password to add a login."
                    else {
                        onSave(changes)
                        password = ""
                        error = "Proxy login saved."
                    }
                },
                enabled = !isBusy,
            ) { Text("Save login") }
            if (settings.upstreamProxyHasLogin) {
                TextButton(
                    onClick = {
                        onSave(mapOf(listOf("network", "upstream_proxy_username") to "", listOf("network", "upstream_proxy_password") to ""))
                        username = ""
                        password = ""
                        error = "Saved login cleared."
                    },
                    enabled = !isBusy,
                ) { Text("Clear login") }
            }
        }
        OutlinedButton(
            onClick = {
                proxyTesting = true
                error = ""
                proxyTest = null
                scope.launch {
                    try {
                        proxyTest = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).testSavedUpstreamProxy() }
                    } catch (exception: Exception) {
                        error = redactFireVpnLogMessage(exception.message ?: "Upstream proxy test failed.")
                    } finally {
                        proxyTesting = false
                    }
                }
            },
            enabled = address.isNotBlank() && settings.upstreamProxyAddress.isNotBlank() && !isBusy && !proxyTesting,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (proxyTesting) "Testing proxy…" else "Test upstream proxy") }
        proxyTest?.let { result ->
            Text(
                "${if (result.ok) "Proxy reachable" else "Proxy test failed"} · ${result.elapsedMillis} ms" +
                    result.country.takeIf(String::isNotBlank)?.let { " · ${redactFireVpnLogMessage(it)}" }.orEmpty(),
                color = if (result.ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            )
            if (result.stage.isNotBlank()) Text("Stage: ${redactFireVpnLogMessage(result.stage)}", style = MaterialTheme.typography.bodySmall)
            if (result.kinds.isNotEmpty()) Text("Supported types: ${result.kinds.joinToString()}", style = MaterialTheme.typography.bodySmall)
            if (result.error.isNotBlank()) Text(redactFireVpnLogMessage(result.error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun FireVpnWarpDiagnosticsSection(address: String, available: Boolean, isBusy: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<FireVpnWarpStatus?>(null) }
    var test by remember { mutableStateOf<FireVpnWarpTest?>(null) }
    var loading by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun refresh() {
        if (address.isBlank() || !available) return
        loading = true
        error = ""
        scope.launch {
            try {
                status = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).loadWarpStatus() }
            } catch (exception: Exception) {
                error = redactFireVpnLogMessage(exception.message ?: "WARP status is unavailable.")
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(address, available) { refresh() }

    FireVpnAdvancedCard {
        Text("WARP diagnostics", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        if (!available) {
            Text("WARP is not available in this build.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@FireVpnAdvancedCard
        }
        val current = status
        if (current != null) {
            val state = when {
                current.active -> "Active"
                current.chosen -> "Selected, not active"
                current.on -> "Enabled, not selected"
                else -> "Off"
            }
            Text("Status: $state${current.colo.takeIf(String::isNotBlank)?.let { " · ${redactFireVpnLogMessage(it)}" }.orEmpty()}")
            if (current.latencyMillis > 0) Text("Latency: ${current.latencyMillis} ms", style = MaterialTheme.typography.bodySmall)
            if (current.network.isNotBlank() || current.networkCountry.isNotBlank()) {
                Text("Network: ${listOf(current.network, current.networkCountry).filter(String::isNotBlank).joinToString(" · ")}", style = MaterialTheme.typography.bodySmall)
            }
            current.lines.take(8).forEach { Text(redactFireVpnLogMessage(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text("Loading WARP status…")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    testing = true
                    test = null
                    error = ""
                    scope.launch {
                        try {
                            val api = FireVpnDashboardApi(context, address)
                            test = withContext(Dispatchers.IO) { api.testWarp() }
                            status = withContext(Dispatchers.IO) { api.loadWarpStatus() }
                        } catch (exception: Exception) {
                            error = redactFireVpnLogMessage(exception.message ?: "WARP test failed.")
                        } finally {
                            testing = false
                        }
                    }
                },
                enabled = address.isNotBlank() && !isBusy && !testing && !loading,
            ) { Text(if (testing) "Testing WARP…" else "Test WARP") }
            OutlinedButton(
                onClick = {
                    loading = true
                    error = ""
                    scope.launch {
                        try {
                            val api = FireVpnDashboardApi(context, address)
                            status = withContext(Dispatchers.IO) {
                                api.clearWarpDiagnostics()
                                api.loadWarpStatus()
                            }
                            test = null
                        } catch (exception: Exception) {
                            error = redactFireVpnLogMessage(exception.message ?: "WARP diagnostics could not be cleared.")
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = address.isNotBlank() && !isBusy && !loading && !testing,
            ) { Text("Clear diagnostics") }
            OutlinedButton(onClick = ::refresh, enabled = address.isNotBlank() && !isBusy && !loading && !testing) { Text("Refresh") }
        }
        test?.let { result ->
            Text(
                "${if (result.ok) "WARP test passed" else "WARP test failed"} · ${result.elapsedMillis} ms" +
                    result.coloCity.takeIf(String::isNotBlank)?.let { " · ${redactFireVpnLogMessage(it)}" }.orEmpty() +
                    result.country.takeIf(String::isNotBlank)?.let { " · ${redactFireVpnLogMessage(it)}" }.orEmpty(),
                color = if (result.ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            )
            if (result.error.isNotBlank()) Text(redactFireVpnLogMessage(result.error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FireVpnAdvancedCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun FireVpnAdvancedInput(
    title: String,
    value: String,
    hint: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean,
    onValueChange: (String) -> Unit = {},
    onSave: (String) -> Unit,
) {
    var local by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = local,
        onValueChange = { local = it; onValueChange(it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(title) },
        placeholder = { Text(hint) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        enabled = enabled,
        singleLine = true,
    )
    OutlinedButton(onClick = { onSave(local) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Save $title") }
}

@Composable
private fun FireVpnAdvancedChoice(
    title: String,
    value: String,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == value }?.second ?: value
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text(selected) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(key) })
            }
        }
    }
}

private fun fireVpnListenPort(listen: String): Int =
    listen.substringAfterLast(':').toIntOrNull()?.takeIf { it in 1..65535 } ?: 10810

private fun fireVpnListenHost(listen: String): String {
    val host = listen.substringBeforeLast(':', "127.0.0.1").removePrefix("[").removeSuffix("]").trim()
    return host.ifBlank { "127.0.0.1" }
}

private fun fireVpnListenIsLoopback(listen: String): Boolean =
    fireVpnProxyListenerIsLoopback(listen)

private fun fireVpnFormatListen(host: String, port: Int): String =
    if (host.contains(':')) "[$host]:$port" else "$host:$port"

private fun fireVpnLocalIpv4Address(context: Context): String? = runCatching {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    connectivity.allNetworks.asSequence()
        .filter { network ->
            val capabilities = connectivity.getNetworkCapabilities(network) ?: return@filter false
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
        .mapNotNull { network -> connectivity.getLinkProperties(network) }
        .flatMap { it.linkAddresses.asSequence() }
        .mapNotNull { it.address as? Inet4Address }
        .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress && it.isSiteLocalAddress }
        ?.hostAddress
}.getOrNull()

private fun formatFireVpnLocalDate(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

private fun formatFireVpnBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    for (unit in units) {
        value /= 1024.0
        if (value < 1024 || unit == units.last()) return String.format(Locale.getDefault(), "%.1f %s", value, unit)
    }
    return "$bytes B"
}
