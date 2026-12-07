package app.novapill.android.overlay.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.MicBand
import app.novapill.android.core.MicLevel
import app.novapill.android.core.MicStatus
import app.novapill.android.overlay.FloatingHandle
import app.novapill.android.sensor.MicMeter
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.flow.catch

private const val SEGMENTS = 30
private val ORANGE = Color(0xFFFF7A1A)

private fun bandColor(band: MicBand): Color = when (band) {
    MicBand.GREEN -> NovaColors.Green
    MicBand.YELLOW -> NovaColors.Yellow
    MicBand.ORANGE -> ORANGE
    MicBand.RED -> NovaColors.Danger
}

/**
 * The microphone test: a level bar that follows the real microphone. It is green while the room is calm and
 * climbs through yellow and orange to red as the sound gets louder. The microphone is only open while the window
 * is on screen; folded into a bubble it lets go of the microphone.
 */
@Composable
internal fun MicTestWindow(handle: FloatingHandle) {
    val minimized = handle.minimized
    var attempt by remember { mutableIntStateOf(0) }
    var level by remember { mutableFloatStateOf(0f) }
    var peak by remember { mutableFloatStateOf(0f) }
    var db by remember { mutableFloatStateOf(MicLevel.FLOOR_DB) }
    var heard by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var silentMs by remember { mutableLongStateOf(0L) }
    val hold = remember { MicLevel.PeakHold() }

    LaunchedEffect(minimized, attempt) {
        if (minimized) {
            level = 0f
            peak = 0f
            db = MicLevel.FLOOR_DB
            return@LaunchedEffect
        }
        failed = false
        val startedAt = SystemClock.elapsedRealtime()
        MicMeter.samples()
            .catch { failed = true }
            .collect { sample ->
                val now = SystemClock.elapsedRealtime()
                level = MicLevel.smooth(level, MicLevel.fraction(sample.rmsDb))
                peak = hold.update(MicLevel.fraction(sample.peakDb), now)
                db = sample.rmsDb
                if (level >= MicLevel.HEARD_FRACTION) heard = true
                silentMs = now - startedAt
            }
    }

    val status = MicLevel.status(heard, level, silentMs)
    val (headline, hint, tone) = if (failed) {
        Triple("Microphone unavailable", "Another app may be using it. Tap to try again.", NovaColors.Danger)
    } else {
        when (status) {
            MicStatus.LISTENING -> Triple("Listening", "Speak or clap near the phone.", NovaColors.Text1)
            MicStatus.WORKS -> Triple("The microphone works", "The bar follows what it hears.", NovaColors.Green)
            MicStatus.LOUD -> Triple("Very loud", "The microphone hears a lot.", NovaColors.Danger)
            MicStatus.SILENT -> Triple("Nothing heard yet", "Check that nothing covers the microphone.", NovaColors.Yellow)
        }
    }

    FloatingFrame(
        title = "Microphone test",
        buttonsZone = 56.dp,
        buttons = {
            RoundButton(
                icon = NovaIcon.CLOSE,
                label = "Close the microphone test",
                onClick = { handle.close() },
                size = 36.dp,
                container = NovaColors.Surface3,
                iconSize = 16.dp,
            )
        },
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Row(
                Modifier.fillMaxWidth().then(if (failed) Modifier.pressable(label = "Try the microphone again") { attempt += 1 } else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MicOrb(level = level, failed = failed)
                Column(Modifier.weight(1f)) {
                    PillText(headline, NovaType.BodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp), color = tone)
                    PillText(hint, NovaType.Caption, color = NovaColors.Text3, maxLines = 2)
                }
                PillText(
                    text = if (db <= MicLevel.FLOOR_DB + 0.5f || failed) "-- dB" else "${db.toInt()} dB",
                    style = NovaType.NumberMid,
                    color = NovaColors.Text2,
                    align = TextAlign.End,
                )
            }
            LevelBar(
                level = level,
                peak = peak,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .semantics { contentDescription = "Microphone level" },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PillText("Quiet", NovaType.Caption, color = NovaColors.Text4)
                PillText("Loud", NovaType.Caption, color = NovaColors.Text4)
            }
        }
    }
}

/** The microphone icon on a disc that takes the colour of the bar and swells a little with the sound. */
@Composable
private fun MicOrb(level: Float, failed: Boolean) {
    val band = MicLevel.band(level)
    val color by animateColorAsState(
        targetValue = if (failed) NovaColors.Danger else if (level > 0.02f) bandColor(band) else NovaColors.Text3,
        animationSpec = tween(180),
        label = "orbColor",
    )
    val swell by animateFloatAsState(1f + 0.14f * level, tween(90, easing = LinearEasing), label = "orbSwell")
    Box(
        Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = swell
                scaleY = swell
            }
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(color, radius = size.minDimension / 2f - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        }
        NovaIconView(NovaIcon.MIC, if (failed) NovaColors.Danger else NovaColors.Text1, size = 22.dp)
    }
}

/**
 * Thirty small segments. Each one keeps its own colour (green to red, left to right) even when it is dark, so the
 * person sees where the loud end is; the lit ones glow, the next one fades in smoothly, and a thin outline marks the
 * highest recent peak.
 */
@Composable
private fun LevelBar(level: Float, peak: Float, modifier: Modifier) {
    val shown by animateFloatAsState(level, tween(80, easing = LinearEasing), label = "barLevel")
    val shownPeak by animateFloatAsState(peak, tween(120, easing = LinearEasing), label = "barPeak")
    Canvas(modifier) {
        val gap = 2.dp.toPx()
        val segW = (size.width - gap * (SEGMENTS - 1)) / SEGMENTS
        val corner = CornerRadius(segW * 0.38f, segW * 0.38f)
        val exact = shown.coerceIn(0f, 1f) * SEGMENTS
        val lit = if (shown <= 0.01f) 0 else exact.toInt().coerceIn(1, SEGMENTS)
        val fade = (exact - lit).coerceIn(0f, 1f)
        for (i in 0 until SEGMENTS) {
            val color = bandColor(MicLevel.segmentBand(i, SEGMENTS))
            val x = i * (segW + gap)
            val alpha = when {
                i < lit -> 1f
                i == lit && lit < SEGMENTS && shown > 0.01f -> 0.13f + 0.87f * fade
                else -> 0.13f
            }
            if (alpha > 0.5f) {
                // A soft halo under the lit segments.
                drawRoundRect(
                    color = color.copy(alpha = 0.18f * alpha),
                    topLeft = Offset(x - 1.5.dp.toPx(), -1.5.dp.toPx()),
                    size = Size(segW + 3.dp.toPx(), size.height + 3.dp.toPx()),
                    cornerRadius = corner,
                )
            }
            drawRoundRect(color.copy(alpha = alpha), Offset(x, 0f), Size(segW, size.height), corner)
        }
        if (shownPeak > 0.02f) {
            val index = (shownPeak.coerceIn(0f, 1f) * SEGMENTS).toInt().coerceIn(0, SEGMENTS - 1)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.9f),
                topLeft = Offset(index * (segW + gap), 0f),
                size = Size(segW, size.height),
                cornerRadius = corner,
                style = Stroke(1.5.dp.toPx()),
            )
        }
    }
}
