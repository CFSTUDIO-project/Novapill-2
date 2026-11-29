package app.novapill.android.overlay.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * A tab that hangs from the top edge of the screen: flat and full width at the top, with a concave "ear" on each
 * side that sweeps into the body, and round bottom corners. Radii are in dp.
 *
 * The body is [size] wide minus an ear on each side, so content is laid out between the ears.
 */
@Immutable
internal class NotchShape(private val earDp: Float, private val bottomDp: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val ear = (earDp * density.density).coerceIn(0f, minOf(w / 4f, h / 2f))
        val bodyW = w - 2f * ear
        val r = (bottomDp * density.density).coerceIn(0f, minOf(bodyW / 2f, h - ear))
        val path = Path()
        path.moveTo(0f, 0f)
        path.lineTo(w, 0f)
        // Right ear: a quarter circle centred on (w, ear), swept from its top point to its left point.
        if (ear > 0f) path.arcTo(Rect(w - ear, 0f, w + ear, 2f * ear), 270f, -90f, false) else path.lineTo(w, 0f)
        path.lineTo(w - ear, h - r)
        if (r > 0f) path.arcTo(Rect(w - ear - 2f * r, h - 2f * r, w - ear, h), 0f, 90f, false)
        path.lineTo(ear + r, h)
        if (r > 0f) path.arcTo(Rect(ear, h - 2f * r, ear + 2f * r, h), 90f, 90f, false)
        path.lineTo(ear, ear)
        // Left ear: a quarter circle centred on (0, ear), swept from its right point back up to its top point.
        if (ear > 0f) path.arcTo(Rect(-ear, 0f, ear, 2f * ear), 0f, -90f, false) else path.lineTo(0f, 0f)
        path.close()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is NotchShape && other.earDp == earDp && other.bottomDp == bottomDp

    override fun hashCode(): Int = 31 * earDp.hashCode() + bottomDp.hashCode()
}
