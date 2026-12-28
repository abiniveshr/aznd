package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * What is drawn of a body in an [outfit]. A large form pulls the surface apart, so it gets more vertices where that happens: [bust] times over the chest and
 * [trunk] times from the ribs to the thighs every triangle there becomes four. The vertices of the outfit come first and each one after them lies between two others.
 */
internal class SkinMesh(private val skin: SkinAsset, val outfit: SkinOutfit, bust: Int = 0, trunk: Int = 0) {
    val woman: Boolean get() = outfit.woman
    val count: Int
    val triangles: IntArray

    /** Metres to the edge of the fabric; less than 0 on the skin. */
    val edge: FloatArray

    private val one: IntArray
    private val other: IntArray

    /** Those on a hem: two surfaces meet there, so they may not bend. */
    private val straight: BooleanArray

    init {
        val plain = outfit.count
        val own = skin.count
        val a = ArrayList<Int>()
        val b = ArrayList<Int>()
        var t = outfit.triangles
        val chest = BooleanArray(plain) { onChest(source(it)) }
        val middle = BooleanArray(plain) { onTrunk(source(it)) }
        for (round in 0 until max(bust, trunk)) {
            val known = HashMap<Long, Int>()
            fun inside(v: Int): Boolean {
                if (v >= plain) return inside(a[v - plain]) && inside(b[v - plain])
                return round < bust && chest[v] || round < trunk && middle[v]
            }
            fun key(i: Int, k: Int) = (min(i, k).toLong() shl 32) or max(i, k).toLong()
            for (i in 0 until t.size / 3) if (inside(t[i * 3]) && inside(t[i * 3 + 1]) && inside(t[i * 3 + 2])) for (k in 0..2) {
                val p = t[i * 3 + k]
                val q = t[i * 3 + (k + 1) % 3]
                known.getOrPut(key(p, q)) {
                    a += min(p, q)
                    b += max(p, q)
                    plain + a.size - 1
                }
            }
            val out = ArrayList<Int>(t.size * 2)
            fun put(x: Int, y: Int, z: Int) {
                out += x
                out += y
                out += z
            }
            for (i in 0 until t.size / 3) {
                val p = IntArray(3) { t[i * 3 + it] }
                val m = IntArray(3) { known[key(p[it], p[(it + 1) % 3])] ?: -1 }
                when (m.count { it >= 0 }) {
                    0 -> put(p[0], p[1], p[2])
                    1 -> m.indexOfFirst { it >= 0 }.let { k ->
                        put(p[k], m[k], p[(k + 2) % 3])
                        put(m[k], p[(k + 1) % 3], p[(k + 2) % 3])
                    }
                    2 -> m.indexOfFirst { it < 0 }.let { k ->
                        // the corner across from the whole side is cut off
                        val x = p[(k + 2) % 3]
                        val before = m[(k + 1) % 3]
                        val after = m[(k + 2) % 3]
                        put(x, after, before)
                        put(p[k], p[(k + 1) % 3], before)
                        put(p[k], before, after)
                    }
                    else -> {
                        put(p[0], m[0], m[2])
                        put(m[0], p[1], m[1])
                        put(m[2], m[1], p[2])
                        put(m[0], m[1], m[2])
                    }
                }
            }
            t = out.toIntArray()
        }
        one = a.toIntArray()
        other = b.toIntArray()
        triangles = t
        count = plain + one.size
        edge = outfit.edge.copyOf(count).also { fill(it, 1) }
        val hem = BooleanArray(count)
        for (c in outfit.cut) hem[own + c] = true
        for (c in own + outfit.rim until plain) hem[c] = true
        straight = BooleanArray(one.size) { i -> (hem[one[i]] && hem[other[i]]).also { hem[plain + i] = it } }
    }

    private fun source(v: Int): Int = if (v < skin.count) v else outfit.from[v - skin.count]

    private fun onChest(v: Int): Boolean = skin.rest[v * 3 + 1] < 0.03f && skin.rest[v * 3 + 2] in 1.09f..1.43f && abs(skin.rest[v * 3]) < 0.185f && skin.armed[v] < 0.6f

    private fun onTrunk(v: Int): Boolean = skin.rest[v * 3 + 2] in 0.62f..1.24f && skin.kind[v].toInt() != 1 && skin.armed[v] < 0.4f

    fun isCloth(v: Int): Boolean {
        var at = v
        while (at >= outfit.count) at = one[at - outfit.count]
        return at >= skin.count
    }

    /** Gives the vertices that were added the mean of the two they lie between: [out] has [width] numbers a vertex. */
    fun fill(out: FloatArray, width: Int) {
        for (i in one.indices) for (k in 0 until width) out[(outfit.count + i) * width + k] = (out[one[i] * width + k] + out[other[i] * width + k]) / 2f
    }

    /** Takes [positions] and [normals] of the outfit to every vertex; what is added lies on the curve that the two beside it are on. */
    fun bend(positions: FloatArray, normals: FloatArray): Pair<FloatArray, FloatArray> {
        if (one.isEmpty()) return positions to normals
        val p = positions.copyOf(count * 3)
        val n = normals.copyOf(count * 3)
        for (i in one.indices) {
            val a = one[i] * 3
            val b = other[i] * 3
            val o = (outfit.count + i) * 3
            var first = 0f
            var last = 0f
            var long = 0f
            for (k in 0 until 3) {
                val d = p[b + k] - p[a + k]
                first += d * n[a + k]
                last -= d * n[b + k]
                long += d * d
            }
            val bent = if (straight[i]) 0f else 1f / 8f
            val turn = 2f * (first - last) / long.coerceAtLeast(1e-12f)
            var size = 0f
            for (k in 0 until 3) {
                p[o + k] = (p[a + k] + p[b + k]) / 2f - (first * n[a + k] + last * n[b + k]) * bent
                n[o + k] = n[a + k] + n[b + k] - (if (straight[i]) 0f else turn) * (p[b + k] - p[a + k])
                size += n[o + k] * n[o + k]
            }
            size = sqrt(size).coerceAtLeast(1e-9f)
            for (k in 0 until 3) n[o + k] /= size
        }
        return p to n
    }
}
