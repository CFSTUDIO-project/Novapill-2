package app.novapill.android.overlay.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.sin

private val FAST = doubleArrayOf(5.1, 7.3, 6.2, 8.4, 5.7)
private val SLOW = doubleArrayOf(2.3, 3.1, 2.7, 3.7, 2.9)
private val PHASE = doubleArrayOf(0.0, 1.7, 3.1, 4.6, 2.2)

/**
 * Five rounded equaliser bars with a light tip. They follow the play/pause state of the player, not the audio
 * signal (Android gives an overlay no access to what another app plays), and the app says so in Settings.
 * Redraws at about 30 fps, only while playing and only when motion is allowed; when playback stops the bars
 * settle down to short dots.
 */
@Composable
internal fun Visualizer(
    playing: Boolean,
    color: Color,
    intensityPercent: Int,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val animate = playing && !reduced
    val clock = rememberFrameClock(animate, 33L)
    val lift by animateFloatAsState(if (playing) 1f else 0f, tween(320), label = "vizLift")
    val level = intensityPercent.coerceIn(10, 100) / 100f
    Canvas(modifier) {
        val bars = FAST.size
        val gap = 2.dp.toPx()
        val barW = min(3.dp.toPx(), (size.width - gap * (bars - 1)) / bars)
        if (barW <= 0f) return@Canvas
        val total = bars * barW + (bars - 1) * gap
        val startX = (size.width - total) / 2f
        val t = if (animate) clock.value / 1000.0 else 0.0
        val tip = lerp(color, Color.White, 0.5f)
        for (i in 0 until bars) {
            val a = sin(t * FAST[i] + PHASE[i])
            val b = sin(t * SLOW[i] + PHASE[i] * 1.7)
            val wave = (0.5 + 0.5 * (0.62 * a + 0.38 * b)).toFloat()
            val f = (0.18f + wave * (0.3f + 0.52f * level) * lift).coerceIn(0.16f, 1f)
            val h = size.height * f
            val top = (size.height - h) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(tip, color), startY = top, endY = top + h),
                topLeft = Offset(startX + i * (barW + gap), top),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}
