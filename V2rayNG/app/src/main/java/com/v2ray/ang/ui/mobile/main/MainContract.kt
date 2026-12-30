package com.v2ray.ang.ui.mobile.main

import android.graphics.Bitmap
import com.v2ray.ang.dto.ConnectionTestResult
import com.v2ray.ang.dto.GroupMapItem
import com.v2ray.ang.dto.LocateTarget
import com.v2ray.ang.dto.RealPingResult
import com.v2ray.ang.dto.entities.ProfileItem
import java.util.UUID

/** Locale-neutral state formatted only when it reaches the main UI. */
sealed interface MainStatus {
    data object Disconnected : MainStatus
    data object Connected : MainStatus
    data object Testing : MainStatus
    data class TestProgress(val progress: String) : MainStatus
    data class ConnectionTest(val result: ConnectionTestResult) : MainStatus
}

/**
 * Main UI state
 */
data class MainUiState(
    val groups: List<GroupMapItem> = emptyList(),
    val selectedGroupId: String = "",
    val selectedGuid: String? = null,
    val isRunning: Boolean = false,
    val isStartingConnection: Boolean = false,
    val hasConnectionTest: Boolean = false,
    val isTesting: Boolean = false,
    val status: MainStatus = MainStatus.Disconnected,
    val connectionTestServerGuid: String? = null,
    val searchQuery: String = "",
    val locateTarget: LocateTarget? = null,
    val confirmRemove: Boolean = false,
    val doubleColumnDisplay: Boolean = false,
    val shareQRCodeBitmap: Bitmap? = null
)

/**
 * All possible user interaction intents
 */
sealed interface MainAction {
    data object Initialize : MainAction
    data object RefreshGroups : MainAction
    data object ToggleService : MainAction
    data object TestCurrentServer : MainAction
    data object TestAllServers : MainAction
    data object TestRealAllServers : MainAction
    data object RemoveAllServers : MainAction
    data object RemoveDuplicateServers : MainAction
    data object RemoveInvalidServers : MainAction
    data object SortByTestResults : MainAction
    data object UpdateSubscriptions : MainAction
    data object ExportAll : MainAction

    data object ImportQRcode : MainAction
    data object ImportClipboard : MainAction
    data object ImportConfigLocal : MainAction
    data class ImportManually(val type: Int) : MainAction
    data object RestartService : MainAction
    data object LocateSelectedServer : MainAction

    data class SelectGroup(val groupId: String) : MainAction
    data class SelectServer(val guid: String) : MainAction
    data class RemoveServer(val guid: String) : MainAction
    data class EditServer(val guid: String, val profile: ProfileItem) : MainAction
    data class Search(val query: String) : MainAction
    data class ShareQRCode(val guid: String) : MainAction
    data class ShareClipboard(val guid: String) : MainAction
    data class ShareFullContent(val guid: String) : MainAction
    data object DismissQRCodeDialog : MainAction

    data class ImportBatchConfig(val configText: String) : MainAction

    data class LocateHandled(val target: LocateTarget) : MainAction
    data class MoveServer(
        val groupId: String,
        val fromGuid: String,
        val toGuid: String,
        val selectedGuids: Set<String> = emptySet(),
    ) : MainAction
    data object Exit : MainAction
}

/**
 * Events received from background V2Ray Core and Test services
 */
sealed class MainServiceEvent {
    data class StateRunning(val guid: String? = null) : MainServiceEvent()
    data object StateNotRunning : MainServiceEvent()
    data class StateStartSuccess(val guid: String? = null) : MainServiceEvent()
    data class StateStartFailure(val message: String? = null) : MainServiceEvent()
    data object StateStopSuccess : MainServiceEvent()
    data class MeasureDelayResult(val result: ConnectionTestResult, val requestId: String) : MainServiceEvent()
    data class MeasureDelayCancelled(val requestId: String) : MainServiceEvent()
    data class MeasureConfigSuccess(val result: RealPingResult, val requestId: String) : MainServiceEvent()
    data class MeasureConfigNotify(val progress: String, val requestId: String) : MainServiceEvent()
    data class MeasureConfigFinish(val requestId: String) : MainServiceEvent()
    data class MeasureConfigCancelled(val requestId: String) : MainServiceEvent()
    data object SubUpdateFinish : MainServiceEvent()
}

/** Main-thread request ownership; a late reply must not complete a newer test. */
internal enum class MainBulkTestPurpose { STANDARD, RECOMMEND_TCP, RECOMMEND_REAL }

internal class MainTestRequests {
    data class Bulk(
        val id: String,
        val groupId: String,
        val onlyTcp: Boolean,
        val targetGuids: List<String>,
        val snapshotGuids: List<String>,
        val purpose: MainBulkTestPurpose,
        val resultMillisByGuid: MutableMap<String, Long> = linkedMapOf(),
    )

    private var current: String? = null
    private var currentServerGuid: String? = null
    var bulk: Bulk? = null
        private set
    val isTesting: Boolean get() = current != null || bulk != null

    fun beginCurrent(serverGuid: String? = null): String = UUID.randomUUID().toString().also {
        current = it
        currentServerGuid = serverGuid
    }

    fun isCurrent(id: String): Boolean = id == current

    fun serverGuidForCurrent(id: String): String? = currentServerGuid.takeIf { id == current }

    fun completeCurrent(id: String): Boolean {
        if (id != current) return false
        current = null
        currentServerGuid = null
        return true
    }

    fun invalidateCurrent() {
        current = null
        currentServerGuid = null
    }

    fun beginBulk(
        groupId: String,
        onlyTcp: Boolean = false,
        targetGuids: List<String> = emptyList(),
        purpose: MainBulkTestPurpose = MainBulkTestPurpose.STANDARD,
        snapshotGuids: List<String> = targetGuids,
    ): Bulk = Bulk(
        id = UUID.randomUUID().toString(),
        groupId = groupId,
        onlyTcp = onlyTcp,
        targetGuids = targetGuids.toList(),
        snapshotGuids = snapshotGuids.toList(),
        purpose = purpose,
    ).also { bulk = it }

    fun completeBulk(id: String): Bulk? {
        val request = bulk?.takeIf { it.id == id } ?: return null
        bulk = null
        return request
    }

    fun cancelBulk() {
        bulk = null
    }
}

internal data class ServerTestDelays(val realPingMillis: Long, val tcpPingMillis: Long)

internal fun updateServerTestDelays(
    current: ServerTestDelays,
    resultMillis: Long,
    onlyTcp: Boolean,
): ServerTestDelays = if (onlyTcp) {
    current.copy(tcpPingMillis = resultMillis)
} else {
    current.copy(realPingMillis = resultMillis)
}

internal fun clearServerTestDelayForTarget(
    current: ServerTestDelays,
    isTarget: Boolean,
    onlyTcp: Boolean,
): ServerTestDelays = if (isTarget) {
    updateServerTestDelays(current, resultMillis = 0L, onlyTcp = onlyTcp)
} else {
    current
}

internal fun selectServerTestTargets(availableGuids: List<String>, selectedGuids: Set<String>): List<String> =
    availableGuids.filter { it in selectedGuids }

internal fun sortServerGuidsByPing(
    targetGuids: List<String>,
    pingResults: Map<String, Long>,
): List<String> = targetGuids.withIndex()
    .sortedWith(
        compareBy<IndexedValue<String>> { entry ->
            pingResults[entry.value]?.takeIf { it >= 0L } ?: Long.MAX_VALUE
        }.thenBy { it.index },
    )
    .map { it.value }

internal fun fastestSuccessfulServerGuid(
    targetGuids: List<String>,
    realPingResults: Map<String, Long>,
): String? = sortServerGuidsByPing(targetGuids, realPingResults)
    .firstOrNull { guid -> realPingResults[guid]?.let { it >= 0L } == true }
