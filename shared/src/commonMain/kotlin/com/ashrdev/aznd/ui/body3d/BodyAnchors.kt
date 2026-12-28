package com.ashrdev.aznd.ui.body3d

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Muscles grow between their ends, and the ends stay where they are grown on: every end goes with the bone it is on, however thick the belly gets. The tendon of the
 * biceps goes where it does in people, between the muscles of the forearm down to the radius.
 */
internal class BodyAnchors(private val asset: BodyAsset) {
    /** One end of one muscle: its vertices, how much of the way of the bone each takes, and the bone near each. */
    private class End(val vertex: IntArray, val share: FloatArray, val start: IntArray, val bone: IntArray, val weight: FloatArray)

    private val ends: List<End> by lazy { find() }

    /** Lays the ends of the muscles in [points], a changed copy of the resting model, on their bones. */
    fun hold(points: FloatArray) {
        val rest = asset.positions
        for (end in ends) for (i in end.vertex.indices) {
            val v = end.vertex[i] * 3
            for (k in 0..2) {
                var way = 0f
                for (e in end.start[i] until end.start[i + 1]) end.bone[e].let { b -> way += (points[b * 3 + k] - rest[b * 3 + k]) * end.weight[e] }
                val to = rest[v + k] + way
                points[v + k] += (to - points[v + k]) * end.share[i]
            }
        }
        for (side in SIDES) biceps(points, side)
    }

    private fun find(): List<End> {
        val t = asset.extra?.insertionT ?: return emptyList()
        val rest = asset.positions
        val grid = HashMap<Long, IntArray>()
        val filling = HashMap<Long, ArrayList<Int>>()
        for (p in asset.parts) if (p.isBone) for (v in p.vertexStart until p.vertexStart + p.vertexCount) filling.getOrPut(cell(rest, v, 0, 0, 0)) { ArrayList() } += v
        for ((k, l) in filling) grid[k] = l.toIntArray()
        val out = ArrayList<End>()
        for (p in asset.parts) {
            if (p.isBone) continue
            val rule = HELD.firstOrNull { p.name.startsWith(it.first) } ?: continue
            for (far in listOf(false, true)) {
                if (far && !rule.third || !far && !rule.second) continue
                val vs = (p.vertexStart until p.vertexStart + p.vertexCount).filter { (if (far) 1f - t[it] else t[it]) < REACH }
                val vertex = ArrayList<Int>()
                val share = ArrayList<Float>()
                val start = arrayListOf(0)
                val bone = ArrayList<Int>()
                val weight = ArrayList<Float>()
                for (v in vs) {
                    val first = bone.size
                    var sum = 0f
                    for (a in -2..2) for (b in -2..2) for (c in -2..2) grid[cell(rest, v, a, b, c)]?.forEach { u ->
                        var d = 0f
                        for (k in 0..2) (rest[u * 3 + k] - rest[v * 3 + k]).let { d += it * it }
                        if (d < WITHIN * WITHIN) {
                            val w = 1f / (d + 9e-6f).let { it * it }
                            bone += u
                            weight += w
                            sum += w
                        }
                    }
                    if (sum <= 0f) continue
                    for (e in first until weight.size) weight[e] = weight[e] / sum
                    vertex += v
                    share += (1f - (if (far) 1f - t[v] else t[v]) / REACH).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                    start += bone.size
                }
                if (vertex.isNotEmpty()) out += End(vertex.toIntArray(), share.toFloatArray(), start.toIntArray(), bone.toIntArray(), weight.toFloatArray())
            }
        }
        return out
    }

    private fun cell(p: FloatArray, v: Int, a: Int, b: Int, c: Int): Long {
        fun at(k: Int) = kotlin.math.floor(p[v * 3 + k] / CELL).toLong() + 512L
        return ((at(0) + a) shl 40) or ((at(1) + b) shl 20) or (at(2) + c)
    }

    /** Leads the tendon of the biceps of [side] into the forearm to the knob on the radius below its head. */
    private fun biceps(points: FloatArray, side: String) {
        val t = asset.extra?.insertionT ?: return
        val own = asset.parts.firstOrNull { it.name == "biceps_brachii$side" } ?: return
        val radius = asset.parts.firstOrNull { it.name == "radius$side" } ?: return
        val on = (radius.vertexStart until radius.vertexStart + radius.vertexCount)
        val high = on.maxOf { points[it * 3 + 2] }
        val low = on.minOf { points[it * 3 + 2] }
        // the knob is a sixth of the way down, on the side towards the body
        val knob = on.filter { ((high - points[it * 3 + 2]) / (high - low)) in 0.13f..0.18f }
        val end = (own.vertexStart until own.vertexStart + own.vertexCount).filter { t[it] > 0.97f }
        if (knob.isEmpty() || end.isEmpty()) return
        fun middle(of: List<Int>) = FloatArray(3) { k -> of.sumOf { points[it * 3 + k].toDouble() }.toFloat() / of.size }
        val to = middle(knob)
        val from = middle(end)
        val inward = if (to[0] > 0f) -1f else 1f
        to[0] += inward * 0.006f
        to[1] -= 0.004f
        val way = FloatArray(3) { to[it] - from[it] }
        val long = sqrt(way[0] * way[0] + way[1] * way[1] + way[2] * way[2])
        if (long < 0.004f || long > 0.09f) return
        for (v in own.vertexStart until own.vertexStart + own.vertexCount) {
            val f = max(0f, (t[v] - DIVES) / (1f - DIVES)).coerceAtMost(1f).let { it * it * (3f - 2f * it) }
            if (f > 0f) for (k in 0..2) points[v * 3 + k] += way[k] * f
        }
    }

    private companion object {
        val SIDES = listOf("_left", "_right")

        /** The muscles whose ends are held, and which: the first, where it begins, and the second, where it pulls. */
        val HELD = listOf(
            Triple("biceps_brachii", true, false), Triple("brachialis", true, true), Triple("brachioradialis", true, true), Triple("coracobrachialis", true, true),
            Triple("teres_major", true, false), Triple("trapezius", false, true), Triple("pectoralis_major", false, true), Triple("latissimus_dorsi", false, true),
            Triple("rhomboids", true, true), Triple("rotator_cuff", true, true), Triple("levator_scapulae", true, true), Triple("triceps_brachii", true, true),
            Triple("deltoid", true, false), Triple("hamstrings", true, true), Triple("gastrocnemius", true, false), Triple("adductors", true, true),
            Triple("gluteus", true, true), Triple("quadriceps", true, false), Triple("sternocleidomastoid", true, true), Triple("pronator_teres", true, true)
        )

        /** The share of the length of a muscle over which its end goes over into the belly. */
        const val REACH = 0.13f

        /** How far a bone may be from an end that is on it, metres. */
        const val WITHIN = 0.022f
        const val CELL = 0.012f

        /** From where on the tendon of the biceps leaves the surface. */
        const val DIVES = 0.84f
    }
}
