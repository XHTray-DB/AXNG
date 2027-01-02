package com.v2ray.ang.ui.mobile.main.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.firevpn.FireVpnConnectionMode
import com.v2ray.ang.firevpn.FireVpnDashboardApi
import com.v2ray.ang.firevpn.FireVpnDashboardSnapshot
import com.v2ray.ang.firevpn.FireVpnHomeStatus
import com.v2ray.ang.firevpn.FireVpnVpnService
import com.v2ray.ang.firevpn.fireVpnDashboardShouldLoadSnapshot
import com.v2ray.ang.firevpn.isValidFireVpnDashboardAddress
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.ui.mobile.compose.LocalDarkTheme
import com.v2ray.ang.ui.mobile.compose.QRCodeDialog
import com.v2ray.ang.ui.mobile.compose.SubscriptionUpdateDialog
import com.v2ray.ang.ui.mobile.main.MainAction
import com.v2ray.ang.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MainScreen(
    mainViewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    onFireVpnPrepare: () -> Unit,
    onFireVpnConnect: (FireVpnConnectionMode) -> Unit,
    onFireVpnDisconnect: () -> Unit,
    onToggleConnection: (MainConnectionEngine) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val groups = uiState.groups
    val isLoading by mainViewModel.isLoading.collectAsStateWithLifecycle()
    val isRunning = uiState.isRunning
    val speed by mainViewModel.speed.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(MAIN_TAB_HOME) }
    var fireVpnState by remember(context) {
        mutableStateOf(FireVpnVpnService.readPersistedState(context))
    }
    var fireVpnAddress by remember(context) {
        mutableStateOf(FireVpnVpnService.readPersistedDashboardAddress(context))
    }
    var fireVpnDashboardSnapshot by remember(context) { mutableStateOf<FireVpnDashboardSnapshot?>(null) }
    var fireVpnSnapshotLoading by remember(context) { mutableStateOf(false) }
    var fireVpnLocationApplying by remember(context) { mutableStateOf(false) }
    var fireVpnLocationError by remember(context) { mutableStateOf("") }
    var fireVpnHomeStatus by remember(context) { mutableStateOf<FireVpnHomeStatus?>(null) }
    var fireVpnTestRunning by remember(context) { mutableStateOf(false) }
    var fireVpnTestFailed by remember(context) { mutableStateOf(false) }
    var fireVpnTestReturned by remember(context) { mutableStateOf(false) }
    var selectedEngine by rememberSaveable {
        mutableStateOf(mainConnectionEngineFromPreference(MmkvManager.decodeSettingsString(AppConfig.PREF_CONNECTION_ENGINE)))
    }
    var fireVpnVirtualGroupSelected by rememberSaveable { mutableStateOf(false) }
    var fireVpnConnectRequested by remember { mutableStateOf(false) }
    var showWelcome by remember {
        mutableStateOf(!MmkvManager.decodeSettingsBool("pref_axng_welcome_seen"))
    }
    val displayText = mainViewModel.formatStatus(uiState.status)
    val selectedGuid = uiState.selectedGuid
    val doubleColumnDisplay = uiState.doubleColumnDisplay
    val confirmRemove = uiState.confirmRemove
    val shareQRCodeBitmap = uiState.shareQRCodeBitmap
    var selectedServerGuids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var quickSettingsTarget by remember { mutableStateOf<Pair<String, ProfileItem>?>(null) }
    val selectedGroupServersFlow = remember(uiState.selectedGroupId, mainViewModel) {
        mainViewModel.serversForGroup(uiState.selectedGroupId)
    }
    val selectedGroupServers by selectedGroupServersFlow.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.selectedGroupId) {
        selectedServerGuids = emptySet()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == FireVpnVpnService.ACTION_STATE) {
                    val nextState = intent.getStringExtra(FireVpnVpnService.EXTRA_STATE)
                        ?: FireVpnVpnService.readPersistedState(context)
                    val previousState = fireVpnState
                    fireVpnState = nextState
                    if (nextState == FireVpnVpnService.STATE_CONNECTED && previousState != nextState) {
                        fireVpnTestReturned = false
                        fireVpnTestFailed = false
                    } else if (nextState != FireVpnVpnService.STATE_CONNECTED &&
                        (previousState == FireVpnVpnService.STATE_CONNECTED ||
                            nextState == FireVpnVpnService.STATE_STOPPED ||
                            nextState == FireVpnVpnService.STATE_ERROR ||
                            nextState == FireVpnVpnService.STATE_STARTING)
                    ) {
                        fireVpnTestReturned = false
                        fireVpnTestFailed = false
                        fireVpnTestRunning = false
                    }
                    if (nextState != FireVpnVpnService.STATE_CONNECTED) fireVpnHomeStatus = null
                    fireVpnAddress = if (nextState == FireVpnVpnService.STATE_STOPPED ||
                        nextState == FireVpnVpnService.STATE_STARTING
                    ) {
                        ""
                    } else {
                        intent.getStringExtra(FireVpnVpnService.EXTRA_ADDRESS).orEmpty()
                    }
                }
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

    suspend fun refreshFireVpnDashboardSnapshot(): FireVpnDashboardSnapshot? {
        val requestedAddress = fireVpnAddress
        if (!fireVpnDashboardShouldLoadSnapshot(requestedAddress, fireVpnState)) return null
        fireVpnSnapshotLoading = true
        try {
            val loaded = withContext(Dispatchers.IO) {
                FireVpnDashboardApi(context, requestedAddress).loadSnapshot()
            }
            if (fireVpnAddress == requestedAddress && fireVpnDashboardShouldLoadSnapshot(requestedAddress, fireVpnState)) {
                fireVpnDashboardSnapshot = loaded
                return loaded
            }
        } catch (exception: Exception) {
            if (fireVpnAddress == requestedAddress) {
                fireVpnLocationError = exception.message ?: "FireVPN locations could not be loaded."
            }
        } finally {
            if (fireVpnAddress == requestedAddress) fireVpnSnapshotLoading = false
        }
        return null
    }

    fun selectFireVpnLocation(country: String) {
        if (fireVpnDashboardSnapshot?.activeAccountReady != true ||
            !fireVpnDashboardShouldLoadSnapshot(fireVpnAddress, fireVpnState) || fireVpnLocationApplying
        ) return
        val requestedAddress = fireVpnAddress
        fireVpnLocationApplying = true
        fireVpnLocationError = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FireVpnDashboardApi(context, requestedAddress).setLocation(country) }
                if (fireVpnAddress == requestedAddress) refreshFireVpnDashboardSnapshot()
            } catch (exception: Exception) {
                fireVpnLocationError = exception.message ?: "The selected location could not be saved."
            } finally {
                fireVpnLocationApplying = false
            }
        }
    }

    LaunchedEffect(fireVpnState, fireVpnAddress) {
        if (fireVpnDashboardShouldLoadSnapshot(fireVpnAddress, fireVpnState)) {
            refreshFireVpnDashboardSnapshot()
        } else if (fireVpnAddress.isBlank() || fireVpnState in setOf(
                FireVpnVpnService.STATE_STOPPED,
                FireVpnVpnService.STATE_STARTING,
            )
        ) {
            fireVpnDashboardSnapshot = null
            fireVpnLocationError = ""
        }
    }

    val fireVpnGroupVisible = fireVpnDashboardSnapshot?.activeAccountReady == true

    LaunchedEffect(fireVpnState, fireVpnAddress, tab) {
        if (fireVpnState != FireVpnVpnService.STATE_CONNECTED ||
            !isValidFireVpnDashboardAddress(fireVpnAddress)
        ) {
            fireVpnHomeStatus = null
            return@LaunchedEffect
        }
        if (tab != MAIN_TAB_HOME) return@LaunchedEffect
        val requestedAddress = fireVpnAddress
        while (isActive) {
            val currentStatus = withContext(Dispatchers.IO) {
                runCatching { FireVpnDashboardApi(context, requestedAddress).loadHomeStatus() }.getOrNull()
            }
            if (fireVpnState != FireVpnVpnService.STATE_CONNECTED || fireVpnAddress != requestedAddress) {
                return@LaunchedEffect
            }
            if (currentStatus != null) {
                val previousTest = fireVpnHomeStatus?.lastConnectionTest
                val receivedTest = currentStatus.lastConnectionTest
                fireVpnHomeStatus = if (
                    previousTest != null &&
                    (receivedTest == null ||
                        (previousTest.atMillis ?: Long.MIN_VALUE) > (receivedTest.atMillis ?: Long.MIN_VALUE))
                ) {
                    currentStatus.copy(lastConnectionTest = previousTest)
                } else {
                    currentStatus
                }
            }
            delay(1_000)
        }
    }

    val isDarkTheme = LocalDarkTheme.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    fun requestFireVpnConnectionTest(force: Boolean = false) {
        if (fireVpnState != FireVpnVpnService.STATE_CONNECTED || fireVpnTestRunning ||
            (!force && fireVpnTestReturned)
        ) return
        val requestedAddress = fireVpnAddress
        if (!isValidFireVpnDashboardAddress(requestedAddress)) {
            fireVpnTestFailed = true
            return
        }
        fireVpnTestRunning = true
        fireVpnTestFailed = false
        scope.launch {
            val testResult = runCatching {
                withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, requestedAddress).testConnection()
                }
            }
            if (fireVpnState == FireVpnVpnService.STATE_CONNECTED && fireVpnAddress == requestedAddress) {
                testResult.onSuccess { result ->
                    fireVpnTestReturned = true
                    fireVpnHomeStatus = (fireVpnHomeStatus ?: FireVpnHomeStatus())
                        .copy(lastConnectionTest = result)
                    fireVpnTestFailed = !result.ok
                }.onFailure {
                    fireVpnTestFailed = true
                }
            }
            fireVpnTestRunning = false
        }
    }
    LaunchedEffect(fireVpnState, fireVpnAddress, fireVpnTestReturned) {
        if (fireVpnState == FireVpnVpnService.STATE_CONNECTED && !fireVpnTestReturned) {
            requestFireVpnConnectionTest()
        }
    }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val searchQuery = uiState.searchQuery
    var showDelAllConfirm by remember { mutableStateOf(false) }
    var showDelDuplicateConfirm by remember { mutableStateOf(false) }
    var showDelInvalidConfirm by remember { mutableStateOf(false) }
    var showSubscriptionUpdateDialog by remember { mutableStateOf(false) }
    var showRemoveConfirm by rememberSaveable(stateSaver = ServerDeleteTarget.Saver) {
        mutableStateOf<ServerDeleteTarget?>(null)
    }

    var shareTarget by remember { mutableStateOf<Triple<String, ProfileItem, Boolean>?>(null) }
    val removeServer: (String, String) -> Unit = { guid, profileName ->
        if (confirmRemove) {
            showRemoveConfirm = ServerDeleteTarget(guid, profileName)
        } else {
            onAction(MainAction.RemoveServer(guid))
        }
    }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { (groups.size + if (fireVpnGroupVisible) 1 else 0).coerceAtLeast(1) },
    )

    LaunchedEffect(groups, uiState.selectedGroupId, fireVpnGroupVisible, fireVpnVirtualGroupSelected) {
        val targetIndex = if (fireVpnVirtualGroupSelected && fireVpnGroupVisible) {
            groups.size
        } else {
            groups.indexOfFirst { it.id == uiState.selectedGroupId }.takeIf { it >= 0 } ?: 0
        }
        if (!pagerState.isScrollInProgress && pagerState.settledPage != targetIndex) {
            pagerState.scrollToPage(targetIndex)
        }
        if (!fireVpnGroupVisible && fireVpnVirtualGroupSelected) fireVpnVirtualGroupSelected = false
    }

    val latestGroups by rememberUpdatedState(groups)
    val latestFireVpnGroupVisible by rememberUpdatedState(fireVpnGroupVisible)
    // Height of the floating connection bar, so the server lists can scroll clear of it.
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val currentGroups = latestGroups
                if (latestFireVpnGroupVisible && page == currentGroups.size) {
                    fireVpnVirtualGroupSelected = true
                    selectedEngine = MainConnectionEngine.FIREVPN
                    MmkvManager.encodeSettings(AppConfig.PREF_CONNECTION_ENGINE, selectedEngine.preferenceValue)
                } else if (page in currentGroups.indices) {
                    fireVpnVirtualGroupSelected = false
                    onAction(MainAction.SelectGroup(currentGroups[page].id))
                    selectedEngine = MainConnectionEngine.XRAY
                    MmkvManager.encodeSettings(AppConfig.PREF_CONNECTION_ENGINE, selectedEngine.preferenceValue)
                }
            }
    }

    MainDialogs(
        showDelAllConfirm = showDelAllConfirm,
        onDismissDelAll = { showDelAllConfirm = false },
        onConfirmDelAll = { showDelAllConfirm = false; onAction(MainAction.RemoveAllServers) },
        showDelDuplicateConfirm = showDelDuplicateConfirm,
        onDismissDelDuplicate = { showDelDuplicateConfirm = false },
        onConfirmDelDuplicate = { showDelDuplicateConfirm = false; onAction(MainAction.RemoveDuplicateServers) },
        showDelInvalidConfirm = showDelInvalidConfirm,
        onDismissDelInvalid = { showDelInvalidConfirm = false },
        onConfirmDelInvalid = { showDelInvalidConfirm = false; onAction(MainAction.RemoveInvalidServers) },
        showRemoveConfirm = showRemoveConfirm,
        onDismissRemove = { showRemoveConfirm = null },
        onConfirmRemove = { guid -> showRemoveConfirm = null; onAction(MainAction.RemoveServer(guid)) }
    )

    if (shareTarget != null) {
        val (guid, profile, more) = shareTarget!!
        ShareMethodDialog(
            guid = guid,
            profile = profile,
            more = more,
            onDismiss = { shareTarget = null },
            onAction = onAction,
            onRemove = removeServer,
        )
    }
    if (shareQRCodeBitmap != null) {
        QRCodeDialog(bitmap = shareQRCodeBitmap, onDismiss = { onAction(MainAction.DismissQRCodeDialog) })
    }
    if (showSubscriptionUpdateDialog) {
        SubscriptionUpdateDialog(
            onLoadingStateChanged = { loading -> mainViewModel.setLoading(loading) },
            onUpdated = {
                onAction(MainAction.RefreshGroups)
                mainViewModel.refreshSelectedGuid()
            },
            onDismiss = { showSubscriptionUpdateDialog = false }
        )
    }
    if (showDeleteSelectedConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteSelectedConfirm = false },
            title = { Text(stringResource(R.string.acc_delete)) },
            text = { Text(stringResource(R.string.main_delete_selected_confirmation, selectedServerGuids.size)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteSelectedConfirm = false
                    mainViewModel.removeSelectedServers(selectedServerGuids)
                    selectedServerGuids = emptySet()
                }) { Text(stringResource(R.string.acc_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    quickSettingsTarget?.let { (guid, profile) ->
        MainQuickSettingsDialog(
            profile = profile,
            onDismiss = { quickSettingsTarget = null },
            onSave = { updated ->
                mainViewModel.saveQuickServerSettings(guid, updated)
                quickSettingsTarget = null
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            MainDrawerContent(
                drawerState = drawerState,
                onNavigate = { route ->
                    scope.launch { drawerState.close() }
                    onNavigate(route)
                }
            )
        }
    ) {
        Scaffold(
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
            topBar = {
                MainTopBar(
                    isLoading = isLoading,
                    showSearch = showSearch,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { onAction(MainAction.Search(it)) },
                    onSearchClose = {
                        onAction(MainAction.Search(""))
                        showSearch = false
                    },
                    onSearchToggle = { show: Boolean -> showSearch = show },
                    onMenuClick = { scope.launch { drawerState.open() } },
                    selectedCount = selectedServerGuids.size,
                    onClearSelection = { selectedServerGuids = emptySet() },
                    onSelectionAction = { action ->
                        when (action) {
                            MainSelectionAction.Copy -> {
                                mainViewModel.copySelectedServers(selectedServerGuids)
                                selectedServerGuids = emptySet()
                            }
                            MainSelectionAction.Delete -> showDeleteSelectedConfirm = true
                            MainSelectionAction.RealPing -> mainViewModel.testSelectedServers(selectedServerGuids, onlyTcp = false)
                            MainSelectionAction.TcpPing -> mainViewModel.testSelectedServers(selectedServerGuids, onlyTcp = true)
                        }
                    },
                    onAction = onAction,
                    onMoreMenuAction = { action ->
                        when (action) {
                            MainMoreMenuAction.RestartService -> onAction(MainAction.RestartService)
                            MainMoreMenuAction.DeleteAll -> showDelAllConfirm = true
                            MainMoreMenuAction.DeleteDuplicate -> showDelDuplicateConfirm = true
                            MainMoreMenuAction.DeleteInvalid -> showDelInvalidConfirm = true
                            MainMoreMenuAction.ExportAll -> onAction(MainAction.ExportAll)
                            MainMoreMenuAction.LocateSelected -> onAction(MainAction.LocateSelectedServer)
                            MainMoreMenuAction.SortByTestResults -> onAction(MainAction.SortByTestResults)
                            MainMoreMenuAction.TestAll -> onAction(MainAction.TestAllServers)
                            MainMoreMenuAction.TestAllRealPing -> onAction(MainAction.TestRealAllServers)
                            MainMoreMenuAction.UpdateSubscriptions -> onAction(MainAction.UpdateSubscriptions)
                            MainMoreMenuAction.UpdateSubscriptionsMore -> showSubscriptionUpdateDialog = true
                        }
                    },
                    showServerActions = tab == MAIN_TAB_SERVERS && !fireVpnVirtualGroupSelected,
                    title = when {
                        fireVpnVirtualGroupSelected -> stringResource(R.string.main_firevpn_group_title)
                        tab == MAIN_TAB_FIREVPN -> stringResource(R.string.firevpn_name)
                        else -> null
                    },
                )
            },
            floatingActionButton = {},
        ) { innerPadding ->
            val layoutDirection = LocalLayoutDirection.current
            val bottomBarHeight = with(LocalDensity.current) { bottomBarHeightPx.toDp() }

            Box(Modifier.fillMaxSize()) {
                if (tab == MAIN_TAB_SERVERS && (groups.isNotEmpty() || fireVpnGroupVisible)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            // No bottom padding: the lists run behind the floating connection bar.
                            .padding(
                                start = innerPadding.calculateStartPadding(layoutDirection),
                                top = innerPadding.calculateTopPadding(),
                                end = innerPadding.calculateEndPadding(layoutDirection)
                            )
                    ) {
                        if (groups.size > 1 || fireVpnGroupVisible) {
                            GroupTabBar(
                                groups = groups,
                                selectedTabIndex = pagerState.currentPage,
                                mainViewModel = mainViewModel,
                                fireVpnGroupVisible = fireVpnGroupVisible,
                                onTabClick = { targetIndex ->
                                    scope.launch {
                                        if (targetIndex == groups.size && fireVpnGroupVisible) {
                                            fireVpnVirtualGroupSelected = true
                                            selectedEngine = MainConnectionEngine.FIREVPN
                                            MmkvManager.encodeSettings(AppConfig.PREF_CONNECTION_ENGINE, selectedEngine.preferenceValue)
                                        } else {
                                            fireVpnVirtualGroupSelected = false
                                        }
                                        pagerState.navigateToPageOptimized(
                                            targetPage = targetIndex,
                                            animateAdjacentPage = true
                                        )
                                    }
                                }
                            )
                        }

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            userScrollEnabled = true,
                            beyondViewportPageCount = 1,
                            key = { page -> groups.getOrNull(page)?.id ?: "group-page-$page" }
                        ) { page ->
                            if (fireVpnGroupVisible && page == groups.size) {
                                FireVpnLocationsGroup(
                                    snapshot = fireVpnDashboardSnapshot,
                                    isLoading = fireVpnSnapshotLoading,
                                    isApplyingLocation = fireVpnLocationApplying,
                                    error = fireVpnLocationError,
                                    contentPadding = PaddingValues(bottom = bottomBarHeight + 8.dp),
                                    onRetry = { scope.launch { refreshFireVpnDashboardSnapshot() } },
                                    onSelectLocation = ::selectFireVpnLocation,
                                )
                            } else {
                                val group = groups.getOrNull(page) ?: return@HorizontalPager
                                GroupPagerPage(
                                groupId = group.id,
                                mainViewModel = mainViewModel,
                                selectedGuid = selectedGuid,
                                locateTarget = uiState.locateTarget,
                                doubleColumnDisplay = doubleColumnDisplay,
                                searchQuery = searchQuery,
                                selectedServerGuids = selectedServerGuids,
                                onSelectServer = { guid -> onAction(MainAction.SelectServer(guid)) },
                                onToggleSelection = { guid ->
                                    showSearch = false
                                    selectedServerGuids = if (guid in selectedServerGuids) {
                                        selectedServerGuids - guid
                                    } else {
                                        selectedServerGuids + guid
                                    }
                                },
                                onTestPing = { guid, onlyTcp ->
                                    mainViewModel.testSelectedServers(setOf(guid), onlyTcp)
                                },
                                onQuickSettings = { guid, profile -> quickSettingsTarget = guid to profile },
                                onEditServer = { guid, profile -> onAction(MainAction.EditServer(guid, profile)) },
                                onShareServer = { guid, profile ->
                                    shareTarget = Triple(guid, profile, false)
                                },
                                onMoreServer = { guid, profile ->
                                    shareTarget = Triple(guid, profile, true)
                                },
                                    contentPadding = PaddingValues(
                                        start = 0.dp,
                                        top = 0.dp,
                                        end = 0.dp,
                                        bottom = bottomBarHeight + 8.dp
                                    )
                                )
                            }
                        }
                    }
                }
                if (tab == MAIN_TAB_HOME) {
                    MainHome(
                        isRunning = isRunning,
                        isStartingConnection = uiState.isStartingConnection,
                        hasXrayConnectionTest = uiState.hasConnectionTest,
                        selectedGuid = selectedGuid,
                        serverList = selectedGroupServers,
                        displayText = displayText,
                        upBytesPerSec = speed.up,
                        downBytesPerSec = speed.down,
                        bottomInset = bottomBarHeight,
                        fireVpnState = fireVpnState,
                        fireVpnHomeStatus = fireVpnHomeStatus,
                        fireVpnTestRunning = fireVpnTestRunning,
                        fireVpnTestFailed = fireVpnTestFailed,
                        fireVpnTestReturned = fireVpnTestReturned,
                        fireVpnConnectRequested = fireVpnConnectRequested,
                        selectedEngine = selectedEngine,
                        onSelectServer = { guid -> onAction(MainAction.SelectServer(guid)) },
                        onToggle = onToggle@{
                            if (uiState.isStartingConnection) return@onToggle
                            if (selectedEngine == MainConnectionEngine.FIREVPN &&
                                !mainConnectionEngineIsActive(selectedEngine, isRunning, fireVpnState)
                            ) {
                                fireVpnConnectRequested = true
                            } else {
                                onToggleConnection(selectedEngine)
                            }
                        },
                        onTest = {
                            when {
                                fireVpnState == FireVpnVpnService.STATE_CONNECTED -> {
                                    requestFireVpnConnectionTest(force = true)
                                }
                                isRunning -> onAction(MainAction.TestCurrentServer)
                            }
                        },
                        onOpenServers = {
                            val activeEngine = when {
                                mainConnectionEngineIsActive(MainConnectionEngine.FIREVPN, isRunning, fireVpnState) ->
                                    MainConnectionEngine.FIREVPN
                                mainConnectionEngineIsActive(MainConnectionEngine.XRAY, isRunning, fireVpnState) ->
                                    MainConnectionEngine.XRAY
                                else -> selectedEngine
                            }
                            tab = if (activeEngine == MainConnectionEngine.XRAY) MAIN_TAB_SERVERS else MAIN_TAB_FIREVPN
                        },
                        onOpenFireVpnGroup = {
                            if (fireVpnGroupVisible) {
                                fireVpnVirtualGroupSelected = true
                                selectedEngine = MainConnectionEngine.FIREVPN
                                MmkvManager.encodeSettings(AppConfig.PREF_CONNECTION_ENGINE, selectedEngine.preferenceValue)
                                tab = MAIN_TAB_SERVERS
                                scope.launch { pagerState.navigateToPageOptimized(groups.size, animateAdjacentPage = true) }
                            } else {
                                tab = MAIN_TAB_FIREVPN
                            }
                        },
                        modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                    )
                }
                if (tab == MAIN_TAB_FIREVPN || fireVpnConnectRequested) {
                    val isFireVpnVisible = tab == MAIN_TAB_FIREVPN
                    FireVpnTab(
                        state = fireVpnState,
                        address = fireVpnAddress,
                        isXrayRunning = isRunning,
                        onPrepare = onFireVpnPrepare,
                        onConnect = onFireVpnConnect,
                        onDisconnect = onFireVpnDisconnect,
                        bottomInset = bottomBarHeight,
                        connectRequest = fireVpnConnectRequested,
                        onConnectRequestConsumed = { fireVpnConnectRequested = false },
                        onOpenLocations = {
                            if (fireVpnGroupVisible) {
                                fireVpnVirtualGroupSelected = true
                                selectedEngine = MainConnectionEngine.FIREVPN
                                MmkvManager.encodeSettings(AppConfig.PREF_CONNECTION_ENGINE, selectedEngine.preferenceValue)
                                tab = MAIN_TAB_SERVERS
                                scope.launch { pagerState.navigateToPageOptimized(groups.size, animateAdjacentPage = true) }
                            }
                        },
                        onSnapshotChanged = { fireVpnDashboardSnapshot = it },
                        onBringIntoView = { tab = MAIN_TAB_FIREVPN },
                        onReturnHome = { tab = MAIN_TAB_HOME },
                        modifier = if (isFireVpnVisible) {
                            Modifier.padding(top = innerPadding.calculateTopPadding())
                        } else {
                            Modifier.size(0.dp)
                        }
                    )
                }
                MainNavBar(
                    selectedTab = tab,
                    onSelectTab = { tab = it },
                    onNavigate = onNavigate,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { bottomBarHeightPx = it.height }
                )
            }
        }
    }
    if (showWelcome) {
        MainWelcome(onStart = {
            MmkvManager.encodeSettings("pref_axng_welcome_seen", true)
            showWelcome = false
        })
    }
    }
}
