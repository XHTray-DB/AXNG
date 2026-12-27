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

/**
 * Big connect button: a glowing, slowly rotating field of dots shaped like a star, with the round
 * power button in the middle. The field brightens and moves faster while connected.
 */
@Composable
fun MainConnectOrb(
    isRunning: Boolean,
    onToggle: () -> Unit,
    actionLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (isRunning) colors.secondary else colors.primary
    val buttonColor = if (isRunning) colors.primary else colors.surfaceVariant
    val buttonContentColor = if (isRunning) colors.onPrimary else colors.onSurfaceVariant
    val twoPi = (2 * PI).toFloat()

    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = twoPi,
        animationSpec = infiniteRepeatable(tween(if (isRunning) 6000 else 16000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbPhase"
    )
    val description = actionLabel?.takeIf(String::isNotBlank)
        ?: if (isRunning) "Disconnect" else "Tap to connect"

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (isRunning) 0.35f else 0.18f), Color.Transparent),
                    center = c,
                    radius = base
                ),
                radius = base,
                center = c
            )
            val strength = if (isRunning) 1f else 0.6f
            for (layer in 0 until 5) {
                val r0 = base * (0.50f + layer * 0.085f)
                val amp = base * 0.045f * (1f + layer * 0.35f)
                val n = 140 + layer * 32
                val speed = 1f + layer * 0.3f
                for (i in 0 until n) {
                    val a = i.toFloat() / n * twoPi
                    val wave = sin(a * 6f + phase * speed + layer) * amp + sin(a * 11f - phase) * amp * 0.4f
                    val r = r0 + wave
                    val p = Offset(c.x + r * cos(a), c.y + r * sin(a))
                    val shade = (sin(a * 3f + layer) + 1f) / 2f
                    drawCircle(
                        color = accent.copy(alpha = (0.22f + 0.55f * shade) * strength),
                        radius = 1.1f + layer * 0.35f,
                        center = p
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(buttonColor.copy(alpha = 0.95f), buttonColor.copy(alpha = 0.5f))))
                .border(2.dp, accent.copy(alpha = 0.7f), CircleShape)
                .clickable(onClick = onToggle)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(R.drawable.ic_power_24dp),
                    contentDescription = null,
                    tint = buttonContentColor,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = description,
                    color = buttonContentColor.copy(alpha = 0.9f),
                    fontSize = if (description.length > 13) 9.sp else 11.sp,
                    maxLines = 1,
                )
            }
        }
    }
}
