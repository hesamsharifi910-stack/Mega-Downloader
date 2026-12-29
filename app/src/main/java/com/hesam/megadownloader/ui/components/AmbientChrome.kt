package com.hesam.megadownloader.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hesam.megadownloader.ui.theme.BlobBlue
import com.hesam.megadownloader.ui.theme.BlobGreen
import com.hesam.megadownloader.ui.theme.BlobPurple
import com.hesam.megadownloader.ui.theme.BlobYellow
import com.hesam.megadownloader.ui.theme.LocalMegaColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Rich, fluid ambient background with softly breathing & drifting Green, Purple,
 * Blue, and Yellow light blobs for a modern, alive glassmorphic backdrop.
 */
@Composable
fun AmbientLightingBackground(
    animateBlobs: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val phase: Float
    val pulse: Float
    if (animateBlobs) {
        val infiniteTransition = rememberInfiniteTransition(label = "ambient_blobs")
        val animatedPhase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "blob_phase"
        )
        val animatedPulse by infiniteTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "blob_pulse"
        )
        phase = animatedPhase
        pulse = animatedPulse
    } else {
        phase = 0.7f
        pulse = 1.0f
    }

    val blobAlpha = if (isDark) 0.28f else 0.34f
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseRadius = w.coerceAtLeast(h) * 0.54f

            // Green blob (top-right area)
            val greenRadius = baseRadius * 0.94f * pulse
            val greenCenter = Offset(
                x = w * (0.82f + 0.14f * sin(phase)),
                y = h * (0.16f + 0.10f * cos(phase * 0.85f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(BlobGreen.copy(alpha = blobAlpha), Color.Transparent),
                    center = greenCenter,
                    radius = greenRadius
                ),
                radius = greenRadius,
                center = greenCenter
            )

            // Purple blob (top-left area)
            val purpleRadius = baseRadius * 1.02f * (2.0f - pulse).coerceIn(0.9f, 1.12f)
            val purpleCenter = Offset(
                x = w * (0.16f + 0.14f * cos(phase + 1.1f)),
                y = h * (0.30f + 0.11f * sin(phase * 0.95f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(BlobPurple.copy(alpha = blobAlpha * 0.95f), Color.Transparent),
                    center = purpleCenter,
                    radius = purpleRadius
                ),
                radius = purpleRadius,
                center = purpleCenter
            )

            // Blue blob (bottom-right area)
            val blueRadius = baseRadius * 0.96f * pulse
            val blueCenter = Offset(
                x = w * (0.78f + 0.13f * cos(phase + 2.4f)),
                y = h * (0.76f + 0.11f * sin(phase + 0.6f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(BlobBlue.copy(alpha = blobAlpha * 0.92f), Color.Transparent),
                    center = blueCenter,
                    radius = blueRadius
                ),
                radius = blueRadius,
                center = blueCenter
            )

            // Yellow blob (bottom-left / mid accent)
            val yellowRadius = baseRadius * 0.80f * (2.0f - pulse).coerceIn(0.88f, 1.12f)
            val yellowCenter = Offset(
                x = w * (0.20f + 0.12f * sin(phase + 3.2f)),
                y = h * (0.74f + 0.10f * cos(phase + 1.7f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(BlobYellow.copy(alpha = blobAlpha * 0.78f), Color.Transparent),
                    center = yellowCenter,
                    radius = yellowRadius
                ),
                radius = yellowRadius,
                center = yellowCenter
            )
        }
        content()
    }
}

/**
 * Translucent glassmorphism card with clean border contrast in both Light and Dark modes.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    contentPadding: Dp = 18.dp,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val megaColors = LocalMegaColors.current
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor ?: megaColors.glassSurface,
        border = BorderStroke(1.dp, borderColor ?: megaColors.glassBorder),
        tonalElevation = 1.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * Smooth expanding wave transition triggered when toggling Light <-> Dark theme.
 */
@Composable
fun ThemeWaveOverlay(
    triggerKey: Int,
    waveColor: Color,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(1f) }

    LaunchedEffect(triggerKey) {
        if (triggerKey > 0) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
    }

    if (progress.value < 0.99f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val maxRadius = hypot(size.width, size.height)
            val currentRadius = maxRadius * progress.value
            val alpha = (1f - progress.value) * 0.36f
            drawCircle(
                color = waveColor.copy(alpha = alpha),
                radius = currentRadius,
                center = Offset(size.width * 0.14f, size.height * 0.08f)
            )
        }
    }
}
