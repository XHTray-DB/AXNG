package com.v2ray.ang.ui.mobile.main.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.v2ray.ang.firevpn.FireVpnDashboardApi
import com.v2ray.ang.firevpn.FireVpnDashboardSnapshot
import com.v2ray.ang.firevpn.FireVpnLocation
import com.v2ray.ang.firevpn.FireVpnSelectionMode
import com.v2ray.ang.firevpn.fireVpnSelectionMode
import com.v2ray.ang.firevpn.FireVpnVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FireVpnPendingAction { ACCOUNTS, SETTINGS }

@Composable
fun FireVpnTab(
    isXrayRunning: Boolean,
    onPrepare: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var state by remember(context) {
        mutableStateOf(FireVpnVpnService.readPersistedState(context))
    }
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf<FireVpnDashboardSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isApplyingLocation by remember { mutableStateOf(false) }
    var showServerSettings by remember { mutableStateOf(false) }
    var showSwitchConfirmation by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<FireVpnPendingAction?>(null) }

    suspend fun refreshSnapshot() {
        if (address.isBlank()) return
        isLoading = true
        error = ""
        try {
            snapshot = withContext(Dispatchers.IO) {
                FireVpnDashboardApi(context, address).loadSnapshot()
            }
        } catch (exception: Exception) {
            error = exception.message ?: "FireVPN status could not be loaded"
        } finally {
            isLoading = false
        }
    }

    suspend fun performPendingAction() {
        val action = pendingAction ?: return
        if (address.isBlank()) return
        pendingAction = null
        when (action) {
            FireVpnPendingAction.ACCOUNTS -> {
                isLoading = true
                error = ""
                try {
                    val link = withContext(Dispatchers.IO) {
                        FireVpnDashboardApi(context, address).createAccountsUrl()
                    }
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (exception: Exception) {
                    error = exception.message ?: "The account page could not be opened"
                } finally {
                    isLoading = false
                }
            }
            FireVpnPendingAction.SETTINGS -> {
                showServerSettings = true
                refreshSnapshot()
            }
        }
    }

    fun requestDashboard(action: FireVpnPendingAction) {
        pendingAction = action
        if (address.isNotBlank()) {
            scope.launch { performPendingAction() }
        } else if (isXrayRunning) {
            showSwitchConfirmation = true
        } else {
            onPrepare()
        }
    }

    fun applyLocation(country: String) {
        if (isApplyingLocation || address.isBlank()) return
        isApplyingLocation = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, address).setLocation(country)
                }
                refreshSnapshot()
            } catch (exception: Exception) {
                error = exception.message ?: "The FireVPN location could not be changed"
            } finally {
                isApplyingLocation = false
            }
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != FireVpnVpnService.ACTION_STATE) return
                val nextState = intent.getStringExtra(FireVpnVpnService.EXTRA_STATE) ?: state
                state = nextState
                if (nextState == FireVpnVpnService.STATE_STOPPED || nextState == FireVpnVpnService.STATE_STARTING) {
                    address = ""
                    snapshot = null
                } else {
                    address = intent.getStringExtra(FireVpnVpnService.EXTRA_ADDRESS) ?: address
                }
                error = intent.getStringExtra(FireVpnVpnService.EXTRA_ERROR).orEmpty()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(FireVpnVpnService.ACTION_STATE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(address) {
        if (address.isNotBlank()) {
            refreshSnapshot()
            performPendingAction()
        }
    }

    DisposableEffect(lifecycleOwner, address) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && address.isNotBlank()) {
                scope.launch { refreshSnapshot() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomInset + 8.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showServerSettings) {
            TextButton(onClick = { showServerSettings = false }) { Text("Back to FireVPN") }
            Text("FireVPN settings", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Choose how FireVPN selects a location. Manual mode lets you pick from the available locations.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            snapshot?.let { current ->
                ServerSelectionCard(
                    snapshot = current,
                    isApplying = isApplyingLocation,
                    onSelect = ::applyLocation,
                )
            } ?: Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Server list is not ready yet.")
                    OutlinedButton(onClick = { scope.launch { refreshSnapshot() } }, enabled = !isLoading) {
                        Text(if (isLoading) "Loading…" else "Refresh server list")
                    }
                }
            }
            if (isLoading || isApplyingLocation) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("FireVPN", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "A separate VPN connection in AXNG",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Connection", style = MaterialTheme.typography.titleMedium)
                    Text(
                        connectionStatusText(state, isLoading),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    when {
                        state == FireVpnVpnService.STATE_CONNECTED -> {
                            OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                                Text("Disconnect FireVPN")
                            }
                        }
                        state == FireVpnVpnService.STATE_STARTING ||
                            state == FireVpnVpnService.STATE_CONNECTING ||
                            state == FireVpnVpnService.STATE_STOPPING -> {
                            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                                Text(connectionActionText(state))
                            }
                        }
                        snapshot != null && !snapshot!!.needsAccountAttention -> {
                            Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) {
                                Text("Connect FireVPN")
                            }
                        }
                        else -> {
                            Button(
                                onClick = { requestDashboard(FireVpnPendingAction.ACCOUNTS) },
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (snapshot?.accountCount == 0) "Add account" else "Connect account")
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Account", style = MaterialTheme.typography.titleMedium)
                    Text(accountStatusText(snapshot))
                    if (snapshot == null || snapshot!!.needsAccountAttention) {
                        Text(
                            "Tap Add account to open the account page in your browser. Finish sign-in there, return to AXNG, then connect FireVPN.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { requestDashboard(FireVpnPendingAction.ACCOUNTS) },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Add / manage account")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Server", style = MaterialTheme.typography.titleMedium)
                    Text(
                        snapshot?.let(::currentLocationLabel) ?: "Prepare FireVPN to load the server list",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = { requestDashboard(FireVpnPendingAction.SETTINGS) },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Server & settings")
                    }
                }
            }
        }

        if (error.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        if (isLoading && !showServerSettings) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator()
            }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (showSwitchConfirmation) {
        AlertDialog(
            onDismissRequest = {
                showSwitchConfirmation = false
                pendingAction = null
            },
            title = { Text("Switch to FireVPN?") },
            text = {
                Text("Only one VPN can run at a time. Continuing will stop the current AXNG connection before FireVPN is prepared.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showSwitchConfirmation = false
                    onPrepare()
                }) { Text("Switch and continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSwitchConfirmation = false
                    pendingAction = null
                }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ServerSelectionCard(
    snapshot: FireVpnDashboardSnapshot,
    isApplying: Boolean,
    onSelect: (String) -> Unit,
) {
    val mode = fireVpnSelectionMode(snapshot.selectedCountry)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Automatic", style = MaterialTheme.typography.titleMedium)
            FireVpnSelectionRow(
                title = "Recommended location",
                subtitle = "Let FireVPN use its recommended location",
                selected = mode == FireVpnSelectionMode.RECOMMENDED,
                enabled = !isApplying,
                onClick = { onSelect("") },
            )
            FireVpnSelectionRow(
                title = "Fastest location",
                subtitle = "Automatically use the location with the best measured delay",
                selected = mode == FireVpnSelectionMode.FASTEST,
                enabled = !isApplying,
                onClick = { onSelect("fastest") },
            )
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Manual location", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose a location to keep as your selection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val manualLocations = snapshot.locations.filterNot(FireVpnLocation::recommended)
            if (manualLocations.isEmpty()) {
                Text("No manual locations are available yet.", modifier = Modifier.padding(top = 8.dp))
            } else {
                manualLocations.forEach { location ->
                    val detail = buildString {
                        if (location.city.isNotBlank()) append(location.city)
                        if (location.pingMs > 0) {
                            if (isNotEmpty()) append(" · ")
                            append(location.pingMs).append(" ms")
                        } else if (location.pingError.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("Delay unavailable")
                        } else {
                            if (isNotEmpty()) append(" · ")
                            append("Delay not measured")
                        }
                    }
                    FireVpnSelectionRow(
                        title = location.name,
                        subtitle = detail,
                        selected = mode == FireVpnSelectionMode.MANUAL &&
                            snapshot.selectedCountry.equals(location.code, ignoreCase = true),
                        enabled = !isApplying,
                        onClick = { onSelect(location.code) },
                    )
                }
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun connectionStatusText(state: String, isLoading: Boolean): String = when (state) {
    FireVpnVpnService.STATE_CONNECTED -> "Connected"
    FireVpnVpnService.STATE_CONNECTING -> "Connecting…"
    FireVpnVpnService.STATE_STARTING -> "Preparing FireVPN…"
    FireVpnVpnService.STATE_STOPPING -> "Disconnecting…"
    FireVpnVpnService.STATE_ERROR -> "FireVPN needs attention"
    FireVpnVpnService.STATE_READY -> if (isLoading) "Checking account and server settings…" else "Ready to connect"
    else -> "Not connected"
}

private fun connectionActionText(state: String): String = when (state) {
    FireVpnVpnService.STATE_STARTING -> "Preparing…"
    FireVpnVpnService.STATE_CONNECTING -> "Connecting…"
    else -> "Disconnecting…"
}

private fun accountStatusText(snapshot: FireVpnDashboardSnapshot?): String = when {
    snapshot == null -> "Account status has not been checked yet."
    snapshot.accountCount == 0 -> "No account is connected."
    snapshot.needsAccountAttention -> "An account needs sign-in or activation."
    else -> "${snapshot.accountCount} account${if (snapshot.accountCount == 1) "" else "s"} available."
}

private fun currentLocationLabel(snapshot: FireVpnDashboardSnapshot): String = when (
    fireVpnSelectionMode(snapshot.selectedCountry)
) {
    FireVpnSelectionMode.RECOMMENDED -> "Automatic · recommended location"
    FireVpnSelectionMode.FASTEST -> "Automatic · fastest location"
    FireVpnSelectionMode.MANUAL -> snapshot.locations
        .firstOrNull { it.code.equals(snapshot.selectedCountry, ignoreCase = true) }
        ?.let { if (it.city.isBlank()) it.name else "${it.name} · ${it.city}" }
        ?: snapshot.selectedLocationName.ifBlank { snapshot.selectedCountry }
}
