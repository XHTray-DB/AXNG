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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.handler.MmkvManager
import kotlinx.coroutines.delay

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
    onToggle: () -> Unit,
    onTest: () -> Unit,
    onOpenServers: () -> Unit,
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
    // Measure the connection once after it comes up, so status and latency fill in on their own.
    LaunchedEffect(isRunning) {
        if (isRunning) {
            delay(2000)
            onTest()
        }
    }
    val serverName = profile?.remarks.orEmpty().ifEmpty { "No server selected" }
    val host = profile?.server.orEmpty()
    val cardShape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = bottomInset + 8.dp)
    ) {
        MainStatusHeader(isRunning = isRunning)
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
                isRunning = isRunning,
                onToggle = onToggle,
                modifier = Modifier.size(orbSize)
            )
        }

        Text(
            text = displayText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onTest)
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
                    Icon(
                        painter = painterResource(R.drawable.ic_list_24dp),
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = serverName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Select server",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(text = "›", style = MaterialTheme.typography.headlineMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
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
                    Text("Server", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(
                        text = host.ifEmpty { "—" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
