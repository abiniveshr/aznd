package com.ashrdev.aznd.ui.body3d

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The lines lean skin shows and the net of the skin is too coarse for: the furrows between two muscles or two heads of one, and the edges where a belly goes over into
 * its tendon. Every vertex knows how far it is from the nearest of each, with a sign for the side, so that the materials can draw them sharp at any size. How deep
 * they are follows the fat over them.
 */
internal class SkinLines(private val asset: SkinAsset, private val body: BodyAsset, private val hitOn: IntArray, private val hitAt: FloatArray) {
    private val n = asset.count

    /** The piece of muscle under every vertex, -1 over bone. */
    val over: IntArray
    private val name = arrayOfNulls<String>(body.vertexCount)

    /** Metres to the nearest furrow and how clear that one can be. */
    private val off = FloatArray(n) { FAR }
    val clear = FloatArray(n)

    init {
        val head = headsOf(body)
        for (part in body.parts) if (!part.isBone) name.fill(part.name.substringBeforeLast('_'), part.vertexStart, part.vertexStart + part.vertexCount)
        val first = IntArray(n) { v ->
            val a = hitOn[v * 3]
            if (a < 0 || name[a] == null || asset.eye[v] || asset.solid[v] > 0.5f) -1 else head[a]
        }
        val of = HashMap<Int, String>()
        for (v in 0 until n) if (first[v] >= 0) of[first[v]] = checkNotNull(name[hitOn[v * 3]])
        val links = asset.fine.links
        // the net is coarser than the borders are straight, so every piece runs out into its neighbours until they are even
        var what = IntArray(n * MOST) { if (it % MOST == 0) first[it / MOST] else NONE }
        var share = FloatArray(n * MOST) { if (it % MOST == 0) 1f else 0f }
        repeat(ROUNDS) {
            val oldWhat = what
            val oldShare = share
            val newWhat = IntArray(n * MOST) { NONE }
            val newShare = FloatArray(n * MOST)
            BodyWork.ranges(n) { a, b ->
                val names = IntArray(48)
                val sums = FloatArray(48)
                for (v in a until b) {
                    var m = 0
                    fun add(u: Int, w: Float) {
                        for (k in u * MOST until (u + 1) * MOST) {
                            if (oldWhat[k] == NONE) break
                            var i = 0
                            while (i < m && names[i] != oldWhat[k]) i++
                            if (i == names.size) continue
                            if (i == m) {
                                names[m] = oldWhat[k]
                                sums[m++] = 0f
                            }
                            sums[i] += w * oldShare[k]
                        }
                    }
                    val from = links.start[v]
                    val until = links.start[v + 1]
                    add(v, if (until > from) 0.4f else 1f)
                    for (e in from until until) add(links.next[e], 0.6f / (until - from))
                    for (k in 0 until MOST) {
                        var best = -1
                        for (i in 0 until m) if (sums[i] > 0f && (best < 0 || sums[i] > sums[best])) best = i
                        if (best < 0) break
                        newWhat[v * MOST + k] = names[best]
                        newShare[v * MOST + k] = sums[best]
                        sums[best] = 0f
                    }
                }
            }
            what = newWhat
            share = newShare
        }
        over = IntArray(n) { what[it * MOST] }
        fun of(v: Int, piece: Int): Float {
            for (k in v * MOST until (v + 1) * MOST) if (what[k] == piece) return share[k]
            return 0f
        }
        val side = sides(what, share, of)
        for (v in 0 until n) {
            val x = what[v * MOST]
            val y = what[v * MOST + 1]
            if (x < 0 || y < 0) continue
            val here = share[v * MOST] - share[v * MOST + 1]
            var change = 0f
            var way = 0f
            for (e in links.start[v] until links.start[v + 1]) {
                val u = links.next[e]
                val d = of(u, x) - of(u, y) - here
                change += d * d
                for (k in 0 until 3) way += (asset.rest[u * 3 + k] - asset.rest[v * 3 + k]).let { it * it }
            }
            if (change <= 0f || way <= 0f) continue
            val far = (here / sqrt(2f * change / way)).coerceAtMost(FAR)
            // which side of the border is the positive one: that of the piece, or for two of the same kind the later one
            off[v] = if (side.getValue(x) != side.getValue(y)) far * side.getValue(x) else if (x < y) -far else far
            clear[v] = clearness(of.getValue(x), of.getValue(y)) * ease((share[v * MOST] + share[v * MOST + 1] - 0.55f) / 0.35f)
        }
    }

    /**
     * A sign for every piece so that as many neighbours as can be have different ones. Then the distance to a border goes on across the middle of a belly to that
     * of the next border without passing zero, where nothing is.
     */
    private fun sides(what: IntArray, share: FloatArray, of: Map<Int, String>): Map<Int, Int> {
        val beside = HashMap<Int, HashMap<Int, Float>>()
        for (v in 0 until n) {
            val x = what[v * MOST]
            val y = what[v * MOST + 1]
            if (x < 0 || y < 0) continue
            val w = share[v * MOST + 1] * clearness(of.getValue(x), of.getValue(y))
            for ((a, b) in listOf(x to y, y to x)) beside.getOrPut(a) { HashMap() }.let { it[b] = (it[b] ?: 0f) + w }
        }
        val side = HashMap<Int, Int>()
        for (p in of.keys) side[p] = 0
        fun best(p: Int): Int = if ((beside[p] ?: emptyMap<Int, Float>()).entries.sumOf { (o, w) -> (w * side.getValue(o)).toDouble() } > 0.0) -1 else 1
        for (p in of.keys.sortedByDescending { beside[it]?.values?.sum() ?: 0f }) side[p] = best(p)
        repeat(8) { for (p in of.keys.sorted()) side[p] = best(p) }
        return side
    }

    /** How clear the edge of its tendon is on every vertex. */
    private val edges = FloatArray(n) { v ->
        val a = hitOn[v * 3]
        val muscle = if (a < 0) null else name[a]
        if (muscle == null) 0f else TENDONS.firstOrNull { muscle.startsWith(it.first) }?.second ?: 0.5f
    }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /**
     * Four numbers a vertex of [mesh]: metres to the furrow and to the edge of the belly (positive on the tendon), each followed by how deep it is, 0 to 1. [layer] is the
     * fat in metres, [at] where the vertices are and [tendon] what every vertex of the model has of a tendon in this shape.
     */
    fun of(mesh: SkinMesh, at: FloatArray, layer: FloatArray, tendon: FloatArray?): FloatArray {
        val out = FloatArray(mesh.count * 4)
        val soft = if (mesh.woman) WOMAN else 1f
        val sinew = FloatArray(n) { v ->
            if (tendon == null || hitOn[v * 3] < 0) 0f
            else {
                val g = hitAt[v * 2]
                val h = hitAt[v * 2 + 1]
                tendon[hitOn[v * 3]] * (1f - g - h) + tendon[hitOn[v * 3 + 1]] * g + tendon[hitOn[v * 3 + 2]] * h
            }
        }
        val links = asset.fine.links
        val cord = links.even(sinew, 1, 14, 0.6f)
        // the borders were measured on the resting body
        fun long(p: FloatArray, a: Int, b: Int): Float = (0 until 3).sumOf { ((p[a * 3 + it] - p[b * 3 + it]) * (p[a * 3 + it] - p[b * 3 + it])).toDouble() }.toFloat()
        val grown = links.even(
            FloatArray(n) { v ->
                var now = 0f
                var then = 0f
                for (e in links.start[v] until links.start[v + 1]) {
                    now += long(at, links.next[e], v)
                    then += long(asset.rest, links.next[e], v)
                }
                if (then <= 0f) 1f else sqrt(now / then).coerceIn(0.5f, 4f)
            }, 1, 4, 0.6f
        )
        for (v in 0 until n) {
            out[v * 4] = off[v] * grown[v]
            out[v * 4 + 2] = FAR
            if (over[v] < 0) continue
            val seen = soft * exp(-(max(0f, layer[v] - DERMIS) / THIN).pow(1.3f))
            // on a tendon two heads are one sheet
            out[v * 4 + 1] = clear[v] * seen * (1f - ease((cord[v] - 0.25f) / 0.4f))
            // how fast the belly goes over into the tendon here
            var change = 0f
            var way = 0f
            for (e in links.start[v] until links.start[v + 1]) {
                val u = links.next[e]
                if (over[u] != over[v]) continue
                change += (cord[u] - cord[v]) * (cord[u] - cord[v])
                for (k in 0 until 3) way += (asset.rest[u * 3 + k] - asset.rest[v * 3 + k]).let { it * it }
            }
            if (way <= 0f) continue
            val steep = sqrt(2f * change / way)
            if (steep < 3f) continue
            out[v * 4 + 2] = ((cord[v] - 0.5f) / steep).coerceIn(-FAR, FAR) * grown[v]
            out[v * 4 + 3] = seen * edges[v] * ease((steep - 3f) / 9f)
        }
        // the lines run even from vertex to vertex
        for (k in intArrayOf(1, 3)) {
            val much = links.even(FloatArray(n) { out[it * 4 + k] }, 1, 2, 0.5f)
            for (v in 0 until n) out[v * 4 + k] = much[v]
        }
        val outfit = mesh.outfit
        for (c in outfit.from.indices) {
            out[(n + c) * 4] = FAR
            out[(n + c) * 4 + 2] = FAR
        }
        mesh.fill(out, 4)
        return out
    }

    private companion object {
        /** Beyond this no line is drawn, metres. */
        const val FAR = 0.03f

        /** How many pieces a vertex can be part of, and how often they are evened. */
        const val MOST = 4
        const val ROUNDS = 18
        const val NONE = -2

        /** The skin itself, which is drawn into every furrow, and the fat over it under which a line has lost most of its depth, metres. */
        const val DERMIS = 0.0012f
        const val THIN = 0.0032f

        /** What a woman's lines have of a man's with the same fat over them. */
        const val WOMAN = 0.7f

        /** What of the edge between belly and tendon shows. The front of the belly has its own form, see [SkinTension]. */
        val TENDONS = listOf(
            "triceps" to 0.15f, "gastrocnemius" to 0.6f, "quadriceps" to 0.4f, "latissimus" to 0f, "trapezius" to 0f, "abdominal_obliques" to 0f, "rectus_abdominis" to 0f,
            "pectoralis" to 0f, "deltoid" to 0f
        )

        val HEADS = listOf("triceps", "quadriceps", "hamstrings", "gastrocnemius", "biceps_brachii")

        /** How clear the furrow between two muscles is where nothing lies over it. Heads that one sheath holds together hardly show one. */
        fun clearness(a: String, b: String): Float {
            fun both(x: String, y: String) = a.startsWith(x) && b.startsWith(y) || a.startsWith(y) && b.startsWith(x)
            fun any(x: String) = a.startsWith(x) || b.startsWith(x)
            return when {
                // the pieces a muscle is made of in the model are nothing anyone can see, but for true heads
                a == b && HEADS.none { a.startsWith(it) } -> 0f
                both("biceps_brachii", "biceps_brachii") -> 0.12f
                both("triceps", "triceps") -> 0f
                // the deltoid hangs over these and its lower border is one of the form itself
                both("deltoid", "triceps") || both("deltoid", "biceps") || both("deltoid", "brachialis") || both("deltoid", "coracobrachialis") -> 0f
                any("triceps") -> 0.3f
                both("biceps_brachii", "brachialis") -> 0.75f
                any("biceps_brachii") -> 0.8f
                both("deltoid", "deltoid") -> 0.5f
                any("deltoid") -> 0.7f
                both("pectoralis_major", "pectoralis_major") -> 0.05f
                any("pectoralis") -> 0f
                both("quadriceps", "quadriceps") -> 1f
                any("quadriceps") -> 0.8f
                any("sartorius") -> 0.6f
                both("hamstrings", "hamstrings") -> 0.7f
                both("gastrocnemius", "gastrocnemius") -> 0.7f
                any("gastrocnemius") -> 0.9f
                any("serratus_anterior") -> 1f
                both("trapezius", "trapezius") -> 0f
                any("trapezius") -> 0.2f
                any("latissimus") -> 0.22f
                any("teres") || any("rotator_cuff") -> 0.3f
                both("rectus_abdominis", "rectus_abdominis") -> 0f
                any("rectus_abdominis") -> 0f
                any("gluteus") -> 0.7f
                any("erector") -> 0.3f
                any("sternocleidomastoid") -> 0.8f
                any("neck") || any("scalenes") || any("splenius") || any("jaw") -> 0.2f
                any("wrist_") || any("finger_") || any("forearm_") || any("brachioradialis") || any("pronator") -> 0.4f
                else -> 0.4f
            }
        }
    }
}
