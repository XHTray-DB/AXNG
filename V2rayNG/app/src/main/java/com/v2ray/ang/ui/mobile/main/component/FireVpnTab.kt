package com.v2ray.ang.ui.mobile.main.component

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.v2ray.ang.firevpn.FireVpnAccountAllowanceState
import com.v2ray.ang.firevpn.FireVpnAccount
import com.v2ray.ang.firevpn.FireVpnAccountListState
import com.v2ray.ang.firevpn.FireVpnBrowserSignIn
import com.v2ray.ang.firevpn.FireVpnConnectionTest
import com.v2ray.ang.firevpn.FireVpnDashboardApi
import com.v2ray.ang.firevpn.FireVpnDashboardSnapshot
import com.v2ray.ang.firevpn.FireVpnDirectSignIn
import com.v2ray.ang.firevpn.FireVpnSignInMethod
import com.v2ray.ang.firevpn.FireVpnHomeLocationDisplay
import com.v2ray.ang.firevpn.FireVpnLocation
import com.v2ray.ang.firevpn.FireVpnPingEvent
import com.v2ray.ang.firevpn.FireVpnSelectionMode
import com.v2ray.ang.firevpn.fireVpnAccountAllowanceState
import com.v2ray.ang.firevpn.fireVpnAccountWasAddedAtEnd
import com.v2ray.ang.firevpn.fireVpnSelectionMode
import com.v2ray.ang.firevpn.fireVpnCountryFlag
import com.v2ray.ang.firevpn.fireVpnAccountListState
import com.v2ray.ang.firevpn.fireVpnDashboardShouldLoadSnapshot
import com.v2ray.ang.firevpn.fireVpnHomeLocationDisplay
import com.v2ray.ang.firevpn.fireVpnSignInMethodFromPreference
import com.v2ray.ang.firevpn.fireVpnShouldFallbackToPasswordEntry
import com.v2ray.ang.firevpn.sortFireVpnLocationsByLatency
import com.v2ray.ang.firevpn.FireVpnVpnService
import com.v2ray.ang.ui.mobile.AboutActivity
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
    sessionGeneration: Int,
    isXrayRunning: Boolean,
    onPrepare: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    bottomInset: Dp,
    connectRequest: Boolean = false,
    onConnectRequestConsumed: () -> Unit = {},
    openServerSelectionRequest: Boolean = false,
    onServerSelectionRequestConsumed: () -> Unit = {},
    onReturnHome: () -> Unit = {},
    onBringIntoView: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val signInPreferences = remember(context) {
        context.getSharedPreferences("firevpn_account_signin", android.content.Context.MODE_PRIVATE)
    }
    var chosenSignInMethod by remember(context) {
        mutableStateOf(fireVpnSignInMethodFromPreference(signInPreferences.getString("method", null)))
    }
    var signInMethodForFlow by remember { mutableStateOf(FireVpnSignInMethod.DIRECT) }
    var signInEmail by remember { mutableStateOf("") }
    var startedSignIn by remember { mutableStateOf<com.v2ray.ang.firevpn.FireVpnSignInState?>(null) }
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
    var accountIdsBeforeSignIn by remember { mutableStateOf<Set<String>?>(null) }
    var accountReadyNotice by remember { mutableStateOf<Pair<String, String>?>(null) }
    var signInCompletionChecking by remember { mutableStateOf(false) }
    var autoLatencyTestStarted by remember { mutableStateOf(false) }
    var homeLatencyError by remember { mutableStateOf("") }
    val recentActivity = remember { mutableStateListOf<String>() }
    var lastRecordedState by remember { mutableStateOf(state) }
    val latestSessionGeneration by rememberUpdatedState(sessionGeneration)
    val latestAddress by rememberUpdatedState(address)
    val latestState by rememberUpdatedState(state)

    fun recordActivity(label: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        recentActivity.add(0, "$time · $label")
        while (recentActivity.size > 5) recentActivity.removeAt(recentActivity.lastIndex)
    }

    suspend fun refreshSnapshot(): FireVpnDashboardSnapshot? {
        if (!fireVpnDashboardShouldLoadSnapshot(address, state)) return null
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isLoading = true
        error = ""
        try {
            val loaded = withContext(Dispatchers.IO) { FireVpnDashboardApi(context, requestedAddress).loadSnapshot() }
            if (fireVpnSessionResultIsCurrent(
                    requestedAddress,
                    requestedGeneration,
                    latestAddress,
                    latestSessionGeneration,
                ) &&
                fireVpnDashboardShouldLoadSnapshot(requestedAddress, latestState)
            ) {
                val previousTest = snapshot?.lastConnectionTest
                val receivedTest = loaded.lastConnectionTest
                val restoredTest = if (
                    previousTest != null &&
                    (receivedTest == null ||
                        (previousTest.atMillis ?: Long.MIN_VALUE) > (receivedTest.atMillis ?: Long.MIN_VALUE))
                ) previousTest else receivedTest
                val confirmedSnapshot = loaded.copy(lastConnectionTest = restoredTest)
                snapshot = confirmedSnapshot
                return confirmedSnapshot
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            if (fireVpnSessionResultIsCurrent(
                    requestedAddress,
                    requestedGeneration,
                    latestAddress,
                    latestSessionGeneration,
                )
            ) {
                error = exception.message ?: "Account and server information could not be loaded"
            }
        } finally {
            if (fireVpnSessionResultIsCurrent(
                    requestedAddress,
                    requestedGeneration,
                    latestAddress,
                    latestSessionGeneration,
                )
            ) {
                isLoading = false
            }
        }
        return null
    }

    fun updateSignInMethod(method: FireVpnSignInMethod) {
        chosenSignInMethod = method
        signInPreferences.edit()
            .putString("method", if (method == FireVpnSignInMethod.BROWSER) "browser" else "direct")
            .apply()
    }

    fun openFireVpnAccountSignup() {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://accounts.firefox.com/")))
            error = ""
        } catch (_: Exception) {
            error = "No browser could open the account creation page."
        }
    }

    fun beginAccountSignIn(email: String = "", reauthenticationAccountId: String? = null) {
        val requestedAddress = address
        if (requestedAddress.isBlank()) return
        val requestedGeneration = sessionGeneration
        scope.launch {
            val isCurrentSession = {
                fireVpnSessionResultIsCurrent(
                    requestedAddress,
                    requestedGeneration,
                    latestAddress,
                    latestSessionGeneration,
                )
            }
            val before = refreshSnapshot()
            if (!isCurrentSession()) return@launch
            if (before == null) {
                accountIdsBeforeSignIn = null
                error = "Saved account status could not be verified. Retry before adding an account."
                screen = FireVpnScreen.ACCOUNTS
                return@launch
            }
            accountIdsBeforeSignIn = before.accounts.map { it.id }.toSet()
            accountReadyNotice = null
            signInCompletionChecking = false
            error = ""
            signInEmail = email
            startedSignIn = null
            signInMethodForFlow = chosenSignInMethod
            if (reauthenticationAccountId.isNullOrBlank()) {
                screen = FireVpnScreen.SIGN_IN
                return@launch
            }
            accountActionInProgress = true
            try {
                val started = withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, requestedAddress).startAccountReauthentication(reauthenticationAccountId)
                }
                if (!isCurrentSession()) return@launch
                startedSignIn = started
                signInEmail = started.email.ifBlank { email }
                signInMethodForFlow = FireVpnSignInMethod.DIRECT
                screen = FireVpnScreen.SIGN_IN
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (!isCurrentSession()) return@launch
                if (fireVpnShouldFallbackToPasswordEntry(exception)) {
                    signInMethodForFlow = chosenSignInMethod
                    screen = FireVpnScreen.SIGN_IN
                } else {
                    error = exception.message ?: "This account could not be signed in again"
                    accountIdsBeforeSignIn = null
                }
            } finally {
                if (isCurrentSession()) accountActionInProgress = false
            }
        }
    }

    fun verifySignedInAccount(accountId: String) {
        val requestedAddress = address
        if (requestedAddress.isBlank()) return
        val requestedGeneration = sessionGeneration
        scope.launch {
            val isCurrentSession = {
                fireVpnSessionResultIsCurrent(
                    requestedAddress,
                    requestedGeneration,
                    latestAddress,
                    latestSessionGeneration,
                )
            }
            screen = FireVpnScreen.ACCOUNTS
            signInCompletionChecking = true
            val previousIds = accountIdsBeforeSignIn
            val refreshed = refreshSnapshot()
            if (!isCurrentSession()) return@launch
            accountIdsBeforeSignIn = null
            signInCompletionChecking = false
            if (refreshed == null) {
                error = "Sign-in completed, but the saved account list could not be verified. Refresh Accounts to check its status."
                return@launch
            }
            val readyAccount = refreshed.accounts.firstOrNull { it.id == accountId }
            if (readyAccount == null) {
                error = "Sign-in completed, but the service did not confirm the account in the refreshed list."
                return@launch
            }
            error = ""
            recordActivity("Account sign-in verified")
            val orderedIds = refreshed.accounts.map { it.id }
            val addedAtEnd = previousIds?.let { fireVpnAccountWasAddedAtEnd(accountId, it, orderedIds) } == true
            accountReadyNotice = if (readyAccount.status == "ready") {
                "Account ready" to if (addedAtEnd) {
                    "It joined the end of the account order."
                } else {
                    "The service confirmed this account in position ${orderedIds.indexOf(accountId) + 1} of the account order."
                }
            } else {
                "Sign-in complete" to "The service saved the account, but its current status is not ready. Review its status under Accounts."
            }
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
        if (openSignIn) {
            accountReadyNotice = null
            signInCompletionChecking = false
        }
        if (address.isNotBlank()) {
            screen = when (section) {
                FireVpnPendingSection.ACCOUNTS -> FireVpnScreen.ACCOUNTS
                FireVpnPendingSection.SERVERS -> FireVpnScreen.SERVERS
                FireVpnPendingSection.SETTINGS -> FireVpnScreen.SETTINGS
                FireVpnPendingSection.LOGS -> FireVpnScreen.LOGS
                FireVpnPendingSection.USAGE -> FireVpnScreen.USAGE
            }
            if (openSignIn) {
                pendingSignIn = false
                beginAccountSignIn()
            }
            if (section == FireVpnPendingSection.ACCOUNTS && !openSignIn) {
                scope.launch { refreshSnapshot() }
            }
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

    LaunchedEffect(sessionGeneration, address) {
        snapshot = null
        isLoading = false
        accountActionInProgress = false
        signInCompletionChecking = false
        accountIdsBeforeSignIn = null
        accountReadyNotice = null
        connectAfterAccount = false
        pendingSignIn = false
        startedSignIn = null
        isRestartingProxy = false
        isApplyingLocation = false
        isApplyingSettings = false
        isTestingConnection = false
        isTestingLocations = false
        pendingLocationCodes = emptySet()
        pingCompleted = 0
        pingTotal = 0
        homeLatencyError = ""
        autoLatencyTestStarted = false
        error = ""
    }

    LaunchedEffect(state, address, sessionGeneration) {
        if (state == FireVpnVpnService.STATE_STOPPED || state == FireVpnVpnService.STATE_STARTING) {
            snapshot = null
            error = ""
            isTestingLocations = false
            pendingLocationCodes = emptySet()
        }
    }

    LaunchedEffect(openServerSelectionRequest) {
        if (openServerSelectionRequest) {
            prepareFor(FireVpnPendingSection.SERVERS)
            onServerSelectionRequestConsumed()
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

    LaunchedEffect(address, state, sessionGeneration) {
        if (fireVpnDashboardShouldLoadSnapshot(address, state)) {
            prepareRequested = false
            refreshSnapshot()
        }
    }

    LaunchedEffect(address, state, sessionGeneration, isTestingLocations) {
        if (address.isNotBlank() && state == FireVpnVpnService.STATE_CONNECTED) {
            while (isActive) {
                delay(8_000)
                if (!isTestingLocations) refreshSnapshot()
            }
        }
    }

    LaunchedEffect(address, pendingSignIn) {
        if (address.isNotBlank() && pendingSignIn) {
            pendingSignIn = false
            beginAccountSignIn()
        }
    }

    LaunchedEffect(connectRequest, error) {
        if (connectRequest && error.isNotBlank()) onBringIntoView()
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
                onBringIntoView()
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
        if (snapshot!!.needsAccountAttention || snapshot!!.accountCount == 0) {
            connectAfterAccount = true
            screen = FireVpnScreen.ACCOUNTS
            onBringIntoView()
        } else {
            onConnect()
            screen = FireVpnScreen.HOME
        }
    }

    LaunchedEffect(snapshot, connectAfterAccount, accountReadyNotice, signInCompletionChecking, isLoading, screen) {
        if (!connectAfterAccount || accountReadyNotice != null || signInCompletionChecking || isLoading || screen == FireVpnScreen.SIGN_IN) {
            return@LaunchedEffect
        }
        val current = snapshot ?: return@LaunchedEffect
        if (current.accountCount > 0 && !current.needsAccountAttention) {
            connectAfterAccount = false
            onConnect()
            screen = FireVpnScreen.HOME
            onReturnHome()
        }
    }

    fun runAccountAction(action: (FireVpnDashboardApi) -> Unit) {
        if (address.isBlank() || accountActionInProgress) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        accountActionInProgress = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action(FireVpnDashboardApi(context, requestedAddress)) }
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    recordActivity("Account settings updated")
                    refreshSnapshot()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    error = exception.message ?: "The account change could not be saved"
                }
            } finally {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    accountActionInProgress = false
                }
            }
        }
    }

    fun applyLocation(country: String) {
        if (isApplyingLocation || address.isBlank()) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isApplyingLocation = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, requestedAddress).setLocation(country) }
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    recordActivity("Server selection updated")
                    refreshSnapshot()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    error = exception.message ?: "The selected server could not be changed"
                }
            } finally {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    isApplyingLocation = false
                }
            }
        }
    }

    fun runSettingsAction(changes: Map<List<String>, Any?>) {
        if (address.isBlank() || isApplyingSettings) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isApplyingSettings = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, requestedAddress).updateSettings(changes)
                }
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    recordActivity("Connection settings updated")
                    refreshSnapshot()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    error = exception.message ?: "The setting could not be saved"
                }
            } finally {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    isApplyingSettings = false
                }
            }
        }
    }

    fun resetSettings() {
        if (address.isBlank() || isApplyingSettings) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isApplyingSettings = true
        error = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, requestedAddress).resetSettings() }
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    recordActivity("Connection settings reset")
                    refreshSnapshot()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    error = exception.message ?: "Settings could not be reset"
                }
            } finally {
                if (fireVpnSessionResultIsCurrent(
                        requestedAddress,
                        requestedGeneration,
                        latestAddress,
                        latestSessionGeneration,
                    )
                ) {
                    isApplyingSettings = false
                }
            }
        }
    }

    fun refreshLocationDelays() {
        if (address.isBlank() || isTestingLocations) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isTestingLocations = true
        error = ""
        pingCompleted = 0
        pingTotal = 0
        pendingLocationCodes = snapshot?.locations.orEmpty().map { it.code.uppercase(Locale.ROOT) }.toSet()
        scope.launch {
            try {
                FireVpnDashboardApi(context, requestedAddress).refreshLocationDelays { event ->
                    withContext(Dispatchers.Main.immediate) {
                        if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress) {
                            applyPingEvent(event)
                        }
                    }
                }
                if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress) {
                    recordActivity("Server delays refreshed")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress) {
                    error = "Server latency test failed. Please try again."
                }
            } finally {
                if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress) {
                    isTestingLocations = false
                    pendingLocationCodes = emptySet()
                }
            }
        }
    }

    fun runConnectionTest() {
        if (address.isBlank() || state != FireVpnVpnService.STATE_CONNECTED || snapshot == null || isTestingConnection) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isTestingConnection = true
        homeLatencyError = ""
        error = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, requestedAddress).testConnection()
                }
                if (latestSessionGeneration != requestedGeneration || latestAddress != requestedAddress ||
                    latestState != FireVpnVpnService.STATE_CONNECTED
                ) return@launch
                snapshot = snapshot?.copy(lastConnectionTest = result)
                if (!result.ok) homeLatencyError = "The HTTPS test did not complete successfully."
                recordActivity(if (result.ok) "Connection test passed" else "Connection test did not pass")
                refreshSnapshot()
            } catch (exception: Exception) {
                if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress) {
                    homeLatencyError = exception.message ?: "The HTTPS latency test could not be completed."
                }
            } finally {
                if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress) {
                    isTestingConnection = false
                }
            }
        }
    }

    LaunchedEffect(state, address, sessionGeneration, snapshot) {
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        if (state != FireVpnVpnService.STATE_CONNECTED) {
            autoLatencyTestStarted = false
            return@LaunchedEffect
        }
        if (address.isBlank() || snapshot == null || autoLatencyTestStarted) return@LaunchedEffect
        delay(500)
        if (latestSessionGeneration == requestedGeneration && latestAddress == requestedAddress &&
            latestState == FireVpnVpnService.STATE_CONNECTED && requestedAddress.isNotBlank() && !autoLatencyTestStarted
        ) {
            autoLatencyTestStarted = true
            runConnectionTest()
        }
    }

    fun closeAccountReadyNotice() {
        accountReadyNotice = null
        val current = snapshot
        if (connectAfterAccount && current != null && current.accountCount > 0 && !current.needsAccountAttention) {
            connectAfterAccount = false
            onConnect()
            screen = FireVpnScreen.HOME
            onReturnHome()
        }
    }

    fun restartProxy() {
        if (address.isBlank() || state != FireVpnVpnService.STATE_CONNECTED || isRestartingProxy) return
        val requestedAddress = address
        val requestedGeneration = sessionGeneration
        isRestartingProxy = true
        error = ""
        scope.launch {
            val isCurrentSession = {
                fireVpnSessionResultIsCurrent(
                    requestedAddress,
                    requestedGeneration,
                    latestAddress,
                    latestSessionGeneration,
                )
            }
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, requestedAddress).restartProxy() }
                if (!isCurrentSession() || latestState != FireVpnVpnService.STATE_CONNECTED) return@launch
                recordActivity("Proxy restart requested")
                delay(700)
                if (!isCurrentSession()) return@launch
                refreshSnapshot()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (isCurrentSession()) error = exception.message ?: "The proxy could not be restarted"
            } finally {
                if (isCurrentSession()) isRestartingProxy = false
            }
        }
    }

    if (screen == FireVpnScreen.SIGN_IN && address.isNotBlank()) {
        val signInModifier = modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomInset + 8.dp)
        if (signInMethodForFlow == FireVpnSignInMethod.DIRECT) {
            FireVpnDirectSignIn(
                address = address,
                initialEmail = signInEmail,
                started = startedSignIn,
                onCancel = { screen = FireVpnScreen.ACCOUNTS },
                onComplete = ::verifySignedInAccount,
                onUseBrowser = { email ->
                    signInEmail = email
                    startedSignIn = null
                    signInMethodForFlow = FireVpnSignInMethod.BROWSER
                },
                modifier = signInModifier,
            )
        } else {
            FireVpnBrowserSignIn(
                address = address,
                email = signInEmail,
                onCancel = { screen = FireVpnScreen.ACCOUNTS },
                onComplete = ::verifySignedInAccount,
                modifier = signInModifier,
            )
        }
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
                    homeLatencyError = homeLatencyError,
                )
                FireVpnScreen.ACCOUNTS -> FireVpnAccountsSection(
                    snapshot = snapshot,
                    isLoading = isLoading || accountActionInProgress,
                    address = address,
                    signInMethod = chosenSignInMethod,
                    onSignInMethodChange = ::updateSignInMethod,
                    onBack = { screen = FireVpnScreen.HOME },
                    onRetry = {
                        if (address.isBlank()) {
                            prepareRequested = false
                            prepareFor(FireVpnPendingSection.ACCOUNTS)
                        } else {
                            scope.launch { refreshSnapshot() }
                        }
                    },
                    onAdd = { prepareFor(FireVpnPendingSection.ACCOUNTS, openSignIn = true) },
                    onCreateAccount = ::openFireVpnAccountSignup,
                    onReauthenticate = { id, email -> beginAccountSignIn(email, id) },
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
                FireVpnScreen.HELP -> FireVpnHelpSection(
                    onBack = { screen = FireVpnScreen.HOME },
                    onOpenLicenses = {
                        context.startActivity(
                            Intent(context, AboutActivity::class.java)
                                .putExtra(AboutActivity.EXTRA_OPEN_SOURCE_LICENSES, true),
                        )
                    },
                )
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

    accountReadyNotice?.let { (title, message) ->
        AlertDialog(
            onDismissRequest = ::closeAccountReadyNotice,
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = ::closeAccountReadyNotice) {
                    Text(if (connectAfterAccount) "Connect" else "Done")
                }
            },
        )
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
    homeLatencyError: String,
) {
    val colors = MaterialTheme.colorScheme
    val connected = state == FireVpnVpnService.STATE_CONNECTED && snapshot != null
    val exitAddresses = if (connected) preferredExitIp(snapshot?.exitIpv4, snapshot?.exitIpv6) else ""
    val exitCountryFlag = if (connected) fireVpnCountryFlag(snapshot?.exitCountryCode) else ""
    val exitCountryName = if (connected) {
        snapshot?.let { it.exitCountryName.ifBlank { it.exitCountryCode } }
            ?.ifBlank { if (isLoading) "Checking…" else "Not available" }
            .orEmpty()
    } else {
        ""
    }
    val locationDisplay = fireVpnHomeLocationDisplay(
        selectedCountry = snapshot?.selectedCountry.orEmpty(),
        selectedLocationName = snapshot?.selectedLocationName.orEmpty(),
        locations = snapshot?.locations.orEmpty(),
        exitCountryCode = snapshot?.exitCountryCode.orEmpty(),
        exitCountryName = snapshot?.exitCountryName.orEmpty(),
        connected = connected,
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("FireVPN", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                Text("Connection and server options", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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
            dashboardConfirmed = snapshot != null,
            isLoading = isLoading,
            accountCount = snapshot?.accountCount,
            currentLocation = locationDisplay,
            lastConnectionTest = snapshot?.lastConnectionTest,
            latencyError = homeLatencyError,
            onAccounts = onAccounts,
            onAddAccount = onAddAccount,
            onTestConnection = onTestConnection,
            onRestartProxy = onRestartProxy,
            isTestingConnection = isTestingConnection,
            isRestartingProxy = isRestartingProxy,
        )

        FireVpnHomeAllowanceCard(snapshot)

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

        FireVpnPanel {
            Text("Server", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            FireVpnDetailRow("Selection mode", locationDisplay.selectionLabel)
            Text(
                "Choose Recommended, Fastest, or a location from the live-tested list.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedButton(onClick = onServers, modifier = Modifier.fillMaxWidth()) {
                Text("Manage servers")
            }
        }
    }
}

@Composable
private fun FireVpnHomeLocationSummary(location: FireVpnHomeLocationDisplay) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        fireVpnCountryFlag(location.countryCode).takeIf(String::isNotBlank)?.let { flag ->
            Text(flag, style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                location.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(location.selectionLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FireVpnHomeLatency(
    result: FireVpnConnectionTest?,
    isTesting: Boolean,
    error: String,
) {
    val value = when {
        isTesting -> "Testing…"
        error.isNotBlank() -> "Unavailable"
        result?.ok == true && result.totalMs > 0L -> "${result.totalMs} ms"
        result != null -> "Unavailable"
        else -> "Waiting for first test…"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("HTTPS latency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (isTesting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
    }
    Text(
        "Measured through the VPN tunnel; this is not an ICMP ping.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FireVpnHomeAllowanceCard(snapshot: FireVpnDashboardSnapshot?) {
    val account = snapshot?.accounts?.firstOrNull { it.active && it.enabled }
    val state = fireVpnAccountAllowanceState(account)
    val colors = MaterialTheme.colorScheme
    FireVpnPanel {
        Text("Data", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        when {
            snapshot == null -> Text("Loading account details…", color = colors.onSurfaceVariant)
            snapshot.accountCount == 0 -> {
                Text("No active account", style = MaterialTheme.typography.titleSmall)
                Text("Add an account to see its reported allowance.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            account == null -> {
                Text("Active account unavailable", style = MaterialTheme.typography.titleSmall)
                Text("Open Accounts to review the saved account status.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            state == FireVpnAccountAllowanceState.UNLIMITED && account != null -> {
                Text("Unlimited", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = colors.secondary)
                Text("Reported by the active account", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            state == FireVpnAccountAllowanceState.LIMITED && account != null -> {
                Text(
                    "${formatDataSize(account.quotaRemainingBytes.coerceAtLeast(0L))} remaining of ${formatDataSize(account.quotaLimitBytes)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            else -> {
                Text("Not reported by service", style = MaterialTheme.typography.titleSmall)
                Text("AXNG does not assume a data amount or reset period that the service has not provided.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        account?.quotaResetAtMillis?.takeIf { it > 0L }?.let { resetAt ->
            Text("Resets ${formatAccountResetDate(resetAt)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

private fun formatAccountResetDate(atMillis: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(atMillis))

@Composable
private fun FireVpnHeroCard(
    state: String,
    dashboardConfirmed: Boolean,
    isLoading: Boolean,
    accountCount: Int?,
    currentLocation: FireVpnHomeLocationDisplay,
    lastConnectionTest: FireVpnConnectionTest?,
    latencyError: String,
    onAccounts: () -> Unit,
    onAddAccount: () -> Unit,
    onTestConnection: () -> Unit,
    onRestartProxy: () -> Unit,
    isTestingConnection: Boolean,
    isRestartingProxy: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val connected = state == FireVpnVpnService.STATE_CONNECTED && dashboardConfirmed
    val displayedState = if (state == FireVpnVpnService.STATE_CONNECTED && !dashboardConfirmed) {
        FireVpnVpnService.STATE_CONNECTING
    } else {
        state
    }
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
                FireVpnStatusBadge(state = displayedState, isLoading = isLoading)
            }
            Text(
                when {
                    connected -> "Connected"
                    state == FireVpnVpnService.STATE_CONNECTING || state == FireVpnVpnService.STATE_STARTING -> "Connecting…"
                    state == FireVpnVpnService.STATE_CONNECTED && !dashboardConfirmed -> "Checking connection…"
                    accountCount == null -> "Set up your account"
                    accountCount == 0 -> "Add an account to get started"
                    state == FireVpnVpnService.STATE_ERROR -> "Connection needs attention"
                    else -> "Ready when you are"
                },
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            FireVpnHomeLocationSummary(currentLocation)
            if (connected) {
                FireVpnHomeLatency(
                    result = lastConnectionTest,
                    isTesting = isTestingConnection,
                    error = latencyError,
                )
            }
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
private fun FireVpnStatusBadge(state: String, isLoading: Boolean) {
    val colors = MaterialTheme.colorScheme
    val active = state == FireVpnVpnService.STATE_CONNECTED
    val pending = state == FireVpnVpnService.STATE_CONNECTING || state == FireVpnVpnService.STATE_STARTING
    val accent = if (active) colors.secondary else if (pending) colors.tertiary else colors.error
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

private fun formatDataSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

@Composable
private fun FireVpnAccountsSection(
    snapshot: FireVpnDashboardSnapshot?,
    isLoading: Boolean,
    address: String,
    signInMethod: FireVpnSignInMethod,
    onSignInMethodChange: (FireVpnSignInMethod) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onCreateAccount: () -> Unit,
    onReauthenticate: (String, String) -> Unit,
    onActivate: (String) -> Unit,
    onEnable: (String, Boolean) -> Unit,
    onRefresh: (String) -> Unit,
    onRemove: (String, String) -> Unit,
    onMove: (String, Int) -> Unit,
    onBackupImported: () -> Unit,
) {
    val accounts = snapshot?.accounts.orEmpty()
    val listState = fireVpnAccountListState(snapshot != null, accounts.isNotEmpty(), isLoading)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubsectionHeader(title = "Accounts", onBack = onBack)
        if (listState == FireVpnAccountListState.EMPTY || listState == FireVpnAccountListState.AVAILABLE) {
            FireVpnAccountSetupCard(
                accountCount = snapshot?.accountCount ?: 0,
                enabledAccountCount = snapshot?.enabledAccountCount ?: 0,
                thresholdPercent = snapshot?.accountSwitchThresholdPercent,
                signInMethod = signInMethod,
                isLoading = isLoading,
                onAdd = onAdd,
                onSignInMethodChange = onSignInMethodChange,
                onCreateAccount = onCreateAccount,
            )
        }
        when (listState) {
            FireVpnAccountListState.LOADING -> FireVpnPanel {
                Text("Loading saved accounts…", style = MaterialTheme.typography.titleMedium)
            }
            FireVpnAccountListState.UNAVAILABLE -> FireVpnPanel {
                Text("Saved account status is unavailable.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Your saved account has not been changed. Retry to check the account list before signing in again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onRetry, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                    Text("Retry")
                }
            }
            FireVpnAccountListState.EMPTY -> FireVpnPanel {
                Text("No account has been added yet.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Create a new account in your browser if needed, return to AXNG, then add it with the in-app sign-in form.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FireVpnAccountListState.AVAILABLE -> {
                accounts.forEachIndexed { index, account ->
                    FireVpnAccountCard(
                        index = index,
                        account = account,
                        isLoading = isLoading,
                        canMoveUp = index > 0,
                        canMoveDown = index < accounts.lastIndex,
                        onReauthenticate = { onReauthenticate(account.id, account.email) },
                        onActivate = { onActivate(account.id) },
                        onEnable = { enabled -> onEnable(account.id, enabled) },
                        onRefresh = { onRefresh(account.id) },
                        onRemove = { onRemove(account.id, "Account ${index + 1}") },
                        onMoveUp = { onMove(account.id, -1) },
                        onMoveDown = { onMove(account.id, 1) },
                    )
                }
            }
        }
        FireVpnBackupControls(address, onBackupImported)
    }
}

@Composable
private fun FireVpnAccountSetupCard(
    accountCount: Int,
    enabledAccountCount: Int,
    thresholdPercent: Int?,
    signInMethod: FireVpnSignInMethod,
    isLoading: Boolean,
    onAdd: () -> Unit,
    onSignInMethodChange: (FireVpnSignInMethod) -> Unit,
    onCreateAccount: () -> Unit,
) {
    FireVpnPanel {
        Text(
            if (accountCount == 0) "Add your first account" else "Add another account",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
            "If you need a new account, open the separate browser link and return here. Add account signs in with the method selected below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FireVpnPanel {
            Text("Sign-in method", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    onSignInMethodChange(FireVpnSignInMethod.DIRECT)
                }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = signInMethod == FireVpnSignInMethod.DIRECT,
                    onClick = { onSignInMethodChange(FireVpnSignInMethod.DIRECT) },
                )
                Column {
                    Text("In-app email and password", style = MaterialTheme.typography.bodyMedium)
                    Text("Default method; verification stays in AXNG.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    onSignInMethodChange(FireVpnSignInMethod.BROWSER)
                }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = signInMethod == FireVpnSignInMethod.BROWSER,
                    onClick = { onSignInMethodChange(FireVpnSignInMethod.BROWSER) },
                )
                Column {
                    Text("Optional in-app browser sign-in", style = MaterialTheme.typography.bodyMedium)
                    Text("Separate from the external account-creation link.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(
            when {
                enabledAccountCount > 1 && thresholdPercent != null ->
                    "Enabled accounts follow the order below. FireVPN can switch to the next eligible account when the current one reaches ${thresholdPercent}% of its usage limit. Reorder with Move up and Move down."
                enabledAccountCount > 1 ->
                    "Enabled accounts follow the order below. FireVPN can switch to the next eligible account when the service-reported usage threshold is reached. Reorder with Move up and Move down."
                thresholdPercent != null ->
                    "If you enable multiple accounts, FireVPN follows the order below and can switch to the next eligible one at ${thresholdPercent}% of the current account's usage limit."
                else ->
                    "If you enable multiple accounts, FireVPN follows the order below and can switch to the next eligible one when the service-reported usage threshold is reached."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Allowance and reset details appear only when the account service reports them.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onCreateAccount, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
            Text("Create account in browser")
        }
        Button(onClick = onAdd, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
            Text("Add account")
        }
    }
}

@Composable
private fun FireVpnAccountCard(
    index: Int,
    account: FireVpnAccount,
    isLoading: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onReauthenticate: () -> Unit,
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
        when (fireVpnAccountAllowanceState(account)) {
            FireVpnAccountAllowanceState.UNLIMITED -> FireVpnDetailRow("Data allowance", "Unlimited")
            FireVpnAccountAllowanceState.LIMITED -> {
                FireVpnDetailRow(
                    "Data remaining",
                    "${formatDataSize(account.quotaRemainingBytes.coerceAtLeast(0L))} / ${formatDataSize(account.quotaLimitBytes)}",
                )
            }
            FireVpnAccountAllowanceState.UNKNOWN -> FireVpnDetailRow("Data allowance", "Not reported by service")
        }
        account.quotaResetAtMillis?.takeIf { it > 0L }?.let {
            FireVpnDetailRow("Resets", formatAccountResetDate(it))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Enabled", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = account.enabled, onCheckedChange = onEnable, enabled = !isLoading)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onActivate, enabled = !account.active && account.enabled && !isLoading, modifier = Modifier.weight(1f)) {
                Text(if (account.active) "Selected" else "Make active")
            }
            OutlinedButton(onClick = onReauthenticate, enabled = !isLoading, modifier = Modifier.weight(1f)) { Text("Sign in again") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = onMoveUp, enabled = canMoveUp && !isLoading) { Text("Move up") }
            TextButton(onClick = onMoveDown, enabled = canMoveDown && !isLoading) { Text("Move down") }
            TextButton(onClick = onRefresh, enabled = !isLoading) { Text("Refresh") }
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
    var searchQuery by remember { mutableStateOf("") }
    val query = searchQuery.trim()
    val visibleLocations = if (query.isBlank()) rankedLocations else rankedLocations.filter { location ->
        listOf(location.name, location.city, location.code).any { it.contains(query, ignoreCase = true) }
    }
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
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Search servers") },
                            placeholder = { Text("Country, city, or code") },
                        )
                    }
                }
                if (rankedLocations.isEmpty()) {
                    item(key = "no-server-locations") {
                        Text("No server locations are available right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (visibleLocations.isEmpty()) {
                    item(key = "no-matching-server-locations") {
                        Text("No servers match ‘$query’.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(
                        items = visibleLocations,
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
