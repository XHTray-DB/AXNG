package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.handler.MmkvManager

/**
 * Status card shown above the server list: shield icon, connection state and the name of the
 * currently selected server.
 */
@Composable
fun MainStatusHeader(
    isRunning: Boolean,
    selectedGuid: String?,
    refreshKey: String = "",
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val profile = remember(selectedGuid) {
        selectedGuid?.let { MmkvManager.decodeServerConfig(it) }
    }
    val serverName = profile?.remarks.orEmpty()
    val address = profile?.let { p ->
        val host = p.server.orEmpty()
        val port = p.serverPort.orEmpty()
        if (host.isEmpty()) "" else "${p.configType.name} • $host" + if (port.isEmpty()) "" else ":$port"
    }.orEmpty()
    // Re-read the last test result whenever the status text changes (a test just finished).
    val delayMs = remember(selectedGuid, refreshKey) {
        selectedGuid?.let { MmkvManager.decodeServerAffiliationInfo(it)?.testDelayMillis } ?: 0L
    }
    val stateColor = if (isRunning) colors.tertiary else colors.outline
    val shape = RoundedCornerShape(20.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(stateColor.copy(alpha = 0.18f))
                .border(1.dp, stateColor.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shield_24dp),
                contentDescription = null,
                tint = stateColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    if (isRunning) R.string.connection_connected_tv else R.string.connection_not_connected
                ),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = stateColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (serverName.isNotEmpty()) {
                Text(
                    text = serverName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (address.isNotEmpty()) {
                Text(
                    text = address,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (delayMs > 0L) {
            Text(
                text = "$delayMs ms",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.secondary
            )
        }
    }
}
