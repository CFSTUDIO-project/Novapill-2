package app.novapill.android.overlay.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import app.novapill.android.util.WeatherCodes
import app.novapill.android.util.WeatherInfo
import app.novapill.android.util.WeatherKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** What to draw for a real reading: the kind from the weather code, and how hard it falls from code and measured amount. */
internal class GlyphSpec(val kind: WeatherKind, val level: Int)

/**
 * A measured amount of water beats a dry-looking code: overcast with 0.3 mm in the last hour is drizzle,
 * and a "rain" code reads heavier when a lot actually fell.
 */
internal fun glyphFor(info: WeatherInfo): GlyphSpec {
    var kind = WeatherCodes.kind(info.code, info.isDay)
    val level = WeatherCodes.intensity(info.code, info.precipMm)
    if ((kind == WeatherKind.CLOUDY || kind == WeatherKind.PARTLY_CLOUDY || kind == WeatherKind.FOG) && info.precipMm >= 0.3) {
        kind = WeatherKind.RAIN
    }
    return GlyphSpec(kind, level)
}

private val SUN_CORE = Color(0xFFFFC83D)
private val SUN_LIGHT = Color(0xFFFFE9A8)
private val SUN_RAY = Color(0xFFFFB020)
private val MOON = Color(0xFFE9EDF7)
private val CLOUD_LIGHT = Color(0xFFE3E7EF)
private val CLOUD_MID = Color(0xFFB4BCC9)
private val CLOUD_DARK = Color(0xFF8C94A4)
private val CLOUD_BACK = Color(0xFF7A8294)
private val RAIN = Color(0xFF7CC4FF)
private val SNOW = Color(0xFFF2F6FF)
private val BOLT = Color(0xFFFFD43B)

/**
 * Animated weather picture drawn with Canvas, so it is crisp at any size and costs no bitmaps.
 * Clear: a sun with turning rays. Partly cloudy: sun behind a cloud. Overcast: clouds only. Rain: a cloud with
 * [level] deciding how many drops fall and how fast. Snow, thunder and fog have their own look. Night shows a moon.
 *
 * The clock is read while drawing, so only the canvas redraws; nothing is recomposed. All periods divide 100 s,
 * which is how the clock wraps, so there is no visible jump.
 */
@Composable
internal fun WeatherGlyph(
    kind: WeatherKind,
    level: Int,
    size: Dp,
    clock: State<Long>?,
    modifier: Modifier = Modifier,
    dim: Boolean = false,
) {
    Canvas(modifier.then(Modifier.size(size))) {
        val t = if (clock == null) 0f else (clock.value % 100_000L) / 1000f
        val s = this.size.minDimension
        val a = if (dim) 0.6f else 1f
        when (kind) {
            WeatherKind.CLEAR_DAY -> sun(Offset(s * 0.5f, s * 0.5f), s * 0.2f, t, a, rays = true)
            WeatherKind.CLEAR_NIGHT -> night(s, t, a)
            WeatherKind.PARTLY_CLOUDY -> {
                sun(Offset(s * 0.36f, s * 0.36f), s * 0.17f, t, a, rays = true)
                cloud(Offset(s * 0.54f + drift(t, 10f) * s * 0.025f, s * 0.6f), s * 0.7f, CLOUD_LIGHT, a)
            }
            WeatherKind.CLOUDY -> {
                cloud(Offset(s * 0.36f - drift(t, 20f) * s * 0.03f, s * 0.42f), s * 0.52f, CLOUD_BACK, a)
                cloud(Offset(s * 0.54f + drift(t, 10f) * s * 0.025f, s * 0.6f), s * 0.72f, CLOUD_LIGHT, a)
            }
            WeatherKind.FOG -> {
                cloud(Offset(s * 0.5f, s * 0.36f), s * 0.66f, CLOUD_MID, a)
                for (i in 0 until 3) {
                    val y = s * (0.66f + 0.12f * i)
                    val dx = drift(t + i * 1.7f, 10f) * s * 0.06f
                    drawLine(
                        color = CLOUD_LIGHT.copy(alpha = (0.85f - 0.2f * i) * a),
                        start = Offset(s * 0.18f + dx, y),
                        end = Offset(s * 0.82f + dx, y),
                        strokeWidth = s * 0.06f,
                        cap = StrokeCap.Round,
                    )
                }
            }
            WeatherKind.DRIZZLE -> {
                cloud(Offset(s * 0.5f, s * 0.36f), s * 0.74f, CLOUD_MID, a)
                drops(s, t, 3 + level.coerceAtMost(1), 0.7f, a)
            }
            WeatherKind.RAIN -> {
                cloud(Offset(s * 0.5f, s * 0.36f), s * 0.74f, if (level >= 3) CLOUD_DARK else CLOUD_MID, a)
                // light 4 drops, moderate 7, heavy 10, violent 12: more water the harder it really rains
                drops(s, t, (1 + 3 * level.coerceIn(1, 4)).coerceAtMost(13), 0.8f + 0.15f * level.coerceIn(1, 4), a)
            }
            WeatherKind.SNOW -> {
                cloud(Offset(s * 0.5f, s * 0.36f), s * 0.74f, CLOUD_MID, a)
                flakes(s, t, 4 + level.coerceIn(0, 4), a)
            }
            WeatherKind.THUNDER -> {
                cloud(Offset(s * 0.5f, s * 0.34f), s * 0.76f, CLOUD_DARK, a)
                drops(s, t, 4 + level.coerceIn(0, 3) * 2, 1.2f, a * 0.8f)
                bolt(s, t, a)
            }
            WeatherKind.UNKNOWN -> cloud(Offset(s * 0.5f, s * 0.5f), s * 0.7f, CLOUD_BACK, a)
        }
    }
}

/** Slow sideways swing between -1 and 1 with the given period in seconds. */
private fun drift(t: Float, periodSec: Float): Float = sin((2.0 * PI * t / periodSec).toFloat())

private fun DrawScope.cloud(center: Offset, w: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = alpha)
    val x = center.x
    val y = center.y
    drawRoundRect(c, Offset(x - 0.5f * w, y - 0.04f * w), Size(w, 0.30f * w), CornerRadius(0.15f * w))
    drawCircle(c, 0.2f * w, Offset(x - 0.2f * w, y - 0.02f * w))
    drawCircle(c, 0.27f * w, Offset(x + 0.04f * w, y - 0.14f * w))
    drawCircle(c, 0.17f * w, Offset(x + 0.28f * w, y))
}

private fun DrawScope.sun(center: Offset, r: Float, t: Float, alpha: Float, rays: Boolean) {
    drawCircle(SUN_CORE.copy(alpha = 0.22f * alpha), r * 1.9f, center)
    if (rays) {
        rotate(degrees = t * 18f, pivot = center) {
            for (i in 0 until 8) {
                val ang = (i * PI / 4.0).toFloat()
                val from = r * 1.35f
                val to = r * (1.75f + 0.12f * (if (i % 2 == 0) 1 else 0))
                drawLine(
                    color = SUN_RAY.copy(alpha = alpha),
                    start = Offset(center.x + cos(ang) * from, center.y + sin(ang) * from),
                    end = Offset(center.x + cos(ang) * to, center.y + sin(ang) * to),
                    strokeWidth = r * 0.28f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(SUN_LIGHT.copy(alpha = alpha), SUN_CORE.copy(alpha = alpha)),
            center = Offset(center.x - r * 0.25f, center.y - r * 0.25f),
            radius = r * 1.3f,
        ),
        radius = r,
        center = center,
    )
}

private fun DrawScope.night(s: Float, t: Float, alpha: Float) {
    val c = Offset(s * 0.48f, s * 0.52f)
    val r = s * 0.3f
    val full = Path().apply { addOval(Rect(c, r)) }
    val bite = Path().apply { addOval(Rect(Offset(c.x + r * 0.62f, c.y - r * 0.38f), r * 0.86f)) }
    val crescent = Path.combine(PathOperation.Difference, full, bite)
    drawPath(crescent, MOON.copy(alpha = alpha))
    val stars = arrayOf(Offset(0.76f, 0.22f), Offset(0.86f, 0.5f), Offset(0.66f, 0.78f))
    for (i in stars.indices) {
        val tw = 0.35f + 0.65f * abs(sin((PI * t / 2.0 + i * 0.9).toFloat()))
        drawCircle(MOON.copy(alpha = tw * alpha), s * 0.032f, Offset(stars[i].x * s, stars[i].y * s))
    }
}

private val DROP_X = floatArrayOf(0.0f, 0.62f, 0.24f, 0.86f, 0.43f, 0.07f, 0.74f, 0.33f, 0.95f, 0.52f, 0.15f, 0.68f, 0.38f)
private val DROP_PHASE = floatArrayOf(0.0f, 0.37f, 0.71f, 0.18f, 0.55f, 0.90f, 0.29f, 0.63f, 0.08f, 0.82f, 0.45f, 0.21f, 0.76f)
private val DROP_SPEED = floatArrayOf(1.0f, 1.2f, 0.8f, 1.1f, 1.3f, 0.9f, 1.0f, 1.2f, 0.8f, 1.1f, 1.3f, 0.9f, 1.0f)

/** [count] drops fall in a band under the cloud. [speed] is in band-heights per second; wraps cleanly every 100 s. */
private fun DrawScope.drops(s: Float, t: Float, count: Int, speed: Float, alpha: Float) {
    val top = s * 0.58f
    val band = s * 0.4f
    val stroke = (s * 0.036f).coerceAtLeast(1f)
    for (i in 0 until min(count, DROP_X.size)) {
        // Rounding the speed to 0.05 keeps every drop's period a divisor of 100 s.
        val v = (Math.round(speed * DROP_SPEED[i] * 20f) / 20f).coerceAtLeast(0.5f)
        val p = (t * v + DROP_PHASE[i]).let { it - kotlin.math.floor(it) }
        val x = s * (0.2f + 0.6f * DROP_X[i]) - p * s * 0.05f
        val y = top + p * band
        val fade = if (p < 0.12f) p / 0.12f else if (p > 0.8f) (1f - p) / 0.2f else 1f
        drawLine(
            color = RAIN.copy(alpha = alpha * fade.coerceIn(0f, 1f)),
            start = Offset(x, y),
            end = Offset(x - s * 0.04f, y + s * 0.11f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.flakes(s: Float, t: Float, count: Int, alpha: Float) {
    val top = s * 0.6f
    val band = s * 0.38f
    for (i in 0 until min(count, DROP_X.size)) {
        val v = Math.round(0.3f * (0.7f + 0.6f * DROP_SPEED[i] / 1.3f) * 20f) / 20f
        val p = (t * v.coerceAtLeast(0.15f) + DROP_PHASE[i]).let { it - kotlin.math.floor(it) }
        val x = s * (0.2f + 0.6f * DROP_X[i]) + sin((2.0 * PI * (t / 4f + DROP_PHASE[i])).toFloat()) * s * 0.03f
        val y = top + p * band
        val fade = if (p < 0.12f) p / 0.12f else if (p > 0.8f) (1f - p) / 0.2f else 1f
        drawCircle(SNOW.copy(alpha = alpha * fade.coerceIn(0f, 1f)), s * 0.032f, Offset(x, y))
    }
}

private fun DrawScope.bolt(s: Float, t: Float, alpha: Float) {
    val ph = t % 5f
    val on = when {
        ph < 0.12f -> 1f
        ph < 0.20f -> 0.15f
        ph < 0.34f -> 1f
        ph < 0.50f -> 0.4f
        else -> 0f
    }
    if (on <= 0f) return
    val path = Path().apply {
        moveTo(s * 0.54f, s * 0.5f)
        lineTo(s * 0.4f, s * 0.74f)
        lineTo(s * 0.5f, s * 0.74f)
        lineTo(s * 0.44f, s * 0.96f)
        lineTo(s * 0.64f, s * 0.68f)
        lineTo(s * 0.53f, s * 0.68f)
        close()
    }
    drawPath(path, BOLT.copy(alpha = on * alpha))
    drawPath(path, Color.White.copy(alpha = 0.35f * on * alpha), style = Stroke(s * 0.012f))
}
