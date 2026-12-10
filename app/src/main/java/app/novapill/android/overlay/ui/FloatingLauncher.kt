package app.novapill.android.overlay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.NovaGraph
import app.novapill.android.core.FloatingCompat
import app.novapill.android.core.WindowSlot
import app.novapill.android.overlay.FloatingHandle
import app.novapill.android.shell.ShizukuSetup
import app.novapill.android.system.FreeformReport
import app.novapill.android.system.FreeformResult
import app.novapill.android.system.FreeformWindowInfo
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WINDOWS_POLL_MS = 2_500L
private const val STATUS_SHOWN_MS = 7_000L

/** The app that was tapped, held back until the memory notice has been read. */
private class PendingNotice(val entry: AppEntry, val lines: List<String>)

/**
 * The Apps window: pick an app and it opens in its own floating window, while this window stays where it is. The
 * second tab lists the floating windows that are open and puts them in place. Whatever Android did with the request
 * is read back and shown, so "floating" is only ever said when the system confirms it.
 */
@Composable
internal fun FloatingLauncherWindow(handle: FloatingHandle) {
    val scope = rememberCoroutineScope()
    val engine = NovaGraph.freeform
    val settings by NovaGraph.settings.settings.collectAsState()
    val shizuku by NovaGraph.shizuku.state.collectAsState()

    var tab by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var opening by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<FreeformReport?>(null) }
    var expanded by remember { mutableIntStateOf(-1) }
    var notice by remember { mutableStateOf<PendingNotice?>(null) }

    val apps by produceState(emptyList<AppEntry>()) {
        value = withContext(Dispatchers.Default) { NovaGraph.appInfo.listLaunchable() }
    }
    val windows by produceState(emptyList<FreeformWindowInfo>(), tab, tick, shizuku) {
        while (true) {
            value = engine.windows()
            if (tab != 1) break
            delay(WINDOWS_POLL_MS)
        }
    }

    LaunchedEffect(report) {
        if (report != null) {
            delay(STATUS_SHOWN_MS)
            report = null
        }
    }

    val pinned = remember(apps, settings.shortcutApps) {
        settings.shortcutApps.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
    }
    val others = remember(apps, pinned) { apps.filter { app -> pinned.none { it.packageName == app.packageName } && app.packageName != handle.context.packageName } }

    fun startOpen(entry: AppEntry) {
        if (opening != null) return
        opening = entry.label
        scope.launch {
            val bounds = engine.nextBounds(settings.floatingWidthPct, settings.floatingHeightPct)
            report = engine.open(entry.packageName, bounds)
            NovaGraph.appDock.refreshSoon()
            opening = null
            tick += 1
        }
    }

    // The first floating app of all: say what it costs in memory and which Android versions carry it, once.
    fun openApp(entry: AppEntry) {
        if (opening != null || notice != null) return
        if (settings.floatingRamNoticeSeen) {
            startOpen(entry)
            return
        }
        scope.launch {
            val facts = withContext(Dispatchers.Default) { NovaGraph.floatingCheck.facts() }
            notice = PendingNotice(entry, FloatingCompat.notice(facts))
        }
    }

    FloatingFrame(
        title = "Apps",
        buttonsZone = 56.dp,
        buttons = {
            RoundButton(
                icon = NovaIcon.CLOSE,
                label = "Close Apps window",
                onClick = { handle.close() },
                size = 36.dp,
                container = NovaColors.Surface3,
                iconSize = 16.dp,
            )
        },
    ) {
        Box(Modifier.padding(horizontal = 12.dp)) {
            Segmented(
                options = listOf("Apps", if (windows.isEmpty()) "Windows" else "Windows ${windows.size}"),
                selected = tab,
                onSelect = { tab = it },
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tab == 0) {
                AppsGrid(pinned, others, opening, settings.shortcutApps.isEmpty(), ::openApp)
            } else {
                WindowsList(
                    windows = windows,
                    shellReady = engine.shellReady(),
                    shizukuLabel = ShizukuSetup.label(shizuku),
                    expanded = expanded,
                    onToggle = { id -> expanded = if (expanded == id) -1 else id },
                    onSetUp = {
                        val outcome = ShizukuSetup.next(NovaGraph.context, NovaGraph.shizuku)
                        if (outcome.hint != null) report = FreeformReport(FreeformResult.REQUESTED, outcome.hint)
                    },
                    onSlot = { w, slot ->
                        scope.launch {
                            if (!engine.place(w, slot)) report = FreeformReport(FreeformResult.FAILED, "Android would not move this window")
                            tick += 1
                        }
                    },
                    onFront = { w ->
                        scope.launch {
                            if (!engine.bringToFront(w)) report = FreeformReport(FreeformResult.FAILED, "Android would not bring this window forward")
                        }
                    },
                    onClose = { w ->
                        scope.launch {
                            expanded = -1
                            if (!engine.close(w)) report = FreeformReport(FreeformResult.FAILED, "Android would not stop this app")
                            delay(400)
                            NovaGraph.appDock.refreshSoon()
                            tick += 1
                        }
                    },
                )
            }
            FloatingRamNotice(
                lines = notice?.lines,
                onContinue = {
                    val pending = notice
                    notice = null
                    NovaGraph.settings.update { it.copy(floatingRamNoticeSeen = true) }
                    if (pending != null) startOpen(pending.entry)
                },
                onCancel = { notice = null },
            )
        }
        StatusLine(
            opening = opening,
            report = report,
            setUpLabel = if (engine.shellReady()) null else ShizukuSetup.label(shizuku),
            onSetUp = {
                val outcome = ShizukuSetup.next(NovaGraph.context, NovaGraph.shizuku)
                if (outcome.hint != null) report = FreeformReport(FreeformResult.REQUESTED, outcome.hint)
            },
        )
    }
}

@Composable
private fun AppsGrid(
    pinned: List<AppEntry>,
    others: List<AppEntry>,
    opening: String?,
    noPins: Boolean,
    onOpen: (AppEntry) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(66.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
    ) {
        if (pinned.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { GridHeader("Pinned") }
            items(pinned, key = { "p-" + it.packageName }) { AppCell(it, opening, onOpen) }
        } else if (noPins) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PillText(
                    "Pin favourite apps in Settings, Quick panel shortcuts, and they show up here first.",
                    NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    color = NovaColors.Text3,
                    maxLines = 3,
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { GridHeader("All apps") }
        items(others, key = { "a-" + it.packageName }) { AppCell(it, opening, onOpen) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(26.dp)) }
    }
}

@Composable
private fun GridHeader(text: String) {
    PillText(
        text,
        NovaType.BodyStrong.copy(fontSize = 12.sp, lineHeight = 16.sp),
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
        color = NovaColors.Text3,
    )
}

@Composable
private fun AppCell(entry: AppEntry, opening: String?, onOpen: (AppEntry) -> Unit) {
    val dim by animateFloatAsState(if (opening == entry.label) 0.45f else 1f, tween(160), label = "cellDim")
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(dim)
            .pressable(enabled = opening == null, label = "Open ${entry.label} in a window", pressedScale = 0.92f, onClick = { onOpen(entry) })
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(entry.packageName, 46.dp, 13.dp)
        Spacer(Modifier.height(5.dp))
        PillText(
            entry.label,
            NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 13.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            color = NovaColors.Text2,
            align = TextAlign.Center,
        )
    }
}

@Composable
private fun WindowsList(
    windows: List<FreeformWindowInfo>,
    shellReady: Boolean,
    shizukuLabel: String?,
    expanded: Int,
    onToggle: (Int) -> Unit,
    onSetUp: () -> Unit,
    onSlot: (FreeformWindowInfo, WindowSlot) -> Unit,
    onFront: (FreeformWindowInfo) -> Unit,
    onClose: (FreeformWindowInfo) -> Unit,
) {
    if (!shellReady) {
        EmptyNote(
            title = "Windows need Shizuku",
            body = "Android lets only Shizuku list and move the windows of other apps.",
            button = shizukuLabel,
            onClick = onSetUp,
        )
        return
    }
    if (windows.isEmpty()) {
        EmptyNote("No app windows open", "Open an app from the Apps tab and it shows up here.", null) {}
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(windows, key = { it.taskId }) { w ->
            WindowRow(w, expanded == w.taskId, { onToggle(w.taskId) }, onSlot, onFront, onClose)
        }
        item { Spacer(Modifier.height(26.dp)) }
    }
}

@Composable
private fun EmptyNote(title: String, body: String, button: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PillText(title, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp), align = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        PillText(body, NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp), color = NovaColors.Text3, maxLines = 3, align = TextAlign.Center)
        if (button != null) {
            Spacer(Modifier.height(12.dp))
            PillButton(button, onClick, container = Color.White, content = Color.Black, height = 36.dp, fontSize = 13)
        }
    }
}

@Composable
private fun WindowRow(
    info: FreeformWindowInfo,
    open: Boolean,
    onToggle: () -> Unit,
    onSlot: (FreeformWindowInfo, WindowSlot) -> Unit,
    onFront: (FreeformWindowInfo) -> Unit,
    onClose: (FreeformWindowInfo) -> Unit,
) {
    val label = remember(info.packageName) { NovaGraph.appInfo.label(info.packageName) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(200), label = "rowTurn")
    Column(
        Modifier
            .fillMaxWidth()
            .background(NovaColors.Surface2, RoundedCornerShape(16.dp)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .pressable(label = "$label window, ${if (open) "hide" else "show"} controls", pressedScale = 0.98f, onClick = onToggle)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(info.packageName, 34.dp, 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                PillText(label, NovaType.BodyStrong.copy(fontSize = 13.sp, lineHeight = 17.sp))
                PillText("Floating window", NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp), color = NovaColors.Text3)
            }
            Box(Modifier.rotate(turn)) { NovaIconView(NovaIcon.CHEVRON_DOWN, NovaColors.Text3, size = 18.dp) }
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(160)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
        ) {
            Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (slot in listOf(WindowSlot.LEFT, WindowSlot.RIGHT, WindowSlot.LARGE)) {
                        PillButton(
                            text = slot.label,
                            onClick = { onSlot(info, slot) },
                            modifier = Modifier.weight(1f),
                            height = 32.dp,
                            fontSize = 11,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillButton("To front", { onFront(info) }, Modifier.weight(1f), height = 32.dp, fontSize = 11)
                    PillButton(
                        text = "Stop app",
                        onClick = { onClose(info) },
                        modifier = Modifier.weight(1f),
                        content = NovaColors.Danger,
                        height = 32.dp,
                        fontSize = 11,
                    )
                }
            }
        }
    }
}

/** Says what is happening or what just happened, and offers the next step when Shizuku is the missing piece. */
@Composable
private fun StatusLine(opening: String?, report: FreeformReport?, setUpLabel: String?, onSetUp: () -> Unit) {
    val text = when {
        opening != null -> "Opening $opening"
        report != null -> report.message
        else -> null
    }
    val showSetUp = setUpLabel != null && opening == null && report != null && report.result != FreeformResult.FLOATING
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn(tween(160)) + expandVertically(tween(200)),
        exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
    ) {
        val latest = rememberLatest(text)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 34.dp, bottom = 10.dp)
                .background(NovaColors.Surface2, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ok = report?.result == FreeformResult.FLOATING && opening == null
            NovaIconView(if (ok) NovaIcon.CHECK else NovaIcon.INFO, if (ok) NovaColors.Green else NovaColors.Text2, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            PillText(latest.orEmpty(), NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 15.sp), modifier = Modifier.weight(1f), color = NovaColors.Text1, maxLines = 3)
            if (showSetUp && setUpLabel != null) {
                Spacer(Modifier.width(8.dp))
                PillButton(setUpLabel, onSetUp, container = Color.White, content = Color.Black, height = 28.dp, fontSize = 11)
            }
        }
    }
}
