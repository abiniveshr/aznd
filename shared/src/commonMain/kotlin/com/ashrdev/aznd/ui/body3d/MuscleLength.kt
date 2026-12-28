package com.ashrdev.aznd.ui.body3d

import kotlin.math.max
import kotlin.math.sqrt

/**
 * How far along its fibres every vertex of a muscle lies, 0 where it starts and 1 where it ends. The file has that, but for some broad muscles of the trunk it takes a
 * border for the far end. For those it is worked out from where they are attached in life: between the two ends it runs as evenly as heat does through a sheet.
 */
internal object MuscleLength {
    fun of(asset: BodyAsset): FloatArray? {
        val out = asset.extra?.insertionT?.copyOf() ?: return null
        val p = asset.positions
        val tied = HashMap<String, Tied>()
        for (part in asset.parts) {
            if (part.isBone) continue
            val side = if (part.name.endsWith("_left")) "left" else if (part.name.endsWith("_right")) "right" else continue
            val name = part.name.removeSuffix("_$side")
            if (name !in BROAD) continue
            val m = if (side == "left") 1f else -1f
            val arm = asset.bones.firstOrNull { it.name == "upper_arm_${side.first()}" }?.head ?: continue
            fun x(v: Int) = p[v * 3] * m
            fun z(v: Int) = p[v * 3 + 2]
            val own = part.vertexStart until part.vertexStart + part.vertexCount
            /** The share [of] of them that is nearest to a place on the arm bone, metres from its head. */
            fun nearest(a: Float, b: Float, c: Float, of: Float): Set<Int> = own.sortedBy { v ->
                (x(v) - arm[0] * m - a).let { it * it } + (p[v * 3 + 1] - arm[1] - b).let { it * it } + (z(v) - arm[2] - c).let { it * it }
            }.take(max(4, (part.vertexCount * of).toInt())).toSet()
            val bone = HashMap<String, FloatArray>()
            fun by(of: String, v: Int): Float {
                val q = bone.getOrPut(of) {
                    val b = asset.parts.firstOrNull { it.name == "${of}_$side" } ?: return@getOrPut FloatArray(0)
                    val step = max(1, b.vertexCount / 1500)
                    FloatArray(b.vertexCount / step * 3) { p[(b.vertexStart + it / 3 * step) * 3 + it % 3] }
                }
                var least = Float.MAX_VALUE
                for (i in q.indices step 3) {
                    val a = q[i] - p[v * 3]
                    val b = q[i + 1] - p[v * 3 + 1]
                    val c = q[i + 2] - p[v * 3 + 2]
                    least = kotlin.math.min(least, a * a + b * b + c * c)
                }
                return sqrt(least)
            }
            val far = own.maxOf { x(it) }
            val (start, end) = when (name) {
                "latissimus_dorsi" -> own.filter { x(it) < 0.022f || z(it) < 1.02f }.toSet() to nearest(0.004f, -0.012f, -0.055f, 0.05f)
                // one tendon for all three parts of the chest: only what reaches the arm bone is on it, the rest hangs on its neighbours
                "pectoralis_major_mid" -> own.filter { x(it) < 0.032f }.toSet() to nearest(0.012f, -0.018f, -0.060f, 0.05f)
                "pectoralis_major_lower" -> own.sortedBy { z(it) }.take(part.vertexCount / 8).toSet() to emptySet()
                "pectoralis_major_upper" -> own.filter { x(it) < 0.105f && by("clavicle", it) < 0.012f }.toSet() to nearest(0.012f, -0.018f, -0.075f, 0.06f)
                "trapezius_middle" -> own.filter { x(it) < 0.016f }.toSet() to own.filter { x(it) > far - 0.022f || x(it) > 0.085f && by("scapula", it) < 0.006f }.toSet()
                "trapezius_lower" -> own.filter { x(it) < 0.012f }.toSet() to own.filter { x(it) > 0.050f && by("scapula", it) < 0.007f }.toSet()
                "trapezius_upper" -> own.filter { x(it) < 0.012f || z(it) > 1.50f }.toSet() to own.filter { x(it) > far - 0.030f }.toSet()
                else -> continue
            }
            if (start.size < 3) continue
            val all = tied.getOrPut(if (name.startsWith("pectoralis")) "pectoralis $side" else part.name) { Tied() }
            all.parts += part
            all.start += start - end
            all.end += end
        }
        for (t in tied.values) heat(asset, t.parts, t.start, t.end, out)
        return out
    }

    /** What is worked out as one piece. */
    private class Tied {
        val parts = ArrayList<BodyPart>()
        val start = HashSet<Int>()
        val end = HashSet<Int>()
    }

    private fun heat(asset: BodyAsset, parts: List<BodyPart>, start: Set<Int>, end: Set<Int>, out: FloatArray) {
        val p = asset.positions
        val all = parts.flatMap { it.vertexStart until it.vertexStart + it.vertexCount }.toIntArray()
        val local = HashMap<Int, Int>(all.size * 2)
        for ((i, v) in all.withIndex()) local[v] = i
        val at = HashMap<Triple<Int, Int, Int>, Int>()
        val place = IntArray(all.size) { i ->
            val v = all[i] * 3
            at.getOrPut(Triple((p[v] * 1e5f).toInt(), (p[v + 1] * 1e5f).toInt(), (p[v + 2] * 1e5f).toInt())) { at.size }
        }
        val n = at.size
        val near = Array(n) { HashSet<Int>() }
        for (part in parts) for (t in part.triStart until part.triStart + part.triCount) for (k in 0..2) {
            val a = place[local.getValue(asset.indices[t * 3 + k])]
            val b = place[local.getValue(asset.indices[t * 3 + (k + 1) % 3])]
            if (a != b) {
                near[a] += b
                near[b] += a
            }
        }
        // the parts of one muscle go over into each other
        if (parts.size > 1) for (one in parts) for (v in one.vertexStart until one.vertexStart + one.vertexCount) {
            var best = -1
            var least = SEAM * SEAM
            for (other in parts) if (other !== one) for (u in other.vertexStart until other.vertexStart + other.vertexCount) {
                val a = p[u * 3] - p[v * 3]
                val b = p[u * 3 + 1] - p[v * 3 + 1]
                val c = p[u * 3 + 2] - p[v * 3 + 2]
                val d = a * a + b * b + c * c
                if (d < least) {
                    least = d
                    best = u
                }
            }
            if (best < 0) continue
            val i = place[local.getValue(v)]
            val j = place[local.getValue(best)]
            if (i == j) continue
            near[i] += j
            near[j] += i
        }
        val x = FloatArray(n) { 0.5f }
        val fixed = BooleanArray(n)
        for (i in all.indices) {
            val v = all[i]
            if (v in start) { x[place[i]] = 0f; fixed[place[i]] = true }
            if (v in end) { x[place[i]] = 1f; fixed[place[i]] = true }
        }
        val next = Array(n) { near[it].toIntArray() }
        fun pull(a: FloatArray, to: FloatArray) {
            for (i in 0 until n) if (fixed[i]) to[i] = 0f else {
                var sum = next[i].size * a[i]
                for (j in next[i]) sum -= a[j]
                to[i] = sum
            }
        }
        val r = FloatArray(n)
        pull(x, r)
        for (i in 0 until n) r[i] = -r[i]
        val d = r.copyOf()
        val ad = FloatArray(n)
        var size = r.sumOf { (it * it).toDouble() }
        for (step in 0 until 400) {
            if (size < 1e-7) break
            pull(d, ad)
            val a = (size / d.indices.sumOf { (d[it] * ad[it]).toDouble() }.coerceAtLeast(1e-12)).toFloat()
            var left = 0.0
            for (i in 0 until n) {
                x[i] += a * d[i]
                r[i] -= a * ad[i]
                left += (r[i] * r[i]).toDouble()
            }
            val b = (left / size).toFloat()
            size = left
            for (i in 0 until n) d[i] = r[i] + b * d[i]
        }
        // a loose piece that does not reach from one end to the other keeps what the file says
        val whole = BooleanArray(n)
        val seen = BooleanArray(n)
        for (i in 0 until n) if (!seen[i]) {
            val piece = ArrayList<Int>().apply { add(i) }
            seen[i] = true
            var k = 0
            while (k < piece.size) for (j in next[piece[k++]]) if (!seen[j]) {
                seen[j] = true
                piece += j
            }
            if (piece.any { fixed[it] && x[it] < 0.5f } && piece.any { fixed[it] && x[it] > 0.5f }) for (j in piece) whole[j] = true
        }
        for (i in all.indices) if (whole[place[i]]) out[all[i]] = x[place[i]].coerceIn(0f, 1f)
    }

    /** Metres between two parts that still are one muscle. */
    private const val SEAM = 0.009f

    private val BROAD = setOf(
        "latissimus_dorsi", "pectoralis_major_upper", "pectoralis_major_mid", "pectoralis_major_lower", "trapezius_upper", "trapezius_middle", "trapezius_lower"
    )
}
