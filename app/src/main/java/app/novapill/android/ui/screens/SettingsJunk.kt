package app.novapill.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.NovaGraph
import app.novapill.android.core.AppCache
import app.novapill.android.core.GameMeters
import app.novapill.android.core.JunkKind
import app.novapill.android.core.JunkMath
import app.novapill.android.core.StorageFormat
import app.novapill.android.perm.Permissions
import app.novapill.android.perm.ShizukuState
import app.novapill.android.shell.ShizukuSetup
import app.novapill.android.system.JunkResult
import app.novapill.android.system.JunkState
import app.novapill.android.system.ScanStep
import app.novapill.android.system.StorageSize
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.AppIconView
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.GameColors
import app.novapill.android.ui.components.Gap
import app.novapill.android.ui.components.InfoRow
import app.novapill.android.ui.components.MeterRing
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NavRow
import app.novapill.android.ui.components.NovaCard
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.NovaSwitch
import app.novapill.android.ui.components.ScreenScaffold
import app.novapill.android.ui.components.SectionLabel
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.IntentLauncher
import java.text.NumberFormat

private enum class Stage { IDLE, SCANNING, READY, DONE }

private fun stageOf(state: JunkState): Stage = when (state) {
    JunkState.Idle -> Stage.IDLE
    is JunkState.Scanning -> Stage.SCANNING
    is JunkState.Ready, is JunkState.Cleaning -> Stage.READY
    is JunkState.Done -> Stage.DONE
}

private val CacheColor = NovaColors.Crimson

private fun colorOf(kind: JunkKind): Color = when (kind) {
    JunkKind.TEMP -> GameColors.Good
    JunkKind.LOG -> NovaColors.Yellow
    JunkKind.THUMBNAILS -> Color(0xFF9B8CFF)
    JunkKind.INSTALLERS -> Color(0xFFFF9F5A)
    JunkKind.TRASH -> Color(0xFF8A8A93)
}

private fun appStorageIntent(packageName: String): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))

/**
 * The cleaner. It looks first, shows exactly what it found with real sizes, and only deletes what the person switched
 * on. Each access it needs (Usage access, All files access, Shizuku) has a row that opens the place to give it.
 */
@Composable
internal fun JunkPage(nav: SettingsNav) {
    val context = LocalContext.current
    val cleaner = NovaGraph.junk
    val shell = NovaGraph.shizuku
    val state by cleaner.state.collectAsState()
    val shizuku by shell.state.collectAsState()
    var fresh by rememberSaveable { mutableStateOf(true) }
    var note by remember { mutableStateOf<String?>(null) }

    // A visit starts clean: a look from earlier would show numbers that are no longer true.
    LaunchedEffect(Unit) {
        if (fresh) {
            fresh = false
            cleaner.reset()
        }
    }
    // Coming back from the Android page where an access was just given: look again so it counts.
    LaunchedEffect(nav.resumeTick) {
        shell.start()
        val current = cleaner.state.value
        if (current is JunkState.Ready) {
            val r = current.result
            val gained = (r.caches == null && Permissions.usageAccess(context)) || (!r.filesLooked && Permissions.allFilesAccess())
            if (gained) {
                cleaner.reset()
                cleaner.scan()
            }
        }
    }

    val shizukuReady = shizuku == ShizukuState.READY
    val usageOn = remember(nav.resumeTick) { Permissions.usageAccess(context) }
    val filesOn = remember(nav.resumeTick) { Permissions.allFilesAccess() }
    val storage = remember(nav.resumeTick, state) { NovaGraph.junkScanner.storage() }

    val openUsage = { IntentLauncher.start(context, Permissions.usageAccessIntent()); Unit }
    val openFiles = {
        val opened = IntentLauncher.start(context, Permissions.allFilesAccessIntent(context)) ||
            IntentLauncher.start(context, Permissions.allFilesAccessListIntent(context))
        if (!opened) note = "Android did not open the page. Find NOVA PILL under All files access in Settings."
    }
    val setUpShizuku = {
        val outcome = ShizukuSetup.next(NovaGraph.context, shell)
        if (outcome.hint != null) note = outcome.hint
    }

    ScreenScaffold(title = "Cleaner", onBack = nav.back) {
        AnimatedContent(
            targetState = state,
            contentKey = { stageOf(it) },
            transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 20 }) togetherWith fadeOut(tween(120))
            },
            label = "cleaner-stage",
        ) { current ->
            when (current) {
                JunkState.Idle -> IdleView(
                    storage = storage,
                    usageOn = usageOn,
                    filesOn = filesOn,
                    shizukuReady = shizukuReady,
                    note = note,
                    onScan = {
                        note = null
                        cleaner.scan()
                    },
                    onUsage = openUsage,
                    onFiles = openFiles,
                    onShizuku = setUpShizuku,
                )
                is JunkState.Scanning -> ScanningView(current, onStop = { cleaner.cancelScan() })
                is JunkState.Ready -> ReadyView(
                    result = current.result,
                    working = false,
                    shizukuReady = shizukuReady,
                    onClean = { kinds, caches -> cleaner.clean(kinds, caches) },
                    onScanAgain = {
                        cleaner.reset()
                        cleaner.scan()
                    },
                    onUsage = openUsage,
                    onFiles = openFiles,
                    onShizuku = setUpShizuku,
                    onOpenApp = { pkg -> IntentLauncher.start(context, appStorageIntent(pkg)) },
                )
                is JunkState.Cleaning -> ReadyView(
                    result = current.result,
                    working = true,
                    shizukuReady = shizukuReady,
                    onClean = { _, _ -> },
                    onScanAgain = {},
                    onUsage = openUsage,
                    onFiles = openFiles,
                    onShizuku = setUpShizuku,
                    onOpenApp = { pkg -> IntentLauncher.start(context, appStorageIntent(pkg)) },
                )
                is JunkState.Done -> DoneView(
                    done = current,
                    onAgain = {
                        cleaner.reset()
                        cleaner.scan()
                    },
                    onClose = nav.back,
                )
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Start
// -------------------------------------------------------------------------------------------------

@Composable
private fun IdleView(
    storage: StorageSize?,
    usageOn: Boolean,
    filesOn: Boolean,
    shizukuReady: Boolean,
    note: String?,
    onScan: () -> Unit,
    onUsage: () -> Unit,
    onFiles: () -> Unit,
    onShizuku: () -> Unit,
) {
    val used = storage?.let { JunkMath.usedFraction(it.total, it.free) }
    val percent = used?.let { Math.round(it * 100f) }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            MeterRing(
                label = "Storage",
                value = percent?.let { "$it%" } ?: "–",
                detail = storage?.let { "${StorageFormat.bytes(it.free)} free of ${StorageFormat.bytes(it.total)}" },
                fraction = used,
                level = percent?.let { GameMeters.ramLevel(it) },
                icon = NovaIcon.FOLDER,
                ringSize = 156.dp,
            )
        }
        Note("Finds app caches, temporary files, logs, old thumbnails and installers. Nothing is deleted until you tap Clean.")
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            AppButton("Scan storage", onScan, Modifier.fillMaxWidth(), ButtonKind.PRIMARY, NovaIcon.SPARKLE)
        }

        SectionLabel("What it can reach")
        NavRow(
            title = "Usage access",
            subtitle = "Shows how much cache each app holds.",
            trailing = if (usageOn) "On" else "Off",
            chevron = !usageOn,
            onClick = { if (!usageOn) onUsage() },
        )
        NavRow(
            title = "Shizuku",
            subtitle = "Clears the caches of other apps.",
            trailing = if (shizukuReady) "Ready" else "Off",
            chevron = !shizukuReady,
            onClick = { if (!shizukuReady) onShizuku() },
        )
        NavRow(
            title = "All files access",
            subtitle = if (android.os.Build.VERSION.SDK_INT >= 30) {
                "Finds temporary files, logs and installers in your storage."
            } else {
                "Needs Android 11 or newer."
            },
            trailing = if (android.os.Build.VERSION.SDK_INT < 30) "Unavailable" else if (filesOn) "On" else "Off",
            chevron = android.os.Build.VERSION.SDK_INT >= 30 && !filesOn,
            onClick = { if (android.os.Build.VERSION.SDK_INT >= 30 && !filesOn) onFiles() },
        )
        if (note != null) Note(note, NovaColors.Yellow)
        Note("Each one is optional. Whatever is off is skipped and says so in the result.")
        Gap(24)
    }
}

// -------------------------------------------------------------------------------------------------
// Looking
// -------------------------------------------------------------------------------------------------

@Composable
private fun ScanningView(state: JunkState.Scanning, onStop: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(20)
        ScanRing(state.step, state.checked)
        Gap(16)
        NText(
            if (state.step == ScanStep.APPS) "Reading the cache of each app" else "Looking through your files",
            style = NovaType.BodyStrong,
        )
        Gap(4)
        NText("Nothing is changed while it looks.", style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp))
        Gap(20)
        Column(Modifier.padding(horizontal = 20.dp)) {
            AppButton("Stop", onStop, Modifier.fillMaxWidth(), ButtonKind.GHOST, height = 44.dp)
        }
        Gap(24)
    }
}

@Composable
private fun ScanRing(step: ScanStep, checked: Int, ringSize: Dp = 156.dp) {
    val spin = rememberInfiniteTransition(label = "scan")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "scanAngle",
    )
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.085f
            val pad = stroke * 0.9f
            val corner = Offset(pad, pad)
            val box = Size(this.size.width - pad * 2f, this.size.height - pad * 2f)
            drawArc(GameColors.Track, 0f, 360f, false, corner, box, style = Stroke(stroke))
            drawArc(CacheColor.copy(alpha = 0.22f), angle, 100f, false, corner, box, style = Stroke(stroke * 2f, cap = StrokeCap.Round))
            drawArc(CacheColor, angle, 100f, false, corner, box, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (step == ScanStep.APPS || checked == 0) {
                NText("Apps", style = NovaType.NumberMid.copy(fontSize = 20.sp, lineHeight = 22.sp))
            } else {
                NText(NumberFormat.getIntegerInstance().format(checked), style = NovaType.NumberMid.copy(fontSize = 20.sp, lineHeight = 22.sp), maxLines = 1)
                NText("items checked", style = NovaType.NumberSmall)
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// What it found
// -------------------------------------------------------------------------------------------------

@Composable
private fun ReadyView(
    result: JunkResult,
    working: Boolean,
    shizukuReady: Boolean,
    onClean: (Set<JunkKind>, Boolean) -> Unit,
    onScanAgain: () -> Unit,
    onUsage: () -> Unit,
    onFiles: () -> Unit,
    onShizuku: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val cacheTotal = result.cacheTotal
    val cachesClearable = result.caches != null && cacheTotal > 0L && shizukuReady
    var cachesOn by remember(result) { mutableStateOf(cachesClearable) }
    var chosen by remember(result) { mutableStateOf(result.files.map { it.kind }.filter { it.onByDefault }.toSet()) }
    var confirming by remember(result) { mutableStateOf(false) }
    // Shizuku can come on while this list is open: the caches then become available without another look.
    val cachesSelected = cachesOn && cachesClearable

    val fileBytes = JunkMath.selectedBytes(result.files, chosen)
    val fileCount = JunkMath.selectedCount(result.files, chosen)
    val total = fileBytes + if (cachesSelected) cacheTotal else 0L
    val confirmLines = JunkMath.confirmLines(result.files, chosen)

    Column(Modifier.fillMaxWidth()) {
        Header(total, result, cachesSelected, chosen)

        if (result.caches == null) {
            Prompt("Usage access is off, so the cache of each app was not counted.", "Open Usage access", onUsage)
        } else if (cacheTotal > 0L) {
            JunkRow(
                color = CacheColor,
                title = "App caches",
                size = StorageFormat.bytes(cacheTotal),
                subtitle = if (shizukuReady) {
                    "${result.caches.size} apps. Stored by apps and made again when needed."
                } else {
                    "${result.caches.size} apps. Needs Shizuku to clear."
                },
                checked = cachesSelected,
                enabled = cachesClearable,
                onChange = { if (!working) cachesOn = it },
            )
            if (!shizukuReady) Prompt("Android only lets Shizuku clear the caches of other apps.", "Set up Shizuku", onShizuku)
        }

        for (found in result.files) {
            JunkRow(
                color = colorOf(found.kind),
                title = found.kind.title,
                size = StorageFormat.bytes(found.bytes),
                subtitle = "${found.count} ${if (found.count == 1) "file" else "files"}. ${found.kind.about}",
                checked = found.kind in chosen,
                enabled = true,
                onChange = { on -> if (!working) chosen = if (on) chosen + found.kind else chosen - found.kind },
            )
        }

        if (!result.filesLooked) {
            Prompt(
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    "All files access is off, so temporary files, logs and installers were not searched."
                } else {
                    "Searching files needs Android 11 or newer."
                },
                if (android.os.Build.VERSION.SDK_INT >= 30) "Open All files access" else null,
                onFiles,
            )
        } else if (result.files.isEmpty()) {
            Note("No temporary files, logs, thumbnails or installers were found.")
        }
        if (!result.complete) Note("The search stopped early to save time, so there may be more.", NovaColors.Yellow)

        val listed = JunkMath.topCaches(result.caches.orEmpty(), 6)
        if (listed.isNotEmpty()) {
            SectionLabel("Biggest caches")
            for (app in listed) CacheRow(app) { onOpenApp(app.packageName) }
            Note("Tap an app to open its storage page in Android and clear its cache there.")
        }

        Gap(8)
        Column(Modifier.padding(horizontal = 20.dp)) {
            AppButton(
                text = when {
                    working -> "Cleaning…"
                    total > 0L -> "Clean ${StorageFormat.bytes(total)}"
                    else -> "Nothing to clean"
                },
                onClick = { if (confirmLines.isNotEmpty()) confirming = true else onClean(chosen, cachesSelected) },
                modifier = Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                icon = NovaIcon.TRASH,
                enabled = !working && !confirming && (total > 0L || fileCount > 0),
            )
            Collapsible(confirming && !working) {
                Column(Modifier.padding(top = 12.dp)) {
                    NovaCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NText("Delete these for good?", style = NovaType.BodyStrong)
                            for (line in confirmLines) NText(line, style = NovaType.Body)
                            NText("This cannot be undone.", style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp), color = NovaColors.Yellow)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AppButton("Keep them", { confirming = false }, Modifier.weight(1f), ButtonKind.SECONDARY, height = 46.dp)
                                AppButton(
                                    "Delete",
                                    {
                                        confirming = false
                                        onClean(chosen, cachesSelected)
                                    },
                                    Modifier.weight(1f),
                                    ButtonKind.DANGER,
                                    height = 46.dp,
                                )
                            }
                        }
                    }
                }
            }
            if (!working && !confirming) {
                Gap(8)
                AppButton("Scan again", onScanAgain, Modifier.fillMaxWidth(), ButtonKind.GHOST, height = 44.dp)
            }
        }
        Gap(24)
    }
}

@Composable
private fun Header(total: Long, result: JunkResult, cachesSelected: Boolean, chosen: Set<JunkKind>) {
    val shown by animateFloatAsState(total.toFloat(), tween(450), label = "junkTotal")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
        NText(StorageFormat.bytes(shown.toLong()), style = NovaType.NumberBig, maxLines = 1)
        NText(
            if (total > 0L) "can be cleaned" else "nothing is switched on",
            Modifier.padding(top = 2.dp),
            NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp),
        )
        Spacer(Modifier.height(12.dp))
        val parts = ArrayList<Pair<Color, Long>>()
        parts.add(CacheColor to if (cachesSelected) result.cacheTotal else 0L)
        for (kind in JunkKind.entries) {
            val bytes = if (kind in chosen) result.files.firstOrNull { it.kind == kind }?.bytes ?: 0L else 0L
            parts.add(colorOf(kind) to bytes)
        }
        ShareBar(parts)
    }
}

/** One thin bar split by what is switched on. Each part eases to its share when something is switched on or off. */
@Composable
private fun ShareBar(parts: List<Pair<Color, Long>>) {
    val sum = parts.sumOf { it.second }
    Row(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(GameColors.Track),
    ) {
        for ((color, bytes) in parts) {
            val weight by animateFloatAsState(
                if (sum > 0L) bytes.toFloat() / sum.toFloat() else 0f,
                spring(dampingRatio = 0.9f, stiffness = 180f),
                label = "share",
            )
            Box(Modifier.weight(weight.coerceAtLeast(0.0001f)).fillMaxHeight().background(color))
        }
        // The empty rest of the bar when nothing is switched on.
        Box(Modifier.weight(if (sum > 0L) 0.0001f else 1f).fillMaxHeight())
    }
}

@Composable
private fun JunkRow(
    color: Color,
    title: String,
    size: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(enabled = enabled, label = "$title, $size", pressedScale = 0.99f, onClick = { onChange(!checked) })
            .defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (enabled) color else NovaColors.Text4))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NText(
                    title,
                    Modifier.weight(1f),
                    NovaType.BodyStrong,
                    color = if (enabled) Color.Unspecified else NovaColors.Text3,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                NText(size, style = NovaType.NumberMid, color = if (enabled) NovaColors.Text1 else NovaColors.Text3, maxLines = 1)
            }
            NText(subtitle, Modifier.padding(top = 2.dp), NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp))
        }
        Spacer(Modifier.width(16.dp))
        NovaSwitch(checked && enabled, null)
    }
}

@Composable
private fun CacheRow(app: AppCache, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(label = "${app.label}, ${StorageFormat.bytes(app.bytes)} of cache. Open its storage page", pressedScale = 0.99f, onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconView(app.packageName, 34.dp)
        Spacer(Modifier.width(14.dp))
        NText(app.label, Modifier.weight(1f), NovaType.Body, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        NText(StorageFormat.bytes(app.bytes), style = NovaType.NumberMid, maxLines = 1)
    }
}

/** A missing access, said plainly, with the one button that opens the place to give it. */
@Composable
private fun Prompt(text: String, button: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        NText(text, style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp), color = NovaColors.Yellow)
        if (button != null) {
            Gap(8)
            AppButton(button, onClick, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, height = 44.dp)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Result
// -------------------------------------------------------------------------------------------------

@Composable
private fun DoneView(done: JunkState.Done, onAgain: () -> Unit, onClose: () -> Unit) {
    val report = done.report
    val success = report.totalBytes >= JunkMath.MEANINGFUL_BYTES || report.filesDeleted > 0
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    val tint = if (success) GameColors.Good else NovaColors.Text3
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(20)
        Box(
            Modifier
                .size(96.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    alpha = pop.value.coerceIn(0f, 1f)
                }
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            NovaIconView(if (success) NovaIcon.CHECK else NovaIcon.INFO, tint, size = 44.dp)
        }
        Gap(14)
        NText(report.headline(), style = NovaType.NumberBig, maxLines = 2)
        Gap(10)
        Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (line in report.lines()) {
                if (line != report.headline()) NText(line, style = NovaType.Body, maxLines = 3)
            }
        }
        if (done.freeNow >= 0L) {
            Gap(8)
            InfoRow("Free space now", StorageFormat.bytes(done.freeNow))
        }
        val cacheFreed = report.cacheFreed
        if (cacheFreed != null && done.result.cacheTotal - cacheFreed >= JunkMath.MEANINGFUL_BYTES) {
            Note("Android decides which caches it can remove, so the space freed can be less than the size found.")
        }
        Gap(16)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppButton("Scan again", onAgain, Modifier.weight(1f), ButtonKind.SECONDARY)
            AppButton("Done", onClose, Modifier.weight(1f), ButtonKind.PRIMARY)
        }
        Gap(24)
    }
}
