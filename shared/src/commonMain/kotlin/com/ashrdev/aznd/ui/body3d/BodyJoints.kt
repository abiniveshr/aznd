package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The tendons that run over a bone right under the skin: the triceps on the elbow, the quadriceps on the kneecap and the front of the shin, the Achilles tendon on the
 * heel. However large the muscle is, its tendon goes flat onto the bone; here the last stretch of it is laid there, so it neither hangs nor stands off.
 */
internal object BodyJoints {
    /**
     * Lays the outer side of [muscles] onto [bones] in [points]. The limb runs from [top] to [end], [out] is where the bone faces; it begins at [from] and is done at
     * [full], in shares of that length. The tendon is [wide] metres to either side and lies [thick] metres over the bone.
     */
    fun lay(
        points: FloatArray, parts: List<BodyPart>, indices: IntArray, muscles: List<String>, bones: List<String>, top: FloatArray, end: FloatArray, out: FloatArray, from: Float, full: Float,
        wide: Float, thick: Float
    ) {
        val u = FloatArray(3) { end[it] - top[it] }
        val long = sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2])
        for (k in 0..2) u[k] /= long
        val on = out[0] * u[0] + out[1] * u[1] + out[2] * u[2]
        val f = FloatArray(3) { out[it] - u[it] * on }
        val l = sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2])
        for (k in 0..2) f[k] /= l
        val s = FloatArray(3) { u[(it + 1) % 3] * f[(it + 2) % 3] - u[(it + 2) % 3] * f[(it + 1) % 3] }
        fun of(d: FloatArray, x: Float, y: Float, z: Float) = (x - top[0]) * d[0] + (y - top[1]) * d[1] + (z - top[2]) * d[2]
        fun bin(h: Float) = ((h / long - from) / (PAST - from) * BINS).toInt()

        val bone = FloatArray(BINS) { NONE }
        val side = FloatArray(BINS)
        fun each(names: List<String>, put: (Float, Float, Float) -> Unit) {
            for (p in parts) if (p.name in names) for (t in p.triStart until p.triStart + p.triCount) {
                val a = indices[t * 3] * 3
                val b = indices[t * 3 + 1] * 3
                val c = indices[t * 3 + 2] * 3
                for (i in 0..STEPS) for (j in 0..STEPS - i) {
                    val g = i / STEPS.toFloat()
                    val h = j / STEPS.toFloat()
                    val r = 1f - g - h
                    val x = points[a] * r + points[b] * g + points[c] * h
                    val y = points[a + 1] * r + points[b + 1] * g + points[c + 1] * h
                    val z = points[a + 2] * r + points[b + 2] * g + points[c + 2] * h
                    put(of(u, x, y, z), of(f, x, y, z), of(s, x, y, z))
                }
            }
        }
        each(bones) { h, high, aside ->
            val i = bin(h)
            if (i in 0 until BINS && high > bone[i]) {
                bone[i] = high
                side[i] = aside
            }
        }
        val first = bone.indexOfFirst { it > NONE }
        val last = bone.indexOfLast { it > NONE }
        if (first < 0) return
        for (i in 0 until BINS) if (i < first || i > last) bone[i] = NONE
        for (i in first + 1..last) if (bone[i] == NONE) {
            bone[i] = bone[i - 1]
            side[i] = side[i - 1]
        }
        // above the bone the tendon comes down to its highest place, below it goes on level
        for (i in 0 until first) {
            bone[i] = bone[first]
            side[i] = side[first]
        }
        for (i in last + 1 until BINS) {
            bone[i] = bone[last]
            side[i] = side[last]
        }
        val high = FloatArray(BINS) { NONE }
        val low = FloatArray(BINS) { -NONE }
        each(muscles) { h, y, aside ->
            val i = bin(h)
            if (i in 0 until BINS && abs(aside - side[i]) < wide) {
                high[i] = max(high[i], y)
                low[i] = min(low[i], y)
            }
        }
        val down = FloatArray(BINS) { i -> if (high[i] == NONE) 0f else max(0f, high[i] - bone[i] - thick) }
        for (i in 1 until BINS) if (high[i] == NONE) down[i] = down[i - 1]
        var even = down
        repeat(4) { val old = even; even = FloatArray(BINS) { i -> (old[max(i - 1, 0)] + 2f * old[i] + old[min(i + 1, BINS - 1)]) / 4f } }
        for (p in parts) if (p.name in muscles) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            val x = points[v * 3]
            val y = points[v * 3 + 1]
            val z = points[v * 3 + 2]
            val h = of(u, x, y, z)
            val i = bin(h)
            if (h / long <= from || i !in 0 until BINS || high[i] == NONE) continue
            val beside = abs(of(s, x, y, z) - side[i])
            val w = OuterBody.ease((h / long - from) / (full - from)) * (1f - OuterBody.ease((beside - wide) / (0.7f * wide)))
            if (w <= 0f) continue
            // the inner side stays, so the tendon gets flatter
            val part = ((of(f, x, y, z) - low[i]) / max(high[i] - low[i], 1e-4f)).coerceIn(0f, 1f)
            val by = even[i] * w * part
            for (k in 0..2) points[v * 3 + k] -= f[k] * by
        }
    }

    private const val BINS = 48
    private const val PAST = 1.25f
    private const val STEPS = 3
    private const val NONE = -9f
}
