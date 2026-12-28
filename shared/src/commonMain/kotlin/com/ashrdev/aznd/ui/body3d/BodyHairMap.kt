package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/** Where hair grows on a body, by places of the resting skin. The material of the skin paints the same places from further off. */
internal object BodyHairMap {
    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private fun arm(x: Float, z: Float): Boolean = abs(x) > (if (z < 1.18f) 0.170f else 0.1835f) && z < 1.42f

    /** 0 to 1 at a place whose skin faces ([nx], [ny]) across. */
    fun much(x: Float, y: Float, z: Float, nx: Float, ny: Float, hair: BodyHair): Float {
        val a = abs(x)
        val side = if (x < 0f) -1f else 1f
        if (arm(x, z)) {
            val fore = ease((z - 0.815f) / 0.05f) * (1f - ease((z - 1.10f) / 0.10f))
            // the back of the forearm and the side of the thumb; the inside is nearly bare
            val outside = ease((ny + 0.65f * nx * side + 0.35f) / 0.9f)
            val upper = 0.16f * ease((z - 1.05f) / 0.1f) * (1f - ease((z - 1.30f) / 0.06f))
            return hair.arms * (fore * (0.12f + 0.88f * outside) + upper) + hair.armpits * pit(a, y, z)
        }
        if (z < 0.80f) {
            val shin = ease((z - 0.115f) / 0.06f)
            val knee = 1f - 0.75f * exp(-((z - 0.495f) / 0.045f).let { it * it }) * ease((-y + 0.012f) / 0.02f)
            return hair.legs * shin * knee * (1f - 0.35f * ease((z - 0.50f) / 0.2f)) * (0.55f + 0.45f * ease((0.75f - ny) / 1.2f))
        }
        val front = ease((-y - 0.015f) / 0.04f)
        val between = exp(-(a / 0.042f).let { it * it })
        val pecs = exp(-((a - 0.075f) / 0.052f).let { it * it }) * exp(-((z - 1.285f) / 0.058f).let { it * it })
        val high = (1f - ease((z - 1.345f) / 0.05f)) * ease((z - 1.150f) / 0.06f)
        val bare = 1f - exp(-(((a - 0.106f) / 0.013f).let { it * it } + ((z - 1.254f) / 0.013f).let { it * it }))
        val chest = front * bare * max(between * high, 0.80f * pecs)
        val wide = 0.013f + 0.022f * ease((1.03f - z) / 0.09f)
        val belly = front * exp(-(a / wide).let { it * it }) * (1f - ease((z - 1.12f) / 0.07f)) + 0.16f * front * exp(-(a / 0.085f).let { it * it }) * (1f - ease((z - 1.08f) / 0.08f))
        return max(hair.chest * chest, hair.belly * belly) + hair.armpits * pit(a, y, z)
    }

    private fun pit(a: Float, y: Float, z: Float): Float =
        exp(-(((a - 0.176f) / 0.020f).let { it * it } + ((y - 0.022f) / 0.034f).let { it * it } + ((z - 1.300f) / 0.036f).let { it * it }))

    /** How long it gets there, 1 for the longest. */
    fun length(x: Float, y: Float, z: Float): Float = when {
        pit(abs(x), y, z) > 0.2f -> 1f
        arm(x, z) -> 0.42f
        z < 0.80f -> 0.52f
        else -> 0.72f
    }

    /** Where it lies to, not yet along the skin. */
    fun way(x: Float, y: Float, z: Float, out: FloatArray) {
        val side = if (x < 0f) -1f else 1f
        when {
            arm(x, z) -> { out[0] = side * 0.55f; out[1] = 0.35f; out[2] = -1f }
            z < 0.80f -> { out[0] = 0f; out[1] = 0.30f; out[2] = -1f }
            z > 1.17f -> { out[0] = -side * ease(abs(x) / 0.03f); out[1] = 0f; out[2] = -0.55f + 0.9f * ease((z - 1.27f) / 0.06f) * ease((0.05f - abs(x)) / 0.05f) }
            else -> { out[0] = -side * ease(abs(x) / 0.02f); out[1] = 0f; out[2] = -0.9f }
        }
    }
}
