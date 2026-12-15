package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.R

private val WelcomeTop = Color(0xFF3F8EF0)
private val WelcomeMid = Color(0xFF0B2A66)
private val WelcomeBottom = Color(0xFF020816)
private val WelcomeText = Color(0xFF5AA9FF)

/** First-launch intro: fanned arcs, a power button and a Get Started pill. Shown once. */
@Composable
fun MainWelcome(
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(WelcomeTop, WelcomeMid, WelcomeBottom), startY = 0f))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val centerY = maxHeight * 0.42f
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.42f
            for (i in 1..7) {
                val r = size.width * 0.15f * i
                drawArc(
                    color = Color.White.copy(alpha = (0.30f - i * 0.03f).coerceAtLeast(0.04f)),
                    startAngle = -135f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = size.width * 0.06f)
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = centerY - 12.dp)
                .size(84.dp)
                .clip(CircleShape)
                .background(Color(0xFF0B2A66))
                .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_power_24dp),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(38.dp)
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            Text(
                text = "Next\nLevel\nPrivacy!",
                color = WelcomeText,
                fontSize = 44.sp,
                lineHeight = 48.sp,
                fontWeight = FontWeight.Light
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Browse confidently with enhanced security and protection.",
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp
            )
            Spacer(Modifier.height(24.dp))
            SlideToStart(onStart = onStart)
        }
    }
}

/** Pill with a round handle the user drags to the right to continue. */
@Composable
private fun SlideToStart(onStart: () -> Unit) {
    val density = LocalDensity.current
    val shape = RoundedCornerShape(32.dp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF12307A), Color(0xFF1E4FC8))))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
    ) {
        val handle = 56.dp
        val maxPx = with(density) { (maxWidth - handle - 12.dp).toPx() }
        var offsetPx by remember { mutableFloatStateOf(0f) }
        val progress = if (maxPx > 0f) (offsetPx / maxPx).coerceIn(0f, 1f) else 0f
        Text(
            text = "Slide to start  »»",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(1f - progress)
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .padding(6.dp)
                .size(handle)
                .clip(CircleShape)
                .background(Color.White)
                .pointerInput(maxPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (offsetPx >= maxPx * 0.75f) onStart() else offsetPx = 0f
                        },
                        onDragCancel = { offsetPx = 0f }
                    ) { change, dragAmount ->
                        change.consume()
                        offsetPx = (offsetPx + dragAmount).coerceIn(0f, maxPx)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_power_24dp),
                contentDescription = "Slide to start",
                tint = Color(0xFF1E4FC8),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
