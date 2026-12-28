package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The look of the side of the trunk of a lean body, see [MuscleForm.OBLIQUE_RIDGES]: slanting ridges of the external oblique that interlock with those of the
 * serratus, one smooth sheet, or a thick block of the muscle over the crest of the hip. All of it is soft: rounded rises with rounded hollows between them.
 */
internal object BodyFlank {
    fun relief(skin: FloatArray, rest: FloatArray, armed: FloatArray, out: FloatArray, even: FloatArray, links: SkinLinks, forms: MuscleFormShape, percent: Float, woman: Boolean) {
        val lean = if (woman) percent - 6f else percent
        val ridged = (1f - ease((lean - 9f) / 10f)) * if (woman) 0.75f else 1f
        val thick = (1f - ease((lean - 12f) / 11f)) * if (woman) 0.6f else 1f
        if (thick <= 0f) return
        val rise = FloatArray(armed.size)
        for (v in armed.indices) {
            val i = v * 3
            val z = rest[i + 2]
            if (armed[v] > 0.5f || z < 0.97f || z > 1.32f) continue
            val angle = atan2(abs(rest[i]), -(rest[i + 1] - AXIS)) * 180f / PI.toFloat()
            if (angle < 25f || angle > 150f) continue
            // the side is drawn smooth first, so that only the asked look is on it
            val side = ease((angle - 35f) / 20f) * ease((125f - angle) / 20f) * ease((z - 1.02f) / 0.05f) * ease((1.27f - z) / 0.05f)
            for (k in i until i + 3) skin[k] += (even[k] - skin[k]) * 0.6f * side * thick
            val x = forms.value(MuscleForm.OBLIQUE_RIDGES, rest[i] > 0f)
            val round = RADIUS * angle * PI.toFloat() / 180f
            // the few slips of the serratus beside the armpit are there whatever the oblique under them looks like
            var by = 0.5f * (1f - max(0f, x)) * ridged * slips(round, z, angle)
            if (x > 0f) by += x * ridged * ridges(round, z, angle)
            if (x < 0f) by += -x * thick * block(z, angle)
            rise[v] = by
        }
        // evened out over the mesh, or the slant of a ridge is drawn as steps
        val soft = links.even(rise, 1, 2, 0.6f)
        for (v in armed.indices) for (k in 0..2) skin[v * 3 + k] += out[v * 3 + k] * soft[v]
    }

    /** Metres at [round], the way round the trunk from the front, and the height [z]. */
    private fun ridges(round: Float, z: Float, angle: Float): Float {
        // the line where the two muscles meet runs down and back
        val dx = 0.235f - 0.098f
        val dz = 1.12f - 1.262f
        val long = sqrt(dx * dx + dz * dz)
        val along = ((round - 0.098f) * dx + (z - 1.262f) * dz) / long
        // more than 0 above and behind the line, which is the serratus
        val over = (-(round - 0.098f) * dz + (z - 1.262f) * dx) / long
        val whole = ease((along + 0.02f) / 0.06f) * ease((long + 0.03f - along) / 0.08f) * ease((angle - 33f) / 18f) * ease((z - 1.07f) / 0.05f)
        if (whole <= 0f) return 0f
        // the ridges run down and forward, at 45 degrees; those of the serratus sit in the gaps of the others
        val phase = (z - round) / (SPACING * SQRT2)
        val oblique = bump(phase) * (1f - ease((over + 0.008f) / 0.018f)) * ease((over + 0.085f) / 0.040f)
        val serratus = bump(phase + 0.5f) * ease((over + 0.008f) / 0.018f) * (1f - ease((over - 0.025f) / 0.030f)) * ease((long * 0.85f - along) / 0.06f)
        return whole * (0.0058f * oblique + 0.0048f * serratus)
    }

    /** Three or four small even slips in a row that runs down and back, a hand's breadth under the armpit. */
    private fun slips(round: Float, z: Float, angle: Float): Float {
        val whole = ease((angle - 55f) / 18f) * ease((112f - angle) / 18f) * ease((z - 1.15f) / 0.04f) * ease((1.29f - z) / 0.04f)
        if (whole <= 0f) return 0f
        return whole * 0.0030f * bump((z + 0.35f * (round - 0.2f)) / 0.030f)
    }

    /** A rounded ridge every whole [phase], as much above the level of the skin as below it on the whole. */
    private fun bump(phase: Float): Float = (0.5f + 0.5f * cos(2f * PI.toFloat() * phase)).pow(1.4f) - 0.42f

    /** The muscle heaped over the crest: full above it and tucked in quickly under it. */
    private fun block(z: Float, angle: Float): Float {
        val d = (z - CREST) / if (z > CREST) 0.050f else 0.022f
        val across = (angle - 92f) / 36f
        val waist = (z - CREST - 0.085f) / 0.035f
        return (0.017f * exp(-d * d) - 0.004f * exp(-waist * waist)) * exp(-across * across * across * across)
    }

    private fun ease(t: Float): Float = max(0f, t).coerceAtMost(1f).let { it * it * (3f - 2f * it) }

    /** Where the middle of the trunk lies in depth, and how far the side is from it. */
    private const val AXIS = -0.01f
    private const val RADIUS = 0.14f
    private const val CREST = 1.055f

    /** From one ridge to the next, metres. */
    private const val SPACING = 0.034f
    private const val SQRT2 = 1.41421f
}
