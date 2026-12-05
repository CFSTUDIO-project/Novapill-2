package app.novapill.android.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.novapill.android.NovaGraph
import app.novapill.android.ui.theme.NovaColors
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// Small decorations that keep the black screens from looking flat. They are quiet on purpose: one soft light, a faint
// dot texture, a loader and a few twinkles. Anything that moves stands still when Android's animations are off.

/** True when the person turned Android's animations off. Decorations then hold still. */
@Composable
fun rememberCalmMotion(): Boolean = remember { NovaGraph.system.systemAnimationsOff() }

/**
 * A soft light that fades into the black behind it. [anchorX] and [anchorY] are fractions of the size and [reach] is a
 * fraction of the width. It is drawn once and costs a single gradient.
 */
fun Modifier.softGlow(
    color: Color = NovaColors.Crimson,
    alpha: Float = 0.12f,
    anchorX: Float = 0.85f,
    anchorY: Float = 0f,
    reach: Float = 0.9f,
): Modifier = drawBehind {
    val radius = size.width * reach
    if (radius > 0f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(size.width * anchorX, size.height * anchorY),
                radius = radius,
            ),
        )
    }
}

/** A faint grid of dots that fades out from a focus point. Static, so it is drawn once. */
@Composable
fun DotGrid(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    spacing: Dp = 14.dp,
    dotSize: Dp = 1.4.dp,
    strength: Float = 0.30f,
    focusX: Float = 0.5f,
    focusY: Float = 0.5f,
) {
    Canvas(modifier) {
        val gap = spacing.toPx()
        if (gap < 4f) return@Canvas
        val radius = dotSize.toPx() / 2f
        val fx = size.width * focusX
        val fy = size.height * focusY
        val reach = maxOf(size.width, size.height) * 0.6f
        var y = gap / 2f
        while (y < size.height) {
            var x = gap / 2f
            while (x < size.width) {
                val fade = 1f - hypot(x - fx, y - fy) / reach
                if (fade > 0.03f) drawCircle(color.copy(alpha = strength * fade * fade), radius, Offset(x, y))
                x += gap
            }
            y += gap
        }
    }
}

/**
 * A quiet loader: a breathing core, a dashed ring and three dots that circle it at their own speeds.
 * Used while the app waits on something it cannot measure.
 */
@Composable
fun OrbitLoader(
    modifier: Modifier = Modifier,
    diameter: Dp = 120.dp,
    color: Color = NovaColors.Crimson,
) {
    val calm = rememberCalmMotion()
    val transition = rememberInfiniteTransition(label = "orbit")
    val turn by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "orbitTurn",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing)),
        label = "orbitPulse",
    )
    Canvas(modifier.size(diameter)) {
        val middle = center
        val outer = size.minDimension / 2f
        val ring = outer * 0.8f
        val angle = if (calm) 0f else turn
        val beat = if (calm) 0.5f else pulse
        drawCircle(color.copy(alpha = 0.16f * (1f - beat)), radius = outer * (0.22f + 0.42f * beat), center = middle)
        drawCircle(color.copy(alpha = 0.9f), radius = outer * 0.11f, center = middle)
        drawCircle(
            color = color.copy(alpha = 0.28f),
            radius = ring,
            center = middle,
            style = Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 8.dp.toPx()), -angle / 360f * 26.dp.toPx()),
            ),
        )
        for (k in 0 until 3) {
            val a = Math.toRadians((angle * (1f + k * 0.35f) + k * 120f).toDouble())
            val at = Offset(middle.x + ring * cos(a).toFloat(), middle.y + ring * sin(a).toFloat())
            drawCircle(color.copy(alpha = 0.95f - k * 0.25f), radius = (3.2f - k * 0.7f).dp.toPx(), center = at)
        }
    }
}

private class Star(val x: Float, val y: Float, val span: Float, val phase: Float)

private fun starsFor(count: Int, seed: Int): List<Star> {
    val random = Random(seed.toLong())
    return List(count) {
        Star(
            x = 0.06f + random.nextFloat() * 0.88f,
            y = 0.08f + random.nextFloat() * 0.84f,
            span = 3f + random.nextFloat() * 3.5f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
        )
    }
}

/** A handful of small twinkles. They sit at fixed spots and fade in and out one after another. */
@Composable
fun Sparkles(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    count: Int = 7,
    seed: Int = 7,
) {
    val calm = rememberCalmMotion()
    val stars = remember(count, seed) { starsFor(count, seed) }
    val transition = rememberInfiniteTransition(label = "sparkles")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "sparklePhase",
    )
    Canvas(modifier) {
        val line = 1.2.dp.toPx()
        val base = if (calm) 0f else phase
        for (star in stars) {
            val twinkle = if (calm) 0.6f else 0.5f + 0.5f * sin(base + star.phase)
            val alpha = 0.15f + 0.65f * twinkle * twinkle
            val reach = star.span.dp.toPx() * (0.7f + 0.3f * twinkle)
            val x = size.width * star.x
            val y = size.height * star.y
            drawLine(color.copy(alpha = alpha), Offset(x - reach, y), Offset(x + reach, y), strokeWidth = line, cap = StrokeCap.Round)
            drawLine(color.copy(alpha = alpha), Offset(x, y - reach), Offset(x, y + reach), strokeWidth = line, cap = StrokeCap.Round)
            drawCircle(color.copy(alpha = alpha), radius = line * 0.9f, center = Offset(x, y))
        }
    }
}
