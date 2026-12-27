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

private val BrandPurple = Color(0xFF6D28D9)
private val BrandGreen = Color(0xFF147A45)

private val LightColor = lightColorScheme(
    primary = BrandPurple,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEBDDFF),
    onPrimaryContainer = Color(0xFF27104E),
    secondary = BrandGreen,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDEFD7),
    onSecondaryContainer = Color(0xFF032B13),
    tertiary = Color(0xFF6045A6),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE8DFFF),
    onTertiaryContainer = Color(0xFF241646),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1D1922),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1D1922),
    surfaceVariant = Color(0xFFEAE1F2),
    onSurfaceVariant = Color(0xFF494151),
    outline = Color(0xFF7B7185),
    outlineVariant = Color(0xFFD1C6DB),
    inverseSurface = Color(0xFF332B3A),
    inverseOnSurface = Color(0xFFF5EFF8),
    inversePrimary = Color(0xFFD5BBFF),
    scrim = Color(0xFF000000),
    surfaceTint = BrandPurple,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F2FC),
    surfaceContainer = Color(0xFFF1EAF7),
    surfaceContainerHigh = Color(0xFFEAE1F2),
    surfaceContainerHighest = Color(0xFFE2D9EC),
)

private val DarkColor = darkColorScheme(
    primary = Color(0xFFD5BBFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378A),
    onPrimaryContainer = Color(0xFFEFDBFF),
    secondary = Color(0xFF8BDEA6),
    onSecondary = Color(0xFF00391D),
    secondaryContainer = Color(0xFF00552A),
    onSecondaryContainer = Color(0xFFA5F5B7),
    tertiary = Color(0xFFCBB9FF),
    onTertiary = Color(0xFF301855),
    tertiaryContainer = Color(0xFF48356F),
    onTertiaryContainer = Color(0xFFE5DAFF),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF15111B),
    onBackground = Color(0xFFF2ECF5),
    surface = Color(0xFF15111B),
    onSurface = Color(0xFFF2ECF5),
    surfaceVariant = Color(0xFF312A38),
    onSurfaceVariant = Color(0xFFD4C7D9),
    outline = Color(0xFF9D91A7),
    outlineVariant = Color(0xFF4B4052),
    inverseSurface = Color(0xFFF2ECF5),
    inverseOnSurface = Color(0xFF312A38),
    inversePrimary = BrandPurple,
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFFD5BBFF),
    surfaceContainerLowest = Color(0xFF100D15),
    surfaceContainerLow = Color(0xFF1B1622),
    surfaceContainer = Color(0xFF211B2A),
    surfaceContainerHigh = Color(0xFF282131),
    surfaceContainerHighest = Color(0xFF302839),
)

// Semantic Colors
val colorPing = BrandGreen
val colorPingRed = Color(0xFFB3261E)
val colorConfigType = BrandPurple
val colorFabActive = BrandPurple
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
