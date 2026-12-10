package app.novapill.android.overlay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.novapill.android.overlay.MINIMIZE_ZONE_DP
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/**
 * The shared look of every floating tool window: a black rounded surface with a hairline edge, a header strip
 * with a crimson dot and the title, and the window's own buttons at the right end of the strip.
 *
 * The strip is also what the window is dragged by. The window itself puts a transparent touch area over the strip
 * and leaves the last [buttonsZone] free (plus the minimise button's zone), so the buttons must live inside that
 * zone (the same value that is written in the window's FloatingSpec). The resize grip is drawn in the bottom-right
 * corner.
 */
@Composable
internal fun FloatingFrame(
    title: String,
    buttonsZone: Dp,
    modifier: Modifier = Modifier,
    headerHeight: Dp = 48.dp,
    titleStyle: TextStyle = NovaType.Label,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxSize()
            .clip(shape)
            .background(NovaColors.Black)
            .border(1.dp, NovaColors.Hairline, shape),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(headerHeight).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(NovaColors.Crimson))
                PillText(title, titleStyle, Modifier.weight(1f).padding(start = 8.dp, end = 6.dp))
                // Sits left of the window's own buttons, so the close button stays in the corner. The window's drag strip
                // leaves this zone free (MINIMIZE_ZONE_DP).
                val minimize = LocalMinimizeAction.current
                if (minimize != null) {
                    Box(Modifier.width(MINIMIZE_ZONE_DP.dp), contentAlignment = Alignment.Center) {
                        RoundButton(
                            icon = NovaIcon.MINUS,
                            label = "Minimize $title to a bubble",
                            onClick = minimize,
                            size = 36.dp,
                            container = NovaColors.Surface3,
                            iconSize = 16.dp,
                        )
                    }
                }
                Row(
                    Modifier.width(buttonsZone).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons,
                )
            }
            content()
        }
        ResizeGrip(Modifier.align(Alignment.BottomEnd).padding(6.dp))
    }
}
