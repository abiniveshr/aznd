package com.ashrdev.aznd.ui.body3d

import kotlin.math.max
import kotlin.math.sqrt

/**
 * The muscles that cross a joint in a pose. Each is an elastic body that is fixed at both ends to its bones: it is drawn out or pushed together along its whole length and
 * never leaves its place because a joint far away turns. What lies on the ribs is held there, and what covers the shoulder goes over the head of the arm bone.
 * The muscles of the limbs ([LIMBS]) lie where their bones bend them to, and only share the stretch out along themselves.
 */
internal class MuscleSheets(private val asset: BodyAsset, private val rig: PoseRig) {
    private val spans = MuscleSpans(asset, rig)

    /** The places of all of them, each with its vertices; [first] is one of these. */
    private val places: Array<IntArray>
    private val first: IntArray
    private val start: BoneShares
    private val far: FloatArray
    private val fixed: FloatArray
    private val own: Array<MuscleSpans.Span?>
    private val sheet: SkinSheet

    /** Which ones the head of an arm bone is under, 0 left, 1 right, -1 none, and how far each is from the middle of it at rest. */
    private val over: IntArray
    private val off: FloatArray
    private val groupOf: IntArray
    private val groups: Int
    private val begin: IntArray
    private val next: IntArray
    private val length: FloatArray
    private val out: FloatArray

    val any: Boolean get() = places.isNotEmpty()

    init {
        val weld = BodyDeformer.weldGroups(asset)
        val at = HashMap<Long, Int>()
        val all = ArrayList<ArrayList<Int>>()
        val partOf = ArrayList<Int>()
        val local = IntArray(asset.vertexCount) { -1 }
        for ((pi, p) in asset.parts.withIndex()) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            if (spans.of(v) == null && LIMBS.none { p.name.startsWith(it) }) continue
            local[v] = at.getOrPut(pi.toLong() * asset.vertexCount + weld[v]) { all += ArrayList<Int>(); partOf += pi; all.size - 1 }
            all[local[v]] += v
        }
        places = Array(all.size) { all[it].toIntArray() }
        first = IntArray(all.size) { all[it][0] }
        own = Array(all.size) { spans.of(first[it]) }
        groupOf = partOf.toIntArray()
        groups = asset.parts.size
        val n = first.size
        val near = Array(n) { HashSet<Int>() }
        val up = FloatArray(n * 3)
        val p = asset.positions
        for (t in 0 until asset.triCount) {
            val a = local[asset.indices[t * 3]]
            if (a < 0) continue
            val b = local[asset.indices[t * 3 + 1]]
            val c = local[asset.indices[t * 3 + 2]]
            if (a == b || b == c || a == c) continue
            near[a] += b; near[b] += a; near[b] += c; near[c] += b; near[a] += c; near[c] += a
            val i = first[a] * 3; val j = first[b] * 3; val k = first[c] * 3
            val x = PoseRig.cross(FloatArray(3) { p[j + it] - p[i + it] }, FloatArray(3) { p[k + it] - p[i + it] })
            for (q in intArrayOf(a, b, c)) for (m in 0..2) up[q * 3 + m] += x[m]
        }
        // through the muscle from one side to the other, and from one part of a broad muscle to the next
        val cells = HashMap<Long, ArrayList<Int>>()
        fun cell(a: Float) = ((a + 4f) / CELL).toLong()
        for (i in 0 until n) cells.getOrPut((cell(p[first[i] * 3]) shl 40) or (cell(p[first[i] * 3 + 1]) shl 20) or cell(p[first[i] * 3 + 2])) { ArrayList() } += i
        val kin = IntArray(asset.parts.size) { k -> asset.parts[k].name.let { s -> KIN.indexOfFirst { s.startsWith(it) } * 2 + if (s.endsWith("_right")) 1 else 0 } }
        for (i in 0 until n) {
            val v = first[i] * 3
            val l = sqrt(up[i * 3] * up[i * 3] + up[i * 3 + 1] * up[i * 3 + 1] + up[i * 3 + 2] * up[i * 3 + 2]).coerceAtLeast(1e-12f)
            var through = -1
            var least = CELL
            var beside = -1
            var close = SEAM
            for (x in -1L..1L) for (y in -1L..1L) for (z in -1L..1L) for (j in cells[((cell(p[v]) + x) shl 40) or ((cell(p[v + 1]) + y) shl 20) or (cell(p[v + 2]) + z)] ?: continue) {
                if (j == i) continue
                val w = first[j] * 3
                val dx = p[w] - p[v]
                val dy = p[w + 1] - p[v + 1]
                val dz = p[w + 2] - p[v + 2]
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (partOf[j] == partOf[i]) {
                    if (d < least && d > 1e-5f && up[i * 3] * up[j * 3] + up[i * 3 + 1] * up[j * 3 + 1] + up[i * 3 + 2] * up[j * 3 + 2] < 0f &&
                        kotlin.math.abs(dx * up[i * 3] + dy * up[i * 3 + 1] + dz * up[i * 3 + 2]) > 0.6f * d * l
                    ) {
                        least = d
                        through = j
                    }
                } else if (kin[partOf[i]] >= 0 && kin[partOf[i]] == kin[partOf[j]] && d < close) {
                    close = d
                    beside = j
                }
            }
            for (j in intArrayOf(through, beside)) if (j >= 0) {
                near[i] += j
                near[j] += i
            }
        }
        begin = IntArray(n + 1)
        for (i in 0 until n) begin[i + 1] = begin[i] + near[i].size
        next = IntArray(begin[n])
        for (i in 0 until n) near[i].sorted().forEachIndexed { k, j -> next[begin[i] + k] = j }
        sheet = SkinSheet(begin, next, n)
        out = FloatArray(n * 3) { i -> (i / 3 * 3).let { o -> up[i] / sqrt(up[o] * up[o] + up[o + 1] * up[o + 1] + up[o + 2] * up[o + 2]).coerceAtLeast(1e-12f) } }
        length = checkNotNull(asset.along).let { t -> FloatArray(n) { t[first[it]] } }
        far = FloatArray(n) { own[it]?.let { s -> spans.far(s, first[it]) } ?: 0f }
        val t = checkNotNull(asset.along)
        fixed = FloatArray(n) { i ->
            val x = t[first[i]]
            when {
                x > (own[i]?.full ?: 1f) - 0.05f -> ENDS
                x < 0.06f -> ENDS
                else -> 0f
            }
        }
        val bone = ShortArray(n * BoneShares.MOST)
        val share = FloatArray(n * BoneShares.MOST)
        val w = FloatArray(rig.count)
        for (i in 0 until n) {
            w.fill(0f)
            val v = first[i]
            for (k in 0..3) w[asset.boneIdx[v * 4 + k].toInt() and 0xFF] += (asset.boneW[v * 4 + k].toInt() and 0xFF) / 255f
            own[i]?.let { spans.share(it, w, v, 0f) }
            for (k in 0 until BoneShares.MOST) {
                var best = 0
                for (b in w.indices) if (w[b] > w[best]) best = b
                bone[i * BoneShares.MOST + k] = best.toShort()
                share[i * BoneShares.MOST + k] = w[best]
                w[best] = 0f
            }
        }
        start = BoneShares(n, bone, share)
        val ball = IntArray(2) { rig.index("upper_arm" + PoseRig.END[it]) }
        over = IntArray(n) { i -> asset.parts[partOf[i]].name.let { s -> if (!s.startsWith("deltoid")) -1 else if (s.endsWith("_left")) 0 else 1 } }
        val still = PoseRig(asset, p)
        off = FloatArray(n) { i ->
            if (over[i] < 0) 0f else (0..2).sumOf { k -> ((p[first[i] * 3 + k] - still.joint[ball[over[i]] * 3 + k]).let { it * it }).toDouble() }.let { sqrt(it).toFloat() }
        }
    }

    /** Puts them where they belong in [out]. [still] is the resting body with its muscles as thick as they are now, [turns] how the vertices of [out] have turned. */
    fun lay(still: FloatArray, bones: PosedBones, out: FloatArray, turns: FloatArray) {
        val n = first.size
        if (n == 0) return
        val rest = FloatArray(n * 3) { still[first[it / 3] * 3 + it % 3] }
        val held = FloatArray(n * 3)
        val q = FloatArray(n * 4)
        val blend = PoseBlend(bones)
        BodyWork.ranges(n) { a, b -> blend.bend(rest, start, held, q, a, b) }
        val p = FloatArray(3)
        val end = FloatArray(n * 3)
        for (i in 0 until n) {
            val span = own[i]
            if (span != null) bones.carry(span.end, rest[i * 3], rest[i * 3 + 1], rest[i * 3 + 2], p).copyInto(end, i * 3) else {
                for (k in 0..2) held[i * 3 + k] = out[first[i] * 3 + k]
                for (k in 0..3) q[i * 4 + k] = turns[first[i] * 4 + k]
            }
        }
        // how far the end of each has gone from where it would be if the joint had not moved
        val gone = FloatArray(groups * 3)
        val number = IntArray(groups)
        for (i in 0 until n) if (far[i] > 0.9f) {
            number[groupOf[i]]++
            for (k in 0..2) gone[groupOf[i] * 3 + k] += end[i * 3 + k] - held[i * 3 + k]
        }
        val x = FloatArray(n * 3) { held[it] + gone[groupOf[it / 3] * 3 + it % 3] / max(1, number[groupOf[it / 3]]) * far[it / 3] }
        val to = FloatArray(n * 3) { if (far[it / 3] > 0.5f) end[it] else held[it] }
        // what lies on the ribs may slide over them but not leave them
        val up = this.out.copyOf()
        for (i in 0 until n) PoseBlend.turned(q, i * 4, up, i * 3)
        val firm = FloatArray(n) { i ->
            if (fixed[i] > 0f) fixed[i] else if (over[i] >= 0) 0.001f else {
                // the further from the end that moves, the more it is held where it lies
                (1f - far[i]).let { it * it } * LIES
            }
        }
        val ball = IntArray(2) { rig.index("upper_arm" + PoseRig.END[it]) }
        val push = firm.copyOf()
        val slip = FloatArray(n) { i -> if (fixed[i] > 0f) fixed[i] else if (over[i] >= 0) firm[i] else firm[i] * SLIDES }
        var wish: FloatArray? = null
        repeat(ROUNDS) { round ->
            sheet.settle(rest, x, q, to, up, push, slip, if (round == 0) 6 else 4, wish)
            if (round == ROUNDS - 1) return@repeat
            wish = drawn(rest, x)
            for (i in 0 until n) {
                if (over[i] < 0 || fixed[i] > 0f) continue
                val j = ball[over[i]] * 3
                val dx = x[i * 3] - bones.place[j]
                val dy = x[i * 3 + 1] - bones.place[j + 1]
                val dz = x[i * 3 + 2] - bones.place[j + 2]
                val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
                val least = kotlin.math.min(off[i] * 0.92f, HEAD)
                push[i] = firm[i]
                slip[i] = firm[i]
                if (d >= least) continue
                push[i] = 1.5f
                slip[i] = 1.5f
                to[i * 3] = bones.place[j] + dx / d * least
                to[i * 3 + 1] = bones.place[j + 1] + dy / d * least
                to[i * 3 + 2] = bones.place[j + 2] + dz / d * least
            }
        }
        for (i in 0 until n) for (v in places[i]) {
            for (k in 0..2) out[v * 3 + k] = x[i * 3 + k]
            for (k in 0..3) turns[v * 4 + k] = q[i * 4 + k]
        }
    }

    /**
     * How the points of every muscle want to lie from each other once it is as long as in [x]: all of it longer by the same share along its fibres, and thinner across
     * them by as much as keeps its volume.
     */
    private fun drawn(rest: FloatArray, x: FloatArray): FloatArray {
        val n = first.size
        val along = FloatArray(n * 3)
        for (i in 0 until n) {
            val o = i * 3
            for (e in begin[i] until begin[i + 1]) {
                val j = next[e]
                if (groupOf[j] != groupOf[i]) continue
                var d = 0f
                for (k in 0..2) d += (rest[j * 3 + k] - rest[o + k]).let { it * it }
                val w = (length[j] - length[i]) / d.coerceAtLeast(1e-8f)
                for (k in 0..2) along[o + k] += (rest[j * 3 + k] - rest[o + k]) * w
            }
            val l = sqrt(along[o] * along[o] + along[o + 1] * along[o + 1] + along[o + 2] * along[o + 2])
            for (k in 0..2) along[o + k] = if (l > 1e-6f) along[o + k] / l else 0f
        }
        val was = FloatArray(groups)
        val now = FloatArray(groups)
        fun edge(i: Int, e: Int, of: FloatArray, to: FloatArray) { for (k in 0..2) to[k] = of[i * 3 + k] - of[next[e] * 3 + k] }
        val r = FloatArray(3)
        val y = FloatArray(3)
        for (i in 0 until n) for (e in begin[i] until begin[i + 1]) {
            if (groupOf[next[e]] != groupOf[i]) continue
            edge(i, e, rest, r)
            edge(i, e, x, y)
            val l = sqrt(PoseRig.dot(r, r)).coerceAtLeast(1e-6f)
            val c = kotlin.math.abs(r[0] * along[i * 3] + r[1] * along[i * 3 + 1] + r[2] * along[i * 3 + 2]) / l
            if (c < 0.7f) continue
            was[groupOf[i]] += l * c
            now[groupOf[i]] += sqrt(PoseRig.dot(y, y)) * c
        }
        val wish = FloatArray(next.size * 3)
        val f = FloatArray(3)
        for (i in 0 until n) {
            val by = if (was[groupOf[i]] > 0f) (now[groupOf[i]] / was[groupOf[i]]).coerceIn(0.55f, 1.8f) else 1f
            val thin = 1f / sqrt(by)
            for (e in begin[i] until begin[i + 1]) {
                val j = next[e]
                edge(i, e, rest, r)
                if (groupOf[j] == groupOf[i]) {
                    val same = if (along[i * 3] * along[j * 3] + along[i * 3 + 1] * along[j * 3 + 1] + along[i * 3 + 2] * along[j * 3 + 2] < 0f) -1f else 1f
                    for (k in 0..2) f[k] = along[i * 3 + k] + same * along[j * 3 + k]
                    val l = sqrt(PoseRig.dot(f, f))
                    if (l > 1e-4f) {
                        for (k in 0..2) f[k] /= l
                        val c = PoseRig.dot(r, f)
                        for (k in 0..2) r[k] = r[k] * thin + f[k] * c * (by - thin)
                    }
                }
                for (k in 0..2) wish[e * 3 + k] = r[k]
            }
        }
        return wish
    }

    private companion object {
        val LIMBS = listOf(
            "triceps_brachii", "biceps_brachii", "brachialis", "brachioradialis", "finger_flexors", "wrist_flexors", "forearm_extensors", "hamstrings", "adductors", "tensor_fasciae_latae",
            "sartorius", "gluteus_maximus", "gluteus_medius_minimus", "gastrocnemius", "iliopsoas", "rotator_cuff"
        )
        val KIN = listOf("deltoid", "pectoralis_major", "trapezius")
        const val CELL = 0.03f
        const val SEAM = 0.008f

        /** How strongly the ends hold, and how what lies on the ribs is held there, next to the pull of one neighbour. */
        const val ENDS = 20f
        const val LIES = 0.30f
        const val SLIDES = 0.04f
        const val ROUNDS = 3

        /** Metres from the middle of the head of the arm bone that no muscle over it comes nearer. */
        const val HEAD = 0.040f
    }
}
