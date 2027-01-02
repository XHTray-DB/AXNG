package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.v2ray.ang.R
import com.v2ray.ang.core.AetherRunner
import com.v2ray.ang.dto.LocateTarget
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.dto.entities.ServersCache
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.isComplexType
import com.v2ray.ang.extension.moveItems
import com.v2ray.ang.extension.nullIfBlank
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.ui.mobile.compose.ItemDivider
import com.v2ray.ang.ui.mobile.compose.ReorderableGridItem
import com.v2ray.ang.ui.mobile.compose.ReorderableListItem
import com.v2ray.ang.ui.mobile.compose.reorderableDragHandle
import com.v2ray.ang.ui.mobile.compose.verticalScrollbar
import com.v2ray.ang.ui.mobile.main.MainAction
import com.v2ray.ang.vm.MainViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.abs

internal data class ServerRowUiModel(
    val guid: String,
    val profile: ProfileItem,
    val remarks: String,
    val statistics: String,
    val typeDescription: String,
    val testDelayMillis: Long,
    val tcpTestDelayMillis: Long,
    val subscriptionBadge: String,
    val showTcpTestResult: Boolean = true,
)

internal data class ServerGroupUiState(
    val servers: List<ServersCache> = emptyList(),
    val rows: List<ServerRowUiModel> = emptyList(),
    val isFiltered: Boolean = false,
) {
    fun canReorder(groupId: String, searchQuery: String): Boolean =
        groupId.isNotEmpty() && searchQuery.isEmpty() && !isFiltered

    fun moveServer(
        fromGuid: String,
        toGuid: String,
        selectedGuids: Set<String> = setOf(fromGuid),
    ): ServerGroupUiState? {
        if (isFiltered) return null
        val movedServers = servers.toMutableList()
        val movedRows = rows.toMutableList()
        if (!movedServers.moveItems(selectedGuids, fromGuid, toGuid) { it.guid }) return null
        if (!movedRows.moveItems(selectedGuids, fromGuid, toGuid) { it.guid }) return null
        return ServerGroupUiState(
            servers = movedServers,
            rows = movedRows,
        )
    }
}

internal fun buildServerRowUiModel(
    server: ServersCache,
    subscriptionRemarks: String,
): ServerRowUiModel {
    val profile = server.profile
    val aetherEndpointText = if (profile.configType == EConfigType.AETHER) {
        AetherRunner.configuredEndpointText(profile)
    } else {
        null
    }
    return ServerRowUiModel(
        guid = server.guid,
        profile = profile,
        remarks = profile.remarks,
        statistics = if (profile.configType == EConfigType.AETHER) {
            aetherEndpointText.orEmpty()
        } else {
            profile.description.nullIfBlank() ?: AngConfigManager.generateDescription(profile)
        },
        typeDescription = serverProtocolDescription(profile),
        testDelayMillis = server.testDelayMillis,
        tcpTestDelayMillis = server.tcpTestDelayMillis,
        subscriptionBadge = subscriptionRemarks.firstOrNull()?.toString().orEmpty(),
        showTcpTestResult = profile.configType != EConfigType.AETHER || aetherEndpointText != null,
    )
}

private fun serverProtocolDescription(profile: ProfileItem): String {
    if (profile.configType.isComplexType()) return profile.configType.name
    val parts = mutableListOf(profile.configType.name)
    profile.network?.let { network ->
        if (network.isNotBlank() && !network.equals("tcp", ignoreCase = true)) {
            parts.add(network)
        }
    }
    profile.security?.let { security ->
        if (security.isNotBlank()) {
            parts.add(
                if (profile.insecure == true && security.equals("tls", ignoreCase = true)) {
                    "$security insecure"
                } else {
                    security
                }
            )
        }
    }
    return parts.joinToString(" / ")
}

@Composable
fun GroupPagerPage(
    groupId: String,
    mainViewModel: MainViewModel,
    selectedGuid: String?,
    locateTarget: LocateTarget?,
    doubleColumnDisplay: Boolean,
    searchQuery: String,
    selectedServerGuids: Set<String>,
    onSelectServer: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onTestPing: (String, Boolean) -> Unit,
    onQuickSettings: (String, ProfileItem) -> Unit,
    onEditServer: (String, ProfileItem) -> Unit,
    onShareServer: (String, ProfileItem) -> Unit,
    onMoreServer: (String, ProfileItem) -> Unit,
    contentPadding: PaddingValues
) {
    val groupStateFlow = remember(groupId) {
        mainViewModel.serverGroupState(groupId)
    }
    val groupState by groupStateFlow.collectAsStateWithLifecycle()
    val canReorder = groupState.canReorder(groupId, searchQuery)
    val groupLocateTarget = locateTarget?.takeIf { it.groupId == groupId }
    val actions = remember(
        onSelectServer,
        onToggleSelection,
        onTestPing,
        onQuickSettings,
        onEditServer,
        onShareServer,
        onMoreServer,
    ) {
        ServerRowActions(
            select = onSelectServer,
            toggleSelection = onToggleSelection,
            testPing = onTestPing,
            quickSettings = onQuickSettings,
            edit = onEditServer,
            share = onShareServer,
            more = onMoreServer,
        )
    }

    ServerListPage(
        rows = groupState.rows,
        selectedGuid = selectedGuid,
        selectedServerGuids = selectedServerGuids,
        locateTarget = groupLocateTarget,
        canReorder = canReorder,
        doubleColumnDisplay = doubleColumnDisplay,
        actions = actions,
        onLocateHandled = { groupLocateTarget?.let { mainViewModel.onAction(MainAction.LocateHandled(it)) } },
        onMoveServer = { from, to, movingGuids ->
            mainViewModel.onAction(MainAction.MoveServer(groupId, from, to, movingGuids))
        },
        contentPadding = contentPadding
    )
}

private class ServerRowActions(
    val select: (String) -> Unit,
    val toggleSelection: (String) -> Unit,
    val testPing: (String, Boolean) -> Unit,
    val quickSettings: (String, ProfileItem) -> Unit,
    val edit: (String, ProfileItem) -> Unit,
    val share: (String, ProfileItem) -> Unit,
    val more: (String, ProfileItem) -> Unit,
)

@Composable
private fun ServerListPage(
    rows: List<ServerRowUiModel>,
    selectedGuid: String?,
    selectedServerGuids: Set<String>,
    locateTarget: LocateTarget?,
    canReorder: Boolean,
    doubleColumnDisplay: Boolean,
    actions: ServerRowActions,
    onLocateHandled: () -> Unit,
    onMoveServer: (String, String, Set<String>) -> Unit,
    contentPadding: PaddingValues
) {
    fun move(from: Any?, to: Any?) {
        if (from is String && to is String) {
            val groupGuids = rows.mapTo(mutableSetOf()) { it.guid }
            val movingGuids = selectedServerGuids.filterTo(mutableSetOf()) { it in groupGuids }
            onMoveServer(from, to, if (from in movingGuids) movingGuids else setOf(from))
        }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    if (doubleColumnDisplay) {
        val reorderableGridState = if (canReorder) {
            rememberReorderableLazyGridState(gridState) { from, to ->
                move(from.key, to.key)
            }
        } else null

        LocateTargetEffect(locateTarget, rows, gridState, onLocateHandled)

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .verticalScrollbar(gridState),
            contentPadding = contentPadding
        ) {
            itemsIndexed(items = rows, key = { _, item -> item.guid }) { _, row ->
                val content: @Composable (Modifier) -> Unit = { dragHandleModifier ->
                    ServerItemColumn(
                        row = row,
                        isSelected = row.guid == selectedGuid,
                        isMultiSelected = row.guid in selectedServerGuids,
                        selectionMode = selectedServerGuids.isNotEmpty(),
                        canReorder = canReorder,
                        dragHandleModifier = dragHandleModifier,
                        doubleColumnDisplay = true,
                        actions = actions
                    )
                }
                if (canReorder && reorderableGridState != null) {
                    ReorderableItem(
                        reorderableGridState,
                        key = row.guid
                    ) { isDragging ->
                        val dragHandleModifier = with(this as ReorderableCollectionItemScope) {
                            reorderableDragHandle()
                        }
                        androidx.compose.material3.Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shadowElevation = if (isDragging) 4.dp else 0.dp,
                        ) { content(dragHandleModifier) }
                    }
                } else {
                    content(Modifier)
                }
            }
        }
    } else {
        val reorderableState = if (canReorder) {
            rememberReorderableLazyListState(listState) { from, to ->
                move(from.key, to.key)
            }
        } else null

        LocateTargetEffect(locateTarget, rows, listState, onLocateHandled)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .verticalScrollbar(listState),
            contentPadding = contentPadding
        ) {
            itemsIndexed(items = rows, key = { _, item -> item.guid }) { _, row ->
                if (canReorder && reorderableState != null) {
                    ReorderableItem(
                        reorderableState,
                        key = row.guid
                    ) { isDragging ->
                        val itemScope = this
                        val dragHandleModifier = with(itemScope as ReorderableCollectionItemScope) {
                            reorderableDragHandle()
                        }
                        androidx.compose.material3.Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shadowElevation = if (isDragging) 4.dp else 0.dp,
                        ) {
                            Column {
                                ServerItemRow(
                                    row = row,
                                    isSelected = row.guid == selectedGuid,
                                    isMultiSelected = row.guid in selectedServerGuids,
                                    selectionMode = selectedServerGuids.isNotEmpty(),
                                    canReorder = canReorder,
                                    dragHandleModifier = dragHandleModifier,
                                    actions = actions
                                )
                                Spacer(Modifier.height(0.dp))
                            }
                        }
                    }
                } else {
                    ServerItemRow(
                        row = row,
                        isSelected = row.guid == selectedGuid,
                        isMultiSelected = row.guid in selectedServerGuids,
                        selectionMode = selectedServerGuids.isNotEmpty(),
                        canReorder = canReorder,
                        dragHandleModifier = Modifier,
                        actions = actions
                    )
                    Spacer(Modifier.height(0.dp))
                }
            }
        }
    }
}

@Composable
private fun LocateTargetEffect(
    target: LocateTarget?,
    rows: List<ServerRowUiModel>,
    state: LazyListState,
    onHandled: () -> Unit,
) {
    if (target == null) return
    LaunchedEffect(target, rows) {
        val index = rows.indexOfFirst { it.guid == target.serverGuid }
        if (index < 0) return@LaunchedEffect
        val offset = if (index == 0) 0 else -state.layoutInfo.viewportSize.height / 3
        state.scrollToItem(index, offset)
        onHandled()
    }
}

@Composable
private fun LocateTargetEffect(
    target: LocateTarget?,
    rows: List<ServerRowUiModel>,
    state: LazyGridState,
    onHandled: () -> Unit,
) {
    if (target == null) return
    LaunchedEffect(target, rows) {
        val index = rows.indexOfFirst { it.guid == target.serverGuid }
        if (index < 0) return@LaunchedEffect
        val offset = if (index == 0) 0 else -state.layoutInfo.viewportSize.height / 3
        state.scrollToItem(index, offset)
        onHandled()
    }
}

@Composable
private fun ServerItemRow(
    row: ServerRowUiModel,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    selectionMode: Boolean,
    canReorder: Boolean,
    dragHandleModifier: Modifier,
    actions: ServerRowActions
) {
    ServerListItem(
        row = row,
        isSelected = isSelected,
        isMultiSelected = isMultiSelected,
        selectionMode = selectionMode,
        canReorder = canReorder,
        dragHandleModifier = dragHandleModifier,
        doubleColumnDisplay = false,
        actions = actions
    )
}

@Composable
private fun ServerItemColumn(
    row: ServerRowUiModel,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    selectionMode: Boolean,
    canReorder: Boolean,
    dragHandleModifier: Modifier,
    doubleColumnDisplay: Boolean,
    actions: ServerRowActions
) {
    Column {
        ServerListItem(
            row = row,
            isSelected = isSelected,
            isMultiSelected = isMultiSelected,
            selectionMode = selectionMode,
            canReorder = canReorder,
            dragHandleModifier = dragHandleModifier,
            doubleColumnDisplay = doubleColumnDisplay,
            actions = actions
        )
        Spacer(Modifier.height(0.dp))
    }
}

@Composable
private fun ServerListItem(
    row: ServerRowUiModel,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    selectionMode: Boolean,
    canReorder: Boolean,
    dragHandleModifier: Modifier,
    doubleColumnDisplay: Boolean,
    actions: ServerRowActions
) {
    val tcpResult = if (row.tcpTestDelayMillis == 0L) "—"
    else stringResource(R.string.server_test_delay_value, row.tcpTestDelayMillis)
    val realResult = if (row.testDelayMillis == 0L) "—"
    else stringResource(R.string.server_test_delay_value, row.testDelayMillis)
    val selectedStateDescription = if (isSelected || isMultiSelected) {
        stringResource(R.string.acc_selected_server)
    } else {
        null
    }
    val itemShape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(itemShape)
            .background(
                if (isMultiSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                else if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceContainer
            )
            .border(
                1.dp,
                if (isMultiSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
                else if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outlineVariant,
                itemShape
            )
            .height(IntrinsicSize.Min)
            .semantics {
                if (selectedStateDescription != null) {
                    stateDescription = selectedStateDescription
                }
            }
            .combinedClickable(
                onClick = {
                    if (selectionMode) actions.toggleSelection(row.guid) else actions.select(row.guid)
                },
                onLongClick = { actions.toggleSelection(row.guid) },
            )
    ) {
        Box(
            Modifier
                .width(10.dp)
                .fillMaxHeight()
        ) {
            if (isSelected) {
                Row {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .padding(vertical = 10.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(row.remarks, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Paragraph), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (selectionMode) {
                    if (isMultiSelected) {
                        Icon(
                            painterResource(R.drawable.ic_action_done),
                            stringResource(R.string.acc_selected_server),
                            Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (canReorder && isMultiSelected) {
                        Icon(
                            painterResource(R.drawable.ic_drag_handle_24dp),
                            stringResource(R.string.main_reorder_selected_servers),
                            Modifier.size(32.dp).then(dragHandleModifier),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (doubleColumnDisplay) {
                    IconButton(onClick = { actions.more(row.guid, row.profile) }, Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_more_vert_24dp),
                            stringResource(R.string.acc_more),
                            Modifier.size(24.dp)
                        )
                    }
                } else {
                    IconButton(onClick = { actions.share(row.guid, row.profile) }, Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_share_24dp),
                            stringResource(R.string.title_configuration_share),
                            Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = { actions.edit(row.guid, row.profile) }, Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_edit_24dp),
                            stringResource(R.string.acc_edit),
                            Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = { actions.testPing(row.guid, false) }, Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_speedometer_24dp),
                            stringResource(R.string.title_real_ping_all_server),
                            Modifier.size(22.dp),
                        )
                    }
                    if (row.showTcpTestResult) {
                        IconButton(onClick = { actions.testPing(row.guid, true) }, Modifier.size(36.dp)) {
                            Icon(
                                painterResource(R.drawable.ic_arrow_forward_24dp),
                                stringResource(R.string.title_ping_all_server),
                                Modifier.size(22.dp),
                            )
                        }
                    }
                    IconButton(onClick = { actions.quickSettings(row.guid, row.profile) }, Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_upward_24dp),
                            stringResource(R.string.main_quick_settings),
                            Modifier.size(24.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (row.subscriptionBadge.isNotBlank()) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)), Alignment.Center
                    ) {
                        Text(row.subscriptionBadge.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    row.statistics,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    row.typeDescription,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                if (row.showTcpTestResult) Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (row.showTcpTestResult) {
                        Column {
                            Text(
                                stringResource(R.string.main_tcp_delay_short),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                tcpResult,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (row.tcpTestDelayMillis < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            stringResource(R.string.main_real_delay_short),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            realResult,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (row.testDelayMillis < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

internal suspend fun PagerState.navigateToPageOptimized(
    targetPage: Int,
    animateAdjacentPage: Boolean = true
) {
    if (pageCount <= 0) return
    val target = targetPage.coerceIn(0, pageCount - 1)
    val current = settledPage.coerceIn(0, pageCount - 1)
    if (target == current) return

    if (abs(target - current) == 1 && animateAdjacentPage) {
        animateScrollToPage(target)
    } else {
        scrollToPage(target)
    }
}
