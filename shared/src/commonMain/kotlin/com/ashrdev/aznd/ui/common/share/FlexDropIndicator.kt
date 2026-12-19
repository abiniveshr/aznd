package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.tiling.DropKind
import com.ashrdev.aznd.ui.common.tiling.DropSpot

/** A drop aimed where it can't go (no room): Flex and the dashboard's edit mode. */
internal val NO_ROOM_RED = Color(0xFFE5484D)

internal val DROP_BAR = 6.dp

/** How opaque a held tile is drawn where it will land, while the layout shows the drop. */
internal const val FLEX_LANDING_ALPHA = 0.45f

/** How long a new drop zone has to be held before the layout previews it. */
internal const val FLEX_DROP_HOVER_MS = 150L

internal fun DrawScope.outlineArea(r: FloatArray, k: Float, color: Color, fill: Float, radius: CornerRadius, width: Dp = 2.5.dp) {
    val at = Offset(r[0] * k, r[1] * k)
    val extent = Size(r[2] * k, r[3] * k)
    if (fill > 0f) drawRoundRect(color.copy(alpha = fill), topLeft = at, size = extent, cornerRadius = radius)
    drawRoundRect(color, topLeft = at, size = extent, cornerRadius = radius, style = Stroke(width = width.toPx()))
}

internal fun DrawScope.dropIndicator(s: DropSpot, k: Float, color: Color, radius: CornerRadius) {
    when (s.kind) {
        DropKind.GAP, DropKind.EDGE -> {
            if (s.spans) outlineArea(s.region, k, color, 0.08f, radius, 1.5.dp)
            val r = s.bar
            val thick = DROP_BAR.toPx()
            val across = r[2] >= r[3]
            val cx = (r[0] + r[2] / 2f) * k
            val cy = (r[1] + r[3] / 2f) * k
            val extent = if (across) Size(r[2] * k, thick) else Size(thick, r[3] * k)
            drawRoundRect(color, topLeft = Offset(cx - extent.width / 2f, cy - extent.height / 2f), size = extent, cornerRadius = CornerRadius(thick / 2f))
        }
        DropKind.SIDE -> outlineArea(s.bar, k, color, 0.28f, radius)
        DropKind.SWAP -> outlineArea(s.bar, k, color, 0.18f, radius)
    }
}
