package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The outline of the upper arm from the cap of the shoulder to the middle. Under the edges of the deltoid lie the bellies of the biceps, the coracobrachialis and the
 * long and lateral heads of the triceps, so there is no waist where it runs out. The muscles of the model leave one, the more the larger they are; here all that lies
 * in it swells outwards from the bone together, as far as the line from the cap to the thickest place of the arm.
 */
internal object BodyArm {
    private const val LONG = 34
    private const val ROUND = 24

    /** The share of the humerus that is looked at, and where the cap and the belly of the arm lie in it. */
    private const val REACH = 0.80f
    private const val CAP = 0.10f
    private const val BELLY = 0.62f

    /** How much of the outline is left as a furrow in front and behind, and at the side, where the deltoid ends. */
    private const val FURROW = 0.015f
    private const val SIDE = 0.035f

    /** The parts that make the outline. */
    private val OUTLINE = listOf("deltoid", "biceps", "triceps", "brachialis", "coracobrachialis")

    /** Fills the waist of the arm on [side] in [points]; it runs from [top] to [end], and [out] and [front] say where the outside and the front of it are. */
    fun fill(points: FloatArray, parts: List<BodyPart>, indices: IntArray, side: String, top: FloatArray, end: FloatArray, out: FloatArray, front: FloatArray) {
        val u = FloatArray(3) { end[it] - top[it] }
        val long = sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2])
        for (k in 0..2) u[k] /= long
        val a = square(out, u)
        val b = FloatArray(3) { a[(it + 1) % 3] * u[(it + 2) % 3] - a[(it + 2) % 3] * u[(it + 1) % 3] }
        if (b[0] * front[0] + b[1] * front[1] + b[2] * front[2] < 0f) for (k in 0..2) b[k] = -b[k]

        var far = FloatArray(LONG * ROUND)
        val at = FloatArray(3)
        fun place(x: Float, y: Float, z: Float) {
            val dx = x - top[0]
            val dy = y - top[1]
            val dz = z - top[2]
            at[0] = (dx * u[0] + dy * u[1] + dz * u[2]) / long
            val p = dx * a[0] + dy * a[1] + dz * a[2]
            val q = dx * b[0] + dy * b[1] + dz * b[2]
            at[1] = sqrt(p * p + q * q)
            at[2] = atan2(q, p)
        }
        fun note() {
            val i = (at[0] / REACH * (LONG - 1) + 0.5f).toInt()
            if (at[0] < 0f || i >= LONG) return
            val o = i * ROUND + ((at[2] / (2f * PI.toFloat()) + 1f) * ROUND + 0.5f).toInt() % ROUND
            far[o] = max(far[o], at[1])
        }
        for (part in parts) if (part.name.endsWith(side) && OUTLINE.any { part.name.startsWith(it) }) for (t in part.triStart until part.triStart + part.triCount) {
            val i = indices[t * 3] * 3
            val j = indices[t * 3 + 1] * 3
            val k = indices[t * 3 + 2] * 3
            for (f in 0..STEPS) for (g in 0..STEPS - f) {
                val x = f / STEPS.toFloat()
                val y = g / STEPS.toFloat()
                val z = 1f - x - y
                place(points[i] * x + points[j] * y + points[k] * z, points[i + 1] * x + points[j + 1] * y + points[k + 1] * z, points[i + 2] * x + points[j + 2] * y + points[k + 2] * z)
                note()
            }
        }
        far = even(filled(far), 1)
        var gain = FloatArray(far.size) { 1f }
        val first = (CAP / REACH * (LONG - 1)).toInt()
        val last = (BELLY / REACH * (LONG - 1)).toInt()
        for (c in 0 until ROUND) {
            val turn = 2f * PI.toFloat() * c / ROUND
            val outwards = kotlin.math.cos(turn)
            val level = level(far, c, first, last)
            for (i in first..last) {
                val o = i * ROUND + c
                val furrow = FURROW + (SIDE - FURROW) * max(0f, outwards)
                val want = max(far[o], level[i - first] * (1f - furrow))
                // on the inside the arm goes over into the armpit
                val inside = OuterBody.ease((-outwards - 0.35f) / 0.4f) * OuterBody.ease((0.42f - REACH * i / (LONG - 1)) / 0.14f)
                gain[o] = 1f + (want / max(far[o], 1e-4f) - 1f) * (1f - inside)
            }
        }
        gain = even(gain, 3)
        val limits = parts.filter { it.name.endsWith(side) }
        for (part in limits) for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
            val o = v * 3
            place(points[o], points[o + 1], points[o + 2])
            if (at[0] <= 0f || at[0] >= REACH) continue
            val h = at[0] / REACH * (LONG - 1)
            val c = (at[2] / (2f * PI.toFloat()) + 1f) * ROUND
            val r = read(far, h, c)
            val g = read(gain, h, c) - 1f
            if (g < 1e-4f || at[1] > 1.45f * r) continue
            // the bone stays, and what lies beside the arm goes along less and less
            val by = g * OuterBody.ease(at[1] / (0.7f * r)) * (1f - OuterBody.ease((at[1] / r - 1.1f) / 0.35f))
            for (k in 0..2) points[o + k] += (points[o + k] - top[k] - u[k] * at[0] * long) * by
        }
    }

    /** The smallest line over the outline at the angle [c] between two heights that is nowhere hollow. */
    private fun level(far: FloatArray, c: Int, first: Int, last: Int): FloatArray {
        val hull = IntArray(last - first + 1)
        var m = 0
        fun y(i: Int) = far[i * ROUND + c]
        for (i in first..last) {
            while (m > 1 && (y(hull[m - 1]) - y(hull[m - 2])) * (i - hull[m - 2]) <= (y(i) - y(hull[m - 2])) * (hull[m - 1] - hull[m - 2])) m--
            hull[m++] = i
        }
        val out = FloatArray(last - first + 1)
        for (k in 1 until m) for (i in hull[k - 1]..hull[k]) out[i - first] = y(hull[k - 1]) + (y(hull[k]) - y(hull[k - 1])) * (i - hull[k - 1]) / (hull[k] - hull[k - 1])
        return out
    }

    /** Places nothing was found at take the mean of what is round them. */
    private fun filled(x: FloatArray): FloatArray {
        var now = x
        repeat(ROUND) {
            if (now.none { it == 0f }) return now
            val old = now
            now = FloatArray(old.size) { o ->
                if (old[o] > 0f) return@FloatArray old[o]
                var sum = 0f
                var count = 0
                for (p in beside(o)) if (old[p] > 0f) {
                    sum += old[p]
                    count++
                }
                if (count == 0) 0f else sum / count
            }
        }
        return now
    }

    private fun beside(o: Int): IntArray {
        val i = o / ROUND
        val c = o % ROUND
        return intArrayOf(i * ROUND + (c + 1) % ROUND, i * ROUND + (c + ROUND - 1) % ROUND, max(i - 1, 0) * ROUND + c, minOf(i + 1, LONG - 1) * ROUND + c)
    }

    private fun even(x: FloatArray, times: Int): FloatArray {
        var now = x
        repeat(times) {
            val old = now
            now = FloatArray(old.size) { o -> old[o] * 0.5f + beside(o).sumOf { old[it].toDouble() }.toFloat() * 0.125f }
        }
        return now
    }

    private fun read(x: FloatArray, h: Float, c: Float): Float {
        val i = h.toInt().coerceIn(0, LONG - 2)
        val f = (h - i).coerceIn(0f, 1f)
        val j = c.toInt()
        val g = c - j
        fun at(i: Int) = x[i * ROUND + j % ROUND] * (1f - g) + x[i * ROUND + (j + 1) % ROUND] * g
        return at(i) * (1f - f) + at(i + 1) * f
    }

    /** What of [d] is square to [u], one long. */
    private fun square(d: FloatArray, u: FloatArray): FloatArray {
        val on = d[0] * u[0] + d[1] * u[1] + d[2] * u[2]
        val r = FloatArray(3) { d[it] - u[it] * on }
        val l = sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2]).coerceAtLeast(1e-6f)
        for (k in 0..2) r[k] /= l
        return r
    }

    /** How finely a triangle is looked at. */
    private const val STEPS = 3
}
