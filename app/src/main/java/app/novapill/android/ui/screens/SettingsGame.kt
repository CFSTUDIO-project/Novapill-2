package app.novapill.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.NovaGraph
import app.novapill.android.R
import app.novapill.android.core.GameMeters
import app.novapill.android.overlay.FloatingKind
import app.novapill.android.perm.Permissions
import app.novapill.android.perm.ShizukuState
import app.novapill.android.shell.ShizukuSetup
import app.novapill.android.system.BoostReport
import app.novapill.android.system.GameReading
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.AppIconView
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.Gap
import app.novapill.android.ui.components.Hairline
import app.novapill.android.ui.components.MeterRing
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NavRow
import app.novapill.android.ui.components.NovaCard
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.ScreenScaffold
import app.novapill.android.ui.components.SectionLabel
import app.novapill.android.ui.components.SwitchRow
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.IntentLauncher
import kotlinx.coroutines.launch

/**
 * Game Boost: the live meters, the games it starts for, and what a boost changes. The meters read the phone only
 * while this page is open. Everything that changes the phone goes through Shizuku and says what Android answered.
 */
@Composable
internal fun GamePage(nav: SettingsNav) {
    val s = rememberSettings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shell = NovaGraph.shizuku
    val monitor = NovaGraph.gameMonitor
    val session = NovaGraph.gameSession

    DisposableEffect(monitor) {
        monitor.acquire()
        onDispose { monitor.release() }
    }
    LaunchedEffect(nav.resumeTick) { shell.start() }

    val shizuku by shell.state.collectAsState()
    val reading by monitor.reading.collectAsState()
    val windows by NovaGraph.floating.open.collectAsState()
    var report by remember { mutableStateOf<BoostReport?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var canUndo by remember(nav.resumeTick) { mutableStateOf(session.canUndo) }
    val ready = shizuku == ShizukuState.READY
    val hudOpen = FloatingKind.GAME_HUD in windows
    val usageAccess = remember(nav.resumeTick) { Permissions.usageAccess(context) }

    ScreenScaffold(title = "Game Boost", onBack = nav.back) {
        SectionLabel("Live meters")
        MeterGrid(reading)
        MeterNotes(reading, shizukuLabel = ShizukuSetup.label(shizuku), onSetUp = {
            val outcome = ShizukuSetup.next(NovaGraph.context, shell)
            if (outcome.hint != null) note = outcome.hint
        })
        Gap(4)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppButton(
                if (hudOpen) "Hide HUD" else "Show HUD",
                {
                    if (!s.floatingTools) {
                        note = context.getString(R.string.floating_off)
                    } else if (!NovaGraph.floating.toggle(FloatingKind.GAME_HUD, s)) {
                        note = context.getString(R.string.floating_failed)
                    } else {
                        note = null
                    }
                },
                Modifier.weight(1f),
                ButtonKind.SECONDARY,
                NovaIcon.GAMEPAD,
                height = 46.dp,
            )
        }
        val shown = note
        if (shown != null) Note(shown, NovaColors.Yellow)
        Note("The frame rate is counted for the app in front, so it shows in the HUD while you play. Memory, battery and temperature work without Shizuku.")

        SectionLabel("Games")
        NavRow(
            title = "Choose games",
            subtitle = if (s.gameApps.isEmpty()) "None chosen yet" else "${s.gameApps.size} chosen. Game Boost starts when one opens.",
            icon = NovaIcon.GAMEPAD,
            onClick = { nav.openPicker(PickerPurpose.GAMES) },
        )
        if (s.gameApps.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pkg in s.gameApps.take(7)) AppIconView(pkg, 36.dp)
                if (s.gameApps.size > 7) {
                    NText("+${s.gameApps.size - 7}", Modifier.align(Alignment.CenterVertically), NovaType.Caption)
                }
            }
        }

        SectionLabel("Boost")
        Column(Modifier.padding(horizontal = 20.dp)) {
            AppButton(
                if (busy) "Boosting…" else "Boost now",
                {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            report = session.boostNow()
                            canUndo = session.canUndo
                            busy = false
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                ButtonKind.PRIMARY,
                NovaIcon.SPARKLE,
                enabled = ready && !busy,
            )
            if (!ready) {
                Gap(8)
                NText(
                    "Boost needs Shizuku. Without it Android does not let an app change Game Mode, the refresh rate or other apps.",
                    style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = NovaColors.Yellow,
                )
                val label = ShizukuSetup.label(shizuku)
                if (label != null) {
                    Gap(8)
                    AppButton(
                        label,
                        {
                            val outcome = ShizukuSetup.next(NovaGraph.context, shell)
                            if (outcome.hint != null) note = outcome.hint
                        },
                        Modifier.fillMaxWidth(),
                        ButtonKind.SECONDARY,
                        height = 44.dp,
                    )
                }
            }
        }
        BoostReportView(report)
        if (canUndo && ready) {
            Gap(6)
            Column(Modifier.padding(horizontal = 20.dp)) {
                AppButton(
                    "Put the phone back",
                    {
                        scope.launch {
                            val problem = session.undoBoost()
                            report = null
                            note = problem
                            canUndo = session.canUndo
                        }
                    },
                    Modifier.fillMaxWidth(),
                    ButtonKind.GHOST,
                    height = 44.dp,
                )
            }
            Note("Restores the refresh rate and Do Not Disturb to what they were before the boost.")
        }

        SectionLabel("When a game opens")
        SwitchRow(
            "Start Game Boost by itself",
            s.gameAuto,
            { v -> save { it.copy(gameAuto = v) } },
            "Applies the boost below when one of your games comes to the front, and puts everything back a few seconds after it leaves.",
        )
        if (s.gameAuto && !usageAccess) {
            Note("Usage access is off, so NOVA PILL cannot tell when a game opens.", NovaColors.Yellow)
            Column(Modifier.padding(horizontal = 20.dp)) {
                AppButton(
                    "Open Usage access",
                    { IntentLauncher.start(context, Permissions.usageAccessIntent()) },
                    Modifier.fillMaxWidth(),
                    ButtonKind.SECONDARY,
                    height = 44.dp,
                )
            }
        }
        Hairline()
        SwitchRow(
            "Show the game HUD",
            s.gameHud,
            { v -> save { it.copy(gameHud = v) } },
            "A small card over the game with the real frame rate, CPU, GPU and temperature. Needs Floating tools to be on.",
        )

        SectionLabel("What a boost does")
        SwitchRow(
            "Game Mode: performance",
            s.gameModePerformance,
            { v -> save { it.copy(gameModePerformance = v) } },
            "Asks Android to run your games in performance mode. Android 12 or newer.",
        )
        Hairline()
        SwitchRow(
            "Highest refresh rate",
            s.gameHighRefresh,
            { v -> save { it.copy(gameHighRefresh = v) } },
            "Keeps the screen at its top rate, then puts your old setting back. Some phones ignore this and say so.",
        )
        Hairline()
        SwitchRow(
            "Close background apps",
            s.gameClearRam,
            { v -> save { it.copy(gameClearRam = v) } },
            "Android closes the apps it can safely close. Apps that play music or run a call stay open.",
        )
        Hairline()
        SwitchRow(
            "Do Not Disturb",
            s.gameFocus,
            { v -> save { it.copy(gameFocus = v) } },
            "Only important interruptions while you play. Put back when the game ends.",
        )
        Note("After a boost, each step shows what Android answered. A step that did not work says why instead of showing a tick.")
        Gap(24)
    }
}

@Composable
private fun MeterGrid(r: GameReading) {
    val s = r.sample
    val batteryTemp = r.batteryTempC
    NovaCard(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth()) {
                val fps = s.fps
                MeterRing(
                    label = "Frame rate",
                    value = GameMeters.fpsText(fps),
                    detail = when {
                        fps != null -> "${Math.round(r.refreshHz)} Hz screen"
                        !r.shellReady -> "needs Shizuku"
                        else -> "shown in the HUD"
                    },
                    fraction = GameMeters.fpsFraction(fps, r.refreshHz),
                    level = fps?.let { GameMeters.fpsLevel(it, r.fpsReference ?: it) },
                    icon = NovaIcon.GAUGE,
                    modifier = Modifier.weight(1f),
                    ringSize = 88.dp,
                )
                MeterRing(
                    label = "CPU",
                    value = s.cpuLoad?.let { "$it%" } ?: "–",
                    detail = s.cpuMhz?.let { GameMeters.ghz(it) } ?: if (!r.shellReady) "needs Shizuku" else null,
                    fraction = GameMeters.percentFraction(s.cpuLoad),
                    level = s.cpuLoad?.let { GameMeters.loadLevel(it) },
                    icon = NovaIcon.CPU,
                    modifier = Modifier.weight(1f),
                    ringSize = 88.dp,
                )
                val gpuLoad = s.gpuLoad
                val gpuFraction = if (gpuLoad != null) GameMeters.percentFraction(gpuLoad) else GameMeters.clockFraction(s.gpuMhz, s.gpuMaxMhz)
                MeterRing(
                    label = "GPU",
                    value = when {
                        gpuLoad != null -> "$gpuLoad%"
                        s.gpuMhz != null -> "${s.gpuMhz}"
                        else -> "–"
                    },
                    detail = when {
                        gpuLoad != null -> s.gpuMhz?.let { "$it MHz" }
                        s.gpuMhz != null -> "MHz, clock only"
                        !r.shellReady -> "needs Shizuku"
                        else -> "not readable here"
                    },
                    fraction = gpuFraction,
                    level = gpuFraction?.let { GameMeters.loadLevel(Math.round(it * 100f)) },
                    icon = NovaIcon.GAMEPAD,
                    modifier = Modifier.weight(1f),
                    ringSize = 88.dp,
                )
            }
            Row(Modifier.fillMaxWidth()) {
                val cpuTemp = s.cpuTempC
                val temp = cpuTemp ?: batteryTemp
                MeterRing(
                    label = "Temperature",
                    value = temp?.let { "${Math.round(it)}°" } ?: "–",
                    detail = when {
                        cpuTemp != null && batteryTemp != null -> "battery ${Math.round(batteryTemp)}°"
                        temp != null -> "battery"
                        else -> null
                    },
                    fraction = GameMeters.tempFraction(temp),
                    level = temp?.let { GameMeters.tempLevel(it) },
                    icon = NovaIcon.THERMO,
                    modifier = Modifier.weight(1f),
                    ringSize = 88.dp,
                )
                MeterRing(
                    label = "Memory",
                    value = r.ramPercent?.let { "$it%" } ?: "–",
                    detail = r.ramFreeMb?.let { "$it MB free" },
                    fraction = GameMeters.percentFraction(r.ramPercent),
                    level = r.ramPercent?.let { GameMeters.ramLevel(it) },
                    icon = NovaIcon.RAM,
                    modifier = Modifier.weight(1f),
                    ringSize = 88.dp,
                )
                MeterRing(
                    label = "Battery",
                    value = r.batteryPercent?.let { "$it%" } ?: "–",
                    detail = if (r.charging) "charging" else null,
                    fraction = GameMeters.percentFraction(r.batteryPercent),
                    level = r.batteryPercent?.let { GameMeters.batteryLevel(it, r.charging) },
                    icon = NovaIcon.BATTERY,
                    modifier = Modifier.weight(1f),
                    ringSize = 88.dp,
                )
            }
        }
    }
}

@Composable
private fun MeterNotes(r: GameReading, shizukuLabel: String?, onSetUp: () -> Unit) {
    if (!r.shellReady) {
        Note("Shizuku is off, so CPU, GPU and frame rate cannot be read. Nothing here is guessed.", NovaColors.Yellow)
        if (shizukuLabel != null) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                AppButton(shizukuLabel, onSetUp, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, height = 44.dp)
            }
        }
        return
    }
    val average = r.fpsAverage
    val low = r.fpsLow
    if (average != null && low != null) {
        Note("This session: average ${Math.round(average)} fps, lowest ${Math.round(low)} fps.")
    }
}

@Composable
private fun BoostReportView(report: BoostReport?) {
    AnimatedVisibility(
        visible = report != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        val shown = report ?: return@AnimatedVisibility
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shown.steps.isEmpty()) {
                NText("Nothing to boost. Turn on at least one option below.", style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp))
            }
            for (step in shown.steps) {
                Row(verticalAlignment = Alignment.Top) {
                    NovaIconView(
                        if (step.ok) NovaIcon.CHECK else NovaIcon.CLOSE,
                        if (step.ok) NovaColors.Green else NovaColors.Yellow,
                        size = 18.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    NText(step.text, style = NovaType.Body, maxLines = 3)
                }
            }
        }
    }
}
