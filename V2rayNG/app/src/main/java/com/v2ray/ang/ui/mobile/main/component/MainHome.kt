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
fun MainHome(
    isRunning: Boolean,
    selectedGuid: String?,
    displayText: String,
    upBytesPerSec: Long,
    downBytesPerSec: Long,
    bottomInset: Dp,
    fireVpnState: String,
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
    // Exit IP and country (looked up through the proxy once it is up).
    var exitInfo by remember { mutableStateOf<SpeedtestManager.RemoteEndpointInfo?>(null) }
    LaunchedEffect(isRunning, selectedGuid) {
        exitInfo = null
        if (isRunning) {
            while (true) {
                exitInfo = withContext(Dispatchers.IO) {
                    runCatching { SpeedtestManager.getRemoteIPInfo() }.getOrNull()
                }
                delay(10_000)
            }
        }
    }
    val flag = countryFlag(exitInfo?.country)
    // Measure the connection once after it comes up, so status and latency fill in on their own.
    LaunchedEffect(isRunning) {
        if (isRunning) {
            delay(2000)
            onTest()
        }
    }
    val serverName = if (selectedEngine == MainConnectionEngine.XRAY) {
        profile?.remarks.orEmpty().ifEmpty { "No server selected" }
    } else {
        "FireVPN"
    }
    val ipText = exitIpForDisplay(isRunning && selectedEngine == MainConnectionEngine.XRAY, exitInfo?.ipAddress)
    val fireVpnActive = fireVpnState == "connected" || fireVpnState == "connecting" ||
        fireVpnState == "starting" || fireVpnState == "stopping"
    val activeEngine = when {
        isRunning -> MainConnectionEngine.XRAY
        fireVpnActive -> MainConnectionEngine.FIREVPN
        else -> null
    }
    val homeStatusText = mainConnectionStatusText(isRunning, fireVpnState, selectedEngine, displayText)
    val cardShape = RoundedCornerShape(24.dp)
    val actionLabel = when {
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
            upBytesPerSec = if (isRunning) upBytesPerSec else 0L,
            downBytesPerSec = if (isRunning) downBytesPerSec else 0L
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val orbSize = minOf(maxWidth, maxHeight, 320.dp)
            MainConnectOrb(
                isRunning = activeEngine != null,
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
                        text = if (selectedEngine == MainConnectionEngine.XRAY) "Select Xray server" else "Open FireVPN server settings",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(text = "›", style = MaterialTheme.typography.headlineMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            if (selectedEngine == MainConnectionEngine.XRAY) {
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
                            text = if (fireVpnActive) "Active" else "Not connected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (fireVpnActive) colors.secondary else colors.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Server options", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text("Recommended · Fastest · Manual", style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                    }
                }
            }
        }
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

internal fun mainConnectionStatusText(
    xrayRunning: Boolean,
    fireVpnState: String,
    selectedEngine: MainConnectionEngine,
    xrayStatus: String,
): String = when {
    xrayRunning && selectedEngine == MainConnectionEngine.FIREVPN -> "Xray is active; tap to switch to FireVPN."
    xrayRunning -> xrayStatus
    fireVpnState == "stopping" -> "FireVPN is disconnecting…"
    fireVpnState == "connecting" || fireVpnState == "starting" -> "FireVPN is connecting…"
    fireVpnState == "connected" && selectedEngine == MainConnectionEngine.XRAY -> "FireVPN is active; tap to switch to Xray."
    fireVpnState == "connected" -> "FireVPN is connected."
    fireVpnState == "ready" -> "FireVPN is ready to connect."
    fireVpnState == "error" -> "FireVPN needs attention. Open its tab for details."
    selectedEngine == MainConnectionEngine.XRAY -> xrayStatus
    else -> "FireVPN is not connected."
}

/** Regional-indicator flag emoji for a two-letter country code, or an empty string. */
private fun countryFlag(code: String?): String {
    val c = code?.trim()?.uppercase().orEmpty()
    if (c.length != 2 || !c.all { it in 'A'..'Z' }) return ""
    val sb = StringBuilder()
    c.forEach { sb.appendCodePoint(0x1F1E6 + (it - 'A')) }
    return sb.toString()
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
