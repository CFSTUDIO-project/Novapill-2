package app.novapill.android.overlay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.WifiNetwork
import app.novapill.android.overlay.IslandActions
import app.novapill.android.overlay.IslandUi
import app.novapill.android.system.BluetoothDeviceInfo
import app.novapill.android.system.ControlAction
import app.novapill.android.system.ControlLogic
import app.novapill.android.system.ControlSheet
import app.novapill.android.system.ControlState
import app.novapill.android.system.FocusMode
import app.novapill.android.system.NightMode
import app.novapill.android.system.RingerMode
import app.novapill.android.system.ShellLink
import app.novapill.android.system.SystemAccess
import app.novapill.android.system.SystemPanel
import app.novapill.android.system.VolumeStream
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/*
 * The sheets behind the More page: Volume, Display, Internet, Bluetooth and Focus. They are NOVA PILL's own screens,
 * so nothing here opens Android's panels unless Android gives an app no other way (and the card then says so with an
 * arrow before the tap, never after). A switch only moves when Android reports that it moved.
 */

private val CARD = RoundedCornerShape(18.dp)
private val SOFT_WHITE = Color.White.copy(alpha = 0.18f)

@Composable
internal fun ControlSheetPanel(ui: IslandUi, sheet: ControlSheet, actions: IslandActions, topPadDp: Float) {
    val c = ui.tools.controls
    val act: (ControlAction) -> Unit = { actions.control(it) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(topPadDp.dp))
        SheetHeader(sheet, c.link) { actions.closeSheet() }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (sheet) {
                ControlSheet.VOLUME -> VolumeSheet(c, act)
                ControlSheet.DISPLAY -> DisplaySheet(c, act)
                ControlSheet.INTERNET -> InternetSheet(c, act)
                ControlSheet.BLUETOOTH -> BluetoothSheet(c, act)
                ControlSheet.FOCUS -> FocusSheet(c, act)
            }
            MessageBar(c.message, Modifier.align(Alignment.BottomCenter))
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Frame
// ---------------------------------------------------------------------------------------------

@Composable
private fun SheetHeader(sheet: ControlSheet, link: ShellLink, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(NovaIcon.CHEVRON_LEFT, "Back to the Quick panel", onBack, size = 40.dp, container = NovaColors.Surface3, iconSize = 20.dp)
        Spacer(Modifier.width(12.dp))
        PillText(sheet.title, NovaType.Title.copy(fontSize = 17.sp, lineHeight = 22.sp), modifier = Modifier.weight(1f))
        if (link == ShellLink.READY) ShellBadge()
    }
}

/** Says that Shizuku is connected, so the person knows the switches here act directly. */
@Composable
private fun ShellBadge() {
    Row(
        Modifier.height(24.dp).clip(CircleShape).background(NovaColors.Surface3).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(NovaColors.Green))
        Spacer(Modifier.width(6.dp))
        PillText("Shizuku", NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 13.sp), color = NovaColors.Text2)
    }
}

@Composable
private fun SheetColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
        Spacer(Modifier.height(22.dp))
    }
}

/** The last thing that could not be done, floating over the bottom of the sheet for a few seconds. */
@Composable
private fun MessageBar(message: String?, modifier: Modifier) {
    val latest = rememberLatest(message)
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 2 },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF2A2A30))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NovaIconView(NovaIcon.INFO, NovaColors.Text2, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            PillText(latest.orEmpty(), NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp), color = NovaColors.Text1, maxLines = 2)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Volume
// ---------------------------------------------------------------------------------------------

@Composable
private fun VolumeSheet(c: ControlState, act: (ControlAction) -> Unit) {
    SheetColumn {
        for (stream in VolumeStream.entries) {
            val level = c.volume(stream)
            LevelSlider(
                icon = volumeIcon(stream, level.fraction),
                label = stream.label,
                fraction = level.fraction,
                valueText = "${ControlLogic.percent(level.fraction)}%",
                enabled = level.max > level.min,
                onChange = { act(ControlAction.SetVolume(stream, it)) },
            )
        }
        Segmented(
            options = listOf("Sound", "Vibrate", "Silent"),
            selected = c.ringer.ordinal,
            onSelect = { act(ControlAction.SetRinger(RingerMode.entries[it])) },
        )
        if (!c.dndAccess && !c.shell) {
            NoticeRow("Silent needs Do Not Disturb access.", "Allow") { act(ControlAction.Allow(SystemAccess.DO_NOT_DISTURB)) }
        }
    }
}

private fun volumeIcon(stream: VolumeStream, fraction: Float): NovaIcon = when (stream) {
    VolumeStream.MEDIA -> when {
        fraction <= 0f -> NovaIcon.MUTE
        fraction < 0.5f -> NovaIcon.VOLUME_LOW
        else -> NovaIcon.VOLUME
    }
    VolumeStream.RING -> NovaIcon.PHONE
    VolumeStream.ALARM -> NovaIcon.ALARM
    VolumeStream.NOTIFICATION -> NovaIcon.BELL
}

// ---------------------------------------------------------------------------------------------
// Display
// ---------------------------------------------------------------------------------------------

@Composable
private fun DisplaySheet(c: ControlState, act: (ControlAction) -> Unit) {
    SheetColumn {
        LevelSlider(
            icon = NovaIcon.SUN,
            label = "Brightness",
            fraction = ControlLogic.brightnessFraction(c.brightness),
            valueText = if (c.autoBrightness) "Auto" else "${ControlLogic.percent(ControlLogic.brightnessFraction(c.brightness))}%",
            enabled = c.canWriteSettings,
            onChange = { act(ControlAction.SetBrightness(it)) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipToggle(NovaIcon.SPARKLE, "Auto brightness", c.autoBrightness, c.canWriteSettings, Modifier.weight(1f)) {
                act(ControlAction.SetAutoBrightness(!c.autoBrightness))
            }
            ChipToggle(NovaIcon.ROTATE, "Auto-rotate", c.autoRotate, c.canWriteSettings, Modifier.weight(1f)) {
                act(ControlAction.SetAutoRotate(!c.autoRotate))
            }
        }
        if (!c.canWriteSettings) {
            NoticeRow("Brightness, timeout and rotation need “Modify system settings”.", "Allow") {
                act(ControlAction.Allow(SystemAccess.WRITE_SETTINGS))
            }
        }
        SheetCaption("Screen turns off after ${ControlLogic.timeoutLong(c.screenTimeoutMs)}")
        Segmented(
            options = ControlLogic.TIMEOUTS_MS.map { ControlLogic.timeoutShort(it) },
            selected = ControlLogic.timeoutIndex(c.screenTimeoutMs),
            enabled = c.canWriteSettings,
            onSelect = { act(ControlAction.SetScreenTimeout(ControlLogic.TIMEOUTS_MS[it])) },
        )
        SheetCaption("Dark mode")
        Segmented(
            options = listOf("Light", "Dark", "Auto"),
            selected = c.nightMode?.let { NightMode.entries.indexOf(it) } ?: -1,
            onSelect = { i ->
                // Without Shizuku Android keeps this switch to itself, so the tap opens its display page.
                if (c.shell) act(ControlAction.SetNightMode(NightMode.entries[i])) else act(ControlAction.OpenSystem(SystemPanel.DISPLAY))
            },
        )
        ShellNotice(c.link, "switch dark mode") { act(ControlAction.SetUpShell) }
    }
}

// ---------------------------------------------------------------------------------------------
// Internet
// ---------------------------------------------------------------------------------------------

@Composable
private fun InternetSheet(c: ControlState, act: (ControlAction) -> Unit) {
    SheetColumn {
        val wifiCaption = buildString {
            append(ControlLogic.wifiCaption(c.wifiEnabled, c.wifiBusy, c.wifiConnected, c.wifiSsid))
            if (c.wifiConnected) ControlLogic.linkCaption(c.wifiFrequencyMhz, c.wifiLinkMbps)?.let { append(" · ").append(it) }
        }
        ToggleCard(
            icon = NovaIcon.WIFI,
            title = "Wi-Fi",
            caption = wifiCaption,
            on = c.wifiEnabled,
            busy = c.wifiBusy,
            direct = c.shell,
        ) { act(ControlAction.SetWifi(!c.wifiEnabled)) }
        ToggleCard(
            icon = NovaIcon.SIGNAL,
            title = "Mobile data",
            caption = ControlLogic.mobileDataCaption(c.mobileData),
            on = c.mobileData == true,
            busy = false,
            direct = c.shell,
        ) { act(ControlAction.SetMobileData(c.mobileData != true)) }
        ToggleCard(
            icon = NovaIcon.AIRPLANE,
            title = "Airplane mode",
            caption = if (c.airplane) "On" else "Off",
            on = c.airplane,
            busy = false,
            direct = c.shell,
        ) { act(ControlAction.SetAirplane(!c.airplane)) }
        if (c.shell && c.wifiEnabled && !c.airplane) NetworkList(c, act)
        ShellNotice(c.link, "switch Wi-Fi, mobile data and airplane mode") { act(ControlAction.SetUpShell) }
    }
}

@Composable
private fun NetworkList(c: ControlState, act: (ControlAction) -> Unit) {
    Spacer(Modifier.height(2.dp))
    Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        PillText("Nearby networks", NovaType.BodyStrong.copy(fontSize = 13.sp, lineHeight = 18.sp), modifier = Modifier.weight(1f))
        PillButton(
            text = if (c.wifiScanning) "Scanning" else "Scan again",
            onClick = { act(ControlAction.ScanWifi) },
            icon = NovaIcon.RESET,
            enabled = !c.wifiScanning,
            height = 30.dp,
            fontSize = 12,
        )
    }
    if (c.wifiNetworks.isEmpty()) {
        SheetCaption(if (c.wifiScanning) "Looking for networks" else "No networks found. Scan again to look.")
    } else {
        for (network in c.wifiNetworks.take(12)) {
            NetworkRow(network, connected = network.ssid == c.wifiSsid) {
                // An open network is joined here. A secured one needs a password, which Android asks for in its own page.
                if (network.secured) act(ControlAction.OpenSystem(SystemPanel.WIFI)) else act(ControlAction.ConnectWifi(network.ssid, null, false))
            }
        }
    }
}

@Composable
private fun NetworkRow(network: WifiNetwork, connected: Boolean, onClick: () -> Unit) {
    val detail = listOfNotNull(
        if (network.is5Ghz) "5 GHz" else "2.4 GHz",
        if (network.secured) "Secured" else "Open",
    ).joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .pressable(label = "${network.ssid}, $detail", pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(if (connected) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SignalBars(network.level, if (connected) NovaColors.Text1 else NovaColors.Text2)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            PillText(network.ssid, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp))
            PillText(detail, NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp), color = NovaColors.Text3)
        }
        when {
            connected -> NovaIconView(NovaIcon.CHECK, NovaColors.Text1, size = 18.dp)
            network.secured -> NovaIconView(NovaIcon.OPEN, NovaColors.Text4, size = 16.dp)
        }
    }
}

/** Four bars; the first [level] of them are lit. */
@Composable
private fun SignalBars(level: Int, tint: Color) {
    Canvas(Modifier.size(width = 20.dp, height = 16.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = 2.6f.dp.toPx()
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        for (i in 0 until 4) {
            val h = this.size.height * (0.32f + 0.22f * i)
            drawRoundRect(
                color = if (i < level) tint else tint.copy(alpha = 0.22f),
                topLeft = Offset(i * (barWidth + gap), this.size.height - h),
                size = Size(barWidth, h),
                cornerRadius = radius,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Bluetooth
// ---------------------------------------------------------------------------------------------

@Composable
private fun BluetoothSheet(c: ControlState, act: (ControlAction) -> Unit) {
    SheetColumn {
        ToggleCard(
            icon = NovaIcon.BLUETOOTH,
            title = "Bluetooth",
            caption = ControlLogic.bluetoothCaption(c.bluetoothEnabled, c.bluetoothBusy),
            on = c.bluetoothEnabled,
            busy = c.bluetoothBusy,
            direct = c.shell,
        ) { act(ControlAction.SetBluetooth(!c.bluetoothEnabled)) }
        if (c.bluetoothEnabled && !c.bluetoothBusy) {
            if (!c.bluetoothCanList) {
                NoticeRow("Seeing paired devices needs Nearby devices access.", "Allow") {
                    act(ControlAction.Allow(SystemAccess.BLUETOOTH))
                }
            } else if (c.bluetoothDevices.isEmpty()) {
                SheetCaption("No paired devices yet.")
            } else {
                for (device in c.bluetoothDevices.take(10)) DeviceRow(device)
            }
            PillButton(
                text = "Pair a new device",
                onClick = { act(ControlAction.OpenSystem(SystemPanel.BLUETOOTH)) },
                modifier = Modifier.fillMaxWidth(),
                icon = NovaIcon.PLUS,
                height = 38.dp,
                fontSize = 13,
            )
        }
        ShellNotice(c.link, "switch Bluetooth") { act(ControlAction.SetUpShell) }
    }
}

@Composable
private fun DeviceRow(device: BluetoothDeviceInfo) {
    val state = when (device.connected) {
        true -> "Connected"
        false -> "Paired, not connected"
        null -> "Paired"
    }
    Row(
        Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NovaIconView(NovaIcon.BLUETOOTH, if (device.connected == true) NovaColors.Text1 else NovaColors.Text3, size = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            PillText(device.name, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp))
            PillText(state, NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp), color = NovaColors.Text3)
        }
        if (device.connected == true) Box(Modifier.size(7.dp).clip(CircleShape).background(NovaColors.Green))
    }
}

// ---------------------------------------------------------------------------------------------
// Focus
// ---------------------------------------------------------------------------------------------

@Composable
private fun FocusSheet(c: ControlState, act: (ControlAction) -> Unit) {
    SheetColumn {
        for (mode in FocusMode.entries) {
            FocusRow(mode, selected = c.focus == mode) { act(ControlAction.SetFocus(mode)) }
        }
        if (!c.dndAccess && !c.shell) {
            NoticeRow("Allow Do Not Disturb access to switch Focus here.", "Allow") {
                act(ControlAction.Allow(SystemAccess.DO_NOT_DISTURB))
            }
        }
    }
}

@Composable
private fun FocusRow(mode: FocusMode, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Color.White else NovaColors.Surface3, tween(180), label = "focusBg")
    val fg by animateColorAsState(if (selected) Color.Black else NovaColors.Text1, tween(180), label = "focusFg")
    val sub by animateColorAsState(if (selected) Color(0xFF4A4A52) else NovaColors.Text3, tween(180), label = "focusSub")
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .pressable(label = "${mode.label}. ${mode.detail}", pressedScale = 0.975f, onClick = onClick)
            .clip(CARD)
            .background(bg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            PillText(mode.label, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp), color = fg)
            PillText(mode.detail, NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp), color = sub)
        }
        val check by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "focusCheck")
        Box(Modifier.size(22.dp).alpha(check)) {
            NovaIconView(NovaIcon.CHECK, Color.Black, size = 22.dp)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------------------------

/**
 * A big, full-width level control. The fill is white; where it covers the icon and the words they turn black, so
 * they stay readable on both sides of the edge. The finger drives the fill directly; once it lifts, the fill eases to
 * the value Android reports.
 */
@Composable
private fun LevelSlider(
    icon: NovaIcon,
    label: String,
    fraction: Float,
    valueText: String,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(0f) }
    val target = if (dragging) local else fraction.coerceIn(0f, 1f)
    val shown by animateFloatAsState(
        targetValue = target,
        animationSpec = if (dragging) snap() else spring(dampingRatio = 0.9f, stiffness = 450f),
        label = "level",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(height / 2))
            .background(NovaColors.Surface3)
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
                if (enabled) {
                    setProgress { v ->
                        onChange(v.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onTap = { o -> onChange((o.x / size.width).coerceIn(0f, 1f)) })
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        local = (o.x / size.width).coerceIn(0f, 1f)
                        onChange(local)
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        local = (local + amount / size.width).coerceIn(0f, 1f)
                        onChange(local)
                    },
                )
            }
            .drawBehind { drawRect(Color.White, size = Size(this.size.width * shown, this.size.height)) },
    ) {
        LevelContent(icon, label, valueText, NovaColors.Text1)
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(right = this.size.width * shown) { this@drawWithContent.drawContent() }
                },
        ) {
            LevelContent(icon, label, valueText, Color.Black)
        }
    }
}

@Composable
private fun LevelContent(icon: NovaIcon, label: String, valueText: String, tint: Color) {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        NovaIconView(icon, tint, size = 20.dp)
        Spacer(Modifier.width(10.dp))
        PillText(label, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp), modifier = Modifier.weight(1f), color = tint)
        PillText(valueText, NovaType.NumberMid.copy(fontSize = 13.sp), color = tint)
    }
}

/** Pill with a sliding white thumb. [selected] may be -1 when Android holds a value none of the options stands for. */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 36.dp,
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(NovaColors.Surface3),
    ) {
        val count = options.size.coerceAtLeast(1)
        val segment = maxWidth / count
        val thumbX by animateDpAsState(segment * selected.coerceAtLeast(0), spring(dampingRatio = 0.8f, stiffness = 520f), label = "segX")
        val thumbAlpha by animateFloatAsState(if (selected >= 0) 1f else 0f, tween(160), label = "segA")
        Box(
            Modifier
                .offset(x = thumbX)
                .width(segment)
                .fillMaxHeight()
                .padding(3.dp)
                .alpha(thumbAlpha)
                .clip(CircleShape)
                .background(Color.White),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, text ->
                val tint by animateColorAsState(if (index == selected) Color.Black else NovaColors.Text2, tween(160), label = "segTint")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable(enabled = enabled, label = text, pressedScale = 0.95f) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    PillText(text, NovaType.Button.copy(fontSize = 12.sp, lineHeight = 16.sp), color = tint)
                }
            }
        }
    }
}

/**
 * A setting that is either on or off. With [direct] the card shows a switch and acts on a tap. Without it, a tap can
 * only send the person to Android's own page, so the card shows an arrow instead of a switch that would not stay put.
 */
@Composable
private fun ToggleCard(
    icon: NovaIcon,
    title: String,
    caption: String,
    on: Boolean,
    busy: Boolean,
    direct: Boolean,
    onClick: () -> Unit,
) {
    val badge by animateColorAsState(if (on) Color.White else Color(0xFF2A2A30), tween(200), label = "badge")
    val glyph by animateColorAsState(if (on) Color.Black else NovaColors.Text2, tween(200), label = "glyph")
    val where = if (direct) "" else ". Opens Android's page"
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressable(enabled = !busy, label = "$title, $caption$where", pressedScale = 0.975f, onClick = onClick)
            .clip(CARD)
            .background(NovaColors.Surface3)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(badge), contentAlignment = Alignment.Center) {
            NovaIconView(icon, glyph, size = 20.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            PillText(title, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp))
            PillText(caption, NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp), color = NovaColors.Text3)
        }
        if (direct) {
            SwitchKnob(on, busy)
        } else {
            NovaIconView(NovaIcon.OPEN, NovaColors.Text3, size = 18.dp)
        }
    }
}

@Composable
private fun SwitchKnob(on: Boolean, busy: Boolean) {
    val track by animateColorAsState(if (on) Color.White else SOFT_WHITE, tween(200), label = "track")
    val knobColor by animateColorAsState(if (on) Color.Black else Color.White, tween(200), label = "knobColor")
    val x by animateDpAsState(if (on) 18.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = 600f), label = "knobX")
    // The breathing loop only exists while Android is still switching; an idle switch costs no frames.
    val knobAlpha = if (busy) {
        val pulse = rememberInfiniteTransition(label = "busy")
        pulse.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
            label = "breath",
        ).value
    } else {
        1f
    }
    Box(Modifier.size(width = 42.dp, height = 24.dp).clip(CircleShape).background(track).padding(3.dp)) {
        Box(
            Modifier
                .offset(x = x)
                .size(18.dp)
                .alpha(knobAlpha)
                .clip(CircleShape)
                .background(knobColor),
        )
    }
}

/** Compact on/off chip with a leading icon. */
@Composable
private fun ChipToggle(icon: NovaIcon, text: String, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Color.White else NovaColors.Surface3, tween(180), label = "chipBg")
    val fg by animateColorAsState(if (on) Color.Black else NovaColors.Text2, tween(180), label = "chipFg")
    Row(
        modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .pressable(enabled = enabled, label = "$text, ${if (on) "on" else "off"}", pressedScale = 0.95f, onClick = onClick)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NovaIconView(icon, fg, size = 16.dp)
        Spacer(Modifier.width(6.dp))
        PillText(text, NovaType.Button.copy(fontSize = 12.sp, lineHeight = 16.sp), color = fg)
    }
}

@Composable
private fun SheetCaption(text: String) {
    PillText(
        text,
        NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
        modifier = Modifier.padding(horizontal = 4.dp),
        color = NovaColors.Text3,
        maxLines = 2,
    )
}

/** A blocked state with its way out: what is missing, and the one button that fixes it. */
@Composable
private fun NoticeRow(text: String, button: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NovaColors.Surface2)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillText(text, NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp), modifier = Modifier.weight(1f), color = NovaColors.Text2, maxLines = 3)
        Spacer(Modifier.width(8.dp))
        PillButton(button, onClick, container = Color.White, content = Color.Black, height = 32.dp, fontSize = 12)
    }
}

/** Shown while Shizuku is not ready: what it would add, and the next step toward it. */
@Composable
private fun ShellNotice(link: ShellLink, what: String, onSetUp: () -> Unit) {
    val (text, button) = when (link) {
        ShellLink.READY -> return
        ShellLink.MISSING -> "Android lets only Shizuku $what. Without it, a tap opens Android's own page." to "Get Shizuku"
        ShellLink.STOPPED -> "Shizuku is installed but not running. Start it to $what from here." to "Open Shizuku"
        ShellLink.NEEDS_PERMISSION -> "Allow NOVA PILL in Shizuku to $what from here." to "Allow"
    }
    NoticeRow(text, button, onSetUp)
}
