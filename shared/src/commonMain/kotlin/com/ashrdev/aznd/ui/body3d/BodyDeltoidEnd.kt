package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The end of the deltoid. Its three heads come together in one short flat tendon that goes down between the brachialis and the triceps to the outside of the humerus,
 * about halfway down the arm: the muscle gets thinner towards it until it lies level with the bellies beside it, and never ends in the air over them.
 */
internal object BodyDeltoidEnd {
    /** How much of the length of the upper arm the heads taper over. */
    private const val TAPER = 0.20f

    /** How far beyond where they ended the tendon reaches, in the same shares. */
    private const val FURTHER = 0.035f

    /** Metres the end keeps over the bellies beside it, and how thick it is. */
    private const val OVER = 0.0006f
    private const val THICK = 0.0035f

    /** How much narrower the end is than the muscle would be there, of 1. */
    private const val DRAWN = 0.72f

    private const val AROUND = 72
    private const val ALONG = 48
    private val BESIDE = listOf("biceps_brachii", "brachialis", "triceps_brachii", "humerus")

    /** Lays the ends in [points] on the arm between [shoulder] and [elbow] of [side] ("_left"). [outward] points away from the body, across the arm. */
    fun lay(points: FloatArray, parts: List<BodyPart>, side: String, shoulder: FloatArray, elbow: FloatArray, outward: FloatArray) {
        val own = parts.filter { it.name.startsWith("deltoid") && it.name.endsWith(side) }
        if (own.isEmpty()) return
        val way = FloatArray(3) { elbow[it] - shoulder[it] }
        val long = sqrt(way[0] * way[0] + way[1] * way[1] + way[2] * way[2])
        for (k in 0..2) way[k] /= long
        val on = outward[0] * way[0] + outward[1] * way[1] + outward[2] * way[2]
        val out = FloatArray(3) { outward[it] - way[it] * on }
        sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]).let { l -> for (k in 0..2) out[k] /= l }
        val ahead = floatArrayOf(way[1] * out[2] - way[2] * out[1], way[2] * out[0] - way[0] * out[2], way[0] * out[1] - way[1] * out[0])
        val at = FloatArray(3)

        // how far down the arm, the angle about it (0 is outward) and the distance from the bone
        fun place(v: Int): FloatArray {
            var s = 0f
            var a = 0f
            var b = 0f
            for (k in 0..2) {
                val d = points[v * 3 + k] - shoulder[k]
                s += d * way[k]
                a += d * out[k]
                b += d * ahead[k]
            }
            at[0] = s / long
            at[1] = atan2(b, a)
            at[2] = sqrt(a * a + b * b)
            return at
        }

        val vertices = own.flatMap { (it.vertexStart until it.vertexStart + it.vertexCount) }
        val down = vertices.map { place(it)[0] }.sorted()
        val end = down[(down.size * 0.995f).toInt().coerceAtMost(down.size - 1)]

        // the outside of what lies beside the end, evened out: the tendon goes down between two bellies as high as they are
        val round = FloatArray(AROUND * ALONG)
        fun cell(s: Float) = ((s - end + 0.35f) / 0.5f * ALONG).toInt()
        for (p in parts) if (BESIDE.any { p.name == it + side }) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            place(v)
            val i = cell(at[0])
            if (i < 0 || i >= ALONG) continue
            val j = ((at[1] / (2f * PI.toFloat()) + 0.5f) * AROUND).toInt().coerceIn(0, AROUND - 1)
            round[i * AROUND + j] = max(round[i * AROUND + j], at[2])
        }
        var from = round
        repeat(14) {
            val to = FloatArray(from.size)
            for (i in 0 until ALONG) for (j in 0 until AROUND) {
                var sum = 0f
                var w = 0f
                for (a in -1..1) for (b in -1..1) {
                    val r = from[(i + a).coerceIn(0, ALONG - 1) * AROUND + (j + b + AROUND) % AROUND]
                    if (r > 0f) { sum += r; w += 1f }
                }
                to[i * AROUND + j] = if (w > 0f) sum / w else 0f
            }
            from = to
        }
        val level = from
        // where on the arm the three come together
        var x = 0f
        var y = 0f
        for (v in vertices) {
            place(v)
            if (at[0] < end - 0.06f) continue
            x += cos(at[1])
            y += sin(at[1])
        }
        val middle = atan2(y, x)
        for (v in vertices) {
            place(v)
            val t = ((at[0] - end + TAPER) / TAPER).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            if (t <= 0f) continue
            var turn = at[1] - middle
            if (turn > PI) turn -= 2f * PI.toFloat()
            if (turn < -PI) turn += 2f * PI.toFloat()
            val angle = middle + turn * (1f - DRAWN * t)
            val i = cell(at[0]).coerceIn(0, ALONG - 1)
            val j = (((angle / (2f * PI.toFloat()) + 0.5f) * AROUND).toInt() + AROUND) % AROUND
            val top = level[i * AROUND + j].takeIf { it > 0f } ?: continue
            val flat = at[2].coerceIn(top + OVER - THICK, top + OVER)
            val r = at[2] + (flat - at[2]) * t
            val s = (at[0] + FURTHER * t * t) * long
            for (k in 0..2) points[v * 3 + k] = shoulder[k] + way[k] * s + (out[k] * cos(angle) + ahead[k] * sin(angle)) * r
        }
    }
}
