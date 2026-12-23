package com.ashrdev.aznd.ui.common.graphs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path

/** A smooth closed line through [points], in their order. Two points or fewer give an empty path. */
fun closedCurve(points: List<Offset>, tension: Float = 0.5f): Path {
    val path = Path()
    val n = points.size
    if (n < 3) return path
    val k = tension / 3f
    path.moveTo(points[0].x, points[0].y)
    for (i in 0 until n) {
        val a = points[(i - 1 + n) % n]
        val b = points[i]
        val c = points[(i + 1) % n]
        val d = points[(i + 2) % n]
        path.cubicTo(
            b.x + (c.x - a.x) * k, b.y + (c.y - a.y) * k,
            c.x - (d.x - b.x) * k, c.y - (d.y - b.y) * k,
            c.x, c.y
        )
    }
    path.close()
    return path
}
