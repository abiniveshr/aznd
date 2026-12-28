package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The line one piece of a muscle pulls along: points from its origin to its insertion through the middle of its flesh, each of them held by the bones the flesh there
 * is held by. A broad muscle has several, side by side.
 */
internal class MuscleLine(
    val head: Int,
    /** Three numbers a point, in the resting body the rig was made for. */
    val points: FloatArray,
    /** The bones of every point and their shares, [HOLDS] each. */
    val bones: IntArray,
    val shares: FloatArray,
    /** The point that slides over the head of the arm bone, -1 without one: it keeps [over] metres off the joint [ball], and has no hold there. */
    val slides: Int = -1,
    val ball: Int = -1,
    val over: Float = 0f
) {
    val count: Int get() = points.size / 3

    /** Where the points are in a pose. */
    fun at(b: PosedBones, out: FloatArray) {
        val p = FloatArray(3)
        for (i in 0 until count) {
            var x = 0f
            var y = 0f
            var z = 0f
            for (k in 0 until HOLDS) {
                val w = shares[i * HOLDS + k]
                if (w <= 0f) continue
                b.carry(bones[i * HOLDS + k], points[i * 3], points[i * 3 + 1], points[i * 3 + 2], p)
                x += p[0] * w
                y += p[1] * w
                z += p[2] * w
            }
            out[i * 3] = x
            out[i * 3 + 1] = y
            out[i * 3 + 2] = z
        }
        if (slides < 0) return
        // it slides to where the way over the round of the joint is shortest: over the point where a straight line between its neighbours comes nearest to the middle
        val o = slides * 3
        val j = ball * 3
        val hinge = axis?.let { Turn.on(b.turn[rests], it) }
        // round a hinge only what is across its axis counts
        fun across(v: FloatArray): Float {
            if (hinge == null) return 0f
            return (v[0] * hinge[0] + v[1] * hinge[1] + v[2] * hinge[2]).also { d -> for (k in 0..2) v[k] -= d * hinge[k] }
        }
        val from = FloatArray(3) { out[o - 3 + it] - b.place[j + it] }
        val to = FloatArray(3) { out[o + 3 + it] - b.place[j + it] }
        val own = FloatArray(3) { out[o + it] - b.place[j + it] }
        val beside = across(from)
        val after = across(to)
        across(own)
        var along = 0f
        var long = 0f
        for (k in 0..2) {
            val w = to[k] - from[k]
            along -= from[k] * w
            long += w * w
        }
        val t = (along / long.coerceAtLeast(1e-9f)).coerceIn(0.03f, 0.97f)
        var flesh = 0f
        for (k in 0..2) flesh += own[k] * own[k]
        flesh = sqrt(flesh).coerceAtLeast(1e-4f)
        val way = FloatArray(3)
        var near = 0f
        for (k in 0..2) {
            way[k] = from[k] + (to[k] - from[k]) * t
            near += way[k] * way[k]
        }
        near = sqrt(near)
        // a line through the middle could go round either side: there the side its flesh is on decides
        val pull = SIDES * (1f - (near / over).coerceAtMost(1f))
        var size = 0f
        for (k in 0..2) {
            way[k] += own[k] / flesh * pull
            size += way[k] * way[k]
        }
        size = sqrt(size).coerceAtLeast(1e-6f)
        val far = if (near > over) near else over
        for (k in 0..2) out[o + k] = b.place[j + k] + way[k] / size * far + if (hinge == null) 0f else hinge[k] * (beside + (after - beside) * t)
    }

    /** The one bone the sliding point rests on when the joint turns. */
    var rests = -1

    /** Set when it goes round a hinge, not a ball: the axis of that, which turns with the bone it [rests] on. */
    var axis: FloatArray? = null

    companion object {
        const val HOLDS = 4

        /** How strongly the side the flesh lies on counts for a line that goes over the middle of a joint, m. */
        private const val SIDES = 0.03f

        fun length(p: FloatArray, count: Int): Float {
            var sum = 0f
            for (i in 1 until count) sum += sqrt((p[i * 3] - p[i * 3 - 3]).let { it * it } + (p[i * 3 + 1] - p[i * 3 - 2]).let { it * it } + (p[i * 3 + 2] - p[i * 3 - 1]).let { it * it })
            return sum
        }
    }
}

/** One head of a muscle: a piece of the model of its own. [volume] in m3, [fibre] the length of its fibres in m. */
internal class MuscleHead(val name: String, val part: Int, val volume: Float, val fibre: Float) {
    var lines: IntRange = 0..0

    /** What it can pull with, N. */
    val strength: Float get() = STRESS * volume / fibre * share

    /** What it is stronger than its own flesh says, where the model parts a muscle elsewhere than its heads do. */
    var share = 1f

    companion object {
        /** Newton that a square metre of muscle pulls with. */
        const val STRESS = 700000f
    }
}

/** The heads of all muscles that move a joint of [PoseRig], and the lines they pull along, taken from the model itself. */
internal class MusclePaths(private val asset: BodyAsset, private val rig: PoseRig, positions: FloatArray) {
    val heads = ArrayList<MuscleHead>()
    val lines = ArrayList<MuscleLine>()

    /** The head every vertex of the model belongs to, -1 on bones and on what moves nothing. */
    val headOf = IntArray(asset.vertexCount) { -1 }

    init {
        val piece = known?.takeIf { it.first === asset }?.second ?: pieces().also { known = asset to it }
        val split = TwistSplit(rig)
        val t = checkNotNull(asset.extra?.insertionT)
        val across = asset.extra?.strands
        for ((pi, part) in asset.parts.withIndex()) {
            if (part.isBone) continue
            val base = BodyParts.baseName(part.name)
            val kind = KINDS[base] ?: continue
            val own = part.vertexStart until part.vertexStart + part.vertexCount
            val groups = own.groupBy { piece[it] }.values.sortedByDescending { it.size }
            val most = groups.first().size
            val large = groups.filter { it.size >= max(14, most / 6) }.sortedBy { g -> -g.maxOf { positions[it * 3 + 2] } }
            val firstHead = heads.size
            val volumes = large.map { volume(part, piece, piece[it[0]], positions) }
            for ((g, group) in large.withIndex()) {
                val h = heads.size
                for (v in group) headOf[v] = h
                val head = MuscleHead(if (large.size == 1) part.name else "${part.name}#$g", pi, volumes[g], fibreOf(base, kind.fibre, group, positions))
                heads += head
                val first = lines.size
                val wide = if (across == null) listOf(group) else {
                    val sorted = group.sortedBy { across[it * 2] }
                    (0 until kind.lines).map { k -> sorted.subList(sorted.size * k / kind.lines, sorted.size * (k + 1) / kind.lines) }
                }
                for (strip in wide) line(h, strip, t, positions, split)?.let { lines += it }
                head.lines = first until lines.size
            }
            tie(base, if (part.name.endsWith("_right")) 1 else 0, firstHead until heads.size, positions)
            // small pieces go with the head they lie next to
            for (group in groups) if (headOf[group[0]] < 0 && heads.size > firstHead) {
                val c = middle(group, positions)
                val near = (firstHead until heads.size).minBy { h -> large[h - firstHead].minOf { v -> (0..2).sumOf { ((positions[v * 3 + it] - c[it]).let { d -> d * d }).toDouble() } } }
                for (v in group) headOf[v] = near
            }
        }
        share(listOf("deltoid_front", "deltoid_side", "deltoid_rear"), floatArrayOf(708f, 2598f, 1324f))
    }

    /** Gives the lines of a muscle the ends they have on the bones, where the flesh of the model stops short of them or hangs on several at once. */
    private fun tie(base: String, side: Int, of: IntRange, p: FloatArray) {
        val e = PoseRig.END[side]
        val out = if (side == 0) 1f else -1f
        val arm = rig.index("upper_arm$e")
        val fore = rig.index("forearm$e")
        val blade = rig.index("scapula$e")
        val foot = rig.index("foot$e")
        val half = mapOf(rig.index("shoulder_half$e") to arm, rig.index("hip_half$e") to rig.index("thigh$e"))
        fun near(bone: Int, x: Float, y: Float, z: Float) = floatArrayOf(rig.joint[bone * 3] + x * out, rig.joint[bone * 3 + 1] + y, rig.joint[bone * 3 + 2] + z)
        for (h in of) for (l in heads[h].lines) {
            val line = lines[l]
            val all = ArrayList<Pair<FloatArray, Map<Int, Float>>>()
            for (i in 0 until line.count) {
                val held = HashMap<Int, Float>()
                for (k in 0 until MuscleLine.HOLDS) line.bones[i * MuscleLine.HOLDS + k].let { b -> held[half[b] ?: b] = (held[half[b] ?: b] ?: 0f) + line.shares[i * MuscleLine.HOLDS + k] }
                all += line.points.copyOfRange(i * 3, i * 3 + 3) to held
            }
            when (base) {
                "biceps_brachii" -> {
                    // the short head from the beak of the shoulder blade, the long one from over the joint, both to the spoke
                    val inner = heads.subList(of.first, of.last + 1).minBy { x -> abs(lines[x.lines.first].points[0]) }
                    if (heads[h] === inner) all.add(0, near(arm, -0.022f, -0.030f, 0f) to mapOf(blade to 1f)) else {
                        all.add(0, near(arm, 0.012f, -0.018f, 0.018f) to mapOf(arm to 1f))
                        all.add(0, near(arm, -0.010f, 0f, 0.024f) to mapOf(blade to 1f))
                    }
                    all.removeAll { it.first[2] < rig.joint[fore * 3 + 2] + 0.02f }
                    all += near(fore, -0.002f, -0.014f, -0.045f) to mapOf(rig.index("twist_low$e") to 0.6f, fore to 0.4f)
                }
                "brachialis" -> all += near(fore, -0.004f, -0.016f, -0.040f) to mapOf(fore to 1f)
                "hamstrings" -> {
                    val shin = rig.index("shin$e")
                    val outer = abs(middleOf(all)[0]) > abs(rig.joint[shin * 3]) + 0.012f
                    // what of the flesh is at the knee already gives way to the tendon
                    all.removeAll { it !== all[0] && ((it.second[shin] ?: 0f) > 0.1f || it.first[2] < rig.joint[shin * 3 + 2] + 0.06f) }
                    all += (if (outer) near(shin, 0.036f, 0.014f, -0.035f) else near(shin, -0.030f, 0.014f, -0.055f)) to mapOf(shin to 1f)
                }
                "triceps_brachii" -> {
                    if (abs(lines[l].points[0]) < abs(rig.joint[arm * 3]) + 0.02f) all.add(0, near(arm, -0.012f, 0.012f, -0.028f) to mapOf(blade to 1f))
                    all += near(fore, 0f, 0.024f, 0.010f) to mapOf(fore to 1f)
                }
                "pectoralis_major_upper", "pectoralis_major_mid", "pectoralis_major_lower" -> {
                    // from the edge of the ribs on it goes straight to the arm: what lies there while the arm hangs moves up with it
                    all.removeAll { abs(it.first[0]) > 0.55f * abs(rig.joint[arm * 3]) && all.size > 1 && it !== all[0] }
                    all += near(arm, 0.012f, -0.018f, if (base.endsWith("upper")) -0.075f else if (base.endsWith("mid")) -0.060f else -0.045f) to mapOf(arm to 1f)
                }
                "latissimus_dorsi", "teres_major" -> {
                    all.removeAll { abs(it.first[0]) > abs(rig.joint[arm * 3]) - 0.012f }
                    all += near(arm, 0.004f, -0.012f, -0.055f) to mapOf(arm to 1f)
                }
                "gastrocnemius", "soleus" -> {
                    all.removeAll { it.first[2] < rig.joint[foot * 3 + 2] + 0.03f }
                    all += near(foot, 0.002f, 0.048f, 0.030f) to mapOf(foot to 0.2f, rig.index("shin$e") to 0.8f)
                    all += near(foot, 0.002f, 0.050f, -0.035f) to mapOf(foot to 1f)
                }
            }
            if (base == "hamstrings" || base == "adductors") {
                // only the origin is on the hip bone; the flesh after it goes with the thigh, so the line never stands further off the joint than its origin does
                val hip = rig.index("pelvis")
                val thigh = rig.index("thigh$e")
                if ((all[0].second[hip] ?: 0f) > 0.1f) all[0] = all[0].first to mapOf(hip to 1f)
                for (i in 1 until all.size) all[i].second[hip]?.let { w -> all[i] = all[i].first to (all[i].second - hip).let { m -> m + (thigh to (m[thigh] ?: 0f) + w) } }
            }
            // each end is on one bone
            fun one(m: Map<Int, Float>) = mapOf(m.maxBy { it.value }.key to 1f)
            val last = all.last().second.let { m ->
                val lead = rig.names[m.maxBy { it.value }.key]
                // what ends at a limb but is held by the trunk beside it as well belongs to the limb
                if (lead.startsWith("spine")) m.filterKeys { rig.names[it].let { n -> n.startsWith("upper_arm") || n.startsWith("scapula") || n.startsWith("clavicle") } }.takeIf { it.values.sum() > 0.3f } ?: m else m
            }
            all[all.size - 1] = all.last().first to if (rig.names[last.maxBy { it.value }.key].startsWith("spine")) last else one(last)
            all[0] = all[0].first to if (rig.names[all[0].second.maxBy { it.value }.key].startsWith("spine")) all[0].second else one(all[0].second)
            // what covers the shoulder goes over the head of the bone: from its origin to its insertion with one point that slides
            val cover = if (base.startsWith("deltoid")) 0.044f else if (base == "rotator_cuff") 0.028f else 0f
            var ball = -1
            if (cover > 0f && all.size > 2) {
                val far = all.subList(1, all.size - 1).minBy { q -> (0..2).sumOf { ((q.first[it] - rig.joint[arm * 3 + it]).let { x -> x * x }).toDouble() } }
                val first = all.first()
                val end = all.last()
                all.clear()
                all += first
                all += far.first to mapOf(blade to 0.5f, arm to 0.5f)
                all += end
                ball = arm
            }
            // a tendon goes straight over the hollow of a joint, whatever the flesh beside it does
            for (j in intArrayOf(fore, rig.index("shin$e"))) for (i in all.size - 2 downTo 1) {
                val q = all[i].first
                val d = (0..2).sumOf { ((q[it] - rig.joint[j * 3 + it]).let { x -> x * x }).toDouble() }
                if (d < 0.055 * 0.055 && all.size > 2) all.removeAt(i)
            }
            if (base == "hamstrings") {
                // behind the knee the tendon goes round the rollers of the thigh bone while the leg is straight, and runs free when it is bent
                val shin = rig.index("shin$e")
                val side = if (abs(all.last().first[0]) > abs(rig.joint[shin * 3])) 0.026f else -0.024f
                all.add(all.size - 1, near(shin, side, 0.028f, 0f) to mapOf(rig.index("thigh$e") to 0.5f, shin to 0.5f))
            }
            val bones = IntArray(all.size * MuscleLine.HOLDS)
            val shares = FloatArray(all.size * MuscleLine.HOLDS)
            for ((i, q) in all.withIndex()) {
                val best = q.second.entries.sortedByDescending { it.value }.take(MuscleLine.HOLDS)
                val sum = best.sumOf { it.value.toDouble() }.toFloat()
                for ((k, b) in best.withIndex()) {
                    bones[i * MuscleLine.HOLDS + k] = b.key
                    shares[i * MuscleLine.HOLDS + k] = b.value / sum
                }
            }
            val knee = base == "hamstrings"
            lines[l] = MuscleLine(line.head, FloatArray(all.size * 3) { all[it / 3].first[it % 3] }, bones, shares, if (knee) all.size - 2 else if (ball >= 0) 1 else -1, if (knee) rig.index("shin$e") else ball, if (knee) 0.028f else cover).also {
                it.rests = if (knee) rig.index("thigh$e") else blade
                if (knee) it.axis = rig.kneeAxis[side]
            }
        }
    }

    /**
     * The model has most of the deltoid in its front and rear parts and only a strip in the middle, while the fibres of the middle are the strongest. The strength of
     * all three together stays; the parts share it as the heads do in people (Seth and others 2019).
     */
    private fun share(part: List<String>, shares: FloatArray) {
        for (side in PoseRig.SIDES) {
            val own = part.map { name -> heads.filter { it.name.startsWith("${name}_$side") } }
            val whole = own.sumOf { all -> all.sumOf { it.strength.toDouble() } }.toFloat()
            for ((i, all) in own.withIndex()) {
                val now = all.sumOf { it.strength.toDouble() }.toFloat().coerceAtLeast(1f)
                for (h in all) h.share = whole * shares[i] / shares.sum() / now
            }
        }
    }

    private fun middleOf(all: List<Pair<FloatArray, Map<Int, Float>>>): FloatArray = FloatArray(3) { k -> all.sumOf { it.first[k].toDouble() }.toFloat() / all.size }

    private fun middle(group: List<Int>, p: FloatArray): FloatArray = FloatArray(3) { k -> group.sumOf { p[it * 3 + k].toDouble() }.toFloat() / group.size }

    /** The flesh of a strip in slices from origin to insertion; the line goes through the middle of each. */
    private fun line(head: Int, strip: List<Int>, t: FloatArray, p: FloatArray, split: TwistSplit): MuscleLine? {
        val low = strip.minOf { t[it] }
        val high = strip.maxOf { t[it] }
        if (high - low < 0.05f) return null
        val slices = strip.groupBy { min(SLICES - 1, ((t[it] - low) / (high - low) * SLICES).toInt()) }.toSortedMap().values.filter { it.isNotEmpty() }
        if (slices.size < 2) return null
        val points = FloatArray(slices.size * 3)
        val bones = IntArray(slices.size * MuscleLine.HOLDS)
        val shares = FloatArray(slices.size * MuscleLine.HOLDS)
        val all = FloatArray(rig.count)
        for ((i, slice) in slices.withIndex()) {
            middle(slice, p).copyInto(points, i * 3)
            all.fill(0f)
            val one = FloatArray(rig.count)
            for (v in slice) {
                one.fill(0f)
                for (k in 0..3) one[asset.boneIdx[v * 4 + k].toInt() and 0xFF] += (asset.boneW[v * 4 + k].toInt() and 0xFF) / 255f
                split.apply(one, 0, asset.positions, v, false)
                for (b in all.indices) all[b] += one[b]
            }
            var sum = 0f
            for (k in 0 until MuscleLine.HOLDS) {
                val best = all.indices.maxBy { all[it] }
                bones[i * MuscleLine.HOLDS + k] = best
                shares[i * MuscleLine.HOLDS + k] = all[best]
                sum += all[best]
                all[best] = 0f
            }
            for (k in 0 until MuscleLine.HOLDS) shares[i * MuscleLine.HOLDS + k] /= sum
        }
        return MuscleLine(head, points, bones, shares)
    }

    /** Which piece of the surface every vertex is on; vertices at one place are one. */
    private fun pieces(): IntArray {
        val n = asset.vertexCount
        val up = IntArray(n) { it }
        fun top(v: Int): Int {
            var a = v
            while (up[a] != a) {
                up[a] = up[up[a]]
                a = up[a]
            }
            return a
        }
        val seen = HashMap<Triple<Int, Int, Int>, Int>()
        val p = asset.positions
        for (part in asset.parts) {
            if (part.isBone) continue
            seen.clear()
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                val o = seen.getOrPut(Triple((p[v * 3] * 1e5f).toInt(), (p[v * 3 + 1] * 1e5f).toInt(), (p[v * 3 + 2] * 1e5f).toInt())) { v }
                up[top(v)] = top(o)
            }
            for (i in part.triStart * 3 until (part.triStart + part.triCount) * 3 step 3) {
                up[top(asset.indices[i])] = top(asset.indices[i + 1])
                up[top(asset.indices[i + 1])] = top(asset.indices[i + 2])
            }
        }
        return IntArray(n) { top(it) }
    }

    private fun volume(part: BodyPart, piece: IntArray, of: Int, p: FloatArray): Float {
        var sum = 0.0
        val c = part.vertexStart * 3
        for (i in part.triStart * 3 until (part.triStart + part.triCount) * 3 step 3) {
            val a = asset.indices[i]
            if (piece[a] != of) continue
            val b = asset.indices[i + 1] * 3
            val d = asset.indices[i + 2] * 3
            val o = a * 3
            fun q(v: Int, k: Int) = (p[v + k] - p[c + k]).toDouble()
            sum += q(o, 0) * (q(b, 1) * q(d, 2) - q(b, 2) * q(d, 1)) + q(o, 1) * (q(b, 2) * q(d, 0) - q(b, 0) * q(d, 2)) + q(o, 2) * (q(b, 0) * q(d, 1) - q(b, 1) * q(d, 0))
        }
        return abs(sum / 6.0).toFloat().coerceAtLeast(5e-7f)
    }

    /** The heads of the thigh and the arm differ in their fibres: one that starts on the hip bone or the shoulder blade is told by where it begins. */
    private fun fibreOf(base: String, usual: Float, group: List<Int>, p: FloatArray): Float = when (base) {
        "quadriceps" -> if (group.maxOf { p[it * 3 + 2] } > rig.joint[rig.index("thigh_l") * 3 + 2]) 0.076f else usual
        "hamstrings" -> {
            val x = middle(group, p)[0].let(::abs)
            val top = group.maxOf { p[it * 3 + 2] }
            // the short head of the biceps comes from the thigh bone; of the others the one in the middle has the long fibres
            if (top < rig.joint[rig.index("thigh_l") * 3 + 2] - 0.10f) 0.110f else if (x > 0.075f) 0.098f else usual
        }
        else -> usual
    }

    private class Kind(val fibre: Float, val lines: Int = 1)

    companion object {
        private const val SLICES = 9

        /** The pieces of the model used last, which are the same in every shape. */
        private var known: Pair<BodyAsset, IntArray>? = null

        /**
         * The length of the fibres (m) and how many lines stand for a muscle. Legs: Ward and others 2009; shoulder and upper arm: the tables of the models that Seth
         * and others 2019 and Holzbaur and others 2005 give; forearm, trunk and neck are rounder numbers.
         */
        private val KINDS: Map<String, Kind> = mapOf(
            "pectoralis_major_upper" to Kind(0.109f, 2), "pectoralis_major_mid" to Kind(0.150f, 2), "pectoralis_major_lower" to Kind(0.183f, 2), "pectoralis_minor" to Kind(0.118f),
            "serratus_anterior" to Kind(0.140f, 3), "deltoid_front" to Kind(0.094f, 2), "deltoid_side" to Kind(0.075f), "deltoid_rear" to Kind(0.095f, 2), "rotator_cuff" to Kind(0.066f),
            "teres_major" to Kind(0.141f), "latissimus_dorsi" to Kind(0.260f), "trapezius_upper" to Kind(0.112f, 2), "trapezius_middle" to Kind(0.083f, 2), "trapezius_lower" to Kind(0.126f, 2),
            "rhomboids" to Kind(0.107f, 2), "levator_scapulae" to Kind(0.158f), "coracobrachialis" to Kind(0.068f), "biceps_brachii" to Kind(0.134f), "brachialis" to Kind(0.095f),
            "brachioradialis" to Kind(0.200f), "triceps_brachii" to Kind(0.097f), "anconeus" to Kind(0.030f), "pronator_teres" to Kind(0.049f), "supinator" to Kind(0.033f),
            "wrist_flexors" to Kind(0.060f), "finger_flexors" to Kind(0.075f), "forearm_extensors" to Kind(0.070f),
            "sternocleidomastoid" to Kind(0.190f), "splenius" to Kind(0.110f), "scalenes" to Kind(0.055f), "deep_neck" to Kind(0.060f),
            "rectus_abdominis" to Kind(0.290f, 2), "abdominal_obliques" to Kind(0.120f, 4), "transversus_abdominis" to Kind(0.100f, 2), "erector_spinae" to Kind(0.115f),
            "transversospinales" to Kind(0.060f), "quadratus_lumborum" to Kind(0.080f),
            "iliopsoas" to Kind(0.112f), "sartorius" to Kind(0.403f), "tensor_fasciae_latae" to Kind(0.095f), "gluteus_medius_minimus" to Kind(0.073f, 3), "gluteus_maximus" to Kind(0.157f, 3),
            "deep_hip_rotators" to Kind(0.040f), "adductors" to Kind(0.125f), "quadriceps" to Kind(0.098f), "hamstrings" to Kind(0.120f), "gastrocnemius" to Kind(0.055f), "soleus" to Kind(0.044f),
            "tibialis_anterior" to Kind(0.068f), "toe_extensors" to Kind(0.070f), "fibularis" to Kind(0.049f), "deep_posterior_leg" to Kind(0.045f)
        )
    }
}
