package com.v2ray.ang.ui.mobile.compose

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.handler.AppNotificationManager
import com.v2ray.ang.handler.MmkvManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val OceanCyan = Color(0xFF35C7D9)
private val OceanMint = Color(0xFF83E0C0)

private val DarkColor = darkColorScheme(
    primary = OceanCyan,
    onPrimary = Color(0xFF0B1220),
    primaryContainer = Color(0xFF1B2B3D),
    onPrimaryContainer = Color(0xFFF2F6FA),
    secondary = OceanMint,
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = Color(0xFF1B2B3D),
    onSecondaryContainer = Color(0xFFD9F8EE),
    tertiary = OceanCyan,
    onTertiary = Color(0xFF0B1220),
    tertiaryContainer = Color(0xFF1B2B3D),
    onTertiaryContainer = Color(0xFFE0F8FA),
    error = Color(0xFFFF6B75),
    errorContainer = Color(0xFF3B1E2A),
    onError = Color(0xFF26080D),
    onErrorContainer = Color(0xFFFFDCE0),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFF2F6FA),
    surface = Color(0xFF131E2D),
    onSurface = Color(0xFFF2F6FA),
    surfaceVariant = Color(0xFF1B2B3D),
    onSurfaceVariant = Color(0xFFA7B4C4),
    outline = Color(0xFF53677C),
    outlineVariant = Color(0xFF2A3B50),
    inverseSurface = Color(0xFFF2F6FA),
    inverseOnSurface = Color(0xFF0B1220),
    inversePrimary = Color(0xFF006874),
    scrim = Color(0xFF000000),
    surfaceTint = OceanCyan,
    surfaceContainerLowest = Color(0xFF0B1220),
    surfaceContainerLow = Color(0xFF101A29),
    surfaceContainer = Color(0xFF131E2D),
    surfaceContainerHigh = Color(0xFF1B2B3D),
    surfaceContainerHighest = Color(0xFF1B2B3D),
)

// Semantic Colors
val colorPing = OceanMint
val colorPingRed = Color(0xFFFF6B75)
val colorConfigType = OceanCyan
val colorFabActive = OceanCyan
val colorFabInactiveLight = Color(0xFF9C9C9C) // Gray
val colorFabInactiveDark = Color(0xFF646464) // Dark Gray
val dividerColorLight = Color(0xFFE0E0E0) // Light Gray
val dividerColorDark = Color(0xFF424242) // Dark Gray

object ThemeManager {
    private val _dynamicColorEnabled = MutableStateFlow(false)
    val dynamicColorEnabled: StateFlow<Boolean> = _dynamicColorEnabled.asStateFlow()

    fun setDynamicColorEnabled(@Suppress("UNUSED_PARAMETER") enabled: Boolean) {
        MmkvManager.encodeSettings(AppConfig.PREF_DYNAMIC_COLOR, false)
        _dynamicColorEnabled.value = false
    }

    fun refresh() {
        MmkvManager.encodeSettings(AppConfig.PREF_UI_MODE_NIGHT, "2")
        MmkvManager.encodeSettings(AppConfig.PREF_DYNAMIC_COLOR, false)
        _dynamicColorEnabled.value = false
    }
}

val LocalDarkTheme = compositionLocalOf { true }

@Composable
fun AppTheme(
    content: @Composable () -> Unit
) {
    val darkTheme = true
    val colorScheme = DarkColor
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalAppNotification provides AppNotificationManager
    ) {
        MaterialTheme(
            colorScheme = colorScheme
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AppNotificationBridge()
                content()
            }
        }
    }
}
