package app.novapill.android.overlay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.NovaGraph
import app.novapill.android.core.GameMeters
import app.novapill.android.core.MeterLevel
import app.novapill.android.overlay.FloatingHandle
import app.novapill.android.system.GameReading
import app.novapill.android.ui.components.GameColors
import app.novapill.android.ui.components.MiniMeter
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/**
 * The game HUD: a small black card that sits over the game with the real frame rate, the CPU and GPU load and the
 * temperature. Drag it by the top; the cross at its corner closes it. It reads the phone only while it is open.
 */
@Composable
internal fun GameHudWindow(handle: FloatingHandle) {
    val monitor = NovaGraph.gameMonitor
    DisposableEffect(monitor) {
        monitor.acquire()
        onDispose { monitor.release() }
    }
    val reading by monitor.reading.collectAsState()
    val shape = RoundedCornerShape(18.dp)
    val fps = reading.sample.fps
    val level = if (fps != null) GameMeters.fpsLevel(fps, reading.fpsReference ?: fps) else null
    val fpsColor by animateColorAsState(
        if (level != null) GameColors.of(level) else NovaColors.Text3,
        tween(350),
        label = "hudFps",
    )

    Box(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.92f))
            .border(1.dp, NovaColors.Hairline, shape),
    ) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                    NText(
                        GameMeters.fpsText(fps),
                        style = NovaType.NumberBig.copy(fontSize = 27.sp, lineHeight = 30.sp),
                        color = fpsColor,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(4.dp))
                    NText(
                        fpsCaption(reading),
                        Modifier.padding(bottom = 4.dp),
                        NovaType.NumberSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                        color = if (reading.shellReady) NovaColors.Text3 else NovaColors.Yellow,
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier.size(28.dp).pressable(label = "Close the game HUD") { handle.close() },
                    contentAlignment = Alignment.Center,
                ) {
                    NovaIconView(NovaIcon.CLOSE, NovaColors.Text3, size = 13.dp)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val s = reading.sample
                MiniMeter(
                    "CPU",
                    s.cpuLoad?.let { "$it%" } ?: "–",
                    GameMeters.percentFraction(s.cpuLoad),
                    s.cpuLoad?.let { GameMeters.loadLevel(it) },
                    Modifier.weight(1f),
                )
                MiniMeter(
                    "GPU",
                    gpuText(reading),
                    gpuFraction(reading),
                    gpuLevel(reading),
                    Modifier.weight(1f),
                )
                val temp = s.cpuTempC ?: reading.batteryTempC
                MiniMeter(
                    "TEMP",
                    temp?.let { "${Math.round(it)}°" } ?: "–",
                    GameMeters.tempFraction(temp),
                    temp?.let { GameMeters.tempLevel(it) },
                    Modifier.weight(1f),
                )
            }
        }
    }
}

private fun fpsCaption(r: GameReading): String = when {
    !r.shellReady -> "needs Shizuku"
    r.sample.fps != null -> "fps"
    r.front == null -> "open a game"
    else -> "no frames"
}

private fun gpuText(r: GameReading): String {
    val s = r.sample
    return when {
        s.gpuLoad != null -> "${s.gpuLoad}%"
        s.gpuMhz != null -> "${s.gpuMhz}M"
        else -> "–"
    }
}

private fun gpuFraction(r: GameReading): Float? {
    val s = r.sample
    return when {
        s.gpuLoad != null -> GameMeters.percentFraction(s.gpuLoad)
        else -> GameMeters.clockFraction(s.gpuMhz, s.gpuMaxMhz)
    }
}

private fun gpuLevel(r: GameReading): MeterLevel? {
    val s = r.sample
    return when {
        s.gpuLoad != null -> GameMeters.loadLevel(s.gpuLoad)
        else -> gpuFraction(r)?.let { GameMeters.loadLevel(Math.round(it * 100f)) }
    }
}
