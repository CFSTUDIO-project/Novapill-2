package app.novapill.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.overlay.PillKind
import app.novapill.android.overlay.ui.NotchShape
import app.novapill.android.settings.IslandStyle
import app.novapill.android.ui.components.Hairline
import app.novapill.android.ui.components.IntSliderRow
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.ScreenScaffold
import app.novapill.android.ui.components.SectionLabel
import app.novapill.android.ui.components.SwitchRow
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

// -------------------------------------------------------------------------------------------------
// Style & effects: Island or Notch, blur, colour glow, weather motion. The live pill stays pinned on top.
// -------------------------------------------------------------------------------------------------

@Composable
internal fun StylePage(nav: SettingsNav) {
    val s = rememberSettings()
    val context = LocalContext.current
    val model = remember { PreviewModel(context.applicationContext) }
    val expanded = model.kind == PillKind.EXPANDED
    val previewHeight by animateDpAsState(
        if (expanded) 300.dp else 104.dp,
        spring(dampingRatio = 0.9f, stiffness = 420f),
        label = "stylePreviewHeight",
    )

    ScreenScaffold(title = "Style & effects", onBack = nav.back, scroll = false) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            PreviewIsland(model, height = previewHeight)
        }
        NText(
            "Live preview with sample data. Tap it to open the music card.",
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
        )
        Hairline(Modifier.padding(top = 4.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SectionLabel("Shape")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StyleCard(
                    title = "Island",
                    caption = "Floats just below the top edge",
                    notch = false,
                    selected = s.islandStyle == IslandStyle.ISLAND,
                    reduced = s.reducedMotion,
                    onClick = { save { it.copy(islandStyle = IslandStyle.ISLAND) } },
                    modifier = Modifier.weight(1f),
                )
                StyleCard(
                    title = "Notch",
                    caption = "Hangs from the top edge",
                    notch = true,
                    selected = s.islandStyle == IslandStyle.NOTCH,
                    reduced = s.reducedMotion,
                    onClick = { save { it.copy(islandStyle = IslandStyle.NOTCH) } },
                    modifier = Modifier.weight(1f),
                )
            }
            val islandChosen = s.islandStyle == IslandStyle.ISLAND
            SwitchRow(
                title = "Notch in landscape",
                checked = s.notchInLandscape || !islandChosen,
                onChange = { v -> save { it.copy(notchInLandscape = v) } },
                subtitle = if (islandChosen) {
                    "When you rotate the phone, the pill attaches to the top edge like a notch and goes back to the Island when you rotate back."
                } else {
                    "Not needed: the Notch shape is already on in every orientation."
                },
                enabled = islandChosen,
            )

            SectionLabel("Blur")
            SwitchRow(
                title = "Blurred cover background",
                checked = s.blurEnabled,
                onChange = { v -> save { it.copy(blurEnabled = v) } },
                subtitle = "The music cards paint the cover art, softly blurred, behind the controls. Off gives a plain black card and saves a little battery.",
            )
            Collapsible(s.blurEnabled) {
                IntSliderRow(
                    title = "Blur strength",
                    value = s.blurStrength,
                    min = 0,
                    max = 100,
                    step = 5,
                    onChange = { v -> save { it.copy(blurStrength = v) } },
                    unit = " %",
                )
            }

            SectionLabel("Music colour")
            SwitchRow(
                title = "Glow from the track colour",
                checked = s.musicGlow,
                onChange = { v -> save { it.copy(musicGlow = v) } },
                subtitle = "The colour of the cover art washes over the music cards and lights the bottom edge, a little transparent.",
            )
            Collapsible(s.musicGlow) {
                IntSliderRow(
                    title = "Glow intensity",
                    value = s.glowIntensity,
                    min = 10,
                    max = 100,
                    step = 5,
                    onChange = { v -> save { it.copy(glowIntensity = v) } },
                    unit = " %",
                )
            }
            SwitchRow(
                title = "Lyrics in the small pill",
                checked = s.compactLyrics,
                onChange = { v -> save { it.copy(compactLyrics = v) } },
                subtitle = "While music plays in the small pill, the current synced line replaces the title. Without synced lyrics the title stays.",
            )

            SectionLabel("Weather")
            SwitchRow(
                title = "Animated weather icon",
                checked = s.weatherAnimated,
                onChange = { v -> save { it.copy(weatherAnimated = v) } },
                subtitle = "Rain, snow, clouds and sun move in the resting pill and the quick panel. The conditions are real data for your city; off shows still icons.",
            )
            Note("The city and the temperature unit are set in Utilities and Quick panel.")
        }
    }
}

/** Shows [content] with a smooth open and close, so dependent controls slide in instead of popping. */
@Composable
internal fun Collapsible(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

// -------------------------------------------------------------------------------------------------
// The two picture cards
// -------------------------------------------------------------------------------------------------

@Composable
private fun StyleCard(
    title: String,
    caption: String,
    notch: Boolean,
    selected: Boolean,
    reduced: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lift by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "styleLift",
    )
    val edge by animateColorAsState(if (selected) NovaColors.Crimson else NovaColors.Hairline, tween(220), label = "styleEdge")
    val edgeWidth by animateDpAsState(if (selected) 2.dp else 1.dp, tween(220), label = "styleEdgeWidth")
    val shape = RoundedCornerShape(20.dp)
    val bobbing = selected && !reduced && !notch
    val bob = rememberInfiniteTransition(label = "styleBob").animateFloat(
        initialValue = -0.8f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "styleBobValue",
    )

    Column(
        modifier
            .pressable(label = "$title style", pressedScale = 0.97f, onClick = onClick)
            .clip(shape)
            .background(NovaColors.Surface2)
            .border(edgeWidth, edge, shape),
    ) {
        Box(Modifier.fillMaxWidth().height(116.dp)) {
            Canvas(Modifier.fillMaxWidth().height(116.dp).clipToBounds()) {
                drawMiniPhone(notch = notch, lift = lift, bob = if (bobbing) bob.value else 0f)
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = lift
                        scaleY = lift
                        alpha = lift.coerceIn(0f, 1f)
                    }
                    .clip(CircleShape)
                    .background(NovaColors.Crimson),
                contentAlignment = Alignment.Center,
            ) {
                NovaIconView(NovaIcon.CHECK, Color.White, size = 13.dp)
            }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp)) {
            NText(title, style = NovaType.BodyStrong, color = lerp(NovaColors.Text2, NovaColors.Text1, lift.coerceIn(0f, 1f)))
            NText(caption, Modifier.padding(top = 2.dp), NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp))
        }
    }
}

/** The top of a phone with the chosen shape drawn on its screen. Cropped at the bottom and faded into the card. */
private fun DrawScope.drawMiniPhone(notch: Boolean, lift: Float, bob: Float) {
    val w = this.size.width
    val h = this.size.height
    val phoneW = w * 0.58f
    val left = (w - phoneW) / 2f
    val top = h * 0.16f
    val phoneH = h * 2f
    val outer = phoneW * 0.17f
    val bezel = 3.dp.toPx()

    drawRoundRect(
        color = Color(0xFF08080A),
        topLeft = Offset(left, top),
        size = Size(phoneW, phoneH),
        cornerRadius = CornerRadius(outer, outer),
    )
    drawRoundRect(
        color = Color(0x33FFFFFF),
        topLeft = Offset(left, top),
        size = Size(phoneW, phoneH),
        cornerRadius = CornerRadius(outer, outer),
        style = Stroke(width = 1.2f.dp.toPx()),
    )

    val sLeft = left + bezel
    val sTop = top + bezel
    val sW = phoneW - bezel * 2f
    val inner = outer - bezel
    val screen = Path().apply {
        addRoundRect(RoundRect(sLeft, sTop, sLeft + sW, sTop + phoneH, CornerRadius(inner, inner)))
    }
    clipPath(screen) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF3B0E1D), Color(0xFF16080F), Color(0xFF09090C)),
                startY = sTop,
                endY = sTop + h * 0.95f,
            ),
            topLeft = Offset(sLeft, sTop),
            size = Size(sW, phoneH),
        )
        val glowCenter = Offset(sLeft + sW * 0.72f, sTop + h * 0.5f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x55E5173F), Color.Transparent),
                center = glowCenter,
                radius = sW * 0.6f,
            ),
            radius = sW * 0.6f,
            center = glowCenter,
        )
        // Four quiet app icons, only to make it read as a home screen.
        val iconSide = sW * 0.15f
        val gap = (sW - iconSide * 4f) / 5f
        for (i in 0..3) {
            drawRoundRect(
                color = Color(0x1AFFFFFF),
                topLeft = Offset(sLeft + gap + i * (iconSide + gap), sTop + h * 0.52f),
                size = Size(iconSide, iconSide),
                cornerRadius = CornerRadius(iconSide * 0.3f, iconSide * 0.3f),
            )
        }

        val cx = sLeft + sW / 2f
        if (notch) {
            val bodyW = sW * (0.40f + 0.05f * lift)
            val bodyH = (9f + 2f * lift).dp.toPx()
            val ear = 4.5f
            val outline = NotchShape(ear, 6f).createOutline(
                Size(bodyW + 2f * ear.dp.toPx(), bodyH),
                LayoutDirection.Ltr,
                this,
            )
            if (outline is Outline.Generic) {
                translate(left = cx - bodyW / 2f - ear.dp.toPx(), top = sTop) {
                    drawPath(outline.path, Color.Black)
                }
            }
            drawCircle(Color(0xFF1B1B22), radius = 1.7f.dp.toPx(), center = Offset(cx + bodyW / 2f - 5.dp.toPx(), sTop + bodyH * 0.5f))
            drawCircle(NovaColors.Crimson, radius = 1.3f.dp.toPx(), center = Offset(cx - bodyW / 2f + 5.dp.toPx(), sTop + bodyH * 0.5f))
        } else {
            val pillW = sW * (0.38f + 0.05f * lift)
            val pillH = 9.dp.toPx()
            val pillTop = sTop + 6.dp.toPx() + bob.dp.toPx()
            val pillLeft = cx - pillW / 2f
            drawRoundRect(
                color = Color.Black,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
            )
            drawRoundRect(
                color = Color(0x1FFFFFFF),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                style = Stroke(width = 0.6f.dp.toPx()),
            )
            drawCircle(Color(0xFF1B1B22), radius = 1.7f.dp.toPx(), center = Offset(pillLeft + pillW - 5.dp.toPx(), pillTop + pillH / 2f))
            drawCircle(NovaColors.Crimson, radius = 1.3f.dp.toPx(), center = Offset(pillLeft + 5.dp.toPx(), pillTop + pillH / 2f))
        }
    }

    // Fade the cropped phone into the card.
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, NovaColors.Surface2),
            startY = h * 0.6f,
            endY = h,
        ),
        topLeft = Offset(0f, h * 0.6f),
        size = Size(w, h * 0.4f),
    )
}
