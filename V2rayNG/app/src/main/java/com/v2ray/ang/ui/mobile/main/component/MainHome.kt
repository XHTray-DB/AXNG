package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.ServersCache
import com.v2ray.ang.firevpn.FireVpnHomeStatus
import com.v2ray.ang.firevpn.FireVpnVpnService
import com.v2ray.ang.firevpn.fireVpnCountryFlag
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.SpeedtestManager
import com.v2ray.ang.util.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Home tab: status card, live speed, the big connect orb and a card for the selected server.
 * Tapping the server card opens the server list.
 */
@Composable
internal fun MainHome(
    isRunning: Boolean,
    isStartingConnection: Boolean,
    hasXrayConnectionTest: Boolean,
    selectedGuid: String?,
    serverList: List<ServersCache>,
    displayText: String,
    upBytesPerSec: Long,
    downBytesPerSec: Long,
    bottomInset: Dp,
    fireVpnState: String,
    fireVpnHomeStatus: FireVpnHomeStatus?,
    fireVpnTestRunning: Boolean,
    fireVpnTestFailed: Boolean,
    fireVpnTestReturned: Boolean,
    fireVpnConnectRequested: Boolean,
    selectedEngine: MainConnectionEngine,
    onSelectServer: (String) -> Unit,
    onSelectEngine: (MainConnectionEngine) -> Unit,
    onToggle: () -> Unit,
    onTest: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenFireVpnServers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val profile = serverList.firstOrNull { it.guid == selectedGuid }?.profile
        ?: remember(selectedGuid) { selectedGuid?.let { MmkvManager.decodeServerConfig(it) } }
    val storedDelay = remember(selectedGuid, displayText) {
        selectedGuid?.let { MmkvManager.decodeServerAffiliationInfo(it)?.testDelayMillis } ?: 0L
    }
    // Fall back to the number in the last status text ("... took 120ms").
    val delayMs = if (storedDelay > 0L) {
        storedDelay
    } else {
        Regex("(\\d+)\\s*ms", RegexOption.IGNORE_CASE).find(displayText)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    }
    val fireVpnActive = fireVpnState in setOf(
        FireVpnVpnService.STATE_STARTING,
        FireVpnVpnService.STATE_CONNECTING,
        FireVpnVpnService.STATE_CONNECTED,
        FireVpnVpnService.STATE_STOPPING,
    )
    val activeEngine = when {
        fireVpnState == FireVpnVpnService.STATE_CONNECTED -> MainConnectionEngine.FIREVPN
        isRunning -> MainConnectionEngine.XRAY
        fireVpnActive -> MainConnectionEngine.FIREVPN
        else -> null
    }
    val orbState = mainConnectOrbState(
        activeEngine = activeEngine,
        xrayStartPending = isStartingConnection,
        fireVpnStartPending = fireVpnState == FireVpnVpnService.STATE_STARTING ||
            fireVpnState == FireVpnVpnService.STATE_CONNECTING,
        fireVpnConnectRequested = fireVpnConnectRequested,
        fireVpnStopPending = fireVpnState == FireVpnVpnService.STATE_STOPPING,
        xrayPingReturned = hasXrayConnectionTest,
        fireVpnPingReturned = fireVpnTestReturned,
    )
    val displayEngine = activeEngine ?: selectedEngine
    val xrayActive = activeEngine == MainConnectionEngine.XRAY
    val speedRates = mainHomeSpeedRates(
        activeEngine = activeEngine,
        xrayUploadBytesPerSec = upBytesPerSec,
        xrayDownloadBytesPerSec = downBytesPerSec,
        fireVpnUploadBytesPerSec = fireVpnHomeStatus?.uploadRateBytesPerSecond ?: 0L,
        fireVpnDownloadBytesPerSec = fireVpnHomeStatus?.downloadRateBytesPerSecond ?: 0L,
    )
    // Xray exit data is fetched only while Xray owns the tunnel.
    var exitInfo by remember { mutableStateOf<SpeedtestManager.RemoteEndpointInfo?>(null) }
    LaunchedEffect(xrayActive, selectedGuid) {
        exitInfo = null
        if (xrayActive) {
            while (true) {
                exitInfo = withContext(Dispatchers.IO) {
                    runCatching { SpeedtestManager.getRemoteIPInfo() }.getOrNull()
                }
                delay(30_000)
            }
        }
    }
    val flag = if (displayEngine == MainConnectionEngine.FIREVPN) {
        fireVpnCountryFlag(fireVpnHomeStatus?.exitInfo?.countryCode)
    } else {
        fireVpnCountryFlag(exitInfo?.country)
    }
    val fireVpnExitIp = if (fireVpnState == FireVpnVpnService.STATE_CONNECTED) {
        preferredExitIp(fireVpnHomeStatus?.exitInfo?.ipv4, fireVpnHomeStatus?.exitInfo?.ipv6)
    } else ""
    val ipText = exitIpForDisplay(xrayActive, exitInfo?.ipv4, exitInfo?.ipv6 ?: exitInfo?.ipAddress)
    // Measure the Xray connection once after it comes up; never test through the wrong engine.
    LaunchedEffect(xrayActive) {
        if (xrayActive) {
            delay(2000)
            onTest()
        }
    }
    val serverName = if (displayEngine == MainConnectionEngine.XRAY) {
        profile?.remarks.orEmpty().ifEmpty { stringResource(R.string.main_home_no_server_selected) }
    } else {
        "FireVPN"
    }
    val actionLabel = when {
        orbState == MainConnectOrbState.CONNECTING -> stringResource(R.string.main_home_connecting)
        activeEngine == null -> stringResource(R.string.main_home_connect)
        activeEngine == selectedEngine -> stringResource(R.string.main_home_disconnect)
        else -> stringResource(R.string.main_home_switch_to, selectedEngine.label)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = bottomInset + 8.dp)
    ) {
        MainSpeedCards(
            upBytesPerSec = speedRates.upBytesPerSec,
            downBytesPerSec = speedRates.downBytesPerSec
        )
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val orbSize = minOf(maxWidth, maxHeight, 360.dp)
            MainConnectOrb(
                state = orbState,
                onToggle = onToggle,
                actionLabel = actionLabel,
                modifier = Modifier.size(orbSize)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MainEngineSelector(selected = selectedEngine, onSelect = onSelectEngine)
        }
        Spacer(Modifier.height(8.dp))

        MainHomeServerSwitcher(
            engine = displayEngine,
            serverName = serverName,
            flag = flag,
            servers = serverList,
            selectedGuid = selectedGuid,
            xrayDelayMs = delayMs,
            xrayExitIp = ipText,
            fireVpnState = fireVpnState,
            fireVpnStatus = fireVpnHomeStatus,
            fireVpnTestRunning = fireVpnTestRunning,
            fireVpnTestFailed = fireVpnTestFailed,
            fireVpnTestReturned = fireVpnTestReturned,
            fireVpnExitIp = fireVpnExitIp,
            isConnected = activeEngine == displayEngine,
            onSelectServer = onSelectServer,
            onOpenServers = if (displayEngine == MainConnectionEngine.XRAY) onOpenServers else onOpenFireVpnServers,
            onTest = onTest,
        )
    }
}

@Composable
private fun MainHomeServerSwitcher(
    engine: MainConnectionEngine,
    serverName: String,
    flag: String,
    servers: List<ServersCache>,
    selectedGuid: String?,
    xrayDelayMs: Long,
    xrayExitIp: String,
    fireVpnState: String,
    fireVpnStatus: FireVpnHomeStatus?,
    fireVpnTestRunning: Boolean,
    fireVpnTestFailed: Boolean,
    fireVpnTestReturned: Boolean,
    fireVpnExitIp: String,
    isConnected: Boolean,
    onSelectServer: (String) -> Unit,
    onOpenServers: () -> Unit,
    onTest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    var menuExpanded by remember(engine) { mutableStateOf(false) }
    val accent by animateColorAsState(
        targetValue = if (engine == MainConnectionEngine.XRAY) colors.primary else colors.secondary,
        animationSpec = tween(durationMillis = 360),
        label = "home-server-switcher-accent",
    )
    val connectionTest = fireVpnStatus?.lastConnectionTest.takeIf { fireVpnTestReturned }
    val latencyText = if (engine == MainConnectionEngine.XRAY) {
        if (xrayDelayMs > 0L) "$xrayDelayMs ms" else "—"
    } else {
        when {
            fireVpnTestRunning -> stringResource(R.string.main_home_testing)
            fireVpnTestFailed || connectionTest?.ok == false -> stringResource(R.string.main_home_failed)
            connectionTest?.ok == true -> "${connectionTest.totalMs} ms"
            fireVpnState == FireVpnVpnService.STATE_CONNECTED -> stringResource(R.string.main_home_tap_to_test)
            else -> "—"
        }
    }
    val latencyColor = when {
        fireVpnTestRunning -> colors.primary
        fireVpnTestFailed || connectionTest?.ok == false -> colors.error
        (engine == MainConnectionEngine.XRAY && xrayDelayMs > 0L) || connectionTest?.ok == true -> colors.secondary
        else -> colors.onSurfaceVariant
    }
    val exitIp = if (engine == MainConnectionEngine.XRAY) xrayExitIp else fireVpnExitIp
    val ipFallback = if (isConnected) stringResource(R.string.main_home_checking) else "—"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (engine == MainConnectionEngine.XRAY && servers.isNotEmpty()) {
                        menuExpanded = true
                    } else {
                        onOpenServers()
                    }
                }
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (flag.isNotEmpty()) {
                    Text(text = flag, style = MaterialTheme.typography.titleMedium)
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_globe_24dp),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(targetState = serverName, label = "home-server-name") { name ->
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = stringResource(
                        if (engine == MainConnectionEngine.XRAY) R.string.main_home_select_xray_server
                        else R.string.main_home_open_firevpn_servers,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(text = "⌄", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceVariant)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(
                        enabled = isConnected && (engine == MainConnectionEngine.XRAY ||
                            (fireVpnState == FireVpnVpnService.STATE_CONNECTED && !fireVpnTestRunning)),
                        onClick = onTest,
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(stringResource(R.string.main_home_latency), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(
                    text = latencyText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = latencyColor,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.main_home_ip), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(
                    text = exitIp.ifEmpty { ipFallback },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (exitIp.isNotEmpty()) colors.secondary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            servers.forEach { server ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = server.profile.remarks.ifBlank { server.guid },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        if (server.guid != selectedGuid) onSelectServer(server.guid)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.main_home_all_servers)) },
                onClick = {
                    menuExpanded = false
                    onOpenServers()
                },
            )
        }
    }
}

@Composable
private fun MainFireVpnExitDetailRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.width(86.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MainEngineSelector(
    selected: MainConnectionEngine,
    onSelect: (MainConnectionEngine) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MainConnectionEngine.entries.forEach { engine ->
            val isSelected = engine == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) colors.primary else Color.Transparent)
                    .clickable { onSelect(engine) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = engine.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** Prefer a live, valid IPv6 exit address, falling back to IPv4. */
internal fun preferredExitIp(ipv4: String?, ipv6: String?): String {
    val validIpv6 = ipv6?.trim()?.takeIf { it.contains(':') && Utils.isPureIpAddress(it) }
    if (validIpv6 != null) return validIpv6
    return ipv4?.trim()?.takeIf { !it.contains(':') && Utils.isPureIpAddress(it) }.orEmpty()
}

/** Show only a live, syntactically valid proxy exit IP; never substitute the selected server address. */
internal fun exitIpForDisplay(isRunning: Boolean, ipv4: String?, ipv6: String?): String =
    if (isRunning) preferredExitIp(ipv4, ipv6) else ""

/** Compatibility overload for sources that provide a single untyped IP value. */
internal fun exitIpForDisplay(isRunning: Boolean, candidate: String?): String =
    exitIpForDisplay(
        isRunning = isRunning,
        ipv4 = candidate?.takeIf { !it.contains(':') },
        ipv6 = candidate?.takeIf { it.contains(':') },
    )

internal fun fireVpnConnectionLabel(state: String): String = when (state) {
    FireVpnVpnService.STATE_CONNECTED -> "Connected"
    FireVpnVpnService.STATE_CONNECTING,
    FireVpnVpnService.STATE_STARTING -> "Connecting…"
    FireVpnVpnService.STATE_STOPPING -> "Disconnecting…"
    FireVpnVpnService.STATE_READY -> "Ready"
    FireVpnVpnService.STATE_ERROR -> "Needs attention"
    else -> "Not connected"
}

internal fun mainConnectionStatusText(
    xrayRunning: Boolean,
    fireVpnState: String,
    selectedEngine: MainConnectionEngine,
    xrayStatus: String,
): String = when {
    fireVpnState == FireVpnVpnService.STATE_CONNECTED && selectedEngine == MainConnectionEngine.XRAY ->
        "FireVPN is active; tap to switch to Xray."
    fireVpnState == FireVpnVpnService.STATE_CONNECTED -> "FireVPN is connected."
    xrayRunning && selectedEngine == MainConnectionEngine.FIREVPN -> "Xray is active; tap to switch to FireVPN."
    xrayRunning -> xrayStatus
    fireVpnState == FireVpnVpnService.STATE_STOPPING -> "FireVPN is disconnecting…"
    fireVpnState == FireVpnVpnService.STATE_CONNECTING || fireVpnState == FireVpnVpnService.STATE_STARTING ->
        "FireVPN is connecting…"
    fireVpnState == FireVpnVpnService.STATE_READY -> "FireVPN is ready to connect."
    fireVpnState == FireVpnVpnService.STATE_ERROR -> "FireVPN needs attention. Open its tab for details."
    selectedEngine == MainConnectionEngine.XRAY -> xrayStatus
    else -> "FireVPN is not connected."
}

/** Small "Pro" pill with a crown, like the reference design. */
@Composable
private fun ProBadge(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(colors.primaryContainer)
            .border(1.dp, colors.primary.copy(alpha = 0.7f), shape)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Pro", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(colors.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_crown_24dp),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
