package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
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
    onSelectEngine: (MainConnectionEngine) -> Unit,
    onToggle: () -> Unit,
    onTest: () -> Unit,
    onOpenServers: () -> Unit,
    onProClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val profile = remember(selectedGuid) { selectedGuid?.let { MmkvManager.decodeServerConfig(it) } }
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
                delay(10_000)
            }
        }
    }
    val flag = if (displayEngine == MainConnectionEngine.FIREVPN) {
        fireVpnCountryFlag(fireVpnHomeStatus?.exitInfo?.countryCode)
    } else {
        fireVpnCountryFlag(exitInfo?.country)
    }
    val fireVpnIpv4 = if (fireVpnState == FireVpnVpnService.STATE_CONNECTED) {
        fireVpnHomeStatus?.exitInfo?.ipv4?.takeIf(Utils::isPureIpAddress).orEmpty()
    } else {
        ""
    }
    val fireVpnIpv6 = if (fireVpnState == FireVpnVpnService.STATE_CONNECTED) {
        fireVpnHomeStatus?.exitInfo?.ipv6?.takeIf(Utils::isPureIpAddress).orEmpty()
    } else {
        ""
    }
    val fireVpnCountryText = if (fireVpnState == FireVpnVpnService.STATE_CONNECTED) {
        listOf(flag, fireVpnHomeStatus?.exitInfo?.countryName.orEmpty())
            .filter(String::isNotBlank)
            .joinToString(" ")
            .ifBlank { "Checking…" }
    } else {
        "—"
    }
    val ipText = exitIpForDisplay(xrayActive, exitInfo?.ipAddress)
    // Measure the Xray connection once after it comes up; never test through the wrong engine.
    LaunchedEffect(xrayActive) {
        if (xrayActive) {
            delay(2000)
            onTest()
        }
    }
    val serverName = if (displayEngine == MainConnectionEngine.XRAY) {
        profile?.remarks.orEmpty().ifEmpty { "No server selected" }
    } else {
        "FireVPN"
    }
    val homeStatusText = when {
        isStartingConnection -> "Xray is starting…"
        fireVpnConnectRequested -> "FireVPN is starting…"
        else -> mainConnectionStatusText(isRunning, fireVpnState, selectedEngine, displayText)
    }
    val cardShape = RoundedCornerShape(24.dp)
    val actionLabel = when {
        orbState == MainConnectOrbState.CONNECTING -> "Connecting…"
        activeEngine == null -> "Connect"
        activeEngine == selectedEngine -> "Disconnect"
        else -> "Switch to ${selectedEngine.label}"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = bottomInset + 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MainStatusHeader(isRunning = activeEngine != null, modifier = Modifier.weight(1f))
            ProBadge(onClick = onProClick)
        }
        Spacer(Modifier.height(10.dp))
        MainSpeedCards(
            upBytesPerSec = speedRates.upBytesPerSec,
            downBytesPerSec = speedRates.downBytesPerSec
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val orbSize = minOf(maxWidth, maxHeight, 320.dp)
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Connect using",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            MainEngineSelector(selected = selectedEngine, onSelect = onSelectEngine)
        }

        Text(
            text = homeStatusText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = selectedEngine == MainConnectionEngine.XRAY && isRunning, onClick = onTest)
                .padding(vertical = 6.dp)
        )
        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant, cardShape)
                .clickable(onClick = onOpenServers)
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.18f))
                        .border(1.dp, colors.primary.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (flag.isNotEmpty()) {
                        Text(text = flag, style = MaterialTheme.typography.titleLarge)
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_globe_24dp),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = serverName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (displayEngine == MainConnectionEngine.XRAY) "Select Xray server" else "Open FireVPN server settings",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(text = "›", style = MaterialTheme.typography.headlineMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            if (displayEngine == MainConnectionEngine.XRAY) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Latency", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(
                            text = if (delayMs > 0L) "$delayMs MS" else "—",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.secondary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Exit IP", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(
                            text = ipText.ifEmpty { "—" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Connection", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(
                            text = fireVpnConnectionLabel(fireVpnState),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = when (fireVpnState) {
                                FireVpnVpnService.STATE_CONNECTED -> colors.secondary
                                FireVpnVpnService.STATE_STARTING,
                                FireVpnVpnService.STATE_CONNECTING,
                                FireVpnVpnService.STATE_STOPPING -> colors.primary
                                else -> colors.error
                            },
                        )
                    }
                    val connectionTest = fireVpnHomeStatus?.lastConnectionTest.takeIf { fireVpnTestReturned }
                    val latencyText = when {
                        fireVpnTestRunning -> "Testing…"
                        fireVpnTestFailed || connectionTest?.ok == false -> "Failed · tap to retry"
                        connectionTest?.ok == true -> "${connectionTest.totalMs} ms"
                        else -> "Tap to test"
                    }
                    val latencyColor = when {
                        fireVpnTestRunning -> colors.primary
                        fireVpnTestFailed || connectionTest?.ok == false -> colors.error
                        connectionTest?.ok == true -> colors.secondary
                        else -> colors.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier.clickable(
                            enabled = fireVpnState == FireVpnVpnService.STATE_CONNECTED && !fireVpnTestRunning,
                            onClick = onTest,
                        ),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text("Latency · HTTPS", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(
                            text = latencyText,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = latencyColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Recommended · Fastest · Manual",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurface,
                        )
                    }
                }
                val addressFallback = if (fireVpnState == FireVpnVpnService.STATE_CONNECTED) "Checking…" else "—"
                val exitValueColor = if (fireVpnState == FireVpnVpnService.STATE_CONNECTED) colors.secondary else colors.onSurface
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MainFireVpnExitDetailRow("IPv4", fireVpnIpv4.ifEmpty { addressFallback }, exitValueColor)
                    MainFireVpnExitDetailRow("IPv6", fireVpnIpv6.ifEmpty { addressFallback }, exitValueColor)
                    MainFireVpnExitDetailRow("Exit country", fireVpnCountryText, exitValueColor)
                }
            }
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

/** Show only a live, syntactically valid proxy exit IP; never substitute the selected server address. */
internal fun exitIpForDisplay(isRunning: Boolean, candidate: String?): String =
    if (isRunning) candidate?.trim()?.takeIf(Utils::isPureIpAddress).orEmpty() else ""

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
