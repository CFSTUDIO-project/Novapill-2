package app.novapill.android.overlay.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.SystemPeekEvent
import app.novapill.android.core.SystemPeekKind
import app.novapill.android.notif.PeekPayload
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/**
 * A peek the phone raises itself (charging, battery, sound mode, Do Not Disturb): a ring around an icon, two short
 * lines, and the battery percentage where there is one. The ring fills to the battery level, or draws in as a full
 * circle for events that have no level.
 */
@Composable
internal fun SystemPeekRow(peek: PeekPayload, event: SystemPeekEvent) {
    val tint = systemTint(event)
    Row(
        Modifier.fillMaxSize().padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SystemBadge(event, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            PillText(peek.sender, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp))
            val body = peek.body
            if (body != null) {
                PillText(body, NovaType.Body.copy(fontSize = 12.sp, lineHeight = 15.sp), color = NovaColors.Text2)
            }
        }
        if (event.level >= 0) {
            Spacer(Modifier.width(8.dp))
            PillText("${event.level}%", NovaType.NumberMid.copy(fontSize = 16.sp), color = tint)
        }
    }
}

@Composable
private fun SystemBadge(event: SystemPeekEvent, tint: Color) {
    val target = event.meter ?: 1f
    val fill = remember(event.key) { Animatable(0f) }
    LaunchedEffect(event) { fill.animateTo(target, tween(650, easing = FastOutSlowInEasing)) }
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2f
            val arc = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(tint.copy(alpha = 0.22f), -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            val sweep = 360f * fill.value.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                drawArc(tint, -90f, sweep, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        NovaIconView(systemIcon(event.kind), tint, size = 18.dp)
    }
}

private fun systemIcon(kind: SystemPeekKind): NovaIcon = when (kind) {
    SystemPeekKind.CHARGING -> NovaIcon.BOLT
    SystemPeekKind.BATTERY_FULL -> NovaIcon.BATTERY
    SystemPeekKind.BATTERY_LOW -> NovaIcon.BATTERY
    SystemPeekKind.RINGER_NORMAL -> NovaIcon.BELL
    SystemPeekKind.RINGER_VIBRATE -> NovaIcon.VIBRATE
    SystemPeekKind.RINGER_SILENT -> NovaIcon.MUTE
    SystemPeekKind.FOCUS_ON -> NovaIcon.MOON
    SystemPeekKind.FOCUS_OFF -> NovaIcon.MOON
}

private fun systemTint(event: SystemPeekEvent): Color = when (event.kind) {
    SystemPeekKind.CHARGING -> NovaColors.Green
    SystemPeekKind.BATTERY_FULL -> NovaColors.Green
    SystemPeekKind.BATTERY_LOW -> if (event.level <= 10) NovaColors.Danger else NovaColors.Yellow
    SystemPeekKind.RINGER_NORMAL -> NovaColors.Text1
    SystemPeekKind.RINGER_VIBRATE -> NovaColors.Yellow
    SystemPeekKind.RINGER_SILENT -> NovaColors.Crimson
    SystemPeekKind.FOCUS_ON -> NovaColors.Crimson
    SystemPeekKind.FOCUS_OFF -> NovaColors.Text2
}
