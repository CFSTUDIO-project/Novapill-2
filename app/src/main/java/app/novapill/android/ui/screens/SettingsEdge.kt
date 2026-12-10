package app.novapill.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.novapill.android.NovaGraph
import app.novapill.android.overlay.ui.EdgeHudMetrics
import app.novapill.android.perm.Permissions
import app.novapill.android.settings.EdgeSide
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.IntSliderRow
import app.novapill.android.ui.components.ScreenScaffold
import app.novapill.android.ui.components.SectionLabel
import app.novapill.android.ui.components.SegmentedRow
import app.novapill.android.ui.components.SwitchRow
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.util.IntentLauncher

// -------------------------------------------------------------------------------------------------
// Edge controls: the slim volume and brightness bar on the screen edge
// -------------------------------------------------------------------------------------------------

@Composable
internal fun EdgeHudPage(nav: SettingsNav) {
    val s = rememberSettings()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val overlayOk = remember(nav.resumeTick) { Permissions.canDrawOverlays(context) }
    val canWrite = remember(nav.resumeTick) { runCatching { Settings.System.canWrite(context) }.getOrDefault(false) }

    ScreenScaffold(title = "Edge controls", onBack = nav.back) {
        EdgePreview(
            side = s.edgeHudSide,
            topDp = s.edgeHudTopDp,
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
            active = s.edgeHud,
        )
        SwitchRow(
            title = "Volume and brightness bar",
            checked = s.edgeHud,
            onChange = { v -> save { it.copy(edgeHud = v) } },
            subtitle = "A slim bar slides out of the screen edge when the volume or the brightness changes. Drag it to set the level.",
        )
        Collapsible(s.edgeHud) {
            EdgeHudOptions(s, overlayOk, canWrite) {
                IntentLauncher.start(
                    context,
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }
        }
    }
}

@Composable
private fun EdgeHudOptions(
    s: app.novapill.android.settings.NovaSettings,
    overlayOk: Boolean,
    canWrite: Boolean,
    onAllowBrightness: () -> Unit,
) {
    SegmentedRow(
        title = "Side",
        options = listOf("Left", "Right"),
        selected = s.edgeHudSide.ordinal,
        onSelect = { i -> save { it.copy(edgeHudSide = EdgeSide.entries[i]) } },
    )

    SectionLabel("Shows")
    SwitchRow(
        title = "Volume",
        checked = s.edgeHudVolume,
        onChange = { v -> save { it.copy(edgeHudVolume = v) } },
        subtitle = "Media, ringtone, alarm, notification and call volume, with the right icon for each.",
    )
    SwitchRow(
        title = "Brightness",
        checked = s.edgeHudBrightness,
        onChange = { v -> save { it.copy(edgeHudBrightness = v) } },
        subtitle = "A sun icon and the percentage when the screen brightness changes.",
    )

    SectionLabel("Timing and place")
    IntSliderRow(
        title = "Visible for",
        value = s.edgeHudTimeoutMs,
        min = 1000,
        max = 6000,
        step = 200,
        onChange = { v -> save { it.copy(edgeHudTimeoutMs = v) } },
        format = { "%.1f s".format(it / 1000f) },
    )
    IntSliderRow(
        title = "Height on the screen",
        value = s.edgeHudTopDp,
        min = 60,
        max = 600,
        step = 10,
        onChange = { v -> save { it.copy(edgeHudTopDp = v) } },
        unit = " dp from the top",
    )

    SectionLabel("Try it")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppButton(
            "Volume bar",
            { NovaGraph.edgeHud.preview(brightness = false) },
            Modifier.weight(1f),
            ButtonKind.SECONDARY,
            enabled = overlayOk && s.edgeHudVolume,
            height = 46.dp,
        )
        AppButton(
            "Brightness bar",
            { NovaGraph.edgeHud.preview(brightness = true) },
            Modifier.weight(1f),
            ButtonKind.SECONDARY,
            enabled = overlayOk && s.edgeHudBrightness,
            height = 46.dp,
        )
    }
    if (!overlayOk) {
        Note("The bar needs \"Display over other apps\". Allow it in Privacy & Permissions.", NovaColors.Danger)
    }

    if (s.edgeHudBrightness) {
        SectionLabel("Changing the brightness")
        if (canWrite) {
            Note("Allowed. Dragging the brightness bar switches the screen to manual brightness.")
        } else {
            Note(
                "Android only lets an app change the brightness after you allow \"Modify system settings\". Until then the brightness bar only " +
                    "shows the level.",
            )
            AppButton(
                "Allow changing brightness",
                onAllowBrightness,
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                ButtonKind.PRIMARY,
                height = 48.dp,
            )
        }
    }
    Note("Android's own volume panel still appears when you press the volume buttons. An app cannot hide it.")
}

/** A phone with the bar drawn where it will appear: it moves to the chosen side and height as the settings change. */
@Composable
private fun EdgePreview(side: EdgeSide, topDp: Int, screenWidthDp: Int, screenHeightDp: Int, active: Boolean) {
    val right by animateFloatAsState(
        targetValue = if (side == EdgeSide.RIGHT) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "edgePreviewSide",
    )
    val top by animateFloatAsState(
        targetValue = (topDp.toFloat() / screenHeightDp.coerceAtLeast(1)).coerceIn(0f, 0.95f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
        label = "edgePreviewTop",
    )
    val dim by animateFloatAsState(if (active) 1f else 0.25f, tween(220), label = "edgePreviewDim")
    val level by rememberInfiniteTransition(label = "edgePreviewLevel").animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "edgePreviewLevelValue",
    )
    val heightFraction = (EdgeHudMetrics.HEIGHT_DP.toFloat() / screenHeightDp.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
    val widthFraction = (EdgeHudMetrics.WIDTH_DP.toFloat() / screenWidthDp.coerceAtLeast(1)).coerceIn(0.05f, 0.4f)

    Box(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 120.dp, height = 214.dp)) {
            drawEdgePreview(right, top, heightFraction, widthFraction, level, dim)
        }
    }
}

private fun DrawScope.drawEdgePreview(
    right: Float,
    top: Float,
    heightFraction: Float,
    widthFraction: Float,
    level: Float,
    dim: Float,
) {
    val w = this.size.width
    val h = this.size.height
    val outer = 20.dp.toPx()
    val bezel = 3.dp.toPx()
    drawRoundRect(color = Color(0xFF08080A), cornerRadius = CornerRadius(outer, outer))
    drawRoundRect(color = Color(0x33FFFFFF), cornerRadius = CornerRadius(outer, outer), style = Stroke(width = 1.2f.dp.toPx()))

    val sL = bezel
    val sT = bezel
    val sW = w - bezel * 2f
    val sH = h - bezel * 2f
    val inner = outer - bezel
    val screen = Path().apply {
        addRoundRect(RoundRect(sL, sT, sL + sW, sT + sH, CornerRadius(inner, inner)))
    }
    clipPath(screen) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF3B0E1D), Color(0xFF16080F), Color(0xFF09090C)),
                startY = sT,
                endY = sT + sH,
            ),
            topLeft = Offset(sL, sT),
            size = Size(sW, sH),
        )
        val capW = (sW * widthFraction).coerceIn(9.dp.toPx(), 24.dp.toPx())
        val capH = sH * heightFraction
        val capTop = sT + sH * top
        val radius = capW / 2f
        // The bar is round on the inner side and runs off the screen on the edge side, like the real one.
        val capLeft = (sL - radius) + (sW - capW + radius) * right
        val capPath = Path().apply {
            addRoundRect(RoundRect(capLeft, capTop, capLeft + capW + radius, capTop + capH, CornerRadius(radius, radius)))
        }
        drawPath(capPath, Color(0xF2070708), alpha = dim)
        clipPath(capPath) {
            val fillH = capH * level
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFF3D5E), NovaColors.Crimson),
                    startY = capTop + capH - fillH,
                    endY = capTop + capH,
                ),
                topLeft = Offset(capLeft, capTop + capH - fillH),
                size = Size(capW + radius, fillH),
                alpha = dim,
            )
        }
        drawPath(capPath, Color(0x4DFFFFFF), alpha = dim, style = Stroke(width = 0.8f.dp.toPx()))
    }
}
