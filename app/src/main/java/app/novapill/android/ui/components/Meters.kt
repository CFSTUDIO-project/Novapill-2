package app.novapill.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.MeterLevel
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/** The colours of a meter. Calm is aqua, so it never reads as the crimson of the app itself. */
object GameColors {
    val Good = Color(0xFF3DDCC8)
    val Warm = NovaColors.Yellow
    val Hot = NovaColors.Danger
    val Track = Color(0x1AFFFFFF)

    /** No level means no reading: the ring is drawn dim and empty. */
    fun of(level: MeterLevel?): Color = when (level) {
        MeterLevel.GOOD -> Good
        MeterLevel.WARM -> Warm
        MeterLevel.HOT -> Hot
        null -> NovaColors.Text4
    }
}

private const val RING_START = 135f
private const val RING_SPAN = 270f

/**
 * A round meter that shows one real reading. The arc follows [fraction]; with no reading ([fraction] is null) no arc
 * is drawn at all and the value says so. The arc eases to each new value and changes colour with [level].
 */
@Composable
fun MeterRing(
    label: String,
    value: String,
    detail: String?,
    fraction: Float?,
    level: MeterLevel?,
    icon: NovaIcon,
    modifier: Modifier = Modifier,
    ringSize: Dp = 96.dp,
) {
    val sweep by animateFloatAsState(fraction ?: 0f, spring(dampingRatio = 0.85f, stiffness = 110f), label = "ringSweep")
    val tint by animateColorAsState(GameColors.of(level), tween(450), label = "ringTint")
    val present = fraction != null
    Column(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = if (detail != null) "$label $value, $detail" else "$label $value"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = this.size.minDimension * 0.085f
                val pad = stroke * 0.9f
                val corner = Offset(pad, pad)
                val box = Size(this.size.width - pad * 2f, this.size.height - pad * 2f)
                drawArc(GameColors.Track, RING_START, RING_SPAN, false, corner, box, style = Stroke(stroke, cap = StrokeCap.Round))
                if (present && sweep > 0.004f) {
                    drawArc(tint.copy(alpha = 0.2f), RING_START, RING_SPAN * sweep, false, corner, box, style = Stroke(stroke * 2f, cap = StrokeCap.Round))
                    drawArc(tint, RING_START, RING_SPAN * sweep, false, corner, box, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NovaIconView(icon, if (present) tint else NovaColors.Text4, size = 14.dp)
                Spacer(Modifier.height(2.dp))
                NText(
                    value,
                    style = NovaType.NumberMid.copy(fontSize = 20.sp, lineHeight = 22.sp),
                    color = if (present) NovaColors.Text1 else NovaColors.Text3,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        NText(label, style = NovaType.BodyStrong.copy(fontSize = 13.sp, lineHeight = 16.sp), maxLines = 1)
        if (detail != null) NText(detail, style = NovaType.NumberSmall, maxLines = 1)
    }
}

/** A small label, a number and a thin bar that follows it. Used where a ring would be too big, like the game HUD. */
@Composable
fun MiniMeter(
    label: String,
    value: String,
    fraction: Float?,
    level: MeterLevel?,
    modifier: Modifier = Modifier,
) {
    val sweep by animateFloatAsState(fraction ?: 0f, spring(dampingRatio = 0.9f, stiffness = 140f), label = "miniSweep")
    val tint by animateColorAsState(GameColors.of(level), tween(400), label = "miniTint")
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value" }) {
        NText(label, style = NovaType.NumberSmall.copy(fontSize = 10.sp, lineHeight = 12.sp), maxLines = 1)
        NText(
            value,
            style = NovaType.NumberMid.copy(fontSize = 13.sp, lineHeight = 15.sp),
            color = if (fraction != null) NovaColors.Text1 else NovaColors.Text3,
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(GameColors.Track)) {
            if (fraction != null) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(sweep.coerceIn(0f, 1f)).clip(CircleShape).background(tint))
            }
        }
    }
}
