package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * How the veins under the skin run. [trunk] is the width of the large ones beside the usual, [side] how many branches they have, [thin] the width of a branch beside
 * what it comes from, [sway] how much they wind and [small] whether the smaller ones that have a name are there too.
 */
enum class VeinType(val label: String, internal val trunk: Float, internal val side: Float, internal val thin: Float, internal val sway: Float, internal val small: Boolean) {
    NATURAL("Natural", 1f, 1f, 0.66f, 1f, true),
    ROPY("Ropy", 1.45f, 0.4f, 0.60f, 1.5f, false),
    BRANCHING("Branching", 0.9f, 2.2f, 0.72f, 1.1f, true),
    FINE("Fine", 0.62f, 1.3f, 0.75f, 0.9f, true)
}

/** What a set of veins is grown from. The same numbers always give the same veins. */
internal data class VeinPlan(val type: VeinType, val width: Float, val branching: Float, val pattern: Int)

/**
 * The veins of the resting skin as short pieces. The large ones go along the ways they have in people, given as places round the bones, a little different with every
 * pattern. Their branches are grown over the skin: they leave at a sharp angle against the flow, wind, thin out, fork again and end where they come near another one.
 */
internal class SkinVeins(private val asset: SkinAsset, private val body: BodyAsset, private val up: FloatArray, private val plan: VeinPlan) {
    private val rest = asset.rest
    private val n = asset.count

    /** Four numbers an end: the place on the resting body, then the radius at the start and the leanness that shows the piece at the end. */
    val starts = FloatArray(MOST * 4)
    val ends = FloatArray(MOST * 4)
    var count = 0
        private set

    private val chance = Random(plan.pattern * 7919 + 13)
    private val cells: Map<Int, IntArray>

    private class Way(val bone: String, val t: Float, val angle: Float)

    /** A point of a vein: the place, the way it goes, its radius. */
    private class Point(val at: FloatArray, val way: FloatArray, val radius: Float, val from: Float, val vein: Int)

    private val points = ArrayList<Point>()
    private var veins = 0

    init {
        cells = (0 until n).filter { rest[it * 3] > -0.02f && !asset.eye[it] }.groupBy { key(cell(rest[it * 3]), cell(rest[it * 3 + 1]), cell(rest[it * 3 + 2])) }.mapValues { it.value.toIntArray() }
        trunks()
        branches()
    }

    private fun cell(x: Float) = floor(x / CELL).toInt()

    private fun key(x: Int, y: Int, z: Int) = ((x + 512) * 1024 + y + 512) * 1024 + z + 512

    private fun some(most: Float): Float = (chance.nextFloat() * 2f - 1f) * most

    private fun length(a: FloatArray) = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])

    private fun unit(a: FloatArray): FloatArray {
        val l = length(a).coerceAtLeast(1e-9f)
        return FloatArray(3) { a[it] / l }
    }

    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    /** The vertex nearest to a place, -1 where there is none within reach. */
    private fun nearest(p: FloatArray): Int {
        var best = -1
        var least = Float.MAX_VALUE
        val x = cell(p[0])
        val y = cell(p[1])
        val z = cell(p[2])
        for (i in -1..1) for (j in -1..1) for (k in -1..1) for (v in cells[key(x + i, y + j, z + k)] ?: continue) {
            val d = (0 until 3).sumOf { ((rest[v * 3 + it] - p[it]) * (rest[v * 3 + it] - p[it])).toDouble() }.toFloat()
            if (d < least) {
                least = d
                best = v
            }
        }
        return best
    }

    /** [p] put onto the skin. */
    private fun onSkin(p: FloatArray): FloatArray {
        val v = nearest(p)
        if (v < 0) return p
        val off = (0 until 3).sumOf { ((p[it] - rest[v * 3 + it]) * up[v * 3 + it]).toDouble() }.toFloat()
        return FloatArray(3) { p[it] - up[v * 3 + it] * off }
    }

    private fun normal(p: FloatArray): FloatArray = nearest(p).let { v -> if (v < 0) floatArrayOf(0f, -1f, 0f) else FloatArray(3) { up[v * 3 + it] } }

    private fun bone(name: String): BodyBone? = body.bones.firstOrNull { it.name == name }

    /** The place of the left arm or leg at [t] along [bone], [angle] degrees round it: 0 in front, 90 on the outer side. */
    private fun onLimb(bone: BodyBone, t: Float, angle: Float): FloatArray? {
        val onArm = "arm" in bone.name || "hand" in bone.name
        val u = unit(FloatArray(3) { bone.tail[it] - bone.head[it] })
        val a = FloatArray(3) { bone.head[it] + (bone.tail[it] - bone.head[it]) * t }
        val front = unit(floatArrayOf(u[1] * u[0], -1f + u[1] * u[1], u[1] * u[2]))
        val outer = unit(floatArrayOf(1f - u[0] * u[0], -u[0] * u[1], -u[0] * u[2]))
        val r = (angle * PI / 180.0).toFloat()
        val dir = FloatArray(3) { front[it] * cos(r) + outer[it] * sin(r) }
        var best = -1
        var most = -2f
        val d = FloatArray(3)
        for (v in 0 until n) {
            if (rest[v * 3] < 0.002f || asset.eye[v] || (asset.armed[v] >= 0.5f) != onArm) continue
            for (k in 0 until 3) d[k] = rest[v * 3 + k] - a[k]
            val along = d[0] * u[0] + d[1] * u[1] + d[2] * u[2]
            if (abs(along) > 0.012f) continue
            for (k in 0 until 3) d[k] -= u[k] * along
            val l = length(d)
            if (l > 0.13f || l < 0.006f) continue
            val c = (d[0] * dir[0] + d[1] * dir[1] + d[2] * dir[2]) / l
            if (c > most) {
                most = c
                best = v
            }
        }
        return if (best < 0) null else FloatArray(3) { rest[best * 3 + it] }
    }

    /** The place of the front of the trunk at [x] and [z]. */
    private fun onFront(x: Float, z: Float): FloatArray {
        var best = 0
        var least = Float.MAX_VALUE
        for (v in 0 until n) {
            if (rest[v * 3 + 1] > 0f || asset.armed[v] >= 0.5f) continue
            val dx = rest[v * 3] - x
            val dz = rest[v * 3 + 2] - z
            if (dx * dx + dz * dz < least) {
                least = dx * dx + dz * dz
                best = v
            }
        }
        return FloatArray(3) { rest[best * 3 + it] }
    }

    private fun piece(a: FloatArray, b: FloatArray, radius: Float, from: Float) {
        if (count >= MOST) return
        for (k in 0 until 3) {
            starts[count * 4 + k] = a[k]
            ends[count * 4 + k] = b[k]
        }
        starts[count * 4 + 3] = radius
        ends[count * 4 + 3] = from
        count++
    }

    /** A vein through [marks], in the order the blood flows, [radius] metres wide where it is widest and seen from the leanness [from] on. */
    private fun trunk(marks: List<FloatArray>, radius: Float, from: Float) {
        if (marks.size < 2) return
        val line = ArrayList<FloatArray>()
        for (i in 0 until marks.size - 1) {
            val a = marks[max(i - 1, 0)]
            val b = marks[i]
            val c = marks[i + 1]
            val d = marks[min(i + 2, marks.size - 1)]
            val parts = max(1, (length(FloatArray(3) { c[it] - b[it] }) / STEP + 0.5f).toInt())
            for (p in (if (i == 0) 0 else 1)..parts) {
                val t = p / parts.toFloat()
                line += FloatArray(3) { k ->
                    0.5f * (2f * b[k] + (c[k] - a[k]) * t + (2f * a[k] - 5f * b[k] + 4f * c[k] - d[k]) * t * t + (3f * b[k] - a[k] - 3f * c[k] + d[k]) * t * t * t)
                }
            }
        }
        val vein = veins++
        val one = chance.nextFloat() * 6.28f
        val two = chance.nextFloat() * 6.28f
        val way = Array(line.size) { i -> unit(FloatArray(3) { line[min(i + 1, line.size - 1)][it] - line[max(i - 1, 0)][it] }) }
        val at = line.mapIndexed { i, p ->
            val f = i / (line.size - 1f)
            val ends = min(1f, 4f * min(f, 1f - f))
            val by = plan.type.sway * ends * (0.0034f * sin(i * 0.95f + one) + 0.0018f * sin(i * 2.3f + two))
            val across = unit(cross(way[i], normal(p)))
            onSkin(FloatArray(3) { p[it] + across[it] * by })
        }
        val wide = radius * plan.type.trunk * (0.5f + plan.width)
        for (i in 0 until at.size - 1) {
            val f = i / max(1f, at.size - 2f)
            // it gathers blood on its way, and both ends run out under the skin
            val taper = (0.75f + 0.35f * f + 0.10f * sin(i * 1.7f + two)) * (0.45f + 0.55f * min(1f, 5f * min(f + 0.05f, 1.05f - f)))
            piece(at[i], at[i + 1], wide * taper, from)
            points += Point(at[i], way[i], wide * taper, from, vein)
        }
        points += Point(at.last(), way.last(), wide * 0.5f, from, vein)
    }

    private fun limb(radius: Float, from: Float, vararg ways: Way) {
        trunk(ways.mapNotNull { w -> bone(w.bone)?.let { onLimb(it, (w.t + some(0.025f)).coerceIn(0.02f, 0.98f), w.angle + some(11f)) } }, radius, from)
    }

    private fun trunks() {
        fun f(t: Float, a: Float) = Way("forearm_l", t, a)
        fun u(t: Float, a: Float) = Way("upper_arm_l", t, a)
        fun s(t: Float, a: Float) = Way("shin_l", t, a)
        fun q(t: Float, a: Float) = Way("thigh_l", t, a)
        // from the thumb side of the wrist over the forearm and along the outside of the biceps to the groove before the shoulder
        limb(0.0024f, 0.15f, f(.96f, 75f), f(.72f, 62f), f(.45f, 48f), f(.2f, 34f), f(.04f, 25f))
        limb(0.0022f, 0.35f, f(.04f, 25f), u(.86f, 24f), u(.62f, 30f), u(.38f, 30f), u(.12f, 22f))
        // from the side of the little finger round to the inside of the arm
        limb(0.0021f, 0.30f, f(.85f, -130f), f(.55f, -115f), f(.28f, -98f), f(.05f, -62f))
        limb(0.0021f, 0.45f, f(.05f, -62f), u(.88f, -76f), u(.55f, -86f))
        // the bend of the elbow: people have one slanting vein across, two that meet, or none
        when (plan.pattern % 3) {
            0 -> limb(0.0022f, 0.20f, f(.06f, 26f), u(.97f, -12f), u(.90f, -46f))
            1 -> {
                limb(0.0019f, 0.25f, f(.42f, -8f), f(.2f, -6f), f(.08f, -2f), u(.92f, 22f))
                limb(0.0019f, 0.25f, f(.08f, -2f), u(.96f, -26f), u(.88f, -60f))
            }
            else -> limb(0.0018f, 0.35f, f(.5f, 6f), f(.25f, -14f), f(.06f, -40f))
        }
        if (plan.type.small) {
            limb(0.0017f, 0.40f, f(.92f, -8f), f(.68f, 6f), f(.42f, -8f), f(.15f, -10f))
            // over the biceps
            limb(0.0017f, 0.55f, u(.84f, 14f), u(.62f, -6f), u(.40f, 6f), u(.28f, 16f))
        }
        // the back of the hand
        val wrist = bone("forearm_l")?.let { onLimb(it, .97f, 160f) }
        if (wrist != null) for (i in 0 until 3) {
            val knuckle = onSkin(floatArrayOf(SkinDetail.KNUCKLES[i * 3] + some(0.002f), SkinDetail.KNUCKLES[i * 3 + 1] + 0.02f, SkinDetail.KNUCKLES[i * 3 + 2] + 0.004f))
            val middle = FloatArray(3) { (knuckle[it] + wrist[it]) / 2f + if (it == 1) 0.008f else some(0.004f) }
            trunk(listOf(knuckle, middle, wrist), 0.0014f, 0.25f)
        }
        // up the inside of the leg, and the short one up the calf
        limb(0.0021f, 0.45f, s(.95f, -70f), s(.72f, -78f), s(.45f, -84f), s(.2f, -92f), s(.03f, -98f))
        limb(0.0019f, 0.55f, q(.95f, -92f), q(.80f, -62f), q(.62f, -48f), q(.45f, -42f))
        limb(0.0015f, 0.70f, s(.55f, 172f), s(.35f, 178f), s(.12f, 180f))
        if (plan.type.small) limb(0.0014f, 0.70f, q(.88f, 28f), q(.76f, 8f), q(.60f, -6f), q(.48f, -10f))
        // front of the shoulder and chest
        val arm = bone("upper_arm_l")?.let { onLimb(it, .12f, 0f) }
        if (arm != null) trunk(listOf(onFront(0.095f + some(0.008f), 1.330f + some(0.01f)), onFront(0.130f, 1.350f), arm), 0.0012f, 0.97f)
        // low on the belly
        trunk(listOf(onFront(0.080f, 0.955f), onFront(0.062f + some(0.006f), 0.985f), onFront(0.052f, 1.015f), onFront(0.060f + some(0.008f), 1.050f)), 0.0012f, 0.94f)
    }

    /** Whether a vein other than [own] is within [reach] of [p]; its nearest point then. */
    private fun other(p: FloatArray, own: Int, parent: Int, reach: Float): Point? {
        var best: Point? = null
        var least = reach * reach
        for (q in points) {
            if (q.vein == own || q.vein == parent) continue
            val d = (0 until 3).sumOf { ((q.at[it] - p[it]) * (q.at[it] - p[it])).toDouble() }.toFloat()
            if (d < least) {
                least = d
                best = q
            }
        }
        return best
    }

    private fun branches() {
        val roots = points.filterIndexed { i, _ -> i % 2 == 1 }.shuffled(chance).toMutableList()
        val most = (BRANCHES * plan.type.side * 2f * plan.branching).toInt()
        var grown = 0
        var turn = 0
        while (grown < most && turn < roots.size && count < MOST) {
            val root = roots[turn++]
            val side = if (chance.nextBoolean()) 1f else -1f
            val out = normal(root.at)
            val across = unit(cross(root.way, out))
            // blood comes down a branch into the vein, so seen from there it goes back against the flow
            val angle = (32f + chance.nextFloat() * 28f) * (PI / 180.0).toFloat()
            var way = unit(FloatArray(3) { -root.way[it] * cos(angle) + across[it] * side * sin(angle) })
            var at = root.at
            var radius = root.radius * plan.type.thin
            if (radius < THINNEST) continue
            val from = min(0.95f, root.from + 0.10f + 0.15f * chance.nextFloat())
            val vein = veins++
            val steps = 3 + chance.nextInt(5)
            var bend = some(0.25f)
            var made = 0
            for (i in 0 until steps) {
                bend = 0.6f * bend + some(0.38f * plan.type.sway)
                val up = normal(at)
                val beside = cross(up, way)
                way = unit(FloatArray(3) { way[it] * cos(bend) + beside[it] * sin(bend) - 0.10f * root.way[it] })
                val next = onSkin(FloatArray(3) { at[it] + way[it] * BRANCH_STEP })
                val met = if (i == 0) null else other(next, vein, root.vein, 0.010f)
                // two that meet become one; a second time near its own trunk it ends before it
                piece(at, met?.at ?: next, radius, from)
                made++
                if (met != null) break
                way = unit(FloatArray(3) { next[it] - at[it] })
                val point = Point(next, FloatArray(3) { -way[it] }, radius, from, vein)
                points += point
                if (i == 1 && radius * plan.type.thin > THINNEST && chance.nextFloat() < 0.55f) roots += point
                at = next
                radius *= 0.88f
                if (radius < THINNEST * 0.8f) break
            }
            if (made > 0) grown++
        }
    }

    /** Metres from every vertex to the nearest vein; the right side is the mirror of the left. */
    fun distances(): FloatArray {
        val out = FloatArray(n) { 1f }
        BodyWork.ranges(n) { from, until ->
            for (v in from until until) {
                val x = abs(rest[v * 3])
                val y = rest[v * 3 + 1]
                val z = rest[v * 3 + 2]
                var best = 1f
                for (i in 0 until count) {
                    val j = i * 4
                    val ex = ends[j] - starts[j]
                    val ey = ends[j + 1] - starts[j + 1]
                    val ez = ends[j + 2] - starts[j + 2]
                    val px = x - starts[j]
                    val py = y - starts[j + 1]
                    val pz = z - starts[j + 2]
                    val t = ((px * ex + py * ey + pz * ez) / (ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-9f)).coerceIn(0f, 1f)
                    val dx = px - ex * t
                    val dy = py - ey * t
                    val dz = pz - ez * t
                    best = min(best, dx * dx + dy * dy + dz * dz)
                }
                out[v] = min(1f, sqrt(best))
            }
        }
        return out
    }

    companion object {
        /** As many pieces as the material can take. */
        const val MOST = 160
        private const val CELL = 0.014f
        private const val STEP = 0.024f
        private const val BRANCH_STEP = 0.013f
        private const val BRANCHES = 17
        private const val THINNEST = 0.0007f
    }
}
