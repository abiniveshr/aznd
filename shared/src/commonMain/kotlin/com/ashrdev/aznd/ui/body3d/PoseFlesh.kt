package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * What muscles look like while they work. A muscle keeps its volume: what it loses in length it gains in thickness, and what is stretched gets thin. The flesh gathers
 * where the muscle is, not at its ends, moves along with the end that comes nearer, and swells away from the bone it lies on. The surface of the muscles moves first
 * and the skin over it follows, the less sharply the more fat is between them.
 */
internal class PoseFlesh(private val asset: BodyAsset, private val paths: MusclePaths, private val rig: PoseRig, private val points: FloatArray, private val up: FloatArray) {
    private val n = asset.vertexCount
    val bellies = PoseBellies(asset, paths, rig, points)

    /** The limb whose bellies lift a vertex, -1 for none. */
    private val limb = IntArray(n) { -1 }
    private val wings = BooleanArray(n)

    /** How much of the swelling of its head a vertex shows, and which way: m for a muscle twice as thick. */
    private val swells = FloatArray(n * 3)

    /** Where it goes when the far end of the muscle comes a metre nearer. */
    private val slides = FloatArray(n * 3)

    /** What of the length of every head is flesh, m, and whether it is a sheet. */
    private val flesh = FloatArray(paths.heads.size)
    private val sheet = BooleanArray(paths.heads.size)

    init {
        val t = checkNotNull(asset.along)
        val tendon = asset.extra?.tendon
        val area = FloatArray(paths.heads.size)
        val soft = FloatArray(paths.heads.size)
        val number = IntArray(paths.heads.size)
        for (i in 0 until asset.triCount) {
            val h = paths.headOf[asset.indices[i * 3]]
            if (h >= 0) area[h] += triangle(i)
        }
        for (v in 0 until n) paths.headOf[v].let { h ->
            if (h >= 0) {
                soft[h] += 1f - (tendon?.get(v) ?: 0f)
                number[h]++
            }
        }
        val low = FloatArray(paths.heads.size) { 1f }
        val high = FloatArray(paths.heads.size)
        for (v in 0 until n) paths.headOf[v].let { h ->
            if (h >= 0) {
                low[h] = min(low[h], t[v])
                high[h] = max(high[h], t[v])
            }
        }
        for ((h, head) in paths.heads.withIndex()) {
            val base = BodyParts.baseName(asset.parts[head.part].name)
            sheet[h] = base in SHEETS
            val long = head.lines.map { l -> paths.lines[l].let { MuscleLine.length(it.points, it.count) } }.average().toFloat().let { if (it.isNaN()) 0.1f else it }
            flesh[h] = long * (soft[h] / max(number[h], 1)).coerceIn(0.35f, 1f)
        }
        for (v in 0 until n) {
            val h = paths.headOf[v]
            if (h < 0) continue
            val head = paths.heads[h]
            BodyParts.baseName(asset.parts[head.part].name).let { name ->
                limb[v] = when {
                    LIMBS.getValue("upper_arm").any { name.startsWith(it) } -> PoseBellies.ARM
                    LIMBS.getValue("thigh").any { name.startsWith(it) } -> PoseBellies.THIGH
                    LIMBS.getValue("shin").any { name.startsWith(it) } -> PoseBellies.SHIN
                    else -> -1
                }
                wings[v] = name.startsWith("latissimus") || name.startsWith("teres")
            }
            val at = ((t[v] - low[h]) / (high[h] - low[h]).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            val belly = exp(-((at - 0.50f) / 0.25f).let { it * it }) * (1f - (tendon?.get(v) ?: 0f))
            // half as thick as a body of its volume and surface is
            val thick = 2f * head.volume / area[h].coerceAtLeast(1e-5f)
            // away from the bone: the middle of the line is on it or beside it
            val out = outward(v, base = asset.parts[head.part].name)
            val face = PoseRig.ease((up[v * 3] * out[0] + up[v * 3 + 1] * out[1] + up[v * 3 + 2] * out[2] + 0.25f) / 0.8f)
            for (k in 0..2) swells[v * 3 + k] = (up[v * 3 + k] * 0.6f + out[k] * 0.4f) * face * belly * thick * if (sheet[h]) 1f else 1.1f
            if (!sheet[h] && head.lines.first <= head.lines.last) {
                val line = paths.lines[head.lines.first]
                val m = line.count
                val i = min(m - 2, (at * (m - 1)).toInt()).coerceAtLeast(0)
                val way = PoseRig.unit(FloatArray(3) { line.points[i * 3 + 3 + it] - line.points[i * 3 + it] })
                val go = PoseRig.ease((at - 0.02f) / 0.62f) * (1f - PoseRig.ease((at - 0.66f) / 0.34f))
                for (k in 0..2) slides[v * 3 + k] = way[k] * go * SLIDE
            }
        }
    }

    private fun triangle(i: Int): Float {
        val a = asset.indices[i * 3] * 3
        val b = asset.indices[i * 3 + 1] * 3
        val c = asset.indices[i * 3 + 2] * 3
        val x = PoseRig.cross(FloatArray(3) { points[b + it] - points[a + it] }, FloatArray(3) { points[c + it] - points[a + it] })
        return sqrt(PoseRig.dot(x, x)) / 2f
    }

    /** From the bone of the limb, or from the middle of the trunk, to the vertex. */
    private fun outward(v: Int, base: String): FloatArray {
        val p = FloatArray(3) { points[v * 3 + it] }
        val side = if (base.endsWith("_right")) "_r" else "_l"
        val name = BodyParts.baseName(base)
        val bone = when {
            LIMBS.getValue("upper_arm").any { name.startsWith(it) } -> "upper_arm"
            LIMBS.getValue("forearm").any { name.startsWith(it) } -> "forearm"
            LIMBS.getValue("thigh").any { name.startsWith(it) } -> "thigh"
            LIMBS.getValue("shin").any { name.startsWith(it) } -> "shin"
            else -> null
        } ?: return PoseRig.unit(floatArrayOf(p[0], p[1] - 0.01f, 0f))
        val b = rig.index(bone + side)
        val w = FloatArray(3) { rig.tip[b * 3 + it] - rig.joint[b * 3 + it] }
        val r = FloatArray(3) { p[it] - rig.joint[b * 3 + it] }
        val s = (PoseRig.dot(w, r) / PoseRig.dot(w, w)).coerceIn(0f, 1f)
        return PoseRig.unit(FloatArray(3) { r[it] - w[it] * s })
    }

    /** How much thicker every head is: 0 as at rest. */
    fun thickness(f: Firing): FloatArray = FloatArray(paths.heads.size) { h ->
        val long = (1f + f.change[h] / flesh[h].coerceAtLeast(0.02f)).coerceIn(0.5f, 1.7f)
        val shape = if (sheet[h]) 1f / sqrt(long) - 1f else 1f / sqrt(long) - 1f
        // a tendon gives a little when it is pulled at, so the flesh of a tense muscle is shorter and rounder at any length
        (shape + TENSE * f.heads[h]).coerceIn(-0.16f, 0.48f)
    }

    /** The resting model with its muscles as they are in [f]; the bones are where they were. */
    fun swollen(f: Firing, bellyIn: Float, rises: Array<FloatArray> = bellies.rises(f), left: Float = 0f, right: Float = 0f): FloatArray {
        val much = thickness(f)
        val out = points.copyOf()
        BodyWork.ranges(n) { a, b ->
            for (v in a until b) {
                val h = paths.headOf[v]
                if (h < 0) continue
                val near = f.change[h].coerceIn(-0.032f, 0.02f)
                for (k in v * 3 until v * 3 + 3) out[k] += swells[k] * much[h] + slides[k] * near
                val side = if (points[v * 3] >= 0f) 0 else 1
                if (limb[v] >= 0) bellies.lift(points, out, v, limb[v], side, rises, 1f, true)
                if (wings[v]) PoseBellies.wing(asset.positions[v * 3], asset.positions[v * 3 + 1], asset.positions[v * 3 + 2], if (side == 0) left else right).let { out[v * 3] += if (side == 0) it else -it }
            }
        }
        if (bellyIn > 0f) hollow(out, bellyIn)
        return out
    }

    /** Draws the wall of the belly in under the ribs, as far as it goes. */
    private fun hollow(p: FloatArray, much: Float) {
        for (part in asset.parts) {
            if (part.isBone || BodyParts.baseName(part.name) !in WALL) continue
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) drawIn(asset.positions[v * 3], asset.positions[v * 3 + 1], asset.positions[v * 3 + 2], much).let { d ->
                p[v * 3] *= 1f - 0.35f * d
                p[v * 3 + 1] += (0.045f - p[v * 3 + 1]).coerceAtLeast(0f) * d
            }
        }
    }

    companion object {
        private const val SLIDE = 0.75f
        private const val TENSE = 0.10f

        /** How much of the way to the spine a place of the resting body goes when the belly is drawn in. */
        fun drawIn(x: Float, y: Float, z: Float, much: Float): Float {
            val high = PoseRig.ease((1.235f - 0.45f * abs(x) - z) / 0.125f) * PoseRig.ease((z - 0.945f) / 0.095f)
            return 0.24f * much / 100f * high * PoseRig.ease((0.055f - y) / 0.06f)
        }

        private val WALL = setOf("rectus_abdominis", "abdominal_obliques", "transversus_abdominis")
        private val SHEETS = setOf(
            "pectoralis_major_upper", "pectoralis_major_mid", "pectoralis_major_lower", "latissimus_dorsi", "trapezius_upper", "trapezius_middle", "trapezius_lower", "rhomboids", "serratus_anterior",
            "rectus_abdominis", "abdominal_obliques", "transversus_abdominis", "gluteus_maximus", "gluteus_medius_minimus", "deltoid_front", "deltoid_side", "deltoid_rear", "rotator_cuff", "teres_major",
            "erector_spinae", "transversospinales"
        )
        private val LIMBS = mapOf(
            "upper_arm" to listOf("biceps", "triceps", "brachialis", "coracobrachialis", "deltoid"), "forearm" to listOf("brachioradialis", "forearm", "finger", "wrist", "pronator", "supinator", "anconeus"),
            "thigh" to listOf("quadriceps", "hamstrings", "adductors", "sartorius", "tensor"), "shin" to listOf("gastrocnemius", "soleus", "tibialis", "toe", "fibularis", "deep_posterior")
        )
    }
}
