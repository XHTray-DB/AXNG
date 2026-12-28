package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Home connect control; its motion and color reflect the active engine's actual connection state. */
@Composable
internal fun MainConnectOrb(
    state: MainConnectOrbState,
    onToggle: () -> Unit,
    actionLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val twoPi = (2 * PI).toFloat()
    val accent = when (state) {
        MainConnectOrbState.DISCONNECTED -> colors.primary
        MainConnectOrbState.CONNECTING -> Color(0xFFFFC857)
        MainConnectOrbState.CONNECTED -> colors.primary
    }
    val buttonFill = when (state) {
        MainConnectOrbState.DISCONNECTED -> Color.Transparent
        MainConnectOrbState.CONNECTING -> accent
        MainConnectOrbState.CONNECTED -> colors.primary
    }
    val buttonContent = if (state == MainConnectOrbState.DISCONNECTED) colors.primary else colors.onPrimary
    val phaseDuration = when (state) {
        MainConnectOrbState.DISCONNECTED -> 16_000
        MainConnectOrbState.CONNECTING -> 1_250
        MainConnectOrbState.CONNECTED -> 900
    }
    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = twoPi,
        animationSpec = infiniteRepeatable(
            tween(phaseDuration, easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "orbPhase",
    )
    val description = actionLabel?.takeIf(String::isNotBlank) ?: when (state) {
        MainConnectOrbState.DISCONNECTED -> "Tap to connect"
        MainConnectOrbState.CONNECTING -> "Connecting"
        MainConnectOrbState.CONNECTED -> "Disconnect"
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension / 2f
            val glowAlpha = when (state) {
                MainConnectOrbState.DISCONNECTED -> 0.12f
                MainConnectOrbState.CONNECTING -> 0.30f
                MainConnectOrbState.CONNECTED -> 0.24f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = glowAlpha), Color.Transparent),
                    center = center,
                    radius = base,
                ),
                radius = base,
                center = center,
            )
            val strength = when (state) {
                MainConnectOrbState.DISCONNECTED -> 0.58f
                MainConnectOrbState.CONNECTING -> 1f
                MainConnectOrbState.CONNECTED -> 0.86f
            }
            for (layer in 0 until 5) {
                val radiusBase = base * (0.50f + layer * 0.085f)
                val amplitude = base * 0.045f * (1f + layer * 0.35f)
                val count = 140 + layer * 32
                val direction = if (layer % 2 == 0) 1f else -0.72f
                for (index in 0 until count) {
                    val baseAngle = index.toFloat() / count * twoPi
                    val irregularMotion = when (state) {
                        MainConnectOrbState.DISCONNECTED -> 0f
                        MainConnectOrbState.CONNECTING ->
                            sin(phase * 2.7f + index * 1.73f + layer * 2.1f) * 0.075f +
                                sin(phase * 4.1f + index * 0.61f) * 0.028f
                        MainConnectOrbState.CONNECTED ->
                            sin(phase * 1.5f + index * 1.31f + layer) * 0.022f
                    }
                    val angle = baseAngle + phase * direction + irregularMotion
                    val wave = sin(angle * 6f + phase * (1f + layer * 0.3f)) * amplitude +
                        sin(angle * 11f - phase) * amplitude * 0.4f
                    val radius = radiusBase + wave
                    val point = Offset(
                        center.x + radius * cos(angle),
                        center.y + radius * sin(angle),
                    )
                    val shade = (sin(angle * 3f + layer) + 1f) / 2f
                    drawCircle(
                        color = accent.copy(alpha = (0.22f + 0.55f * shade) * strength),
                        radius = 1.1f + layer * 0.35f,
                        center = point,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(buttonFill.copy(alpha = if (state == MainConnectOrbState.DISCONNECTED) 0f else 0.96f), buttonFill.copy(alpha = if (state == MainConnectOrbState.DISCONNECTED) 0f else 0.72f)),
                    ),
                )
                .border(2.dp, accent.copy(alpha = if (state == MainConnectOrbState.DISCONNECTED) 0.95f else 0.82f), CircleShape)
                .clickable(onClick = onToggle)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(R.drawable.ic_power_24dp),
                    contentDescription = null,
                    tint = buttonContent,
                    modifier = Modifier.size(44.dp),
                )
                Text(
                    text = description,
                    color = buttonContent.copy(alpha = 0.94f),
                    fontSize = if (description.length > 13) 9.sp else 11.sp,
                    maxLines = 1,
                )
            }
        }
    }
}
