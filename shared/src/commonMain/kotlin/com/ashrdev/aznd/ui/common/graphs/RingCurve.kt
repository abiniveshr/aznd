package com.ashrdev.aznd.ui.common.graphs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A closed, softly waving line round [centre] through one point for each of [angles] (degrees, 0 is up, clockwise) at the distances [radii]. It bends in the
 * distance from the centre and not across the points, so equal distances give a true circle, however few there are, and it never comes nearer to the centre than
 * the nearer one of two neighbours.
 */
fun ringCurve(centre: Offset, angles: List<Float>, radii: List<Float>): Path {
    val path = Path()
    val n = angles.size
    if (n < 2) return path
    val order = angles.indices.sortedBy { angles[it] }
    fun radius(k: Int) = radii[order[(k % n + n) % n]]
    var first = true
    for (k in 0 until n) {
        val from = angles[order[k]]
        val to = if (k == n - 1) angles[order[0]] + 360f else angles[order[k + 1]]
        val steps = ((to - from) / 3f).toInt().coerceIn(2, 120)
        val a = radius(k - 1)
        val b = radius(k)
        val c = radius(k + 1)
        val d = radius(k + 2)
        for (s in 0 until steps) {
            val t = s / steps.toFloat()
            val u = t * t * (3f - 2f * t)
            val r = b + (c - b) * u + slope(a, b, c) * t * (1f - t) * (1f - t) - slope(b, c, d) * t * t * (1f - t)
            val angle = (from + (to - from) * t) * PI.toFloat() / 180f
            val x = centre.x + sin(angle) * r.coerceAtLeast(0f)
            val y = centre.y - cos(angle) * r.coerceAtLeast(0f)
            if (first) path.moveTo(x, y) else path.lineTo(x, y)
            first = false
        }
    }
    path.close()
    return path
}

/** How steeply the line passes the middle one of three neighbours: level where it is the largest or the smallest, otherwise like the flatter side. */
private fun slope(before: Float, at: Float, after: Float): Float {
    val x = at - before
    val y = after - at
    return if (x * y <= 0f) 0f else 2f * x * y / (x + y)
}
