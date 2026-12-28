package com.ashrdev.aznd.ui.body3d

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Sizes no muscle comes to. The body is first made as large as the largest people are, muscle by muscle: [sound]. What a tape asks for beyond that is a warp of the
 * space round its bones, [gains], that takes muscles, bones and skin along alike, so the limb stays the one it was and only gets larger.
 */
internal class BodyGrowth private constructor(val sound: BodyShape, private val gains: Map<String, Float>) {
    /** How much larger than on the [sound] body the tape of [site] is. */
    fun gain(site: String): Float = gains[site] ?: 1f

    /** The largest of the gains. */
    val most: Float get() = gains.values.maxOrNull() ?: 1f

    /** The warp on a body whose joints are [joints], see [Warp]. [points] are its muscles, [arm] and [leg] how much of each goes by the limbs, left more than 0. */
    fun warp(points: FloatArray, joints: Joints, arm: FloatArray, leg: FloatArray): Warp = Warp(joints, gains, points, arm, leg)

    /** Shoulder, elbow, wrist and knuckles, hip, knee, ankle and toes, left then right, and the axis of trunk and neck: three numbers each. */
    class Joints(val limbs: Array<FloatArray>, val low: FloatArray, val neck: FloatArray, val high: FloatArray, val size: Float)

    class Warp(private val joints: Joints, gains: Map<String, Float>, points: FloatArray, arm: FloatArray, leg: FloatArray) {
        private val more: (String) -> Float = { (gains[it] ?: 1f) - 1f }
        private val chest = more("chest")
        private val neck = more("neck")
        private val lines = Array(4) { i -> Line(joints.limbs[i], profile(i, if (i < 2) more(ARMS[i]) else more(THIGHS[i - 2]), if (i < 2) more(FOREARMS[i]) else more(CALVES[i - 2]))) }
        private val root = FloatArray(4) { lines[it].at(0f) }
        private val turn = FloatArray(4)
        private val carried = Array(4) { i -> trunk(joints.limbs[i][0], joints.limbs[i][1], joints.limbs[i][2]).also { t -> for (k in 0..2) t[k] -= joints.limbs[i][k] } }
        private var down = 0f

        init {
            // the arms swing out until they hang beside the trunk, the legs until the thighs only touch
            val wide = FloatArray(2)
            val radius = FloatArray(4)
            val counted = FloatArray(4)
            val shoulder = joints.limbs[0][2]
            val elbow = joints.limbs[0][5]
            for (v in 0 until points.size / 3) {
                val x = points[v * 3]
                val y = points[v * 3 + 1]
                val z = points[v * 3 + 2]
                val i = if (arm[v] > 0.9f) 0 else if (arm[v] < -0.9f) 1 else if (leg[v] > 0.9f) 2 else if (leg[v] < -0.9f) 3 else -1
                if (i >= 0) {
                    val near = lines[i].nearest(x, y, z)
                    if (near[3] in 0.3f..0.7f) {
                        val dx = x - near[0]
                        val dy = y - near[1]
                        val dz = z - near[2]
                        // the mean of the squares leans towards the outside
                        val r = dx * dx + dy * dy + dz * dz
                        radius[i] += r * r
                        counted[i] += r
                    }
                } else if (z > elbow && z < elbow + 0.55f * (shoulder - elbow)) for (s in 0..1) wide[s] = max(wide[s], trunk(x, y, z)[0] * if (s == 0) 1f else -1f)
            }
            for (i in 0..3) {
                val line = joints.limbs[i]
                val r = sqrt(radius[i] / max(counted[i], 1e-9f)) * (1f + lines[i].at(0.5f)) * 1.12f
                val x = kotlin.math.abs(line[0] + carried[i][0])
                val dx = kotlin.math.abs(line[3]) - kotlin.math.abs(line[0])
                val dz = line[2] - line[5]
                val long = sqrt(dx * dx + dz * dz)
                val now = asin((dx / long).coerceIn(-1f, 1f))
                val need = if (i < 2) (wide[i] + 0.80f * r - x) / (0.68f * long) else (r + 0.004f - x) / (0.45f * long)
                val most = if (i < 2) ARM_OUT else LEG_OUT
                val any = lines[i].any || (if (i < 2) chest > 0f else false)
                if (any) turn[i] = (asin(need.coerceIn(-1f, 0.95f)) - now).coerceIn(0f, most)
            }
            // both legs open alike
            max(turn[2], turn[3]).let { turn[2] = it; turn[3] = it }
            // the hands clear hips and thighs that got wider
            if (lines[2].any || lines[3].any) {
                val to = FloatArray(3)
                for (i in 0..1) {
                    val p = joints.limbs[i]
                    val sign = if (i == 0) 1f else -1f
                    var most = 0f
                    for (v in 0 until points.size / 3) if (leg[v] * sign > 0.5f) {
                        move(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], 0f, leg[v], to)
                        if (to[2] > p[11] - 0.10f * joints.size && to[2] < p[5]) most = max(most, to[0] * sign)
                    }
                    val x = p[0] * sign
                    val dx = p[6] * sign - x
                    val dz = p[2] - p[8]
                    val long = sqrt(dx * dx + dz * dz)
                    val need = asin(((most + 0.05f * joints.size - x) / long).coerceIn(-1f, 0.95f)) - asin((dx / long).coerceIn(-1f, 1f))
                    turn[i] = max(turn[i], (need * 1.25f).coerceIn(0f, ARM_OUT))
                }
            }
            var low = Float.MAX_VALUE
            val to = FloatArray(3)
            for (v in 0 until points.size / 3) if (points[v * 3 + 2] < 0.1f * joints.size) {
                move(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], arm[v], leg[v], to)
                low = min(low, to[2])
            }
            down = if (low < Float.MAX_VALUE) low else 0f
        }

        /** A line through the joints of a limb and how much is gained along it. */
        private class Line(val p: FloatArray, private val gain: FloatArray) {
            val any = gain.any { it > 0f }
            private val back = FloatArray(4)

            /** The nearest place on the line, rounded where it bends, and how far along it is: 1 at the second joint. */
            fun nearest(x: Float, y: Float, z: Float): FloatArray {
                val at = FloatArray(3)
                val far = FloatArray(3)
                for (s in 0..2) {
                    val o = s * 3
                    val ux = p[o + 3] - p[o]
                    val uy = p[o + 4] - p[o + 1]
                    val uz = p[o + 5] - p[o + 2]
                    val t = (((x - p[o]) * ux + (y - p[o + 1]) * uy + (z - p[o + 2]) * uz) / (ux * ux + uy * uy + uz * uz)).coerceIn(0f, 1f)
                    at[s] = t
                    val dx = x - p[o] - t * ux
                    val dy = y - p[o + 1] - t * uy
                    val dz = z - p[o + 2] - t * uz
                    far[s] = dx * dx + dy * dy + dz * dz
                }
                val best = min(far[0], min(far[1], far[2]))
                val out = FloatArray(4)
                var sum = 0f
                for (s in 0..2) {
                    val w = exp(-(far[s] - best) / (ROUND * ROUND))
                    sum += w
                    for (k in 0..2) out[k] += w * (p[s * 3 + k] + (p[s * 3 + 3 + k] - p[s * 3 + k]) * at[s])
                    out[3] += w * (s + at[s])
                }
                for (k in 0..3) out[k] /= sum
                return out
            }

            fun at(t: Float): Float {
                val f = (t / 3f * (gain.size - 1)).coerceIn(0f, gain.size - 1.001f)
                val i = f.toInt()
                return gain[i] + (gain[i + 1] - gain[i]) * (f - i)
            }
        }

        /** The gain along a limb: thickest in the middle of either stretch, less at the joint between them, little at the end. */
        private fun profile(limb: Int, upper: Float, lower: Float): FloatArray {
            val joint = JOINT * (upper + lower) / 2f
            val end = END * lower
            val hand = min(LAST * lower, LAST)
            val x = floatArrayOf(0f, if (limb < 2) 0.48f else 0.34f, 1f, 1.30f, 1.62f, 1.95f, 2.4f, 3f)
            val y = floatArrayOf((if (limb < 2) TOP else 0.85f) * upper, upper, joint, lower, (if (limb < 2) 0.50f else 0.62f) * lower, end, hand, hand)
            var out = FloatArray(97) { OuterBody.curve(x, y, it / 32f) }
            repeat(20) {
                val old = out
                out = FloatArray(old.size) { i -> (old[max(i - 1, 0)] + 2f * old[i] + old[min(i + 1, old.size - 1)]) / 4f }
            }
            // the tapes lie at the thickest places and keep what was asked for
            val a = if (upper > 0f) upper / max(out[if (limb < 2) 15 else 11], 1e-6f) else 1f
            val b = if (lower > 0f) lower / max(out[42], 1e-6f) else 1f
            return FloatArray(out.size) { i -> out[i] * (a + (b - a) * OuterBody.ease((i / 32f - 0.7f) / 0.5f)) }
        }

        /** The trunk and the neck round their own axis. */
        private fun trunk(x: Float, y: Float, z: Float): FloatArray {
            val h = z / joints.size
            val c = chest * OuterBody.curve(CHEST_Z, CHEST_G, h)
            val n = neck * OuterBody.curve(NECK_Z, NECK_G, h)
            val t = ((z - joints.low[2]) / (joints.neck[2] - joints.low[2])).coerceIn(0f, 1f)
            val u = ((z - joints.neck[2]) / (joints.high[2] - joints.neck[2])).coerceIn(0f, 1f)
            val axis = joints.low[1] + (joints.neck[1] - joints.low[1]) * t + (joints.high[1] - joints.neck[1]) * u
            val r = sqrt(x * x + (y - axis) * (y - axis)) / joints.size
            // the neck takes along what is close to it, not the shoulders
            val g = c + n / (1f + (r / 0.11f).pow(4))
            // sideways and forwards alike it would be a wing: front and back take more, the height some of it
            return floatArrayOf(x * (1f + 0.92f * c + (g - c)), axis + (y - axis) * (1f + 1.25f * c + (g - c)), z + 0.32f * c * (z - CHEST_AT * joints.size))
        }

        /** Where the point [x], [y], [z] goes, whose share of an arm is [arm] and of a leg [leg]: more than 0 on the left. */
        fun move(x: Float, y: Float, z: Float, arm: Float, leg: Float, to: FloatArray) {
            var sx = 0f
            var sy = 0f
            var sz = 0f
            val on = kotlin.math.abs(arm).coerceAtMost(1f)
            val below = kotlin.math.abs(leg).coerceAtMost(1f)
            val rest = 1f - max(on, below)
            for (which in 0..1) {
                val w = if (which == 0) on else below
                if (w <= 0.001f || which == 1 && on > below) continue
                val i = which * 2 + if ((if (which == 0) arm else leg) > 0f) 0 else 1
                val line = lines[i]
                val a = line.nearest(x, y, z)
                val g = 1f + line.at(a[3])
                val p = joints.limbs[i]
                val dx = a[0] + (x - a[0]) * g - p[0]
                val dy = a[1] + (y - a[1]) * g - p[1]
                val dz = a[2] + (z - a[2]) * g - p[2]
                val side = if (i % 2 == 0) 1f else -1f
                // the forearm and the foot turn back a part of the way
                val full = turn[i] * side
                val back = if (which == 0) 0.35f else 1f
                val bend = OuterBody.ease((a[3] - if (which == 0) 0.75f else 1.75f) / 0.5f) * back
                val c = cos(full)
                val s = sin(full)
                var qx = dx * c - dz * s
                var qz = dx * s + dz * c
                if (bend > 0f && full != 0f) {
                    val o = if (which == 0) 3 else 6
                    val jx = (p[o] - p[0]) * c - (p[o + 2] - p[2]) * s
                    val jz = (p[o] - p[0]) * s + (p[o + 2] - p[2]) * c
                    val cb = cos(-full * bend)
                    val sb = sin(-full * bend)
                    val ex = qx - jx
                    val ez = qz - jz
                    qx = jx + ex * cb - ez * sb
                    qz = jz + ex * sb + ez * cb
                }
                sx += w * (p[0] + qx + carried[i][0])
                sy += w * (p[1] + dy + carried[i][1])
                sz += w * (p[2] + qz + carried[i][2])
            }
            if (rest > 0.001f) {
                val t = trunk(x, y, z)
                // the shoulders and the hips swell towards the limbs that hang on them
                for (i in 0..3) {
                    val g = root[i]
                    val p = joints.limbs[i]
                    if (g <= 0f || x * p[0] < 0f) continue
                    val u = (x / p[0]).coerceIn(0f, 1f)
                    val e = OuterBody.ease(u)
                    val ax = p[0] * u
                    val dy = y - p[1]
                    val dz = z - p[2]
                    val far = (if (i < 2) REACH else 1.5f * REACH) * joints.size
                    val r = (dy * dy + dz * dz) / (far * far)
                    val f = g * e / (1f + r)
                    t[0] += (x - ax) * f
                    t[1] += dy * f
                    t[2] += dz * f * if (i < 2) OuterBody.ease((dz / joints.size + 0.34f) / 0.2f) * if (dz > 0f) UPWARDS else 1f else OuterBody.ease((0.30f - dz / joints.size) / 0.2f)
                }
                sx += rest * t[0]
                sy += rest * t[1]
                sz += rest * t[2]
            }
            val all = rest + if (on > below) on else below
            to[0] = sx / all
            to[1] = sy / all
            to[2] = sz / all - down
            // the thighs press flat against each other
            if (below > 0f && (lines[2].any || lines[3].any)) {
                val side = if (leg > 0f) 1f else -1f
                val soft = 0.006f * joints.size
                val far = to[0] * side
                if (far < 6f * soft) to[0] = side * (far + (soft * ln(1f + exp((far / soft).coerceAtLeast(-30f))) - far) * below)
            }
        }

        /** Moves all [points]. */
        fun apply(points: FloatArray, arm: FloatArray, leg: FloatArray) {
            BodyWork.ranges(points.size / 3) { from, end ->
                val to = FloatArray(3)
                for (v in from until end) {
                    move(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], arm[v], leg[v], to)
                    for (k in 0..2) points[v * 3 + k] = to[k]
                }
            }
        }
    }

    companion object {
        /** What is not fat in each tape of the largest people, next to the average of their sex. */
        private val SOUND = mapOf("upper_arm" to 1.83f, "forearm" to 1.46f, "thigh" to 1.58f, "calf" to 1.44f, "chest" to 1.50f, "neck" to 1.45f)

        /** The most each tape can have. */
        private val MOST = mapOf("upper_arm" to 4.4f, "forearm" to 3.3f, "thigh" to 2.9f, "calf" to 2.8f, "chest" to 2.4f, "neck" to 2.6f)

        /** What goes along with a tape beyond [FROM] when nobody set it: a power of the growth. */
        private val FOLLOWS = mapOf(
            "upper_arm" to mapOf("forearm" to 0.70f, "chest" to 0.40f, "neck" to 0.35f), "forearm" to mapOf("upper_arm" to 0.45f),
            "chest" to mapOf("upper_arm" to 0.45f, "neck" to 0.45f, "forearm" to 0.25f), "thigh" to mapOf("calf" to 0.55f, "hips" to 0.30f), "calf" to mapOf("thigh" to 0.35f),
            "neck" to mapOf("chest" to 0.25f)
        )
        private const val FROM = 1.50f
        private const val WAIST_ALONG = 0.6f

        private val ARMS = listOf("upper_arm_l", "upper_arm_r")
        private val FOREARMS = listOf("forearm_l", "forearm_r")
        private val THIGHS = listOf("thigh_l", "thigh_r")
        private val CALVES = listOf("calf_l", "calf_r")

        /** The parts of the gain at the top of a limb, at its middle joint, at its end, and the most a hand or foot takes. */
        private const val TOP = 0.75f
        private const val JOINT = 0.84f
        private const val END = 0.25f
        private const val LAST = 0.18f

        /** The shoulders swell less upwards than to the front and the back, or they stand beside the neck. */
        private const val UPWARDS = 0.4f

        private const val ARM_OUT = 0.62f
        private const val LEG_OUT = 0.20f

        /** How gently one stretch goes over into the next, and how far from the line between them the shoulders swell, metres. */
        private const val ROUND = 0.055f
        private const val REACH = 0.13f

        private const val CHEST_AT = 1.26f
        private val CHEST_Z = floatArrayOf(0.86f, 1.02f, 1.14f, 1.26f, 1.38f, 1.45f, 1.52f)
        private val CHEST_G = floatArrayOf(0f, 0.40f, 0.86f, 1f, 1f, 0.70f, 0f)
        private val NECK_Z = floatArrayOf(1.36f, 1.44f, 1.475f, 1.51f, 1.56f)
        private val NECK_G = floatArrayOf(0f, 0.8f, 1f, 0.75f, 0f)

        private fun side(site: String) = if (site.endsWith("_l")) "_l" else if (site.endsWith("_r")) "_r" else ""

        /** [shape] with what people can be and the rest as a growth of its own; null when nothing goes beyond that. */
        fun of(shape: BodyShape): BodyGrowth? {
            val sites = BodyShape.siteOf.values
            var all = shape
            for (site in sites) {
                if (site !in shape.free) continue
                val s = side(site)
                var by = 1f
                for ((driver, on) in FOLLOWS) {
                    val part = on[site.removeSuffix(s)] ?: continue
                    val names = if (driver in PAIRED) (if (s == "") listOf("${driver}_l", "${driver}_r") else listOf(driver + s)) else listOf(driver)
                    for (n in names) if (n !in shape.free) by = max(by, (shape.tape(n) / FROM).coerceAtLeast(1f).pow(part))
                }
                if (by > 1f) all = all.withTape(site, by)
            }
            val gains = HashMap<String, Float>()
            var sound = all
            for (site in sites) {
                val name = site.removeSuffix(side(site))
                val most = SOUND[name] ?: continue
                if (site in all.free) continue
                val r = min(all.tape(site), MOST.getValue(name))
                if (r <= most) continue
                gains[site] = r / most
                sound = sound.withTape(site, most)
            }
            // the chest takes the waist along, which nobody asked it to
            gains["chest"]?.let { if ("waist" !in all.free) sound = sound.withTape("waist", all.waistGirth / (1f + WAIST_ALONG * (it - 1f))) }
            return if (gains.isEmpty() && all == shape) null else BodyGrowth(sound, gains)
        }

        private val PAIRED = setOf("upper_arm", "forearm", "thigh", "calf")
    }
}
