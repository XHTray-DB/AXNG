package com.v2ray.ang.ui.mobile.compose

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.handler.AppNotificationManager
import com.v2ray.ang.handler.MmkvManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val LightColor = lightColorScheme(
    primary = Color(0xFF0B57C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E6FF),
    onPrimaryContainer = Color(0xFF001B3F),
    secondary = Color(0xFF008FB3),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFBDF0FF),
    onSecondaryContainer = Color(0xFF001F29),
    tertiary = Color(0xFF009966),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA0F2D0),
    onTertiaryContainer = Color(0xFF00201A),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F9FF),
    onBackground = Color(0xFF0A1633),
    surface = Color(0xFFF6F9FF),
    onSurface = Color(0xFF0A1633),
    surfaceVariant = Color(0xFFDCE5F7),
    onSurfaceVariant = Color(0xFF3B4A6B),
    outline = Color(0xFF6F7FA3),
    outlineVariant = Color(0xFFC3CEE6),
    inverseSurface = Color(0xFF0C1A3E),
    inverseOnSurface = Color(0xFFE3EBFF),
    inversePrimary = Color(0xFF9CC4FF),
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF0B57C8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF4FF),
    surfaceContainer = Color(0xFFE8EFFC),
    surfaceContainerHigh = Color(0xFFE0E9FA),
    surfaceContainerHighest = Color(0xFFD8E3F7),
)

private val DarkColor = darkColorScheme(
    primary = Color(0xFF2E8BFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF12306B),
    onPrimaryContainer = Color(0xFFBFE0FF),
    secondary = Color(0xFF00D4FF),
    onSecondary = Color(0xFF00212B),
    secondaryContainer = Color(0xFF0B3A57),
    onSecondaryContainer = Color(0xFFBDF0FF),
    tertiary = Color(0xFF3DDC97),
    onTertiary = Color(0xFF00382A),
    tertiaryContainer = Color(0xFF0B4A3A),
    onTertiaryContainer = Color(0xFFA0F2D0),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF040B1E),
    onBackground = Color(0xFFE3EBFF),
    surface = Color(0xFF040B1E),
    onSurface = Color(0xFFE3EBFF),
    surfaceVariant = Color(0xFF14285A),
    onSurfaceVariant = Color(0xFFB4C4E8),
    outline = Color(0xFF4A6AAE),
    outlineVariant = Color(0xFF1B3166),
    inverseSurface = Color(0xFFE3EBFF),
    inverseOnSurface = Color(0xFF040B1E),
    inversePrimary = Color(0xFF0B57C8),
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF2E8BFF),
    surfaceContainerLowest = Color(0xFF030816),
    surfaceContainerLow = Color(0xFF081330),
    surfaceContainer = Color(0xFF0C1A3E),
    surfaceContainerHigh = Color(0xFF112250),
    surfaceContainerHighest = Color(0xFF172B62),
)

// Semantic Colors
val colorPing = Color(0xFF009966) // Green
val colorPingRed = Color(0xFFFF0099) // Pink Red
val colorConfigType = Color(0xFF00D4FF) // Cyan
val colorFabActive = Color(0xFF1E88FF) // Blue
val colorFabInactiveLight = Color(0xFF9C9C9C) // Gray
val colorFabInactiveDark = Color(0xFF646464) // Dark Gray
val dividerColorLight = Color(0xFFE0E0E0) // Light Gray
val dividerColorDark = Color(0xFF424242) // Dark Gray

object ThemeManager {
    private val _themeMode = MutableStateFlow(
        MmkvManager.decodeSettingsString(AppConfig.PREF_UI_MODE_NIGHT, "2") ?: "2"
    )
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _dynamicColorEnabled = MutableStateFlow(
        MmkvManager.decodeSettingsBool(AppConfig.PREF_DYNAMIC_COLOR, false)
    )
    val dynamicColorEnabled: StateFlow<Boolean> = _dynamicColorEnabled.asStateFlow()

    fun setThemeMode(mode: String) {
        MmkvManager.encodeSettings(AppConfig.PREF_UI_MODE_NIGHT, mode)
        _themeMode.value = mode
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        MmkvManager.encodeSettings(AppConfig.PREF_DYNAMIC_COLOR, enabled)
        _dynamicColorEnabled.value = enabled
    }

    fun refresh() {
        _themeMode.value =
            MmkvManager.decodeSettingsString(AppConfig.PREF_UI_MODE_NIGHT, "2") ?: "2"
        _dynamicColorEnabled.value =
            MmkvManager.decodeSettingsBool(AppConfig.PREF_DYNAMIC_COLOR, false)
    }
}

@Composable
fun resolveDarkTheme(): Boolean {
    val mode by ThemeManager.themeMode.collectAsState()
    return when (mode) {
        "1" -> false
        "2" -> true
        else -> isSystemInDarkTheme()
    }
}

val LocalDarkTheme = compositionLocalOf { false }

@Composable
fun AppTheme(
    darkTheme: Boolean = resolveDarkTheme(),
    content: @Composable () -> Unit
) {
    val dynamicColor by ThemeManager.dynamicColorEnabled.collectAsState()
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColor
        else -> LightColor
    }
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
