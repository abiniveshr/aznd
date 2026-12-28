package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The order of the layers round the waist: the ribs lie under the obliques and the flat tendon of the obliques under the bellies of the abs. A slim waist brings
 * the sheets closer than they are thick, and one shows through the other; here the outer ones are lifted off again, all that lies there together.
 */
internal object BodyWaist {
    private const val LONG = 72
    private const val ROUND = 96

    /** Metres between the ribs and the obliques, and between their tendon and the abs. */
    private const val OVER_RIBS = 0.0020f
    private const val OVER_TENDON = 0.0010f
    private const val MOST = 0.018f

    /** The abs are only lifted where they nearly reach the tendon; further down is their edge. */
    private const val EDGE = 0.0050f

    fun order(points: FloatArray, parts: List<BodyPart>, indices: IntArray) {
        val obliques = parts.filter { it.name.startsWith("abdominal_obliques") }
        val abs = parts.filter { it.name.startsWith("rectus_abdominis") }
        val ribs = parts.filter { it.name == "rib_cage" }
        if (obliques.isEmpty() || abs.isEmpty() || ribs.isEmpty()) return
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (p in obliques) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            low = min(low, points[v * 3 + 2])
            high = max(high, points[v * 3 + 2])
        }
        var middle = 0f
        for (v in ribs[0].vertexStart until ribs[0].vertexStart + ribs[0].vertexCount) middle += points[v * 3 + 1]
        middle /= ribs[0].vertexCount

        fun row(z: Float) = (z - low) / (high - low) * (LONG - 1)
        fun turn(x: Float, y: Float) = (atan2(y - middle, x) / (2f * PI.toFloat()) + 1f) * ROUND
        fun far(of: List<BodyPart>): FloatArray {
            val out = FloatArray(LONG * ROUND)
            for (p in of) for (t in p.triStart until p.triStart + p.triCount) {
                val i = indices[t * 3] * 3
                val j = indices[t * 3 + 1] * 3
                val k = indices[t * 3 + 2] * 3
                for (f in 0..STEPS) for (g in 0..STEPS - f) {
                    val a = f / STEPS.toFloat()
                    val b = g / STEPS.toFloat()
                    val c = 1f - a - b
                    val x = points[i] * a + points[j] * b + points[k] * c
                    val y = points[i + 1] * a + points[j + 1] * b + points[k + 1] * c
                    val r = (row(points[i + 2] * a + points[j + 2] * b + points[k + 2] * c) + 0.5f).toInt()
                    if (r !in 0 until LONG) continue
                    val o = r * ROUND + (turn(x, y) + 0.5f).toInt() % ROUND
                    out[o] = max(out[o], sqrt(x * x + (y - middle) * (y - middle)))
                }
            }
            return out
        }
        fun lift(of: List<BodyPart>, by: FloatArray, from: FloatArray) {
            for (p in of) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                val x = points[v * 3]
                val y = points[v * 3 + 1] - middle
                val r = row(points[v * 3 + 2])
                if (r < 0f || r > LONG - 1f) continue
                val a = turn(x, y + middle)
                val i = r.toInt().coerceAtMost(LONG - 2)
                val j = a.toInt()
                val s = r - i
                val q = a - j
                fun at(g: FloatArray) = (g[i * ROUND + j % ROUND] * (1f - q) + g[i * ROUND + (j + 1) % ROUND] * q) * (1f - s) +
                    (g[(i + 1) * ROUND + j % ROUND] * (1f - q) + g[(i + 1) * ROUND + (j + 1) % ROUND] * q) * s
                val more = at(by)
                val d = sqrt(x * x + y * y)
                if (more < 1e-5f || d < 0.02f) continue
                // the deep side of a sheet stays, so that nothing below it is pushed out
                val on = ((d - at(from) + 0.016f) / 0.008f).coerceIn(0f, 1f)
                points[v * 3] += x / d * more * on
                points[v * 3 + 1] += y / d * more * on
            }
        }

        val bone = far(ribs)
        val sheet = far(obliques)
        val level = even(sheet, 3)
        val first = FloatArray(sheet.size) { if (sheet[it] == 0f) 0f else (max(if (bone[it] > 0f) bone[it] + OVER_RIBS else 0f, level[it]) - sheet[it]).coerceIn(0f, MOST) }
        val outer = obliques + abs + parts.filter { it.name.startsWith("latissimus_dorsi") || it.name.startsWith("serratus_anterior") }
        lift(outer, even(grown(first), 1), sheet)

        val tendon = far(obliques)
        val flesh = far(abs)
        val second = FloatArray(sheet.size) {
            val d = if (flesh[it] == 0f || tendon[it] == 0f) 0f else (tendon[it] + OVER_TENDON - flesh[it]).coerceAtLeast(0f)
            if (d <= EDGE) d else (2f * EDGE - d).coerceAtLeast(0f)
        }
        lift(abs, even(grown(second), 1), flesh)
    }

    /** The largest value of every place and its neighbours. */
    private fun grown(g: FloatArray) = FloatArray(g.size) { o ->
        var m = 0f
        for (i in -1..1) for (j in -1..1) (o / ROUND + i).let { r -> if (r in 0 until LONG) m = max(m, g[r * ROUND + (o % ROUND + j + ROUND) % ROUND]) }
        m
    }

    /** The mean of every place and its neighbours, [times] over; what is empty does not count. */
    private fun even(g: FloatArray, times: Int): FloatArray {
        val empty = BooleanArray(g.size) { g[it] == 0f }
        val hollow = empty.any { it } && g.maxOrNull().let { it != null && it > 0.05f }
        var a = g
        repeat(times) {
            val from = a
            a = FloatArray(g.size) { o ->
                if (hollow && empty[o]) return@FloatArray 0f
                var sum = 0f
                var n = 0
                for (i in -1..1) for (j in -1..1) {
                    val r = o / ROUND + i
                    if (r !in 0 until LONG) continue
                    val q = r * ROUND + (o % ROUND + j + ROUND) % ROUND
                    if (hollow && empty[q]) continue
                    sum += from[q]
                    n++
                }
                sum / n
            }
        }
        return a
    }

    private const val STEPS = 3
}
