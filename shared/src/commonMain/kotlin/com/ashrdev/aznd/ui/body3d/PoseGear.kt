package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** What a body holds or hangs from. The radius of its [plates] in metres, 0 for none. */
enum class PoseGear(val plates: Float) {
    NONE(0f),
    BARBELL(0.225f),
    LIGHT_BARBELL(0.115f),
    DUMBBELLS(0.055f),

    /** One dumbbell in both hands. */
    ONE_DUMBBELL(0.075f),
    PULL_UP_BAR(0f)
}

/** Equipment as triangles in the space of the model. */
internal class GearMesh(val positions: FloatArray, val normals: FloatArray, val colours: ByteArray, val triangles: IntArray) {
    /** Middle and half extent of the box round it. */
    val box: FloatArray by lazy {
        val low = FloatArray(3) { k -> (k until positions.size step 3).minOf { positions[it] } }
        val high = FloatArray(3) { k -> (k until positions.size step 3).maxOf { positions[it] } }
        FloatArray(6) { if (it < 3) (low[it] + high[it]) / 2f else (high[it - 3] - low[it - 3]) / 2f + 0.01f }
    }

    /** Puts turned parts and boxes together. */
    private class Maker {
        val at = ArrayList<Float>()
        val up = ArrayList<Float>()
        val colour = ArrayList<Byte>()
        val triangles = ArrayList<Int>()
        val count get() = at.size / 3

        fun point(p: FloatArray, n: FloatArray, c: IntArray) {
            for (k in 0..2) at += p[k]
            for (k in 0..2) up += n[k]
            for (k in 0..3) colour += c[k].toByte()
        }

        /** A body of revolution round the line from [from] along [way]: [outline] has pairs of distance along it and radius, every piece with an edge of its own. */
        fun turned(from: FloatArray, way: FloatArray, outline: List<Pair<Float, Float>>, c: IntArray) {
            val side = PoseRig.unit(if (abs(way[2]) < 0.9f) PoseRig.cross(way, floatArrayOf(0f, 0f, 1f)) else PoseRig.cross(way, floatArrayOf(1f, 0f, 0f)))
            val other = PoseRig.cross(way, side)
            for ((a, b) in outline.zipWithNext()) {
                val along = b.first - a.first
                val out = b.second - a.second
                val l = sqrt(along * along + out * out).coerceAtLeast(1e-6f)
                val first = count
                for (i in 0..ROUND) {
                    val t = 2f * PI.toFloat() * i / ROUND
                    val r = FloatArray(3) { side[it] * cos(t) + other[it] * sin(t) }
                    val n = FloatArray(3) { (r[it] * along - way[it] * out) / l }
                    point(FloatArray(3) { from[it] + way[it] * a.first + r[it] * a.second }, n, c)
                    point(FloatArray(3) { from[it] + way[it] * b.first + r[it] * b.second }, n, c)
                }
                for (i in 0 until ROUND) for (k in intArrayOf(0, 1, 2, 2, 1, 3)) triangles += first + i * 2 + k
            }
        }

        fun rod(from: FloatArray, way: FloatArray, start: Float, end: Float, radius: Float, c: IntArray) =
            turned(from, way, listOf(start to 0f, start to radius, end to radius, end to 0f), c)

        fun box(low: FloatArray, high: FloatArray, c: IntArray) {
            for (axis in 0..2) for (end in 0..1) {
                val first = count
                val n = FloatArray(3) { if (it == axis) end * 2f - 1f else 0f }
                for (i in 0..3) {
                    val p = FloatArray(3)
                    p[axis] = if (end == 0) low[axis] else high[axis]
                    val u = (axis + 1) % 3
                    val w = (axis + 2) % 3
                    p[u] = if (i and 1 == 0) low[u] else high[u]
                    p[w] = if (i and 2 == 0) low[w] else high[w]
                    point(p, n, c)
                }
                for (k in intArrayOf(0, 1, 2, 2, 1, 3)) triangles += first + k
            }
        }

        fun made() = GearMesh(at.toFloatArray(), up.toFloatArray(), colour.toByteArray(), triangles.toIntArray())
    }

    companion object {
        private const val ROUND = 28

        /** The middle of a bar lies this far from the bones of the hand, m. */
        private const val PALM = 0.026f

        // red, green, blue and how much of a metal it is
        private val STEEL = intArrayOf(112, 116, 124, 255)
        private val IRON = intArrayOf(7, 8, 10, 40)
        private val RIM = intArrayOf(16, 17, 21, 90)
        private val PAD = intArrayOf(9, 10, 13, 10)

        /** The bar in the hand of [side]: a point on it and the way it runs, to the thumb. */
        private fun hold(bones: PosedBones, side: Int): Pair<FloatArray, FloatArray> {
            val rig = bones.rig
            val e = PoseRig.END[side]
            val hand = rig.index("hand$e")
            val finger = rig.index("middle_prox$e")
            val way = PoseRig.unit(FloatArray(3) { rig.joint[finger * 3 + it] - rig.joint[hand * 3 + it] })
            val across = PoseRig.unit(rig.curlAxis(side))
            val palm = PoseRig.unit(PoseRig.cross(across, way))
            val out = Turn.on(bones.turn[hand], palm)
            val at = PoseMass.grip(bones, e)
            return FloatArray(3) { at[it] + out[it] * PALM } to Turn.on(bones.turn[hand], across)
        }

        /** The middle of what both hands hold. */
        fun middle(bones: PosedBones): FloatArray {
            val a = hold(bones, 0).first
            val b = hold(bones, 1).first
            return FloatArray(3) { (a[it] + b[it]) / 2f }
        }

        /** The equipment [load] speaks of for a body in the pose [bones]; [back] is the height of its back when it lies on a bench. */
        fun of(bones: PosedBones, load: PoseLoad, back: Float?): GearMesh? {
            val lying = bones.pose.ground == PoseGround.BENCH && back != null
            if (load.gear == PoseGear.NONE && !lying) return null
            val m = Maker()
            val left = hold(bones, 0)
            val right = hold(bones, 1)
            when (load.gear) {
                PoseGear.NONE -> {}
                PoseGear.DUMBBELLS -> for ((at, way) in listOf(left, right)) {
                    m.rod(at, way, -0.07f, 0.07f, 0.015f, STEEL)
                    for (s in intArrayOf(-1, 1)) m.turned(at, FloatArray(3) { way[it] * s }, listOf(0.062f to 0f, 0.062f to 0.040f, 0.070f to load.gear.plates, 0.140f to load.gear.plates, 0.148f to 0.040f, 0.148f to 0f), IRON)
                }
                PoseGear.ONE_DUMBBELL -> {
                    // upright before the chest, its upper end between the hands; over a lying body it hangs from them
                    val mid = middle(bones)
                    val way = if (lying) FloatArray(3) { k -> listOf("_l", "_r").sumOf { e -> (bones.joint("hand$e")[k] - bones.joint("forearm$e")[k]).toDouble() }.toFloat() }.let { PoseRig.unit(it) }
                    else Turn.on(bones.turn[bones.rig.index("spine_T3")], floatArrayOf(0f, 0f, -1f))
                    val r = load.gear.plates
                    m.rod(mid, way, 0.02f, 0.18f, 0.016f, STEEL)
                    for (x in floatArrayOf(-0.055f, 0.145f)) m.turned(mid, way, listOf(x to 0f, x to r * 0.8f, x + 0.012f to r, x + 0.078f to r, x + 0.09f to r * 0.8f, x + 0.09f to 0f), IRON)
                }
                else -> {
                    val mid = FloatArray(3) { (left.first[it] + right.first[it]) / 2f }
                    val apart = FloatArray(3) { left.first[it] - right.first[it] }
                    val wide = sqrt(PoseRig.dot(apart, apart)) / 2f
                    val way = PoseRig.unit(apart)
                    if (load.gear == PoseGear.PULL_UP_BAR) {
                        // palms that face each other hold two handles
                        if (abs(PoseRig.dot(left.second, way)) < 0.5f) for ((at, to) in listOf(left, right)) m.rod(at, to, -0.10f, 0.10f, 0.016f, STEEL)
                        else m.rod(mid, way, -wide - 0.25f, wide + 0.25f, 0.016f, STEEL)
                    } else {
                        val small = load.gear == PoseGear.LIGHT_BARBELL
                        val inner = max(if (small) 0.42f else 0.655f, wide + 0.08f)
                        val sleeve = if (small) 0.20f else 0.40f
                        m.rod(mid, way, -inner, inner, 0.014f, STEEL)
                        val r = load.gear.plates
                        for (s in intArrayOf(-1, 1)) {
                            val w = FloatArray(3) { way[it] * s }
                            m.turned(mid, w, listOf(inner to 0f, inner to 0.036f, inner + 0.022f to 0.036f, inner + 0.022f to 0.025f, inner + sleeve to 0.025f, inner + sleeve to 0f), STEEL)
                            for (p in 0 until if (small) 1 else 2) {
                                val x = inner + 0.026f + p * 0.050f
                                val thick = if (small) 0.026f else 0.044f
                                m.turned(mid, w, listOf(x + 0.008f to 0.03f, x + 0.008f to r * 0.80f, x to r * 0.86f, x to r - 0.006f, x + 0.006f to r), if (small) IRON else RIM)
                                m.turned(mid, w, listOf(x + 0.006f to r, x + thick - 0.006f to r), IRON)
                                m.turned(mid, w, listOf(x + thick - 0.006f to r, x + thick to r - 0.006f, x + thick to r * 0.86f, x + thick - 0.008f to r * 0.80f, x + thick - 0.008f to 0.03f), if (small) IRON else RIM)
                            }
                        }
                    }
                }
            }
            if (lying) {
                val head = bones.joint("head")
                val hip = bones.joint("pelvis")
                val top = checkNotNull(back)
                val from = minOf(head[1], hip[1]) - 0.14f
                val to = maxOf(head[1], hip[1]) + 0.14f
                // the head is where y is larger or smaller, whichever way the body lies
                m.box(floatArrayOf(-0.145f, from, top - 0.075f), floatArrayOf(0.145f, to, top), PAD)
                m.box(floatArrayOf(-0.03f, from + 0.10f, top - 0.125f), floatArrayOf(0.03f, to - 0.10f, top - 0.075f), STEEL)
                for (y in floatArrayOf(from + 0.14f, to - 0.14f)) {
                    m.box(floatArrayOf(-0.03f, y - 0.03f, 0.04f), floatArrayOf(0.03f, y + 0.03f, top - 0.125f), STEEL)
                    m.box(floatArrayOf(-0.24f, y - 0.03f, 0f), floatArrayOf(0.24f, y + 0.03f, 0.04f), STEEL)
                }
            }
            return m.made()
        }

        /** How high the back of a lying body is over the floor: the lowest of its trunk in [positions]. */
        fun back(bones: PosedBones, positions: FloatArray): Float {
            val a = bones.joint("spine_T3")
            val b = bones.joint("spine_L4")
            val from = minOf(a[1], b[1])
            val to = maxOf(a[1], b[1])
            val low = ArrayList<Float>()
            for (v in 0 until positions.size / 3) if (abs(positions[v * 3]) < 0.12f && positions[v * 3 + 1] in from..to && positions[v * 3 + 2] > 0.15f) low += positions[v * 3 + 2]
            low.sort()
            return if (low.isEmpty()) b[2] - 0.10f else low[low.size / 100]
        }
    }
}
