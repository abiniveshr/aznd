package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The large bellies of the limbs and the wing of the back, as they stand out when they work. Each has its place along its bone and round it. How far it rises comes
 * from what its muscle does: how much shorter it is, and how hard it pulls. The same rise goes to the muscles and to the skin, so both keep one form.
 */
internal class PoseBellies(private val asset: BodyAsset, private val paths: MusclePaths, private val rig: PoseRig, private val points: FloatArray) {
    /**
     * [at] and [half] are the middle and half the length in shares of the bone, [round] the direction in degrees (0 front, 90 outside, 180 back, -90 inside) and [wide]
     * how far it reaches to both sides of that. [high] is the rise in shares of how far the muscle stands off the bone; [blunt] ends are steeper.
     */
    private class Belly(
        val bone: Int, val muscles: List<String>, val at: Float, val half: Float, val round: Float, val wide: Float, val high: Float, val blunt: Float, val kind: Kind, val inner: Boolean? = null
    )

    /** What makes it rise: getting shorter, pulling at any length, or both. */
    private enum class Kind { SHORT, PULL, HANGS }

    private val bellies = listOf(
        // the ball of the biceps, and the hollow over its tendon
        Belly(ARM, listOf("biceps_brachii"), 0.50f, 0.30f, -4f, 82f, 0.50f, 0.85f, Kind.SHORT),
        Belly(ARM, listOf("biceps_brachii"), 0.84f, 0.15f, 0f, 60f, -0.10f, 1f, Kind.SHORT),
        // the horseshoe: the outer head higher up, the long one inside, and the flat tendon between them
        Belly(ARM, listOf("triceps_brachii"), 0.42f, 0.29f, 132f, 58f, 0.115f, 0.65f, Kind.PULL),
        Belly(ARM, listOf("triceps_brachii"), 0.48f, 0.31f, -138f, 62f, 0.10f, 0.65f, Kind.PULL),
        Belly(ARM, listOf("triceps_brachii"), 0.76f, 0.17f, 178f, 34f, -0.10f, 1f, Kind.PULL),
        Belly(ARM, listOf("triceps_brachii"), 0.47f, 0.34f, 180f, 80f, 0.065f, 0.8f, Kind.HANGS),
        // the cap of the shoulder with its lower edge
        Belly(ARM, listOf("deltoid_side", "deltoid_front", "deltoid_rear"), 0.13f, 0.27f, 92f, 105f, 0.13f, 0.6f, Kind.PULL),
        Belly(ARM, listOf("deltoid_side", "deltoid_front", "deltoid_rear"), 0.47f, 0.10f, 88f, 40f, -0.06f, 1f, Kind.PULL),
        // the sweep of the outer thigh, the middle, and the drop over the inside of the knee
        Belly(THIGH, listOf("quadriceps"), 0.52f, 0.36f, 62f, 58f, 0.050f, 0.9f, Kind.PULL),
        Belly(THIGH, listOf("quadriceps"), 0.46f, 0.38f, 0f, 48f, 0.050f, 0.9f, Kind.PULL),
        Belly(THIGH, listOf("quadriceps"), 0.80f, 0.14f, -48f, 46f, 0.095f, 0.7f, Kind.PULL),
        Belly(THIGH, listOf("quadriceps"), 0.76f, 0.13f, 52f, 36f, 0.045f, 0.7f, Kind.PULL),
        Belly(THIGH, listOf("hamstrings"), 0.52f, 0.34f, 180f, 62f, 0.14f, 0.8f, Kind.SHORT),
        // the two heads of the calf, the inner one lower
        Belly(SHIN, listOf("gastrocnemius"), 0.21f, 0.17f, -146f, 52f, 0.12f, 0.55f, Kind.SHORT),
        Belly(SHIN, listOf("gastrocnemius"), 0.18f, 0.15f, 146f, 46f, 0.10f, 0.55f, Kind.SHORT),
        Belly(SHIN, listOf("gastrocnemius"), 0.24f, 0.13f, 180f, 14f, -0.05f, 1f, Kind.SHORT),
        Belly(SHIN, listOf("soleus"), 0.44f, 0.20f, 112f, 40f, 0.06f, 0.9f, Kind.SHORT),
        Belly(SHIN, listOf("gastrocnemius"), 0.52f, 0.16f, 180f, 70f, -0.05f, 1f, Kind.SHORT)
    )

    private class Frame(val from: FloatArray, val along: FloatArray, val front: FloatArray, val out: FloatArray, val long: Float)

    private val frames = Array(3) { b ->
        Array(2) { s ->
            val i = rig.index(BONES[b] + PoseRig.END[s])
            val w = FloatArray(3) { rig.tip[i * 3 + it] - rig.joint[i * 3 + it] }
            val u = PoseRig.unit(w)
            val f = PoseRig.unit(floatArrayOf(u[0] * u[1], u[1] * u[1] - 1f, u[2] * u[1]))
            val o = PoseRig.cross(u, f).let { if (it[0] * (if (s == 0) 1f else -1f) < 0f) FloatArray(3) { k -> -it[k] } else it }
            Frame(FloatArray(3) { rig.joint[i * 3 + it] }, u, f, o, sqrt(PoseRig.dot(w, w)))
        }
    }

    /** The heads of every belly on each side, and how far they stand off the bone. */
    private val heads = Array(bellies.size) { i -> Array(2) { s -> paths.heads.indices.filter { h -> paths.heads[h].name.let { n -> PoseRig.SIDES[s] in n && bellies[i].muscles.any { n.startsWith(it) } } }.toIntArray() } }
    private val stand = Array(bellies.size) { i ->
        FloatArray(2) { s ->
            val f = frames[bellies[i].bone][s]
            val own = heads[i][s].toSet()
            var most = 0f
            for (v in 0 until asset.vertexCount) if (paths.headOf[v] in own) {
                val r = FloatArray(3) { points[v * 3 + it] - f.from[it] }
                val t = PoseRig.dot(r, f.along) / f.long
                if (abs(t - bellies[i].at) > 0.2f) continue
                val x = PoseRig.dot(r, f.front)
                val y = PoseRig.dot(r, f.out)
                if (abs(apart(atan2(y, x) / PoseRig.RAD, bellies[i].round)) < 50f) most = max(most, sqrt(x * x + y * y))
            }
            most
        }
    }

    private fun apart(a: Float, b: Float): Float = (a - b).let { if (it > 180f) it - 360f else if (it < -180f) it + 360f else it }

    /** How far every belly rises in [f], left and right, m. */
    fun rises(f: Firing): Array<FloatArray> {
        val biceps = FloatArray(2)
        return Array(bellies.size) { i ->
            val b = bellies[i]
            FloatArray(2) { s ->
                val own = heads[i][s]
                val size = own.sumOf { paths.heads[it].volume.toDouble() }.toFloat().coerceAtLeast(1e-9f)
                val pull = own.sumOf { (f.heads[it] * paths.heads[it].volume).toDouble() }.toFloat() / size
                val nearer = -own.sumOf { (f.change[it] * paths.heads[it].volume).toDouble() }.toFloat() / size
                val tight = PoseRig.ease(pull / 0.55f)
                val share = when (b.kind) {
                    // a muscle that is let go keeps some of the form its length gives it
                    Kind.SHORT -> PoseRig.ease(nearer / if (b.bone == ARM) 0.072f else if (b.bone == SHIN) 0.036f else 0.075f) * (0.45f + 0.55f * tight)
                    Kind.PULL -> tight * (1f + (nearer / 0.09f).coerceIn(-0.55f, 0.2f))
                    Kind.HANGS -> biceps[s] * 0.9f
                }
                if (i == 0) biceps[s] = share
                share * b.high * stand[i][s]
            }
        }
    }

    /** Moves the point at [v] of [out], which lies at the same place of [rest], a [share] of what the bellies of [bone] rise there. */
    fun lift(rest: FloatArray, out: FloatArray, v: Int, bone: Int, side: Int, rises: Array<FloatArray>, share: Float, deep: Boolean) {
        val f = frames[bone][side]
        val rx = rest[v * 3] - f.from[0]
        val ry = rest[v * 3 + 1] - f.from[1]
        val rz = rest[v * 3 + 2] - f.from[2]
        val t = (rx * f.along[0] + ry * f.along[1] + rz * f.along[2]) / f.long
        if (t < -0.2f || t > 1.05f) return
        val x = rx * f.front[0] + ry * f.front[1] + rz * f.front[2]
        val y = rx * f.out[0] + ry * f.out[1] + rz * f.out[2]
        val far = sqrt(x * x + y * y)
        if (far < 1e-4f) return
        val angle = atan2(y, x) / PoseRig.RAD
        var by = 0f
        for (i in bellies.indices) {
            val b = bellies[i]
            if (b.bone != bone || rises[i][side] == 0f) continue
            val a = abs(t - b.at) / b.half
            if (a >= 1f) continue
            val c = abs(apart(angle, b.round)) / b.wide
            if (c >= 1f) continue
            val over = cos(c * PI.toFloat() / 2f)
            // a dome, with steps at its ends when it is blunt, that runs out softly at the very rim
            by += rises[i][side] * (1f - a * a).pow(b.blunt) * PoseRig.ease(min(1f, (1f - a) / 0.3f)) * over * sqrt(over) * if (deep) min(1f, far / stand[i][side].coerceAtLeast(0.01f)).let { it * it } else 1f
        }
        by *= share / far
        if (by == 0f) return
        for (k in 0..2) out[v * 3 + k] += (f.front[k] * x + f.out[k] * y) * by
    }

    companion object {
        const val ARM = 0
        const val THIGH = 1
        const val SHIN = 2
        private val BONES = listOf("upper_arm", "thigh", "shin")

        /** How far the wing of the back stands out where the shoulder blades are drawn apart: [spread] of 0..1 at a place of the resting body, m. */
        fun wing(x: Float, y: Float, z: Float, spread: Float): Float {
            val high = PoseRig.ease((z - 1.10f) / 0.13f) * (1f - PoseRig.ease((z - 1.285f) / 0.06f))
            val side = PoseRig.ease((abs(x) - 0.085f) / 0.05f) * PoseRig.ease((y + 0.030f) / 0.045f)
            return 0.024f * spread * high * side
        }

        /** How far the blades are apart in a pose of a body that tenses. */
        fun spread(pose: JointPose, left: Boolean, tense: Float): Float =
            ((pose[PoseAxis.BLADE_FORWARD, left] / 24f).coerceIn(0f, 1f) * 0.7f + PoseRig.ease((pose[PoseAxis.ARM_LIFT, left] - 40f) / 50f) * 0.6f).coerceAtMost(1f) * PoseRig.ease(tense / 0.6f)
    }
}
