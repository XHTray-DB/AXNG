package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R

const val MAIN_TAB_HOME = 0
const val MAIN_TAB_SERVERS = 1
const val MAIN_TAB_FIREVPN = 2

/**
 * Floating rounded navigation bar: Home, Servers, FireVPN and shortcuts to Routing and Settings.
 * The selected tab gets a glowing round highlight.
 */
@Composable
fun MainNavBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)

    Row(
        modifier = modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .clip(shape)
            .background(colors.surfaceContainerHigh.copy(alpha = 0.95f))
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem(R.drawable.ic_home_24dp, "Home", selectedTab == MAIN_TAB_HOME) { onSelectTab(MAIN_TAB_HOME) }
        NavItem(R.drawable.ic_globe_24dp, "Servers", selectedTab == MAIN_TAB_SERVERS) { onSelectTab(MAIN_TAB_SERVERS) }
        NavItem(R.drawable.firevpn_logo, "FireVPN", selectedTab == MAIN_TAB_FIREVPN) { onSelectTab(MAIN_TAB_FIREVPN) }
        NavItem(MainDestination.Routing.iconRes, "Routing", false) { onNavigate(MainDestination.Routing) }
        NavItem(MainDestination.Settings.iconRes, "Settings", false) { onNavigate(MainDestination.Settings) }
    }
}

@Composable
private fun NavItem(iconRes: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val base = Modifier
        .size(52.dp)
        .clip(CircleShape)
    val styled = if (selected) {
        base
            .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.55f), colors.primary.copy(alpha = 0.2f))))
            .border(1.5.dp, colors.secondary.copy(alpha = 0.8f), CircleShape)
    } else {
        base
    }
    Box(
        modifier = styled
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (iconRes == R.drawable.firevpn_logo) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
        } else {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (selected) colors.onSurface else colors.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
