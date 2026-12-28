package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp

/**
 * Places of the finished skin that are set right one by one, each by where it lies on the resting skin: the front wall of the armpit of a large chest, the loop
 * behind the rear deltoid, the folds over the waistband of the shorts, the two heads of the calf, a man's flat buttock and the high trapezius of a large man.
 */
internal object BodyTouches {
    fun over(skin: FloatArray, rest: FloatArray, armed: FloatArray, shorts: FloatArray, links: SkinLinks, out: FloatArray, large: Float, percent: Float, woman: Boolean) {
        val count = armed.size
        val smooth = FloatArray(count)
        val fold = FloatArray(count)
        val rise = FloatArray(count)
        val forward = FloatArray(count)
        val groove = 1f - ease(((if (woman) percent - 8f else percent) - 10f) / 10f)
        val big = if (woman) 0f else large
        for (v in 0 until count) {
            val x = abs(rest[v * 3])
            val y = rest[v * 3 + 1]
            val z = rest[v * 3 + 2]
            val arm = armed[v] > 0.5f
            // from the lower outer corner of the chest to the arm there is one thick fold, without a slot under it or a knob
            if (large > 0f && y < -0.03f && z > 1.18f && z < 1.37f) {
                val t = (((x - 0.115f) * 0.035f + (y + 0.112f) * 0.032f + (z - 1.235f) * 0.080f) / (0.035f * 0.035f + 0.032f * 0.032f + 0.080f * 0.080f)).coerceIn(0f, 1f)
                val dx = x - 0.115f - 0.035f * t
                val dy = y + 0.112f - 0.032f * t
                val dz = z - 1.235f - 0.080f * t
                val d = (dx * dx + dy * dy + dz * dz) / (0.034f * 0.034f)
                fold[v] = large * exp(-d * d)
            }
            if (!arm) {
                // the loop behind the rear of the shoulder
                val dx = x - 0.135f
                val dy = y - 0.118f
                val dz = z - 1.358f
                val d = (dx * dx + dy * dy + dz * dz) / (0.045f * 0.045f)
                smooth[v] = 0.45f * exp(-d * d)
            }
            // the skin lies smooth over the waistband at the back and the side
            val e = shorts[v]
            if (!arm && z > 0.90f && z < 1.12f && e < 0.015f && e > -0.09f) {
                smooth[v] = maxOf(smooth[v], 0.9f * ease((1.12f - z) / 0.05f) * ease((e + 0.085f) / 0.05f) * maxOf(ease((y - 0.01f) / 0.04f), ease((x - 0.08f) / 0.04f)))
            }
            // the calf: the inner head reaches lower than the outer, with a shallow groove between them, and the belly begins gradually
            if (!arm && z > 0.22f && z < 0.50f && y > 0.035f && x < 0.17f) {
                val side = x - 0.082f
                val back = ease((y - 0.045f) / 0.03f)
                val inner = gauss((side + 0.022f) / 0.022f) * gauss((z - 0.318f) / 0.034f)
                val outer = gauss((side - 0.024f) / 0.022f) * gauss((z - 0.318f) / 0.030f)
                val between = gauss(side / 0.009f) * ease((z - 0.27f) / 0.05f) * ease((0.41f - z) / 0.06f)
                rise[v] += back * (0.0065f * inner - 0.0045f * outer - 0.0032f * groove * between)
                rise[v] += back * 0.0045f * gauss((z - 0.412f) / 0.028f) * gauss(side / 0.045f)
            }
            // a man's buttock is flatter
            if (!woman && !arm && y > 0.04f && z > 0.82f && z < 1.03f) forward[v] = 0.009f * gauss((z - 0.915f) / 0.055f) * ease((0.18f - x) / 0.06f) * ease((y - 0.04f) / 0.05f)
            // on a large man the muscle from the neck to the shoulder starts high
            if (big > 0f && !arm && z > 1.42f && z < 1.54f) rise[v] += big * 0.010f * gauss((x - 0.090f) / 0.048f) * gauss((z - 1.478f) / 0.036f) * ease((y + 0.02f) / 0.05f)
        }
        val soft = links.even(rise, 1, 3, 0.6f)
        for (v in 0 until count) {
            for (k in 0..2) skin[v * 3 + k] += out[v * 3 + k] * soft[v]
            skin[v * 3 + 1] -= forward[v]
        }
        repeat(3) {
            val even = links.even(skin, 3, 30, 0.6f)
            for (v in 0 until count) {
                val by = maxOf(fold[v], smooth[v])
                if (by > 0.01f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * by
            }
        }
    }

    private fun gauss(t: Float): Float = exp(-t * t)

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
}
