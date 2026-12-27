package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.v2ray.ang.firevpn.FireVpnAccount
import com.v2ray.ang.firevpn.FireVpnBrowserSignIn
import com.v2ray.ang.firevpn.FireVpnDashboardApi
import com.v2ray.ang.firevpn.FireVpnDashboardSnapshot
import com.v2ray.ang.firevpn.FireVpnLocation
import com.v2ray.ang.firevpn.FireVpnPingEvent
import com.v2ray.ang.firevpn.FireVpnSelectionMode
import com.v2ray.ang.firevpn.fireVpnSelectionMode
import com.v2ray.ang.firevpn.fireVpnCountryFlag
import com.v2ray.ang.firevpn.sortFireVpnLocationsByLatency
import com.v2ray.ang.firevpn.FireVpnVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FireVpnScreen { HOME, SERVERS, ACCOUNTS, LOGS, SETTINGS, USAGE, HELP, ACTIVITY, SIGN_IN }
private enum class FireVpnPendingSection { ACCOUNTS, SERVERS, SETTINGS, LOGS, USAGE }

@Composable
fun FireVpnTab(
    state: String,
    address: String,
    isXrayRunning: Boolean,
    onPrepare: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    bottomInset: Dp,
    connectRequest: Boolean = false,
    onConnectRequestConsumed: () -> Unit = {},
    onReturnHome: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf<FireVpnDashboardSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isApplyingLocation by remember { mutableStateOf(false) }
    var isApplyingSettings by remember { mutableStateOf(false) }
    var isTestingLocations by remember { mutableStateOf(false) }
    var pendingLocationCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pingCompleted by remember { mutableIntStateOf(0) }
    var pingTotal by remember { mutableIntStateOf(0) }
    var screen by remember { mutableStateOf(FireVpnScreen.HOME) }
    var usageReturnScreen by remember { mutableStateOf(FireVpnScreen.HOME) }
    var pendingSection by remember { mutableStateOf<FireVpnPendingSection?>(null) }
    var showSwitchConfirmation by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingSignIn by remember { mutableStateOf(false) }
    var connectAfterAccount by remember { mutableStateOf(false) }
    var connectRequestHandled by remember { mutableStateOf(false) }
    var prepareRequested by remember { mutableStateOf(false) }
    var accountActionInProgress by remember { mutableStateOf(false) }
    var isTestingConnection by remember { mutableStateOf(false) }
    var isRestartingProxy by remember { mutableStateOf(false) }
    var showSectionMenu by remember { mutableStateOf(false) }
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val recentActivity = remember { mutableStateListOf<String>() }
    var lastRecordedState by remember { mutableStateOf(state) }

    fun recordActivity(label: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        recentActivity.add(0, "$time · $label")
        while (recentActivity.size > 5) recentActivity.removeAt(recentActivity.lastIndex)
    }

    suspend fun refreshSnapshot() {
        if (address.isBlank()) return
        val requestedAddress = address
        isLoading = true
        error = ""
        try {
            val loaded = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, requestedAddress).loadSnapshot() }
            if (address == requestedAddress && state !in setOf(
                    FireVpnVpnService.STATE_STOPPED,
                    FireVpnVpnService.STATE_STARTING,
                )
            ) snapshot = loaded
        } catch (exception: Exception) {
            if (address == requestedAddress) error = exception.message ?: "Account and server information could not be loaded"
        } finally {
            if (address == requestedAddress) isLoading = false
        }
    }

    fun mergePingLocations(tested: List<FireVpnLocation>) {
        val current = snapshot ?: return
        val byCode = tested.associateBy { it.code.uppercase(Locale.ROOT) }
        snapshot = current.copy(
            locations = sortFireVpnLocationsByLatency(current.locations.map { location ->
                val result = byCode[location.code.uppercase(Locale.ROOT)] ?: return@map location
                location.copy(pingMs = result.pingMs, pingError = result.pingError)
            }),
        )
    }

    fun applyPingEvent(event: FireVpnPingEvent) {
        when (event) {
            is FireVpnPingEvent.Started -> {
                pendingLocationCodes = event.codes.map { it.uppercase(Locale.ROOT) }.toSet()
                pingCompleted = 0
                pingTotal = event.codes.size
            }
            is FireVpnPingEvent.Location -> {
                mergePingLocations(
                    listOf(
                        FireVpnLocation(
                            code = event.code,
                            name = event.code,
                            city = "",
                            recommended = false,
                            pingMs = event.pingMs,
                            pingError = event.pingError,
                        ),
                    ),
                )
                pendingLocationCodes = pendingLocationCodes - event.code.uppercase(Locale.ROOT)
                pingCompleted = (pingCompleted + 1).coerceAtMost(pingTotal)
            }
            is FireVpnPingEvent.Finished -> {
                mergePingLocations(event.locations)
                pendingLocationCodes = emptySet()
                pingTotal = maxOf(pingTotal, event.locations.size)
                pingCompleted = event.locations.size
            }
            FireVpnPingEvent.Failed -> error = "Server latency test failed. Please try again."
        }
    }

    LaunchedEffect(state) {
        if (state != lastRecordedState) {
            val label = when (state) {
                FireVpnVpnService.STATE_CONNECTED -> "Connection established"
                FireVpnVpnService.STATE_CONNECTING -> "Connection starting"
                FireVpnVpnService.STATE_READY -> "Service ready"
                FireVpnVpnService.STATE_STOPPING -> "Connection stopping"
                FireVpnVpnService.STATE_ERROR -> "Connection needs attention"
                else -> "Disconnected"
            }
            recordActivity(label)
            lastRecordedState = state
        }
    }

    fun prepareFor(section: FireVpnPendingSection, openSignIn: Boolean = false) {
        pendingSection = section
        pendingSignIn = openSignIn
        if (address.isNotBlank()) {
            screen = when (section) {
                FireVpnPendingSection.ACCOUNTS -> FireVpnScreen.ACCOUNTS
                FireVpnPendingSection.SERVERS -> FireVpnScreen.SERVERS
                FireVpnPendingSection.SETTINGS -> FireVpnScreen.SETTINGS
                FireVpnPendingSection.LOGS -> FireVpnScreen.LOGS
                FireVpnPendingSection.USAGE -> FireVpnScreen.USAGE
            }
            if (openSignIn) screen = FireVpnScreen.SIGN_IN
            return
        }
        if (isXrayRunning) {
            showSwitchConfirmation = true
        } else {
            screen = when (section) {
                FireVpnPendingSection.ACCOUNTS -> FireVpnScreen.ACCOUNTS
                FireVpnPendingSection.SERVERS -> FireVpnScreen.SERVERS
                FireVpnPendingSection.SETTINGS -> FireVpnScreen.SETTINGS
                FireVpnPendingSection.LOGS -> FireVpnScreen.LOGS
                FireVpnPendingSection.USAGE -> FireVpnScreen.USAGE
            }
            if (!prepareRequested) {
                prepareRequested = true
                onPrepare()
            }
        }
    }

    LaunchedEffect(state, address) {
        if (state == FireVpnVpnService.STATE_STOPPED || state == FireVpnVpnService.STATE_STARTING) {
            snapshot = null
            error = ""
            isTestingLocations = false
            pendingLocationCodes = emptySet()
        }
    }

    LaunchedEffect(state) {
        if (state in setOf(
                FireVpnVpnService.STATE_READY,
                FireVpnVpnService.STATE_CONNECTING,
                FireVpnVpnService.STATE_CONNECTED,
            ) && address.isBlank() && !prepareRequested
        ) {
            prepareRequested = true
            onPrepare()
        }
    }

    LaunchedEffect(address) {
        if (address.isNotBlank()) {
            prepareRequested = false
            refreshSnapshot()
        }
    }

    LaunchedEffect(address, state, isTestingLocations) {
        if (address.isNotBlank() && state == FireVpnVpnService.STATE_CONNECTED) {
            while (isActive) {
                delay(8_000)
                if (!isTestingLocations) refreshSnapshot()
            }
        }
    }

    LaunchedEffect(snapshot?.proxyStartedAtMillis, state) {
        if (state == FireVpnVpnService.STATE_CONNECTED && snapshot?.proxyStartedAtMillis != null) {
            while (isActive) {
                currentTimeMillis = System.currentTimeMillis()
                delay(1_000)
            }
        }
    }

    LaunchedEffect(address, pendingSignIn) {
        if (address.isNotBlank() && pendingSignIn) {
            pendingSignIn = false
            screen = FireVpnScreen.SIGN_IN
        }
    }

    LaunchedEffect(connectRequest, isXrayRunning, state, address, snapshot, isLoading) {
        if (!connectRequest) {
            connectRequestHandled = false
            return@LaunchedEffect
        }
        if (connectRequestHandled) return@LaunchedEffect
        if (address.isBlank()) {
            screen = FireVpnScreen.HOME
            if (state == FireVpnVpnService.STATE_ERROR) {
                connectRequestHandled = true
                onConnectRequestConsumed()
                return@LaunchedEffect
            }
            if (state == FireVpnVpnService.STATE_STARTING || state == FireVpnVpnService.STATE_STOPPING) {
                return@LaunchedEffect
            }
            if (!prepareRequested) {
                prepareRequested = true
                onPrepare()
            }
            return@LaunchedEffect
        }
        if (snapshot == null || isLoading) return@LaunchedEffect
        connectRequestHandled = true
        onConnectRequestConsumed()
        if (snapshot!!.needsAccountAttention) {
            connectAfterAccount = true
            screen = FireVpnScreen.ACCOUNTS
        } else {
            onConnect()
            screen = FireVpnScreen.HOME
        }
    }

    LaunchedEffect(snapshot, connectAfterAccount) {
        val current = snapshot ?: return@LaunchedEffect
        if (connectAfterAccount && !current.needsAccountAttention) {
            connectAfterAccount = false
            onConnect()
            screen = FireVpnScreen.HOME
            onReturnHome()
        }
    }

    fun runAccountAction(action: (FireVpnDashboardApi) -> Unit) {
        if (address.isBlank() || accountActionInProgress) return
        accountActionInProgress = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action(FireVpnDashboardApi(context, address)) }
                recordActivity("Account settings updated")
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "The account change could not be saved"
            } finally {
                accountActionInProgress = false
            }
        }
    }

    fun applyLocation(country: String) {
        if (isApplyingLocation || address.isBlank()) return
        isApplyingLocation = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).setLocation(country) }
                recordActivity("Server selection updated")
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "The selected server could not be changed"
            } finally {
                isApplyingLocation = false
            }
        }
    }

    fun runSettingsAction(changes: Map<List<String>, Any?>) {
        if (address.isBlank() || isApplyingSettings) return
        isApplyingSettings = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).updateSettings(changes) }
                recordActivity("Connection settings updated")
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "The setting could not be saved"
            } finally {
                isApplyingSettings = false
            }
        }
    }

    fun resetSettings() {
        if (address.isBlank() || isApplyingSettings) return
        isApplyingSettings = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).resetSettings() }
                recordActivity("Connection settings reset")
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "Settings could not be reset"
            } finally {
                isApplyingSettings = false
            }
        }
    }

    fun refreshLocationDelays() {
        if (address.isBlank() || isTestingLocations) return
        isTestingLocations = true
        error = ""
        pingCompleted = 0
        pingTotal = 0
        pendingLocationCodes = snapshot?.locations.orEmpty().map { it.code.uppercase(Locale.ROOT) }.toSet()
        scope.launch {
            try {
                FireVpnDashboardApi(context, address).refreshLocationDelays { event ->
                    withContext(Dispatchers.Main.immediate) { applyPingEvent(event) }
                }
                recordActivity("Server delays refreshed")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Server latency test failed. Please try again."
            } finally {
                isTestingLocations = false
                pendingLocationCodes = emptySet()
            }
        }
    }

    fun runConnectionTest() {
        if (address.isBlank() || state != FireVpnVpnService.STATE_CONNECTED || isTestingConnection) return
        isTestingConnection = true
        error = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, address).testConnection()
                }
                recordActivity(if (result.ok) "Connection test passed" else "Connection test did not pass")
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "The connection test could not be completed"
            } finally {
                isTestingConnection = false
            }
        }
    }

    fun restartProxy() {
        if (address.isBlank() || state != FireVpnVpnService.STATE_CONNECTED || isRestartingProxy) return
        isRestartingProxy = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, address).restartProxy() }
                recordActivity("Proxy restart requested")
                delay(700)
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "The proxy could not be restarted"
            } finally {
                isRestartingProxy = false
            }
        }
    }

    if (screen == FireVpnScreen.SIGN_IN && address.isNotBlank()) {
        FireVpnBrowserSignIn(
            address = address,
            onCancel = { screen = FireVpnScreen.ACCOUNTS },
            onComplete = {
                scope.launch {
                    screen = FireVpnScreen.ACCOUNTS
                    refreshSnapshot()
                }
            },
            modifier = modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomInset + 8.dp),
        )
    } else {
        val contentModifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = bottomInset + 8.dp)
            .then(
                if (screen == FireVpnScreen.LOGS || screen == FireVpnScreen.SERVERS) Modifier
                else Modifier.verticalScroll(rememberScrollState()),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
        Column(modifier = contentModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (screen) {
                FireVpnScreen.HOME -> FireVpnHomeSection(
                    state = state,
                    snapshot = snapshot,
                    isLoading = isLoading,
                    isTestingConnection = isTestingConnection,
                    isRestartingProxy = isRestartingProxy,
                    currentTimeMillis = currentTimeMillis,
                    recentActivity = recentActivity,
                    showSectionMenu = showSectionMenu,
                    onShowSectionMenu = { showSectionMenu = it },
                    onAccounts = { prepareFor(FireVpnPendingSection.ACCOUNTS) },
                    onAddAccount = { prepareFor(FireVpnPendingSection.ACCOUNTS, openSignIn = true) },
                    onServers = { prepareFor(FireVpnPendingSection.SERVERS) },
                    onSettings = { prepareFor(FireVpnPendingSection.SETTINGS) },
                    onLogs = { prepareFor(FireVpnPendingSection.LOGS) },
                    onUsage = { usageReturnScreen = FireVpnScreen.HOME; prepareFor(FireVpnPendingSection.USAGE) },
                    onHelp = { screen = FireVpnScreen.HELP },
                    onActivity = { screen = FireVpnScreen.ACTIVITY },
                    onTestConnection = ::runConnectionTest,
                    onRestartProxy = ::restartProxy,
                )
                FireVpnScreen.ACCOUNTS -> FireVpnAccountsSection(
                    snapshot = snapshot,
                    isLoading = isLoading || accountActionInProgress,
                    address = address,
                    onBack = { screen = FireVpnScreen.HOME },
                    onAdd = { prepareFor(FireVpnPendingSection.ACCOUNTS, openSignIn = true) },
                    onActivate = { id -> runAccountAction { it.activateAccount(id) } },
                    onEnable = { id, enabled -> runAccountAction { it.setAccountEnabled(id, enabled) } },
                    onRefresh = { id -> runAccountAction { it.refreshAccount(id) } },
                    onRemove = { id, label -> removeTarget = id to label },
                    onMove = { id, delta ->
                        val list = snapshot?.accounts.orEmpty().toMutableList()
                        val from = list.indexOfFirst { it.id == id }
                        val to = (from + delta).coerceIn(0, list.lastIndex)
                        if (from >= 0 && to in list.indices && from != to) {
                            val moved = list.removeAt(from)
                            list.add(to, moved)
                            runAccountAction { api -> api.setAccountOrder(list.map(FireVpnAccount::id)) }
                        }
                    },
                    onBackupImported = { scope.launch { refreshSnapshot() } },
                )
                FireVpnScreen.SERVERS -> FireVpnServersSection(
                    modifier = Modifier.weight(1f),
                    snapshot = snapshot,
                    isLoading = isLoading || isApplyingLocation,
                    isTestingLocations = isTestingLocations,
                    pendingLocationCodes = pendingLocationCodes,
                    pingCompleted = pingCompleted,
                    pingTotal = pingTotal,
                    onBack = { screen = FireVpnScreen.HOME },
                    onSelect = ::applyLocation,
                    onRefresh = { scope.launch { refreshSnapshot() } },
                    onTestDelays = ::refreshLocationDelays,
                )
                FireVpnScreen.LOGS -> FireVpnLogsSection(
                    modifier = Modifier.weight(1f),
                    address = address,
                    verbose = snapshot?.settings?.verboseLogs == true,
                    onVerboseChange = { enabled -> runSettingsAction(mapOf(listOf("logging", "verbose") to enabled)) },
                    onBack = { screen = FireVpnScreen.HOME },
                )
                FireVpnScreen.SETTINGS -> FireVpnSettingsSection(
                    address = address,
                    snapshot = snapshot,
                    isBusy = isLoading || isApplyingSettings,
                    isConnected = state in setOf(
                        FireVpnVpnService.STATE_STARTING,
                        FireVpnVpnService.STATE_CONNECTING,
                        FireVpnVpnService.STATE_CONNECTED,
                        FireVpnVpnService.STATE_STOPPING,
                    ),
                    onBack = { screen = FireVpnScreen.HOME },
                    onSave = ::runSettingsAction,
                    onReset = ::resetSettings,
                    onUsage = { usageReturnScreen = FireVpnScreen.SETTINGS; screen = FireVpnScreen.USAGE },
                )
                FireVpnScreen.USAGE -> FireVpnUsageSection(
                    address = address,
                    onBack = { screen = usageReturnScreen },
                )
                FireVpnScreen.HELP -> FireVpnHelpSection(onBack = { screen = FireVpnScreen.HOME })
                FireVpnScreen.ACTIVITY -> FireVpnActivitySection(
                    recentActivity = recentActivity,
                    onBack = { screen = FireVpnScreen.HOME },
                )
                FireVpnScreen.SIGN_IN -> Unit
            }

            if (error.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(error, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
                }
            }
            if (isLoading && screen !in setOf(FireVpnScreen.HOME, FireVpnScreen.LOGS)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (showSwitchConfirmation) {
        AlertDialog(
                onDismissRequest = {
                    showSwitchConfirmation = false
                    pendingSection = null
                    pendingSignIn = false
                },
                title = { Text("Switch connection?") },
                text = {
                    Text("AXNG and FireVPN cannot run together. To open FireVPN accounts or server settings, the current AXNG connection must stop first.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSwitchConfirmation = false
                        screen = when (pendingSection) {
                            FireVpnPendingSection.ACCOUNTS -> FireVpnScreen.ACCOUNTS
                            FireVpnPendingSection.SERVERS -> FireVpnScreen.SERVERS
                            FireVpnPendingSection.SETTINGS -> FireVpnScreen.SETTINGS
                            FireVpnPendingSection.LOGS -> FireVpnScreen.LOGS
                            FireVpnPendingSection.USAGE -> FireVpnScreen.USAGE
                            null -> FireVpnScreen.HOME
                        }
                        prepareRequested = true
                        onPrepare()
                    }) { Text("Stop AXNG and continue") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showSwitchConfirmation = false
                        pendingSection = null
                        pendingSignIn = false
                    }) { Text("Cancel") }
                },
            )
    }

    removeTarget?.let { (id, label) ->
        AlertDialog(
                onDismissRequest = { removeTarget = null },
                title = { Text("Remove $label?") },
                text = { Text("This account will be removed from this device.") },
                confirmButton = {
                    TextButton(onClick = {
                        removeTarget = null
                        runAccountAction { it.removeAccount(id) }
                    }) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Cancel") } },
            )
    }
}

@Composable
private fun FireVpnHomeSection(
    state: String,
    snapshot: FireVpnDashboardSnapshot?,
    isLoading: Boolean,
    isTestingConnection: Boolean,
    isRestartingProxy: Boolean,
    currentTimeMillis: Long,
    recentActivity: List<String>,
    showSectionMenu: Boolean,
    onShowSectionMenu: (Boolean) -> Unit,
    onAccounts: () -> Unit,
    onAddAccount: () -> Unit,
    onServers: () -> Unit,
    onSettings: () -> Unit,
    onLogs: () -> Unit,
    onUsage: () -> Unit,
    onHelp: () -> Unit,
    onActivity: () -> Unit,
    onTestConnection: () -> Unit,
    onRestartProxy: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val activeAccountIndex = snapshot?.accounts?.indexOfFirst { it.active } ?: -1
    val activeAccount = snapshot?.accounts?.getOrNull(activeAccountIndex)
    val test = snapshot?.lastConnectionTest
    val connected = state == FireVpnVpnService.STATE_CONNECTED
    val exitAddresses = if (connected) {
        listOf(snapshot?.exitIpv4.orEmpty(), snapshot?.exitIpv6.orEmpty())
            .filter(String::isNotBlank)
            .distinct()
            .joinToString(" · ")
    } else {
        ""
    }
    val exitCountryFlag = if (connected) fireVpnCountryFlag(snapshot?.exitCountryCode) else ""
    val exitCountryName = if (connected) {
        snapshot?.let { it.exitCountryName.ifBlank { it.exitCountryCode } }
            ?.ifBlank { if (isLoading) "Checking…" else "Not available" }
            .orEmpty()
    } else {
        ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Overview", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                Text("FireVPN", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Box {
                OutlinedButton(
                    onClick = { onShowSectionMenu(true) },
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Menu  ⌄") }
                DropdownMenu(expanded = showSectionMenu, onDismissRequest = { onShowSectionMenu(false) }) {
                    DropdownMenuItem(
                        text = { Text("Accounts") },
                        onClick = { onShowSectionMenu(false); onAccounts() },
                    )
                    DropdownMenuItem(text = { Text("Servers") }, onClick = { onShowSectionMenu(false); onServers() })
                    DropdownMenuItem(text = { Text("Logs") }, onClick = { onShowSectionMenu(false); onLogs() })
                    DropdownMenuItem(text = { Text("Settings") }, onClick = { onShowSectionMenu(false); onSettings() })
                    DropdownMenuItem(text = { Text("Data usage") }, onClick = { onShowSectionMenu(false); onUsage() })
                    DropdownMenuItem(text = { Text("Help & About") }, onClick = { onShowSectionMenu(false); onHelp() })
                    DropdownMenuItem(
                        text = { Text("Recent activity") },
                        onClick = { onShowSectionMenu(false); onActivity() },
                    )
                }
            }
        }

        FireVpnHeroCard(
            state = state,
            isLoading = isLoading,
            accountCount = snapshot?.accountCount,
            currentLocation = snapshot?.let(::currentLocationLabel) ?: "Choose a server under Servers",
            onAccounts = onAccounts,
            onAddAccount = onAddAccount,
            onTestConnection = onTestConnection,
            onRestartProxy = onRestartProxy,
            isTestingConnection = isTestingConnection,
            isRestartingProxy = isRestartingProxy,
        )

        if (connected) {
            FireVpnPanel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (exitCountryFlag.isNotBlank()) {
                        Text(exitCountryFlag, style = MaterialTheme.typography.headlineMedium)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Exit location", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(exitCountryName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                        Text("Exit IP", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(
                            exitAddresses.ifBlank { if (isLoading) "Checking…" else "Not available" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FireVpnMetricCard(
                title = "Active account",
                value = when {
                    snapshot == null -> "—"
                    activeAccount == null -> if (snapshot.accountCount == 0) "Not added" else "Select one"
                    activeAccount.status == "ready" && activeAccount.enabled -> "Ready"
                    else -> accountStatusLabel(activeAccount)
                },
                details = when {
                    activeAccountIndex >= 0 -> "Account ${activeAccountIndex + 1}"
                    snapshot?.accountCount == 0 -> "Add an account to continue"
                    else -> "Account status"
                },
                modifier = Modifier.weight(1f),
                accent = colors.secondary,
            )
            FireVpnMetricCard(
                title = "Latency",
                value = test?.takeIf { it.ok }?.totalMs?.let { "$it ms" }
                    ?: snapshot?.locations?.firstOrNull { it.code.equals(snapshot.selectedCountry, true) }
                        ?.pingMs?.takeIf { it > 0 }?.let { "$it ms" }
                    ?: "—",
                details = if (test != null) "Connection test" else "Selected server delay",
                modifier = Modifier.weight(1f),
                accent = colors.tertiary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FireVpnMetricCard(
                title = "Speed",
                value = if (snapshot == null) "—" else "↓ ${formatDataRate(snapshot.downloadRateBytesPerSecond)}",
                details = if (snapshot == null) "Upload and download" else "↑ ${formatDataRate(snapshot.uploadRateBytesPerSecond)} upload",
                modifier = Modifier.weight(1f),
                accent = colors.primary,
            )
            val uptime = snapshot?.proxyStartedAtMillis?.let { formatElapsed(currentTimeMillis - it) }
            FireVpnMetricCard(
                title = "Uptime",
                value = if (connected) uptime ?: "Starting" else "—",
                details = if (connected) "Current session" else "Not connected",
                modifier = Modifier.weight(1f),
                accent = colors.secondary,
            )
        }

        FireVpnPanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Account management", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        when {
                            snapshot == null -> "Account status appears after service setup."
                            snapshot.accountCount == 0 -> "No account yet. Add one here in AXNG to get started."
                            snapshot.needsAccountAttention -> "Sign in or activate an account before connecting."
                            else -> "Your account is ready to use."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    snapshot?.accountCount?.toString() ?: "—",
                    color = colors.secondary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
            Button(
                onClick = if (snapshot == null || snapshot.accountCount == 0) onAddAccount else onAccounts,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (snapshot == null) "Set up account" else if (snapshot.accountCount == 0) "Add account" else "Manage accounts")
            }
        }

        FireVpnPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Connection test", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        test?.let { if (it.ok) "Last result · Passed" else "Last result · Needs attention" }
                            ?: "Check tunnel, TLS, and response timing",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    test?.takeIf { it.ok }?.totalMs?.let { "$it ms" } ?: "—",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.tertiary,
                )
            }
            if (test == null) {
                Text(
                    "Connect first, then run a test to see current timing details.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FireVpnStageChip("Tunnel", test.tunnelMs, colors.primary, Modifier.weight(1f))
                    FireVpnStageChip("TLS", test.tlsMs, colors.tertiary, Modifier.weight(1f))
                    FireVpnStageChip("Response", test.responseMs, colors.secondary, Modifier.weight(1f))
                }
                if (test.httpStatus > 0) {
                    Text("HTTP ${test.httpStatus}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }

        FireVpnPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Proxy", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                FireVpnStatusBadge(state = state, isLoading = isLoading)
            }
            FireVpnDetailRow("Server", snapshot?.let(::currentLocationLabel) ?: "Not selected")
            FireVpnDetailRow("Transport", snapshot?.proxyTransport?.ifBlank { "Not available" } ?: "Not available")
            FireVpnDetailRow(
                "Account time",
                snapshot?.passSecondsUntilRenewal?.takeIf { it > 0 }?.let(::formatDurationSeconds) ?: "Not available",
            )
            OutlinedButton(onClick = onServers, modifier = Modifier.fillMaxWidth()) {
                Text("Servers")
            }
        }

        FireVpnPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent activity", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                TextButton(onClick = onActivity) { Text("View all") }
            }
            if (recentActivity.isEmpty()) {
                Text("Connection and account actions will appear here.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                recentActivity.take(3).forEach { entry ->
                    Text(entry, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun FireVpnHeroCard(
    state: String,
    isLoading: Boolean,
    accountCount: Int?,
    currentLocation: String,
    onAccounts: () -> Unit,
    onAddAccount: () -> Unit,
    onTestConnection: () -> Unit,
    onRestartProxy: () -> Unit,
    isTestingConnection: Boolean,
    isRestartingProxy: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val connected = state == FireVpnVpnService.STATE_CONNECTED
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(colors.primary.copy(alpha = 0.28f), colors.surface, colors.secondary.copy(alpha = 0.18f)),
                ),
            )
            .border(1.dp, colors.primary.copy(alpha = 0.35f), shape),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(150.dp)
                .background(colors.secondary.copy(alpha = 0.12f), CircleShape),
        )
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (connected) "PROTECTED CONNECTION" else "FIREVPN CONNECTION",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.secondary,
                    modifier = Modifier.weight(1f),
                )
                FireVpnStatusBadge(state = state, isLoading = isLoading)
            }
            Text(
                when {
                    connected -> "Connected"
                    state == FireVpnVpnService.STATE_CONNECTING || state == FireVpnVpnService.STATE_STARTING -> "Connecting…"
                    accountCount == null -> "Set up your account"
                    accountCount == 0 -> "Add an account to get started"
                    state == FireVpnVpnService.STATE_ERROR -> "Connection needs attention"
                    else -> "Ready when you are"
                },
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(currentLocation, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (!connected && accountCount == null) {
                Text(
                    "Start by adding and verifying an account here in the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Button(
                    onClick = onAddAccount,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                ) { Text("Set up account") }
            } else if (!connected && accountCount == 0) {
                Text(
                    "Add and verify an account in this app, then return here to connect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Button(
                    onClick = onAddAccount,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                ) { Text("Add account") }
            } else if (!connected) {
                OutlinedButton(onClick = onAccounts, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                    Text("Check account")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTestConnection,
                        enabled = !isTestingConnection && !isRestartingProxy,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                    ) { Text(if (isTestingConnection) "Testing…" else "Test connection") }
                    OutlinedButton(
                        onClick = onRestartProxy,
                        enabled = !isRestartingProxy && !isTestingConnection,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (isRestartingProxy) "Restarting…" else "Restart") }
                }
            }
        }
    }
}

@Composable
private fun FireVpnMetricCard(
    title: String,
    value: String,
    details: String,
    modifier: Modifier = Modifier,
    accent: Color,
) {
    val shape = RoundedCornerShape(22.dp)
    Card(
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.23f), shape),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FireVpnStatusBadge(state: String, isLoading: Boolean) {
    val colors = MaterialTheme.colorScheme
    val active = state == FireVpnVpnService.STATE_CONNECTED
    val pending = state == FireVpnVpnService.STATE_CONNECTING || state == FireVpnVpnService.STATE_STARTING
    val accent = if (active) colors.secondary else if (pending) colors.tertiary else colors.onSurfaceVariant
    Surface(color = accent.copy(alpha = 0.14f), shape = CircleShape) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(7.dp).background(accent, CircleShape))
            Text(connectionStatusText(state, isLoading), style = MaterialTheme.typography.labelSmall, color = accent)
        }
    }
}

@Composable
private fun FireVpnStageChip(title: String, millis: Long, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.1f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text("${millis} ms", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = accent, maxLines = 1)
        }
    }
}

@Composable
private fun FireVpnDetailRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FireVpnActivitySection(recentActivity: List<String>, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubsectionHeader(title = "Recent activity", onBack = onBack)
        FireVpnPanel {
            if (recentActivity.isEmpty()) {
                Text("There is no recent activity yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                recentActivity.forEachIndexed { index, event ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(8.dp).background(if (index == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary, CircleShape))
                        Text(event, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun formatDataRate(bytesPerSecond: Long): String = when {
    bytesPerSecond >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB/s", bytesPerSecond / 1_000_000.0)
    bytesPerSecond >= 1_000 -> String.format(Locale.getDefault(), "%.0f KB/s", bytesPerSecond / 1_000.0)
    else -> "$bytesPerSecond B/s"
}

private fun formatDataSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

private fun formatElapsed(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0) / 1_000)
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}

private fun formatDurationSeconds(seconds: Long): String {
    val hours = seconds / 3_600
    val minutes = (seconds % 3_600) / 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m"
        else -> "${seconds}s"
    }
}

@Composable
private fun FireVpnAccountsSection(
    snapshot: FireVpnDashboardSnapshot?,
    isLoading: Boolean,
    address: String,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onActivate: (String) -> Unit,
    onEnable: (String, Boolean) -> Unit,
    onRefresh: (String) -> Unit,
    onRemove: (String, String) -> Unit,
    onMove: (String, Int) -> Unit,
    onBackupImported: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubsectionHeader(title = "Accounts", onBack = onBack)
        if (snapshot == null || snapshot.accounts.isEmpty()) {
            FireVpnPanel {
                Text("No account has been added yet.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Add an account here. Sign-in and verification stay inside this app; you will not be sent to an external browser.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onAdd, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                    Text("Add account")
                }
            }
        } else {
            snapshot.accounts.forEachIndexed { index, account ->
                FireVpnAccountCard(
                    index = index,
                    account = account,
                    isLoading = isLoading,
                    canMoveUp = index > 0,
                    canMoveDown = index < snapshot.accounts.lastIndex,
                    onActivate = { onActivate(account.id) },
                    onEnable = { enabled -> onEnable(account.id, enabled) },
                    onRefresh = { onRefresh(account.id) },
                    onRemove = { onRemove(account.id, "Account ${index + 1}") },
                    onMoveUp = { onMove(account.id, -1) },
                    onMoveDown = { onMove(account.id, 1) },
                )
            }
            OutlinedButton(onClick = onAdd, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                Text("Add another account")
            }
        }
        FireVpnBackupControls(address, onBackupImported)
    }
}

@Composable
private fun FireVpnAccountCard(
    index: Int,
    account: FireVpnAccount,
    isLoading: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onActivate: () -> Unit,
    onEnable: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    FireVpnPanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Account ${index + 1}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                if (account.email.isNotBlank()) {
                    Text(account.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(accountStatusLabel(account), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (account.active) Text("Active", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
        }
        if (account.quotaUnlimited) {
            FireVpnDetailRow("Data allowance", "Unlimited")
        } else if (account.quotaLimitBytes > 0L) {
            FireVpnDetailRow(
                "Data remaining",
                "${formatDataSize(account.quotaRemainingBytes)} / ${formatDataSize(account.quotaLimitBytes)}",
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Enabled", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = account.enabled, onCheckedChange = onEnable, enabled = !isLoading)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onActivate, enabled = !account.active && account.enabled && !isLoading, modifier = Modifier.weight(1f)) {
                Text(if (account.active) "Selected" else "Make active")
            }
            OutlinedButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.weight(1f)) { Text("Refresh") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = onMoveUp, enabled = canMoveUp && !isLoading) { Text("Move up") }
            TextButton(onClick = onMoveDown, enabled = canMoveDown && !isLoading) { Text("Move down") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRemove, enabled = !isLoading) { Text("Remove") }
        }
    }
}

@Composable
private fun FireVpnServersSection(
    modifier: Modifier = Modifier,
    snapshot: FireVpnDashboardSnapshot?,
    isLoading: Boolean,
    isTestingLocations: Boolean,
    pendingLocationCodes: Set<String>,
    pingCompleted: Int,
    pingTotal: Int,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onTestDelays: () -> Unit,
) {
    val rankedLocations = snapshot?.locations?.let(::sortFireVpnLocationsByLatency).orEmpty()
    val selectionMode = snapshot?.let { fireVpnSelectionMode(it.selectedCountry) }
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SubsectionHeader(title = "Servers", onBack = onBack)
        FireVpnPanel {
            Text("Current selection", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(
                snapshot?.let(::currentLocationLabel) ?: "Loading server preferences…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Choose a recommended location, the lowest measured delay, or a server from the full list.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onTestDelays,
                    enabled = snapshot != null && !isLoading && !isTestingLocations,
                    modifier = Modifier.weight(1f),
                ) { Text(if (isTestingLocations) "Testing live…" else "Test all servers") }
                if (isTestingLocations) {
                    Text(
                        if (pingTotal > 0) "$pingCompleted / $pingTotal tested" else "Starting…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            if (isTestingLocations) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (snapshot == null) {
            FireVpnPanel {
                Text("The server list is not available yet.")
                OutlinedButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isLoading) "Loading…" else "Refresh server list")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "automatic-server-selection") {
                    ServerSelectionCard(
                        selectedMode = selectionMode ?: FireVpnSelectionMode.RECOMMENDED,
                        isApplying = isLoading,
                        onSelect = onSelect,
                    )
                }
                item(key = "server-list-heading") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("All servers", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            if (isTestingLocations) "Results move into fastest-first order as each server replies."
                            else "Test all servers to rank them by measured delay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (rankedLocations.isEmpty()) {
                    item(key = "no-server-locations") {
                        Text("No server locations are available right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(
                        items = rankedLocations,
                        key = { location -> "location-${location.code.uppercase(Locale.ROOT)}" },
                    ) { location ->
                        FireVpnServerLocationRow(
                            modifier = Modifier.animateItem(),
                            location = location,
                            selected = selectionMode == FireVpnSelectionMode.MANUAL &&
                                snapshot.selectedCountry.equals(location.code, ignoreCase = true),
                            enabled = !isLoading,
                            isPending = isTestingLocations && location.code.uppercase(Locale.ROOT) in pendingLocationCodes,
                            onClick = { onSelect(location.code) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSelectionCard(
    selectedMode: FireVpnSelectionMode,
    isApplying: Boolean,
    onSelect: (String) -> Unit,
) {
    FireVpnPanel {
        Text("Automatic", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        FireVpnSelectionRow(
            title = "Recommended",
            subtitle = "Use the provider's recommended server",
            selected = selectedMode == FireVpnSelectionMode.RECOMMENDED,
            enabled = !isApplying,
            onClick = { onSelect("") },
        )
        FireVpnSelectionRow(
            title = "Fastest",
            subtitle = "Automatically choose the lowest measured delay",
            selected = selectedMode == FireVpnSelectionMode.FASTEST,
            enabled = !isApplying,
            onClick = { onSelect("fastest") },
        )
    }
}

@Composable
private fun FireVpnServerLocationRow(
    location: FireVpnLocation,
    selected: Boolean,
    enabled: Boolean,
    isPending: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val flag = fireVpnCountryFlag(location.code)
    val latencyText = when {
        location.pingMs > 0 -> "${location.pingMs} ms"
        location.pingError.isNotBlank() -> "Unavailable"
        else -> "—"
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RadioButton(selected = selected, onClick = onClick, enabled = enabled)
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape).background(colors.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = flag.ifBlank { location.code.take(2).uppercase(Locale.ROOT) },
                    style = if (flag.isNotBlank()) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
                    color = colors.onSecondaryContainer,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (location.city.isBlank()) location.name else "${location.name} · ${location.city}",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    location.code.uppercase(Locale.ROOT) + if (location.recommended) " · Recommended" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (isPending) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        latencyText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (location.pingMs > 0) colors.secondary else colors.onSurfaceVariant,
                    )
                }
                if (isPending) Text("Testing", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FireVpnSelectionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SubsectionHeader(title: String, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = onBack,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceVariant, contentColor = colors.primary),
        ) { Text("‹ Back") }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Text("FireVPN · AXNG", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun FireVpnPanel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val colors = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
        shape = shape,
        modifier = Modifier.fillMaxWidth().border(1.dp, colors.outlineVariant, shape),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}

private fun connectionStatusText(state: String, isLoading: Boolean): String = when (state) {
    FireVpnVpnService.STATE_CONNECTED -> "Connected"
    FireVpnVpnService.STATE_CONNECTING -> "Connecting…"
    FireVpnVpnService.STATE_STARTING -> "Preparing connection…"
    FireVpnVpnService.STATE_STOPPING -> "Disconnecting…"
    FireVpnVpnService.STATE_ERROR -> "Needs attention"
    FireVpnVpnService.STATE_READY -> if (isLoading) "Checking account and server…" else "Ready to connect"
    else -> "Not connected"
}

private fun accountStatusLabel(account: FireVpnAccount): String = when {
    !account.enabled -> "Disabled"
    account.status == "reauth_required" || account.reasonCode == "not_entitled" -> "Sign-in required"
    account.status == "ready" -> "Ready"
    account.status.isBlank() -> "Status not available"
    else -> account.status.replace('_', ' ').replaceFirstChar(Char::uppercase)
}

private fun currentLocationLabel(snapshot: FireVpnDashboardSnapshot): String = when (
    fireVpnSelectionMode(snapshot.selectedCountry)
) {
    FireVpnSelectionMode.RECOMMENDED -> "Automatic · recommended"
    FireVpnSelectionMode.FASTEST -> "Automatic · fastest"
    FireVpnSelectionMode.MANUAL -> snapshot.locations
        .firstOrNull { it.code.equals(snapshot.selectedCountry, ignoreCase = true) }
        ?.let { if (it.city.isBlank()) it.name else "${it.name} · ${it.city}" }
        ?: snapshot.selectedLocationName.ifBlank { snapshot.selectedCountry }
}
