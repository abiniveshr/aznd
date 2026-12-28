package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The growth of the deltoid. Its three heads lie like a shell over the shoulder joint, so the shell thickens away from a line that runs from the shoulder blade
 * through the head of the humerus and down to where the muscle ends on it: most in the middle of the fibres, not at all at their ends, and little on top, where
 * the acromion holds it. All three heads take part alike, which keeps the cap round and the furrows between them closed.
 */
internal object BodyDeltoid {
    private val HEADS = listOf("deltoid_front", "deltoid_side", "deltoid_rear")

    /** Metres the muscle is thicker at weight 1. A very well trained one ([BodyMorphLimit.elite]) is 9 mm thicker than the resting one. */
    private const val MOST = 0.030f

    private val limit = BodyMorphLimit(BodyMorphLimit.Default.elite, 0.62f)

    /** A wasted deltoid is still a sheet that covers the joint: how far down its growth line it lies, and the metres it keeps off the bones at least. */
    private const val WASTED = 0.62f
    private const val SHEET = 0.006f

    /** Metres beside a line to the inside within which a bone lies under the place it starts from. */
    private const val BESIDE = 0.010f

    /** Where along the fibres they are thickest, 0 origin .. 1 insertion. */
    private const val BELLY = 0.42f

    /** How far down the humerus the muscle reaches, as a share of the bone, and metres from the joint to the middle of the shoulder blade's neck. */
    private const val INSERTION = 0.46f
    private const val NECK = 0.055f

    /** The share of the growth that is missing on top of the joint, and between which upward slopes that sets in. */
    private const val TOP = 0.75f
    private const val TOP_FROM = 0.25f
    private const val TOP_FULL = 0.80f

    /** Rounds of averaging that carry the growth from the outside of the shell to its inside. */
    private const val ROUNDS = 80

    /** [set] with the growth of the deltoids worked out on this model; what they push aside stays as it is. */
    fun grown(set: BodyMorphSet, bones: List<BodyBone>, parts: List<BodyPart>, positions: FloatArray, indices: IntArray, insertionT: FloatArray?): BodyMorphSet {
        if (insertionT == null) return set
        val delta = HashMap<Int, FloatArray>()
        for (side in listOf("left", "right")) {
            val own = HEADS.mapNotNull { h -> parts.firstOrNull { it.name == "${h}_$side" } }
            val arm = bones.firstOrNull { it.name == "upper_arm_${side.first()}" } ?: return set
            if (own.size != HEADS.size) return set
            Shell(own, positions, indices, insertionT).grow(line(arm, if (side == "left") 1f else -1f), delta)
        }
        val morphs = set.morphs.map { m ->
            val head = HEADS.firstOrNull { m.name.startsWith(it) }
            if (head == null || m.kind != BodyMorph.HYPER) return@map m
            val part = parts.first { it.name == m.name }
            val beside = m.vertex.indices.filter { m.vertex[it] !in delta }
            val vertex = IntArray(beside.size + part.vertexCount) { if (it < beside.size) m.vertex[beside[it]] else part.vertexStart + it - beside.size }
            val d = FloatArray(vertex.size * 3)
            for (i in vertex.indices) for (k in 0 until 3) d[i * 3 + k] = if (i < beside.size) m.delta[beside[i] * 3 + k] else delta.getValue(vertex[i])[k]
            BodyMorph(m.name, m.kind, m.drivers, vertex, d)
        }
        return BodyMorphSet(morphs, set.limits + morphs.filter { m -> HEADS.any { m.name.startsWith(it) } }.associate { it.name to limit })
    }

    /** [set] with the wasted shape of the deltoids: the growth taken back, but never so far that the bones come through. */
    fun wasted(set: BodyMorphSet, parts: List<BodyPart>, positions: FloatArray): BodyMorphSet {
        val more = ArrayList<BodyMorph>()
        for (m in set.morphs) {
            if (m.kind != BodyMorph.HYPER || HEADS.none { m.name.startsWith(it) }) continue
            val side = m.name.substringAfterLast('_')
            val bones = parts.filter { p -> listOf("humerus", "scapula", "clavicle").any { p.name == "${it}_$side" } }
            val d = FloatArray(m.delta.size)
            for (i in 0 until m.count) {
                val x = m.delta[i * 3]
                val y = m.delta[i * 3 + 1]
                val z = m.delta[i * 3 + 2]
                val l = sqrt(x * x + y * y + z * z)
                if (l < 1e-6f) continue
                val v = m.vertex[i] * 3
                var room = 1f
                for (p in bones) for (b in p.vertexStart until p.vertexStart + p.vertexCount) {
                    val bx = positions[v] - positions[b * 3]
                    val by = positions[v + 1] - positions[b * 3 + 1]
                    val bz = positions[v + 2] - positions[b * 3 + 2]
                    val deep = (bx * x + by * y + bz * z) / l
                    if (deep < 0f || deep >= room) continue
                    if (bx * bx + by * by + bz * bz - deep * deep < BESIDE * BESIDE) room = deep
                }
                val f = -WASTED * ((room - SHEET) / (WASTED * l)).coerceIn(0f, 1f)
                d[i * 3] = x * f
                d[i * 3 + 1] = y * f
                d[i * 3 + 2] = z * f
            }
            more += BodyMorph(m.name, BodyMorph.ATROPHY, m.drivers, m.vertex, d)
        }
        return if (more.isEmpty()) set else BodyMorphSet(set.morphs + more, set.limits)
    }

    /** The line the shell lies around: the neck of the shoulder blade, the joint and the insertion. */
    private fun line(arm: BodyBone, sign: Float): List<FloatArray> {
        val joint = arm.head
        return listOf(
            floatArrayOf(joint[0] - sign * NECK, joint[1], joint[2]),
            joint,
            FloatArray(3) { joint[it] + (arm.tail[it] - joint[it]) * INSERTION }
        )
    }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** The surface of the three heads of one side, with vertices at the same place as one point. */
    private class Shell(parts: List<BodyPart>, private val positions: FloatArray, indices: IntArray, private val insertionT: FloatArray) {
        private val vertices = parts.flatMap { it.vertexStart until it.vertexStart + it.vertexCount }.toIntArray()
        private val point = IntArray(vertices.size)
        private val first: IntArray
        private val corners: IntArray
        private val neighbours: IntArray

        init {
            val at = HashMap<Triple<Float, Float, Float>, Int>()
            val local = HashMap<Int, Int>(vertices.size * 2)
            val firsts = ArrayList<Int>()
            for ((i, v) in vertices.withIndex()) {
                point[i] = at.getOrPut(Triple(positions[v * 3], positions[v * 3 + 1], positions[v * 3 + 2])) { firsts.add(v); firsts.size - 1 }
                local[v] = point[i]
            }
            first = firsts.toIntArray()
            corners = parts.flatMap { p -> (p.triStart * 3 until (p.triStart + p.triCount) * 3).map { local.getValue(indices[it]) } }.toIntArray()
            neighbours = IntArray(first.size)
            for (c in corners) neighbours[c] += 2
        }

        private fun place(p: Int, k: Int) = positions[first[p] * 3 + k]

        /** [rounds] times the average of the points around each; those [fixed] stay. */
        private fun spread(values: FloatArray, rounds: Int, fixed: BooleanArray? = null): FloatArray {
            var from = values
            repeat(rounds) {
                val to = FloatArray(from.size)
                for (t in corners.indices step 3) {
                    val a = corners[t]
                    val b = corners[t + 1]
                    val c = corners[t + 2]
                    to[a] += from[b] + from[c]
                    to[b] += from[c] + from[a]
                    to[c] += from[a] + from[b]
                }
                for (p in to.indices) to[p] = if (fixed != null && fixed[p] || neighbours[p] == 0) from[p] else to[p] / neighbours[p]
                from = to
            }
            return from
        }

        private fun normals(): FloatArray {
            val out = FloatArray(first.size * 3)
            for (t in corners.indices step 3) {
                val a = corners[t]
                val b = corners[t + 1]
                val c = corners[t + 2]
                val ux = place(b, 0) - place(a, 0); val uy = place(b, 1) - place(a, 1); val uz = place(b, 2) - place(a, 2)
                val vx = place(c, 0) - place(a, 0); val vy = place(c, 1) - place(a, 1); val vz = place(c, 2) - place(a, 2)
                for (p in intArrayOf(a, b, c)) {
                    out[p * 3] += uy * vz - uz * vy
                    out[p * 3 + 1] += uz * vx - ux * vz
                    out[p * 3 + 2] += ux * vy - uy * vx
                }
            }
            return out
        }

        /** Puts the growth at weight 1 of every vertex into [out]. */
        fun grow(line: List<FloatArray>, out: MutableMap<Int, FloatArray>) {
            val n = first.size
            val away = FloatArray(n * 3) { place(it / 3, it % 3) }
            for (p in 0 until n) awayFrom(line, away, p)
            val normal = normals()
            // the outside of the shell takes the growth, the inside stays on the joint, and what lies between is stretched
            val facing = spread(FloatArray(n) { p ->
                val l = sqrt(normal[p * 3] * normal[p * 3] + normal[p * 3 + 1] * normal[p * 3 + 1] + normal[p * 3 + 2] * normal[p * 3 + 2]).coerceAtLeast(1e-12f)
                (normal[p * 3] * away[p * 3] + normal[p * 3 + 1] * away[p * 3 + 1] + normal[p * 3 + 2] * away[p * 3 + 2]) / l
            }, 2)
            val known = BooleanArray(n) { facing[it] > OUTSIDE || facing[it] < INSIDE }
            val share = spread(spread(FloatArray(n) { if (facing[it] > OUTSIDE) 1f else if (facing[it] < INSIDE) 0f else 0.5f }, ROUNDS, known), 4)
            val along = spread(FloatArray(n) { insertionT[first[it]] }, 6)
            val amount = FloatArray(n) { p ->
                val t = along[p].coerceIn(0f, 1f)
                val belly = sin(PI.toFloat() * (if (t < BELLY) 0.5f * t / BELLY else 0.5f + 0.5f * (t - BELLY) / (1f - BELLY)))
                MOST * belly * share[p] * (1f - TOP * ease((away[p * 3 + 2] - TOP_FROM) / (TOP_FULL - TOP_FROM)))
            }
            val d = Array(3) { k -> spread(FloatArray(n) { amount[it] * away[it * 3 + k] }, 6) }
            for ((i, v) in vertices.withIndex()) out[v] = FloatArray(3) { d[it][point[i]] }
        }

        /** Turns the place of point [p] in [at] into the direction away from the nearest place on [line]. */
        private fun awayFrom(line: List<FloatArray>, at: FloatArray, p: Int) {
            var best = Float.MAX_VALUE
            val found = FloatArray(3)
            val d = FloatArray(3)
            for (s in 0 until line.size - 1) {
                val a = line[s]
                val b = line[s + 1]
                var along = 0f
                var length = 0f
                for (k in 0 until 3) { along += (at[p * 3 + k] - a[k]) * (b[k] - a[k]); length += (b[k] - a[k]) * (b[k] - a[k]) }
                val t = (along / length).coerceIn(0f, 1f)
                var r = 0f
                for (k in 0 until 3) { d[k] = at[p * 3 + k] - a[k] - t * (b[k] - a[k]); r += d[k] * d[k] }
                if (r < best) { best = r; d.copyInto(found) }
            }
            val r = sqrt(best).coerceAtLeast(1e-6f)
            for (k in 0 until 3) at[p * 3 + k] = found[k] / r
        }

        private companion object {
            /** How far a place on the shell faces away from the joint (1) or towards it (-1) to count as its outside or its inside. */
            const val OUTSIDE = 0.25f
            const val INSIDE = -0.3f
        }
    }
}
