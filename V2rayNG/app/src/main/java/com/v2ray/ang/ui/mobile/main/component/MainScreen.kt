package com.v2ray.ang.ui.mobile.main.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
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
fun MainScreen(
    mainViewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    onFireVpnPrepare: () -> Unit,
    onFireVpnConnect: () -> Unit,
    onFireVpnDisconnect: () -> Unit,
    onToggleConnection: (MainConnectionEngine) -> Unit,
) {
    val context = LocalContext.current
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val groups = uiState.groups
    val isLoading by mainViewModel.isLoading.collectAsStateWithLifecycle()
    val isRunning = uiState.isRunning
    val speed by mainViewModel.speed.collectAsStateWithLifecycle()
    var mode by MmkvManager.rememberMmkvString(AppConfig.PREF_MODE, AppConfig.VPN)
    var allowLanSharing by MmkvManager.rememberMmkvBool(AppConfig.PREF_PROXY_SHARING, false)
    val modeValues = stringArrayResource(R.array.mode_value)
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
    var fireVpnSessionGeneration by remember(context) { mutableIntStateOf(0) }
    var fireVpnHomeStatus by remember(context) { mutableStateOf<FireVpnHomeStatus?>(null) }
    var fireVpnTestRunning by remember(context) { mutableStateOf(false) }
    var fireVpnTestFailed by remember(context) { mutableStateOf(false) }
    var fireVpnTestReturned by remember(context) { mutableStateOf(false) }
    var fireVpnVirtualGroupSelected by rememberSaveable { mutableStateOf(false) }
    val selectedEngine = mainConnectionEngineForSelectedConfigType(fireVpnVirtualGroupSelected)
    var fireVpnConnectRequested by remember { mutableStateOf(false) }
    var openFireVpnServersRequest by remember { mutableStateOf(false) }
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
    LaunchedEffect(fireVpnVirtualGroupSelected) {
        selectedServerGuids = emptySet()
        MmkvManager.encodeSettings(AppConfig.PREF_CONNECTION_ENGINE, selectedEngine.preferenceValue)
    }
    val selectedGroupServersFlow = remember(uiState.selectedGroupId, mainViewModel) {
        mainViewModel.serversForGroup(uiState.selectedGroupId)
    }
    val selectedGroupServers by selectedGroupServersFlow.collectAsStateWithLifecycle()
    val homeServers by mainViewModel.homeServers.collectAsStateWithLifecycle()
    val deletableSelectedCount = selectedServerGuids.count { guid ->
        guid != selectedGuid && selectedGroupServers.any { it.guid == guid }
    }

    LaunchedEffect(uiState.selectedGroupId) {
        selectedServerGuids = emptySet()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == FireVpnVpnService.ACTION_STATE) {
                    val nextState = intent.getStringExtra(FireVpnVpnService.EXTRA_STATE)
                        ?: FireVpnVpnService.readPersistedState(context)
                    val nextAddress = if (nextState == FireVpnVpnService.STATE_STOPPED ||
                        nextState == FireVpnVpnService.STATE_STARTING
                    ) {
                        ""
                    } else {
                        intent.getStringExtra(FireVpnVpnService.EXTRA_ADDRESS).orEmpty()
                    }
                    if (nextState != fireVpnState || nextAddress != fireVpnAddress) {
                        fireVpnSessionGeneration += 1
                        fireVpnDashboardSnapshot = null
                        fireVpnSnapshotLoading = false
                        fireVpnLocationApplying = false
                        fireVpnLocationError = ""
                        fireVpnHomeStatus = null
                        fireVpnTestReturned = false
                        fireVpnTestFailed = false
                        fireVpnTestRunning = false
                    }
                    fireVpnState = nextState
                    fireVpnAddress = nextAddress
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
        val requestedGeneration = fireVpnSessionGeneration
        if (!fireVpnDashboardShouldLoadSnapshot(requestedAddress, fireVpnState)) return null
        fireVpnSnapshotLoading = true
        fireVpnLocationError = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                FireVpnDashboardApi(context, requestedAddress).loadSnapshot()
            }
            if (requestedGeneration == fireVpnSessionGeneration &&
                fireVpnAddress == requestedAddress &&
                fireVpnDashboardShouldLoadSnapshot(requestedAddress, fireVpnState)
            ) {
                fireVpnDashboardSnapshot = loaded
                return loaded
            }
        } catch (exception: Exception) {
            if (requestedGeneration == fireVpnSessionGeneration && fireVpnAddress == requestedAddress) {
                fireVpnDashboardSnapshot = null
                fireVpnLocationError = exception.message
                    ?: context.getString(R.string.main_firevpn_locations_unavailable)
            }
        } finally {
            if (requestedGeneration == fireVpnSessionGeneration && fireVpnAddress == requestedAddress) {
                fireVpnSnapshotLoading = false
            }
        }
        return null
    }

    LaunchedEffect(fireVpnState, fireVpnAddress, fireVpnSessionGeneration) {
        if (fireVpnDashboardShouldLoadSnapshot(fireVpnAddress, fireVpnState)) {
            refreshFireVpnDashboardSnapshot()
        } else {
            fireVpnDashboardSnapshot = null
            fireVpnSnapshotLoading = false
            fireVpnLocationError = ""
        }
    }

    val fireVpnGroupVisible = fireVpnDashboardSnapshot?.activeAccountReady == true

    LaunchedEffect(fireVpnState, fireVpnAddress, fireVpnSessionGeneration, tab) {
        if (fireVpnState != FireVpnVpnService.STATE_CONNECTED ||
            !isValidFireVpnDashboardAddress(fireVpnAddress)
        ) return@LaunchedEffect
        if (tab != MAIN_TAB_HOME) return@LaunchedEffect
        val requestedAddress = fireVpnAddress
        val requestedGeneration = fireVpnSessionGeneration
        while (isActive) {
            val currentStatus = withContext(Dispatchers.IO) {
                runCatching { FireVpnDashboardApi(context, requestedAddress).loadHomeStatus() }.getOrNull()
            }
            if (requestedGeneration != fireVpnSessionGeneration ||
                fireVpnState != FireVpnVpnService.STATE_CONNECTED || fireVpnAddress != requestedAddress
            ) return@LaunchedEffect
            if (currentStatus != null) {
                val previousTest = fireVpnHomeStatus?.lastConnectionTest
                val receivedTest = currentStatus.lastConnectionTest
                val lastTest = if (
                    previousTest != null &&
                    (receivedTest == null ||
                        (previousTest.atMillis ?: Long.MIN_VALUE) > (receivedTest.atMillis ?: Long.MIN_VALUE))
                ) previousTest else receivedTest
                fireVpnHomeStatus = currentStatus.copy(lastConnectionTest = lastTest)
                if (lastTest != null) {
                    fireVpnTestReturned = true
                    fireVpnTestFailed = !lastTest.ok
                }
            }
            delay(1_000)
        }
    }

    val isDarkTheme = LocalDarkTheme.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun selectFireVpnLocation(country: String) {
        if (!fireVpnGroupVisible || fireVpnLocationApplying ||
            !fireVpnDashboardShouldLoadSnapshot(fireVpnAddress, fireVpnState)
        ) return
        val requestedAddress = fireVpnAddress
        val requestedGeneration = fireVpnSessionGeneration
        fireVpnLocationApplying = true
        fireVpnLocationError = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    FireVpnDashboardApi(context, requestedAddress).setLocation(country)
                }
                if (requestedGeneration == fireVpnSessionGeneration && fireVpnAddress == requestedAddress) {
                    refreshFireVpnDashboardSnapshot()
                }
            } catch (exception: Exception) {
                if (requestedGeneration == fireVpnSessionGeneration && fireVpnAddress == requestedAddress) {
                    fireVpnLocationError = exception.message
                        ?: context.getString(R.string.main_firevpn_locations_unavailable)
                }
            } finally {
                if (requestedGeneration == fireVpnSessionGeneration && fireVpnAddress == requestedAddress) {
                    fireVpnLocationApplying = false
                }
            }
        }
    }
    fun requestFireVpnConnectionTest(force: Boolean = false) {
        if (fireVpnState != FireVpnVpnService.STATE_CONNECTED || fireVpnHomeStatus == null ||
            fireVpnTestRunning || (!force && fireVpnTestReturned)
        ) return
        val requestedAddress = fireVpnAddress
        val requestedGeneration = fireVpnSessionGeneration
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
            if (requestedGeneration == fireVpnSessionGeneration &&
                fireVpnState == FireVpnVpnService.STATE_CONNECTED && fireVpnAddress == requestedAddress
            ) {
                testResult.onSuccess { result ->
                    fireVpnTestReturned = true
                    fireVpnHomeStatus = fireVpnHomeStatus?.copy(lastConnectionTest = result)
                    fireVpnTestFailed = !result.ok
                }.onFailure {
                    fireVpnTestFailed = true
                }
                fireVpnTestRunning = false
            }
        }
    }
    LaunchedEffect(fireVpnState, fireVpnAddress, fireVpnSessionGeneration, fireVpnHomeStatus, fireVpnTestReturned) {
        if (fireVpnState == FireVpnVpnService.STATE_CONNECTED &&
            fireVpnHomeStatus != null && !fireVpnTestReturned
        ) requestFireVpnConnectionTest()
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
        pageCount = { (groups.size + if (fireVpnGroupVisible) 1 else 0).coerceAtLeast(1) }
    )

    LaunchedEffect(groups, uiState.selectedGroupId, uiState.locateTarget?.groupId, fireVpnGroupVisible, fireVpnVirtualGroupSelected) {
        if (groups.isEmpty() && !fireVpnGroupVisible) return@LaunchedEffect
        val selectedIndex = if (fireVpnGroupVisible && fireVpnVirtualGroupSelected) {
            groups.size
        } else {
            groups.indexOfFirst { it.id == uiState.selectedGroupId }.takeIf { it >= 0 } ?: 0
        }
        val locateRequested = !fireVpnVirtualGroupSelected && uiState.locateTarget?.groupId == uiState.selectedGroupId
        if ((!pagerState.isScrollInProgress || locateRequested) && pagerState.settledPage != selectedIndex) {
            pagerState.scrollToPage(selectedIndex)
        }
    }

    val latestGroups by rememberUpdatedState(groups)
    val latestFireVpnGroupVisible by rememberUpdatedState(fireVpnGroupVisible)
    // Height of the floating connection bar, so the server lists can scroll clear of it.
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(pagerState, fireVpnGroupVisible, groups.size) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val currentGroups = latestGroups
                fireVpnVirtualGroupSelected = latestFireVpnGroupVisible && page == currentGroups.size
                if (page in currentGroups.indices) {
                    onAction(MainAction.SelectGroup(currentGroups[page].id))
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
            text = { Text(stringResource(R.string.main_delete_selected_confirmation, deletableSelectedCount)) },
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
            initialCustomRawConfig = remember(guid) { MmkvManager.decodeServerRaw(guid) },
            onDismiss = { quickSettingsTarget = null },
            onSave = { updated, updatedCustomRawConfig ->
                mainViewModel.saveQuickServerSettings(guid, updated, updatedCustomRawConfig) {
                    val state = mainViewModel.uiState.value
                    if (state.isRunning && state.selectedGuid == guid) {
                        onAction(MainAction.RestartService)
                    }
                }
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
                    selectedCount = if (tab == MAIN_TAB_SERVERS && fireVpnVirtualGroupSelected) 0 else selectedServerGuids.size,
                    onClearSelection = { selectedServerGuids = emptySet() },
                    onSelectionAction = { action ->
                        when (action) {
                            MainSelectionAction.Copy -> {
                                mainViewModel.copySelectedServers(selectedServerGuids)
                                selectedServerGuids = emptySet()
                            }
                            MainSelectionAction.Delete -> {
                                if (deletableSelectedCount > 0) showDeleteSelectedConfirm = true
                                else mainViewModel.removeSelectedServers(selectedServerGuids)
                            }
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
                    title = if (tab == MAIN_TAB_SERVERS && fireVpnVirtualGroupSelected) {
                        stringResource(R.string.main_firevpn_group_title)
                    } else null,
                    showServerActions = tab != MAIN_TAB_SERVERS || !fireVpnVirtualGroupSelected,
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
                        val visibleGroupCount = groups.size + if (fireVpnGroupVisible) 1 else 0
                        if (visibleGroupCount > 1) {
                            GroupTabBar(
                                groups = groups,
                                selectedTabIndex = pagerState.currentPage.coerceIn(0, visibleGroupCount - 1),
                                mainViewModel = mainViewModel,
                                fireVpnGroupVisible = fireVpnGroupVisible,
                                onTabClick = { targetIndex ->
                                    scope.launch {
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
                            key = { page ->
                                groups.getOrNull(page)?.id
                                    ?: if (fireVpnGroupVisible && page == groups.size) "firevpn-fixed-group"
                                    else "group-page-$page"
                            }
                        ) { page ->
                            val group = groups.getOrNull(page)
                            val contentPadding = PaddingValues(
                                start = 0.dp,
                                top = 0.dp,
                                end = 0.dp,
                                bottom = bottomBarHeight + 8.dp
                            )
                            if (fireVpnGroupVisible && page == groups.size) {
                                FireVpnLocationsGroup(
                                    snapshot = fireVpnDashboardSnapshot,
                                    isLoading = fireVpnSnapshotLoading,
                                    isApplyingLocation = fireVpnLocationApplying,
                                    error = fireVpnLocationError,
                                    contentPadding = contentPadding,
                                    onRetry = { scope.launch { refreshFireVpnDashboardSnapshot() } },
                                    onSelectLocation = { country -> selectFireVpnLocation(country) },
                                )
                            } else if (group != null) {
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
                                    contentPadding = contentPadding
                                )
                            }
                        }
                    }
                }
                if (tab == MAIN_TAB_HOME) {
                    MainHome(
                        isRunning = isRunning,
                        isStartingConnection = uiState.isStartingConnection,
                        activeXrayGuid = uiState.connectionTestServerGuid,
                        selectedGuid = selectedGuid,
                        serverList = homeServers,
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
                        isVpnMode = mode == AppConfig.VPN,
                        allowLanSharing = allowLanSharing,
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
                        onToggleMode = {
                            if (mode == AppConfig.VPN && fireVpnState != FireVpnVpnService.STATE_STOPPED) {
                                onFireVpnDisconnect()
                            }
                            mode = if (mode == AppConfig.VPN) {
                                modeValues.getOrNull(1) ?: "Proxy only"
                            } else {
                                AppConfig.VPN
                            }
                        },
                        onToggleLanSharing = {
                            allowLanSharing = !allowLanSharing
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
                        onOpenFireVpnServers = {
                            if (fireVpnGroupVisible) {
                                openFireVpnServersRequest = false
                                fireVpnVirtualGroupSelected = true
                                tab = MAIN_TAB_SERVERS
                            } else {
                                openFireVpnServersRequest = true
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
                        sessionGeneration = fireVpnSessionGeneration,
                        isXrayRunning = isRunning,
                        onPrepare = onFireVpnPrepare,
                        onConnect = onFireVpnConnect,
                        onDisconnect = onFireVpnDisconnect,
                        bottomInset = bottomBarHeight,
                        connectRequest = fireVpnConnectRequested,
                        onConnectRequestConsumed = { fireVpnConnectRequested = false },
                        openServerSelectionRequest = openFireVpnServersRequest,
                        onServerSelectionRequestConsumed = { openFireVpnServersRequest = false },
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
