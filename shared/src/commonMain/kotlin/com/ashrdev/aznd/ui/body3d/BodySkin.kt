package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.platform.AppAssets
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Which vertices are next to each other. */
internal class SkinLinks(count: Int, quads: IntArray) {
    val start = IntArray(count + 1)
    val next: IntArray

    init {
        val pairs = LongArray(quads.size * 2)
        for (q in 0 until quads.size / 4) for (k in 0 until 4) {
            val a = quads[q * 4 + k].toLong()
            val b = quads[q * 4 + (k + 1) % 4].toLong()
            pairs[(q * 4 + k) * 2] = (a shl 32) or b
            pairs[(q * 4 + k) * 2 + 1] = (b shl 32) or a
        }
        pairs.sort()
        val found = IntArray(pairs.size)
        var n = 0
        for (i in pairs.indices) {
            if (i > 0 && pairs[i] == pairs[i - 1]) continue
            found[n++] = (pairs[i] and 0xFFFFFFFFL).toInt()
            start[(pairs[i] ushr 32).toInt() + 1]++
        }
        for (v in 0 until count) start[v + 1] += start[v]
        next = found.copyOf(n)
    }

    /** Every vertex goes [share] of the way to the middle of its neighbours, [times] over. [width] is 1 for numbers and 3 for points. */
    fun even(values: FloatArray, width: Int, times: Int, share: Float): FloatArray {
        var from = values
        var to = FloatArray(values.size)
        repeat(times) { round ->
            val old = from
            val new = to
            BodyWork.ranges(values.size / width) { a, b -> if (width == 1) numbers(old, new, a, b, share) else points(old, new, a, b, share) }
            from = new
            to = if (round == 0 && times > 1) FloatArray(values.size) else old
        }
        return from
    }

    private fun numbers(old: FloatArray, new: FloatArray, a: Int, b: Int, share: Float) {
        for (v in a until b) {
            val end = start[v + 1]
            var sum = 0f
            for (e in start[v] until end) sum += old[next[e]]
            val n = end - start[v]
            new[v] = if (n == 0) old[v] else old[v] * (1f - share) + sum / n * share
        }
    }

    private fun points(old: FloatArray, new: FloatArray, a: Int, b: Int, share: Float) {
        for (v in a until b) {
            val end = start[v + 1]
            val at = v * 3
            var x = 0f
            var y = 0f
            var z = 0f
            for (e in start[v] until end) {
                val o = next[e] * 3
                x += old[o]
                y += old[o + 1]
                z += old[o + 2]
            }
            val n = end - start[v]
            val f = if (n == 0) 0f else share / n
            val keep = if (n == 0) 1f else 1f - share
            new[at] = old[at] * keep + x * f
            new[at + 1] = old[at + 1] * keep + y * f
            new[at + 2] = old[at + 2] * keep + z * f
        }
    }
}

/** One Catmull-Clark step: the corners of the cage first, then one vertex an edge, sorted by its corners, then one a face. */
internal class SkinSubdivision(private val corners: Int, private val quads: IntArray) {
    private val edges: LongArray
    private val edgeOf: IntArray
    private val faces = quads.size / 4
    private val uses: IntArray
    private val ends: IntArray
    private val valence = IntArray(corners)
    private val open = IntArray(corners)
    val count: Int
    val quadsOut: IntArray

    init {
        val all = LongArray(quads.size) { i ->
            val a = quads[i]
            val b = quads[i / 4 * 4 + (i + 1) % 4]
            (min(a, b).toLong() shl 32) or max(a, b).toLong()
        }
        val sorted = all.copyOf().also { it.sort() }
        var n = 0
        for (i in sorted.indices) if (i == 0 || sorted[i] != sorted[i - 1]) sorted[n++] = sorted[i]
        edges = sorted.copyOf(n)
        edgeOf = IntArray(all.size) { i -> find(all[i]) }
        uses = IntArray(n)
        for (e in edgeOf) uses[e]++
        ends = IntArray(n * 2) { i -> if (i % 2 == 0) (edges[i / 2] ushr 32).toInt() else (edges[i / 2] and 0xFFFFFFFFL).toInt() }
        for (v in quads) valence[v]++
        for (e in 0 until n) if (uses[e] == 1) {
            open[ends[e * 2]]++
            open[ends[e * 2 + 1]]++
        }
        count = corners + n + faces
        val out = IntArray(quads.size * 4)
        for (f in 0 until faces) for (k in 0 until 4) {
            val at = (f * 4 + k) * 4
            out[at] = quads[f * 4 + k]
            out[at + 1] = corners + edgeOf[f * 4 + k]
            out[at + 2] = corners + n + f
            out[at + 3] = corners + edgeOf[f * 4 + (k + 3) % 4]
        }
        quadsOut = out
    }

    private fun find(key: Long): Int {
        var low = 0
        var high = edges.size - 1
        while (low < high) {
            val mid = (low + high) ushr 1
            if (edges[mid] < key) low = mid + 1 else high = mid
        }
        return low
    }

    /** For every vertex what one of the corners it comes from has, 0 only where all have that. */
    fun nearest(x: ByteArray): ByteArray {
        val n = edges.size
        return ByteArray(count) { v ->
            if (v < corners) x[v]
            else if (v < corners + n) (v - corners).let { e -> x[ends[e * 2]].takeIf { it.toInt() != 0 } ?: x[ends[e * 2 + 1]] }
            else (v - corners - n).let { f -> (0 until 4).map { x[quads[f * 4 + it]] }.firstOrNull { it.toInt() != 0 } ?: 0 }
        }
    }

    fun apply(x: FloatArray): FloatArray {
        val n = edges.size
        val out = FloatArray(count * 3)
        val face = (corners + n) * 3
        for (f in 0 until faces) for (k in 0 until 3) {
            out[face + f * 3 + k] = (x[quads[f * 4] * 3 + k] + x[quads[f * 4 + 1] * 3 + k] + x[quads[f * 4 + 2] * 3 + k] + x[quads[f * 4 + 3] * 3 + k]) / 4f
        }
        val beside = FloatArray(n * 3)
        val around = FloatArray(corners * 3)
        for (i in quads.indices) for (k in 0 until 3) {
            val m = out[face + i / 4 * 3 + k]
            beside[edgeOf[i] * 3 + k] += m
            around[quads[i] * 3 + k] += m
        }
        val middle = FloatArray(corners * 3)
        val rim = FloatArray(corners * 3)
        val lines = IntArray(corners)
        for (e in 0 until n) {
            val a = ends[e * 2]
            val b = ends[e * 2 + 1]
            lines[a]++
            lines[b]++
            for (k in 0 until 3) {
                val pa = x[a * 3 + k]
                val pb = x[b * 3 + k]
                val m = (pa + pb) / 2f
                out[(corners + e) * 3 + k] = if (uses[e] == 2) (2f * m + beside[e * 3 + k]) / 4f else m
                middle[a * 3 + k] += m
                middle[b * 3 + k] += m
                if (uses[e] == 1) {
                    rim[a * 3 + k] += pb
                    rim[b * 3 + k] += pa
                }
            }
        }
        for (v in 0 until corners) for (k in 0 until 3) {
            val d = valence[v].coerceAtLeast(1)
            val p = x[v * 3 + k]
            out[v * 3 + k] = when (open[v]) {
                0 -> (around[v * 3 + k] / d + 2f * middle[v * 3 + k] / lines[v].coerceAtLeast(1) + (d - 3) * p) / d
                2 -> p * 0.75f + rim[v * 3 + k] * 0.125f
                else -> p
            }
        }
        return out
    }
}

/** The skin with the vertices of the cage alone, or all of them; the first are the same in both. [detail] is how many times finer than the cage it is. */
internal class SkinLevel(val count: Int, val quads: IntArray, val detail: Int) {
    val links = SkinLinks(count, quads)
}

/** The bundled outer surface of the body: a closed form that lies tight on the resting model, with the place of fat of every vertex. */
internal class SkinAsset(
    val cage: FloatArray,
    val cageQuads: IntArray,
    val subdivision: SkinSubdivision,
    /** Six a vertex: which [FatSite] and its share in 255. */
    val site: ByteArray,
    val share: ByteArray,
    /** How much of the usual thickness there is where the skin is held to what is under it. */
    val held: FloatArray,
    /** 1 lies on the arm, 2 does not, 0 may be either. */
    val kind: ByteArray,
    /** How much of a vertex goes by the arm, the rest by the trunk. */
    val armed: FloatArray,
    /** How much of it goes along with its [limb] as one piece: 1 the head, 2 and 3 the hands, 4 and 5 the feet, left first. */
    val solid: FloatArray,
    val limb: ByteArray,
    val eye: BooleanArray,
    /** Metres to the edge of the shorts and of the bra, more than 0 inside. */
    val shorts: FloatArray,
    val bra: FloatArray,
    /** What makes the head of a woman, for every corner of the cage. */
    val womanCage: FloatArray,
    val sculpt: SculptAsset
) {
    val cageCount = cage.size / 3
    val count = subdivision.count
    val quads = subdivision.quadsOut
    val rest = subdivision.apply(cage)
    val woman = subdivision.apply(womanCage)
    val coarse = SkinLevel(cageCount, cageQuads, 1)
    val fine = SkinLevel(count, quads, 2)

    private val outfits = arrayOfNulls<SkinOutfit>(4)

    /** The clothes of a [woman] or a man; [low] is the waistband that sits under a large belly. */
    fun outfit(woman: Boolean, low: Boolean = false): SkinOutfit =
        ((if (woman) 1 else 0) + if (low) 2 else 0).let { i -> outfits[i] ?: SkinOutfit(this, woman, low).also { outfits[i] = it } }

    private val meshes = HashMap<Triple<SkinOutfit, Int, Int>, SkinMesh>()

    /** What is drawn of a body in an [outfit], see [SkinMesh]. */
    fun mesh(outfit: SkinOutfit, bust: Int, trunk: Int): SkinMesh = meshes.getOrPut(Triple(outfit, bust, trunk)) { SkinMesh(this, outfit, bust, trunk) }

    companion object {
        const val PLACES = 6
        private var cached: SkinAsset? = null

        /** Reads a file; call it off the main thread. */
        fun load(): SkinAsset = cached ?: parse(AppAssets.readBytes("body/body_skin.bin")).also { cached = it }

        fun parse(bytes: ByteArray): SkinAsset {
            val r = LeReader(bytes)
            require(r.string(4) == "AZSK" && r.u16() == 4) { "not a skin file" }
            val places = r.u16()
            require(places == FatSite.entries.size) { "other places than the app knows" }
            val corners = r.i32()
            val faces = r.i32()
            val first = r.i32()
            fun next(size: Int) = bytes.copyOfRange(r.pos, r.pos + size).also { r.pos += size }
            fun shares() = next(corners).let { b -> FloatArray(corners) { (b[it].toInt() and 0xFF) / 255f } }
            val base = r.floats(first * 3)
            val quads = IntArray(faces * 4) { r.u16() }
            val level = SkinSubdivision(corners, quads)
            val n = level.count
            val site = next(corners * PLACES)
            val share = next(corners * PLACES)
            val held = shares()
            val kind = next(corners)
            val armed = shares()
            val solid = shares()
            val limb = next(corners)
            val eye = next(corners)
            val shorts = FloatArray(corners) { r.i16() / 10000f }
            val bra = FloatArray(corners) { r.i16() / 10000f }
            val woman = FloatArray(first * 3) { r.i16() / 100000f }
            val bone = next(corners * 4)
            val pull = next(corners * 4)
            // how loose and how stiff the flesh is and what can touch: for moving it, nothing here needs it yet
            r.pos += corners * 3
            val sculpt = SculptAsset.read(r, bytes, base, woman, bone, pull)
            val numbers = List(2) { i -> level.apply(FloatArray(corners * 3) { v -> (if (i == 0) listOf(held, armed, solid) else listOf(shorts, bra, bra))[v % 3][v / 3] }) }
            fun number(i: Int, k: Int) = FloatArray(n) { numbers[i][it * 3 + k] }
            val (sites, much) = places(level, site, share, places)
            return SkinAsset(
                sculpt.refine(base, corners), quads, level, sites, much, number(0, 0), level.nearest(kind), number(0, 1), number(0, 2).also { for (i in it.indices) if (it[i] > 0.995f) it[i] = 1f }, level.nearest(limb),
                level.nearest(eye).let { b -> BooleanArray(n) { b[it].toInt() != 0 } }, number(1, 0), number(1, 1), sculpt.refine(woman, corners), sculpt
            )
        }

        /** The places of the fat at every vertex, from those of the corners. */
        private fun places(level: SkinSubdivision, site: ByteArray, share: ByteArray, count: Int): Pair<ByteArray, ByteArray> {
            val corners = site.size / PLACES
            val n = level.count
            val all = FloatArray(n * count)
            for (first in 0 until count step 3) {
                val x = FloatArray(corners * 3)
                for (i in site.indices) (site[i] - first).let { if (it in 0..2) x[i / PLACES * 3 + it] += (share[i].toInt() and 0xFF) / 255f }
                val y = level.apply(x)
                for (v in 0 until n) for (k in 0 until 3) if (first + k < count) all[v * count + first + k] = y[v * 3 + k]
            }
            val sites = ByteArray(n * PLACES)
            val much = ByteArray(n * PLACES)
            val best = IntArray(PLACES)
            for (v in 0 until n) {
                var sum = 0f
                for (k in 0 until PLACES) {
                    var at = -1
                    for (s in 0 until count) if ((0 until k).none { best[it] == s } && (at < 0 || all[v * count + s] > all[v * count + at])) at = s
                    best[k] = at
                    sum += max(0f, all[v * count + at])
                }
                var left = 255
                for (k in PLACES - 1 downTo 0) {
                    sites[v * PLACES + k] = best[k].toByte()
                    val w = if (k == 0) left else (255f * max(0f, all[v * count + best[k]]) / max(sum, 1e-6f)).toInt()
                    much[v * PLACES + k] = w.toByte()
                    left -= w
                }
            }
            return sites to much
        }
    }
}

/**
 * The clothes: shorts, and a sports bra for a woman. They are cut out of the skin along clean lines and lie over it as a surface of their own with a rim round every
 * edge. What they cover is not drawn at all. The vertices of the skin come first, those of the clothes after them.
 */
internal class SkinOutfit(skin: SkinAsset, val woman: Boolean, low: Boolean = false) {
    private val own = skin.count

    /** Metres to the edge of the shorts for every vertex of the skin, more than 0 inside. */
    val shorts: FloatArray = if (!low) skin.shorts else FloatArray(own) { v -> min(skin.shorts[v], waist(skin.rest, v) - skin.rest[v * 3 + 2]) }

    /** Every vertex of the clothes lies between two of the skin, [share] of the way from the first. */
    val from: IntArray
    val to: IntArray
    val share: FloatArray

    /** The vertices at the edge of the fabric, the place of the ones before and after each along it, and the first of their copies: the upper and the lower side of the rim. */
    val cut: IntArray
    val before: IntArray
    val after: IntArray
    val rim: Int
    val count: Int
    val triangles: IntArray

    /** Metres to the edge of the fabric; less than 0 on the skin. */
    val edge: FloatArray

    /** Which vertices of the clothes, up to [rim], are next to each other. */
    val clothStart: IntArray
    val clothNext: IntArray

    init {
        val inside = FloatArray(own) { if (skin.eye[it]) -1f else if (woman) max(shorts[it], skin.bra[it]) else shorts[it] }
        val a = ArrayList<Int>()
        val b = ArrayList<Int>()
        val f = ArrayList<Float>()
        val known = HashMap<Long, Int>()
        fun point(i: Int, k: Int): Int = known.getOrPut((min(i, k).toLong() shl 32) or max(i, k).toLong()) {
            val low = min(i, k)
            val high = max(i, k)
            a += low
            b += high
            f += if (i == k) 0f else (inside[low] / (inside[low] - inside[high])).coerceIn(0f, 1f)
            a.size - 1
        }
        val cloth = ArrayList<Int>()
        val cuts = ArrayList<Int>()
        val seen = ArrayList<Int>()
        for (q in 0 until skin.quads.size / 4) for (o in 0..1) {
            val t = intArrayOf(skin.quads[q * 4], skin.quads[q * 4 + 1 + o], skin.quads[q * 4 + 2 + o])
            if (t.any { inside[it] < COVERED }) t.forEach { seen += it }
            val ring = ArrayList<Int>()
            val edges = ArrayList<Int>()
            for (k in 0..2) {
                val i = t[k]
                val j = t[(k + 1) % 3]
                if (inside[i] > 0f) ring += point(i, i)
                if ((inside[i] > 0f) != (inside[j] > 0f)) {
                    ring += point(i, j)
                    edges += ring.size - 1
                }
            }
            for (k in 1 until ring.size - 1) {
                cloth += ring[0]
                cloth += ring[k]
                cloth += ring[k + 1]
            }
            if (edges.size == 2) {
                // the side of the piece that is the cut runs from the point where it leaves the fabric to the one where it enters again
                val (x, y) = edges
                if ((x + 1) % ring.size == y) { cuts += ring[x]; cuts += ring[y] } else { cuts += ring[y]; cuts += ring[x] }
            }
        }
        val main = a.size
        val sides = HashSet<Long>()
        for (k in 0 until cloth.size / 3) for (o in 0..2) {
            val i = cloth[k * 3 + o].toLong()
            val j = cloth[k * 3 + (o + 1) % 3].toLong()
            sides += (i shl 32) or j
            sides += (j shl 32) or i
        }
        val ordered = sides.toLongArray().also { it.sort() }
        clothStart = IntArray(main + 1)
        for (e in ordered) clothStart[(e ushr 32).toInt() + 1]++
        for (i in 0 until main) clothStart[i + 1] += clothStart[i]
        clothNext = IntArray(ordered.size) { (ordered[it] and 0xFFFFFFFFL).toInt() }
        val round = cuts.distinct()
        val upper = round.withIndex().associate { (i, c) -> c to main + i }
        val lower = round.withIndex().associate { (i, c) -> c to main + round.size + i }
        repeat(2) { for (c in round) { a += a[c]; b += b[c]; f += f[c] } }
        for (k in 0 until cuts.size / 2) {
            val i = cuts[k * 2]
            val j = cuts[k * 2 + 1]
            for (v in listOf(upper.getValue(j), upper.getValue(i), lower.getValue(i), upper.getValue(j), lower.getValue(i), lower.getValue(j))) cloth += v
        }
        from = a.toIntArray()
        to = b.toIntArray()
        share = f.toFloatArray()
        cut = round.toIntArray()
        val place = round.withIndex().associate { (i, c) -> c to i }
        before = IntArray(cut.size) { it }
        after = IntArray(cut.size) { it }
        for (k in 0 until cuts.size / 2) {
            val i = place.getValue(cuts[k * 2])
            val j = place.getValue(cuts[k * 2 + 1])
            after[i] = j
            before[j] = i
        }
        rim = main
        count = own + a.size
        triangles = IntArray(seen.size + cloth.size) { if (it < seen.size) seen[it] else own + cloth[it - seen.size] }
        edge = FloatArray(count) { v -> if (v < own) -1f else (v - own).let { inside[from[it]] * (1f - share[it]) + inside[to[it]] * share[it] }.coerceAtLeast(0f) }
    }

    companion object {
        /** So far from the edge the skin under the fabric is left out, metres. */
        private const val COVERED = 0.008f

        /** The height of the low waistband at the vertex [v] of the resting skin: it dips under the belly in front. */
        fun waist(rest: FloatArray, v: Int): Float {
            val front = OuterBody.ease((0.05f - rest[v * 3 + 1]) / 0.14f)
            return 0.988f - 0.052f * front
        }
    }
}

/** The tapes of arms and legs in [OuterBody.SITES]. */
private val LIMB_TAPES = 4..11
private val ARM_TAPES = 4..5
private const val HIP_TAPE = 3

/** What the fat of a figure comes to. Lengths in millimetres, weights in kilograms. */
class FatReport(
    val shape: FatShape,
    val mass: FatMass,
    /** Millimetres under the skin at every [FatSite]. */
    val thickness: FloatArray,
    /** Fat of both arms, both legs, the trunk and the head. */
    val regions: FloatArray,
    /** What of the same four is no fat. */
    val lean: FloatArray,
    /** Litres on each side of the chest of a woman. */
    val bust: Float
)

/** The outer surface of a body, in the space of the model. */

internal class SkinFigure(val mesh: SkinMesh, val positions: FloatArray, val normals: FloatArray, val thickness: FloatArray, val report: FatReport)

/**
 * The skin over a deformed model: the outer form of an adult with the tapes and the fat that are asked for, the muscles of the model showing through it as far as the
 * fat lets them, and the clothes.
 */
internal class BodySkinner(private val asset: SkinAsset, body: BodyAsset, private val faces: FaceAsset? = null) {
    private val n = asset.count
    private val under = body.positions
    private var clothNormals = FloatArray(0)
    private val restNormals = normals(asset.rest, asset.fine)
    private val form = OuterBody(asset, body)
    private val upperArm = body.upperArm
    private val tension = SkinTension(asset)
    private val chestOf by lazy { BodyBust(asset) }

    /** The three corners of the muscle or bone right under each vertex, -1 where there is none near, and what the hit has of the second and third. */
    val hitOn = IntArray(n * 3) { -1 }
    val hitAt = FloatArray(n * 2)

    /** Where the skin shows what is under it: not where it turns from the trunk to an arm, between the thighs, on head, hands and feet, or in the middle of either side of the chest. */
    private val open = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        val front = asset.rest[v * 3 + 1] < 0f
        val spot = if (front) ease((sqrt((x - 0.105f) * (x - 0.105f) + (z - 1.253f) * (z - 1.253f)) - 0.016f) / 0.020f) else 1f
        val throat = ((z - 1.39f) / 0.03f).coerceIn(0f, 1f) * ((1.56f - z) / 0.03f).coerceIn(0f, 1f) * ((0.09f - x) / 0.02f).coerceIn(0f, 1f)
        val between = if (z < 0.83f) ((x - 0.012f) / 0.02f).coerceIn(0f, 1f) else 1f
        val back = asset.rest[v * 3 + 1]
        fun near(ax: Float, ay: Float, az: Float, wide: Float, high: Float) = ((x - ax) / wide).let { it * it } + ((back - ay) / wide).let { it * it } + ((z - az) / high).let { it * it }
        // where many thin ends meet or a muscle turns its edge: the point of the shoulder, where the deltoid ends, both sides of the armpit, the edge of the back, the loins, the crease of the elbow
        val top = (1f - 0.85f * exp(-near(0.190f, 0.04f, 1.42f, 0.055f, 0.050f))) * (1f - 0.75f * exp(-near(0.235f, 0.035f, 1.255f, 0.050f, 0.045f))) *
            (1f - 0.85f * exp(-near(0.155f, 0.075f, 1.30f, 0.050f, 0.070f))) * (1f - 0.5f * exp(-near(0.155f, -0.045f, 1.27f, 0.040f, 0.045f))) * (1f - 0.7f * exp(-near(0.140f, 0.045f, 1.12f, 0.045f, 0.075f))) *
            (1f - 0.6f * exp(-near(0.075f, 0.09f, 1.02f, 0.060f, 0.045f))) * (1f - 0.75f * exp(-near(0.224f, 0.008f, 1.105f, 0.035f, 0.022f))) *
            // the lower end of the lat, which runs out into its sheath, and the side under the armpit
            (1f - 0.85f * exp(-near(0.110f, 0.080f, 1.130f, 0.050f, 0.050f))) * (1f - 0.65f * exp(-near(0.165f, 0.010f, 1.215f, 0.040f, 0.050f)))
        if (asset.eye[v]) 0f else top * spot * between * (1f - 0.8f * throat) * (1f - asset.solid[v]) * abs(2f * asset.armed[v] - 1f)
    }
    private val relief: OuterRelief
    private val seat: OuterSeat

    /** Where a bone lies right under the skin, with hardly any fat over it. */
    private val bony: FloatArray

    /** Where the hands begin. */
    private val wrist: FloatArray = FloatArray(n) { v -> if (asset.limb[v].toInt() in 2..3) (4f * asset.solid[v] * (1f - asset.solid[v])).coerceIn(0f, 1f) else 0f }
        .let { w -> asset.fine.links.even(w, 1, 16, 0.6f) }.also { w -> for (i in w.indices) w[i] = (3f * w[i]).coerceAtMost(1f) }

    /** How much of the front of the shorts a vertex is. */
    private val lap = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        ease((0.045f - asset.rest[v * 3 + 1]) / 0.03f) * ease((LAP_WIDE - x) / 0.035f) * ease((z - 0.735f) / 0.035f) * ease((0.985f - z) / 0.05f)
    }

    /** The place between the legs, where the shorts are a film. */
    private val fork = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        ease((0.065f - x) / 0.035f) * ease((z - 0.745f) / 0.035f) * ease((0.905f - z) / 0.05f) * ease((0.075f - asset.rest[v * 3 + 1]) / 0.03f)
    }

    /** Where a bone or tendon may not come through: below the knee, and at the elbow. */
    private val clears = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.5f) ease((1.17f - z) / 0.03f) * (1f - asset.solid[v]) else ease((0.60f - z) / 0.04f) * if (asset.solid[v] > 0f) ease((asset.rest[v * 3 + 1] + 0.02f) / 0.02f) else 1f
    }

    /** The armpit, which skin and fat span from the chest to the back. */
    private val pit = FloatArray(n) { v ->
        val x = (abs(asset.rest[v * 3]) - 0.176f) / 0.030f
        val y = (asset.rest[v * 3 + 1] - 0.022f) / 0.080f
        val z = (asset.rest[v * 3 + 2] - 1.290f) / 0.050f
        ease(1.6f * exp(-(x * x + y * y + z * z)))
    }

    /** Along the collarbone and over the shoulder to the neck, where many thin ends meet right under the skin. */
    private val collar = FloatArray(n) { v ->
        val x = (abs(asset.rest[v * 3]) - 0.095f) / 0.070f
        val z = (asset.rest[v * 3 + 2] - 1.440f) / 0.045f
        if (asset.armed[v] > 0.5f) 0f else 0.75f * ease(1.7f * exp(-(x * x + z * z))) * ease((asset.rest[v * 3 + 1] + 0.005f) / 0.03f)
    }

    /** Over the edge of the hip bone, where the flank goes over into the hip in one line. */
    private val crest = FloatArray(n) { v ->
        val x = (abs(asset.rest[v * 3]) - 0.150f) / 0.055f
        val z = (asset.rest[v * 3 + 2] - 1.015f) / 0.055f
        if (asset.armed[v] > 0.5f) 0f else ease(1.7f * exp(-(x * x + z * z)))
    }

    /** Where the skin is even whoever wears it. */
    private val calm = FloatArray(n) { max(max(wrist[it], pit[it]), max(crest[it], collar[it])) }

    /** Where an edge under the skin is one between muscles, not of a joint, a tendon or the tangle of ends behind the armpit. */
    private val sharp = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        val knee = 0.95f * exp(-((z - 0.490f) / 0.050f).let { it * it })
        val ankle = 1f - ease((z - 0.120f) / 0.110f)
        val leg = if (z < 0.80f && asset.armed[v] < 0.5f) (1f - knee) * (1f - ankle) else 1f
        val spot = if (asset.rest[v * 3 + 1] < 0f && asset.armed[v] < 0.5f) 1f else open[v]
        val behind = if (asset.armed[v] > 0.5f) 0f else exp(-near(v, 0.135f, 0.090f, 1.325f, 0.060f))
        leg * spot * (1f - 0.85f * behind) * (1f - pit[v]) * (1f - 0.8f * wrist[v]) * (1f - 0.6f * collar[v]) * (1f - 0.6f * crest[v])
    }

    /** Where thin ends of muscles and tendons cross under the skin, which goes over all of them in one: the end of the lat, the side under the armpit, the inside of the knee, the thigh over it. */
    private val tangled = FloatArray(n) { v ->
        if (asset.armed[v] > 0.5f) 0f else {
            fun spot(x: Float, y: Float, z: Float, wide: Float) = exp(-near(v, x, y, z, wide).let { it * it })
            max(max(spot(0.105f, 0.080f, 1.135f, 0.058f), spot(0.150f, 0.020f, 1.220f, 0.050f)), max(spot(0.058f, 0f, 0.428f, 0.040f), max(spot(0.110f, -0.040f, 0.585f, 0.035f), 0.7f * spot(0.140f, 0.090f, 1.310f, 0.060f))))
        }
    }

    /** The loins, which are one slope on a heavy body. */
    private val loins = FloatArray(n) { v ->
        val z = (asset.rest[v * 3 + 2] - 1.100f) / 0.075f
        if (asset.armed[v] > 0.5f) 0f else ease(1.7f * exp(-z * z)) * ease((asset.rest[v * 3 + 1] + 0.02f) / 0.05f)
    }

    /** Where the skin lies on the muscles: not in the armpit, between the legs, or on head, hands and feet. */
    private val laid = FloatArray(n) { v -> (1f - fork[v]) * (1f - asset.solid[v]) * (1f - 0.9f * pit[v]) }
    private val forked = (0 until n).filter { fork[it] > 0f }.toIntArray()

    /** The cleft of the seat, from the waistband down to where the legs part. */
    private val cleave = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        ease((0.055f - abs(asset.rest[v * 3])) / 0.030f) * ease((asset.rest[v * 3 + 1] - 0.03f) / 0.03f) * ease((z - 0.835f) / 0.04f) * ease((1.03f - z) / 0.03f)
    }
    private val cleaved = (0 until n).filter { cleave[it] > 0f }.toIntArray()

    init {
        strike(body)
        val muscles = OuterMuscles(asset, body)
        // the places where the ends of small muscles make a tangle but large ones stand apart
        val bare = FloatArray(n) { v -> if (asset.eye[v]) 0f else (1f - asset.solid[v]) * abs(2f * asset.armed[v] - 1f) * ease((1.40f - asset.rest[v * 3 + 2]) / 0.03f + if (abs(asset.rest[v * 3]) > 0.11f) 1f else 0f) * ease((abs(asset.rest[v * 3]) - 0.03f) / 0.02f) *
            (1f - exp(-near(v, 0.150f, 0.075f, 1.31f, 0.075f))) }
        relief = OuterRelief(asset, muscles, open, bare)
        bony = muscles.bony(body)
        seat = OuterSeat(asset, relief, body, hitOn, pit, fork)
    }

    private fun near(v: Int, x: Float, y: Float, z: Float, wide: Float): Float =
        ((abs(asset.rest[v * 3]) - x) / wide).let { it * it } + ((asset.rest[v * 3 + 1] - y) / wide).let { it * it } + ((asset.rest[v * 3 + 2] - z) / wide).let { it * it }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** The tapes the outside has to have, in the order of [OuterBody.SITES]. [tapes] is what the muscles came to, for those that nobody asked for. */
    private fun aims(shape: BodyShape, tapes: Map<String, Float>, fat: FatShape): Array<TapeAim> {
        val now = FatModel.girths(shape.sex, fat)
        val norm = FatModel.girths(shape.sex, FatShape(FatModel.median(shape.sex)))
        val sites = BodyShape.siteOf.entries.associate { it.value to it.key }
        fun ratio(site: String) = if (site in shape.free) tapes[site] ?: 1f else shape.tape(site)
        return Array(OuterBody.SITES.size) { i ->
            val site = OuterBody.SITES[i]
            val tape = sites[site]
            if (tape == null) {
                val usual = BodyReference.cm(MeasurementSite.SHOULDERS, shape.sex).toFloat() * shape.height / BodyPresets.blend(shape.sex).height
                val arms = (ratio("upper_arm_l") + ratio("upper_arm_r")) / 2f
                val by = if (shape.shoulderWidth.isNaN()) 1f + 0.12f * (arms - 1f) + 0.30f * (ratio("chest") - 1f) else shape.shoulderWidth
                val layer = FatModel.thickness(shape.sex, fat)[FatSite.SHOULDER.ordinal] - FatModel.thickness(shape.sex, FatShape(FatModel.median(shape.sex)))[FatSite.SHOULDER.ordinal]
                return@Array TapeAim(usual * by + 2f * PI.toFloat() * layer / 10f, 0f, usual, 0f)
            }
            val unit = BodyReference.unit(tape, shape.sex, shape.height * 100f, shape.skeleton, shape.keepProportions)
            TapeAim(ratio(site) * (unit - norm.getValue(tape)) + now.getValue(tape), now.getValue(tape), unit, norm.getValue(tape))
        }
    }

    /**
     * The figure over the deformed model [body] of [asked], whose muscles have the tapes [tapes], with the fat [fat] on it, in shorts, and a woman in a sports bra.
     */
    fun figure(body: DeformedBody, asked: BodyShape, tapes: Map<String, Float>, fat: FatShape, face: FaceShape = FaceShape()): SkinFigure {
        // a body larger than anybody is made as large as people are first, and then taken along
        val grown = body.grown
        val points = grown?.sound ?: body.positions
        val shape = grown?.growth?.sound ?: asked
        return dressed(points, shape, asked, tapes, fat, face, grown, body.positions)
    }

    private fun dressed(points: FloatArray, shape: BodyShape, wanted: BodyShape, tapes: Map<String, Float>, fat: FatShape, face: FaceShape, grown: DeformedBody.Grown?, last: FloatArray): SkinFigure {
        val sex = shape.sex
        val size = shape.height / OuterBody.REST_HEIGHT
        val bust = if (sex >= 0.5f) FatModel.bust(fat) else 0f
        val asked = aims(shape, tapes, fat)
        // the bust has a share of the tape round the chest
        val round = FatModel.bustGirth(bust, shape.height)
        val usualRound = if (bust > 0f) FatModel.bustGirth(FatModel.bust(FatShape(FatModel.median(sex))), shape.height) else 0f
        val flat = asked.copyOf()
        // the front of the shorts goes straight across, which takes a little off the hips
        flat[3] = asked[3].let { TapeAim(it.whole * 1.030f, it.fat, it.usual, it.usualFat) }
        flat[1] = asked[1].let { TapeAim(it.whole - round, max(it.fat - round, 1f), it.usual - usualRound, it.usualFat - usualRound) }
        val muscle = ln((asked[4].whole - asked[4].fat).coerceAtLeast(1f) / (asked[4].usual - asked[4].usualFat)).let { (it / 0.35f).coerceIn(0f, 1f) }
        val head = faces?.cageDelta(asset, face, sex, fat.percent, muscle)
        var aim = flat
        var skin = FloatArray(0)
        var layer = FloatArray(n)
        val mass = FloatArray(1)
        var parts: FatMass? = null
        var belly = FloatArray(n)
        repeat(PASSES) { pass ->
            val mix = form.solve(points, sex, size, aim)
            skin = asset.subdivision.apply(form.cage(points, sex, size, mix, head))
            val litres = volume(skin, asset.fine) * 1000f + 2f * bust - AIR
            val share = fat.percent / 100f
            mass[0] = litres / (share / 0.9f + (1f - share) / 1.1f)
            parts = FatModel.mass(sex, mass[0] * (1f - share), fat)
            layer = spreadOver(skin, parts!!, sex, fat, bust)
            belly = shift(skin, layer, parts!!, sex, fat)
            if (pass < PASSES - 1) {
                val got = form.tapes(skin, points, size)
                aim = Array(aim.size) { i -> aim[i].let { TapeAim(it.whole * (flat[i].whole / got[i]).coerceIn(0.85f, 1.15f), it.fat, it.usual, it.usualFat) } }
            }
        }
        val own = skin.copyOf()
        val heavy = OuterBody.ease((fat.percent - 8f * sex - 27f) / 16f)
        val outfit = asset.outfit(sex >= 0.5f, heavy > 0.15f)
        val sites = SkinThickness.sites(sex, fat)
        val cover = FloatArray(n) { OuterRelief.SKIN + (SkinThickness.point(sites, asset.site, asset.share, it * SkinAsset.PLACES) - OuterRelief.SKIN) * (1f - 0.55f * bony[it]) }
        seat.place(cover, sex, fat.percent, sites[FatSite.CALF.ordinal])
        // the fat between the organs holds the wall of the belly, and the skin with it, that far off the muscles of the model
        val off = seat.thickness(cover, layer).let { o -> FloatArray(n) { max(o[it] + belly[it], OuterRelief.SKIN) } }
        val lies = FloatArray(n) { laid[it] * (1f - ease(belly[it] / HELD_OFF)) }
        val first = asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f)
        // where the muscle lies, for the least the skin keeps off it
        var stood = skin.copyOf()
        var along = first
        var buried = relief.height(skin, first, points, FAR)
        relief.settle(buried, off).let { s -> for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += first[k] * s[v] * lies[v] }
        round(skin, ((flat[2].whole / flat[2].usual - 1.25f) / 0.35f).coerceIn(0f, 1f))
        if (heavy > 0f) roll(skin, heavy, size)
        val large = large(asked)
        // a body beyond people gets its relief when it has its size
        val up = follow(skin, points, off, seat.tethered(cover), lies, outfit, large, tone(asked, sex, fat.percent), grown == null)
        soften(skin, FloatArray(n) { max(calm[it] * (1f - 0.6f * large * (1f - wrist[it])), heavy * loins[it]) })
        repeat(2) { form.close(skin, up, flat, form.tapes(skin, points, size)) }
        val fresh = asset.fine.links.even(normals(skin, asset.fine), 3, 2, 0.5f)
        relief.clear(relief.height(skin, fresh, points, NEAR)).let { c -> for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += fresh[k] * c[v] * clears[v] }
        if (grown == null) repeat(2) { time -> seat.lay(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 4, 0.5f), points, off, large, outfit.woman, shown(outfit), time == 1) }
        if (grown == null) place(skin, points, size, flat, layer, parts!!, sex, fat)
        part(skin)
        if (grown != null) {
            val moved = skin.copyOf().also { grown.warp.apply(it, limb(grown.arm, asset.sculpt, true), limb(grown.leg, asset.sculpt, false)) }
            for (i in moved.indices) moved[i] -= skin[i]
            // the head keeps its form however thick the neck under it gets
            val top = (0 until n).maxBy { skin[it * 3 + 2] } * 3
            val lifted = FloatArray(3) { moved[top + it] }
            for (v in 0 until n) if (asset.limb[v].toInt() == 1) for (k in 0..2) moved[v * 3 + k] += (lifted[k] - moved[v * 3 + k]) * ease(asset.solid[v] * 1.5f)
            val even = asset.fine.links.even(moved, 3, 8, 0.5f)
            for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += if (asset.solid[v] > 0f) moved[k] else even[k]
            // what was asked for stays so, whatever grew beside it
            val whole = aims(wanted, tapes, fat)
            val got = form.tapes(skin, points, size)
            // the arms have turned away from the planes of their tapes, and have what they were asked for already
            for (i in got.indices) if (i !in 2..3 && i !in 8..9 || OuterBody.SITES[i] in wanted.free) got[i] = whole[i].whole
            form.close(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f), whole, got)
            val over = asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f)
            stood = skin.copyOf()
            along = over
            buried = relief.height(skin, over, last, FAR, 1f)
            relief.settle(buried, off).let { r -> for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += over[k] * r[v] * lies[v] }
            follow(skin, last, off, seat.tethered(cover), lies, outfit, 1f, 1f, true)
            seat.lay(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 4, 0.5f), last, off, 1f, outfit.woman, shown(outfit), true)
            place(skin, points, size, whole, layer, parts!!, sex, fat)
            part(skin)
            calm(skin, outfit, 1f)
            val broad = asset.fine.links.even(skin, 3, (SPREAD * ease((grown.growth.most - 1f) / 0.5f)).roundToInt(), 0.6f)
            for (v in 0 until n) ease((outfit.shorts[v] - 0.02f) / 0.12f).let { f -> if (f > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (broad[k] - skin[k]) * f }
            // legs that meet in the middle go on growing to the outside
            repeat(REACHES) {
                val now = form.tapes(skin, points, size)
                for (i in now.indices) if (i !in 8..11 || OuterBody.SITES[i] in wanted.free) now[i] = whole[i].whole
                val was = skin.copyOf()
                form.close(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f), whole, now)
                // a thigh is thickest at the top and has the width of the knee where it ends
                for (v in 0 until n) if (asset.armed[v] < 0.5f) {
                    val z = asset.rest[v * 3 + 2]
                    val f = if (z < KNEE) 1f - ease((z - KNEE + 0.10f) / 0.05f) else ease((z - KNEE - 0.02f) / 0.24f)
                    for (k in v * 3 until v * 3 + 3) skin[k] = was[k] + (skin[k] - was[k]) * f
                }
                part(skin)
            }
        }
        if (grown == null && heavy > 0f) calm(skin, outfit, heavy)
        seat.bridge(skin, if (grown == null) points else last)
        seat.soften(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f), off, outfit.woman)
        seat.floor(skin, stood, along, buried, cover, outfit.woman)
        seat.comb(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f))
        seat.tauten(skin, if (grown == null) points else last, off, shape.forms, outfit.woman)
        shallow(skin, belly)
        tension.calm(skin)
        tension.settle(skin, off)
        tension.bind(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f), off)
        asset.fine.links.even(skin, 3, 20, 0.6f).let { wide ->
            val out = normals(wide, asset.fine)
            tension.over(skin, wide, out, off, shape.abs.definition, sex)
            tension.carve(skin, wide, out, off, sex)
        }
        // laid on its muscles an arm has lost a little of its tape
        aims(wanted, tapes, fat).let { whole ->
            val got = form.tapes(skin, points, size)
            for (i in got.indices) if (i !in ARM_TAPES) got[i] = whole[i].whole
            form.close(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f), whole, got)
        }
        run {
            val even = asset.fine.links.even(skin, 3, 12, 0.6f)
            upperArm.carve(skin, if (grown == null) points else last, asset.rest, asset.armed, asset.fine.links.even(normals(skin, asset.fine), 3, 3, 0.5f), even, shape.forms, fat.percent, outfit.woman)
            val side = asset.fine.links.even(skin, 3, 14, 0.6f)
            BodyFlank.relief(skin, asset.rest, asset.armed, asset.fine.links.even(normals(skin, asset.fine), 3, 3, 0.5f), side, asset.fine.links, shape.forms, fat.percent, outfit.woman)
        }
        tension.span(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f))
        tension.bones(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 4, 0.5f), off)
        tension.level(skin)
        tension.outline(skin, sex)
        // the arm and the hips have their tapes again
        aims(wanted, tapes, fat).let { whole ->
            val got = form.tapes(skin, points, size)
            for (i in got.indices) if (i !in ARM_TAPES && i != HIP_TAPE) got[i] = whole[i].whole
            form.close(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f), whole, got)
        }
        // what lies beside them has drawn the forearms and calves in and the neck out
        aims(wanted, tapes, fat).let { whole ->
            repeat(3) {
                val got = form.tapes(skin, points, size)
                for (i in got.indices) if (i != 0 && (grown != null || i !in 6..7 && i !in 10..11)) got[i] = whole[i].whole
                form.close(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f), whole, got)
            }
        }
        drape(skin, if (grown == null) points else last, off)
        // every tape is met once more, the chest still without the bust; thighs that have grown stay as they are
        aims(wanted, tapes, fat).let { whole ->
            if (grown == null) whole[1] = flat[1]
            repeat(3) {
                val got = form.tapes(skin, points, size)
                if (grown != null) for (i in 8..11) got[i] = whole[i].whole
                form.close(skin, asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f), whole, got)
            }
        }
        crown(skin, own, ease((fat.percent - 8f * sex - 27f) / 10f))
        BodyTouches.over(skin, asset.rest, asset.armed, outfit.shorts, asset.fine.links, asset.fine.links.even(normals(skin, asset.fine), 3, 4, 0.5f), large(asked), fat.percent, outfit.woman)
        lay(skin, size)
        val muscles = if (grown == null) points else last
        wrap(skin, muscles, off, outfit)
        fill(skin, muscles)
        grain(skin, muscles, outfit)
        soften(skin, joined)
        armForms(skin, muscles, off, (0.35f + 0.65f * large(asked)) * (1f - 0.45f * sex))
        backForms(skin, off, (0.30f + 0.70f * large(asked)) * (1f - 0.35f * sex))
        if (sex < 0.5f) borders(skin, off, 0.35f + 0.65f * large(asked))
        if (bust > 0f) chestOf.dress(skin, bust, shape.height / BodyPresets.male.height, fat.forms)
        // a heavy one draws the skin of the armpit down with it
        ease((bust - 1.5f) / 3f).let { f -> if (f > 0f) soften(skin, FloatArray(n) { f * pit[it] }) }
        press(skin, layer, outfit)
        val all = dress(skin, outfit, HEMMED + (30f * ease((bust - 1.5f) / 3f)).roundToInt(), if (grown != null) 1f + 2f * ease((grown.growth.most - 1f) / 0.4f) else 1f, 0.030f * ease((bust - 1.4f) / 1.5f))
        shut(all, outfit)
        val wide = form.tapes(skin, points, size).let { max(it[2], it[3]) } / size
        val mesh = asset.mesh(outfit, if (bust > 6f) 2 else if (bust > 1.4f) 1 else 0, if (wide > STRETCHED) 1 else 0)
        val (drawn, facing) = mesh.bend(all, tilted(normals(skin, all, outfit), normals(crisp(skin, off), all, outfit)))
        return SkinFigure(mesh, drawn, facing, layer, report(fat, parts!!, layer, areas(skin), sex, bust))
    }

    /**
     * The skin of an arm lies on its muscles, [off] metres of skin and fat off them, evened a little: the cap of the shoulder and the long bellies of the arm
     * keep the form they have under it.
     */
    private fun drape(skin: FloatArray, points: FloatArray, off: FloatArray) {
        val links = asset.fine.links
        // down to where the biceps ends: over the elbow and on the forearm the skin spans what lies under it
        val axes = Array(2) { upperArm.axis(points, it) }
        val much = links.even(FloatArray(n * 3) { i ->
            val v = i / 3
            if (i % 3 != 0 || asset.armed[v] <= 0.35f) 0f else {
                val arm = axes[if (asset.rest[v * 3] > 0f) 0 else 1]
                val down = (0 until 3).sumOf { ((skin[v * 3 + it] - arm.start[it]) * arm.along[it]).toDouble() }.toFloat() / arm.length
                ease((asset.armed[v] - 0.35f) / 0.5f) * (1f - ease((down - 0.62f) / 0.24f))
            }
        }, 3, 10, 0.6f)
        repeat(2) {
            val up = links.even(normals(skin, asset.fine), 3, 6, 0.5f)
            val height = relief.height(skin, up, points, FAR)
            val known = FloatArray(n * 3) { if (it % 3 == 0 && !height[it / 3].isNaN()) 1f else 0f }
            val by = links.even(FloatArray(n * 3) { if (known[it] == 0f) 0f else (height[it / 3] + off[it / 3]).coerceIn(-0.006f, 0.018f) }, 3, 8, 0.6f)
            val all = links.even(known, 3, 8, 0.6f)
            for (v in 0 until n) if (much[v * 3] > 0.001f) for (k in 0 until 3) skin[v * 3 + k] += up[v * 3 + k] * by[v * 3] / max(all[v * 3], 0.3f) * much[v * 3]
        }
        val even = links.even(skin, 3, 6, 0.5f)
        for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * much[v * 3]
    }

    /**
     * Fills what is hollow in the model but not on people: the waist of an elbow, where the joint and what is round it hold the skin out, the pit beside the shoulder,
     * and the step at the end of the collarbone. Nothing is taken off.
     */
    private fun fill(skin: FloatArray, points: FloatArray) {
        val links = asset.fine.links
        val axes = Array(2) { upperArm.axis(points, it) }
        val wide = links.even(skin, 3, 120, 0.6f)
        val out = links.even(normals(skin, asset.fine), 3, 6, 0.5f)
        val more = FloatArray(n * 3)
        for (v in 0 until n) if (asset.solid[v] <= 0f && asset.limb[v].toInt() != 1) {
            val cap = 0.85f * exp(-near(v, 0.165f, 0.005f, 1.435f, 0.045f).let { it * it })
            val here = if (asset.armed[v] <= 0.2f) cap else {
                val down = along(axes, skin, v)
                max(cap, max(1f - ease(abs(down - 1.02f) / 0.36f), 0.8f * (1f - ease(abs(down - 0.20f) / 0.16f)) * (1f - ease((asset.armed[v] - 0.6f) / 0.3f))))
            }
            if (here <= 0f) continue
            val short = (0 until 3).sumOf { ((wide[v * 3 + it] - skin[v * 3 + it]) * out[v * 3 + it]).toDouble() }.toFloat()
            more[v * 3] = max(0f, short).coerceAtMost(0.022f) * here
        }
        val by = links.even(more, 3, 6, 0.6f)
        for (v in 0 until n) for (k in 0 until 3) skin[v * 3 + k] += out[v * 3 + k] * by[v * 3]
    }

    /** How far down its upper arm a vertex of an arm is: 0 the shoulder, 1 the elbow. */
    private fun along(axes: Array<BodyUpperArm.Axis>, skin: FloatArray, v: Int): Float {
        val arm = axes[if (asset.rest[v * 3] > 0f) 0 else 1]
        return (0 until 3).sumOf { ((skin[v * 3 + it] - arm.start[it]) * arm.along[it]).toDouble() }.toFloat() / arm.length
    }

    /** Draws the skin over the muscles of [points] like a film, [off] metres of skin and fat thick, wherever muscles are what gives it its form. */
    private fun wrap(skin: FloatArray, points: FloatArray, off: FloatArray, outfit: SkinOutfit) {
        val axes = Array(2) { upperArm.axis(points, it) }
        val elbow = FloatArray(n) { v -> if (asset.armed[v] < 0.5f) 0f else 1f - ease(abs(along(axes, skin, v) - 1.02f) / 0.22f) }
        repeat(2) {
            val up = asset.fine.links.even(normals(skin, asset.fine), 3, 5, 0.5f)
            val by = relief.wrapped(relief.height(skin, up, points, FAR), FloatArray(n) { max(0f, off[it] - OuterRelief.SKIN) }, taut)
            for (v in 0 until n) {
                val much = film[v] * (1f - 0.7f * elbow[v]) * if (outfit.shorts[v] > 0f || outfit.woman && asset.bra[v] > 0f) 0.25f else 1f
                if (much > 0f) for (k in 0 until 3) skin[v * 3 + k] += up[v * 3 + k] * by[v] * much
            }
        }
    }

    /**
     * Muscles run from where they begin to their tendon, and so do their forms under the skin: a groove follows two bellies that lie side by side, and nothing on them
     * goes across. The relief of the skin is evened out along that way alone, which leaves the grooves and takes every knob and step between the ends of muscles.
     */
    private fun grain(skin: FloatArray, points: FloatArray, outfit: SkinOutfit) {
        val links = asset.fine.links
        val axes = Array(2) { upperArm.axis(points, it) }
        val hands = Array(2) { side ->
            val sum = FloatArray(4)
            for (v in 0 until n) if (wrist[v] > 0.7f && asset.armed[v] > 0.5f && (asset.rest[v * 3] > 0f) == (side == 0)) {
                for (k in 0..2) sum[k] += skin[v * 3 + k]
                sum[3] += 1f
            }
            FloatArray(3) { sum[it] / max(sum[3], 1f) }
        }
        val base = links.even(skin, 3, 90, 0.6f)
        val up = links.even(normals(base, asset.fine), 3, 4, 0.5f)
        val way = FloatArray(n * 3)
        val much = FloatArray(n)
        for (v in 0 until n) {
            if (asset.eye[v] || asset.solid[v] > 0.4f || heads[v] > 0.6f) continue
            val side = if (asset.rest[v * 3] > 0f) 0 else 1
            val arm = axes[side]
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            fun at(s: Float, out: Float, k: Int) = arm.start[k] + arm.along[k] * arm.length * s + arm.out[k] * out
            val o = v * 3
            var w = 0f
            if (asset.armed[v] > 0.35f || z > 1.33f && x > 0.150f) {
                val down = along(axes, skin, v)
                if (down > 1.02f) for (k in 0..2) way[o + k] = hands[side][k] - at(1f, 0f, k)
                else {
                    // the three heads of the deltoid come together on the outside of the arm, a little over its middle
                    val out = (0..2).sumOf { ((skin[o + it] - at(down, 0f, it)) * arm.out[it]).toDouble() }.toFloat()
                    val cap = (1f - ease((down - 0.30f) / 0.18f)) * ease((out + 0.012f) / 0.025f)
                    for (k in 0..2) way[o + k] = arm.along[k] * (1f - cap) + (at(0.56f, 0.040f, k) - skin[o + k]) / 0.12f * cap
                }
                w = ease((asset.armed[v] - 0.10f) / 0.4f + (if (z > 1.33f && x > 0.150f) 0.6f else 0f))
            } else if (z in 1.02f..1.42f && (y < -0.02f && z > 1.20f || y > 0.03f)) {
                // the plate of the chest and the broad muscle of the back both end on the arm
                for (k in 0..2) way[o + k] = at(if (y < 0f) 0.22f else 0.12f, 0f, k) - skin[o + k]
                w = (if (y < 0f) 0.9f else 0.25f) * ease((x - 0.020f) / 0.03f)
            } else if (z < 0.86f) {
                way[o + 2] = 1f
                way[o] = 0.10f * if (side == 0) 1f else -1f
                w = 0.8f * (1f - exp(-((z - 0.480f) / 0.055f).let { it * it })) * ease((z - 0.14f) / 0.06f)
            }
            much[v] = w * if (outfit.shorts[v] > 0f || outfit.woman && asset.bra[v] > 0f) 0.4f else 1f
        }
        val soft = links.even(way, 3, 4, 0.5f)
        val share = links.even(much, 1, 6, 0.6f)
        // how much each neighbour lies on the way
        val pull = FloatArray(links.next.size)
        for (v in 0 until n) {
            val o = v * 3
            val l = sqrt(soft[o] * soft[o] + soft[o + 1] * soft[o + 1] + soft[o + 2] * soft[o + 2])
            if (l < 1e-6f) continue
            var sum = 0f
            for (e in links.start[v] until links.start[v + 1]) {
                val u = links.next[e] * 3
                val a = skin[u] - skin[o]
                val b = skin[u + 1] - skin[o + 1]
                val c = skin[u + 2] - skin[o + 2]
                val f = (a * soft[o] + b * soft[o + 1] + c * soft[o + 2]) / (l * sqrt(a * a + b * b + c * c).coerceAtLeast(1e-6f))
                pull[e] = f * f * f * f
                sum += pull[e]
            }
            if (sum > 0f) for (e in links.start[v] until links.start[v + 1]) pull[e] /= sum
        }
        val first = FloatArray(n) { v -> (0..2).sumOf { ((skin[v * 3 + it] - base[v * 3 + it]) * up[v * 3 + it]).toDouble() }.toFloat() }
        var from = first
        var to = FloatArray(n)
        repeat(GRAIN) { round ->
            val old = from
            val new = to
            BodyWork.ranges(n) { a, b ->
                for (v in a until b) {
                    var sum = 0f
                    for (e in links.start[v] until links.start[v + 1]) sum += old[links.next[e]] * pull[e]
                    new[v] = old[v] + (sum - old[v]) * 0.6f * share[v]
                }
            }
            from = new
            to = if (round == 0) FloatArray(n) else old
        }
        for (v in 0 until n) for (k in 0 until 3) skin[v * 3 + k] += up[v * 3 + k] * (from[v] - first[v])
    }

    /** Where one form goes over into the next without an edge: over the end of the collarbone, and along the edge of the broad back muscle under the armpit. */
    private val joined by lazy {
        asset.fine.links.even(FloatArray(n) { v ->
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            val top = 0.8f * exp(-near(v, 0.160f, 0.008f, 1.440f, 0.036f).let { it * it })
            val under = if (asset.armed[v] > 0.5f) 0f else 0.85f * ease((x - 0.118f) / 0.02f) * ease((z - 1.10f) / 0.04f) * (1f - ease((z - 1.31f) / 0.03f)) * ease((y + 0.015f) / 0.02f) * (1f - ease((y - 0.085f) / 0.03f))
            max(top, under)
        }, 1, 5, 0.6f)
    }

    /**
     * The heads of the arm as a lean one shows them: the edges of the deltoid, which come together in a V on the outside, the biceps with a groove on either side of it
     * and its highest place a little below the middle, and the triceps, whose heads lie like a horseshoe round its flat tendon.
     */
    private fun armForms(skin: FloatArray, points: FloatArray, off: FloatArray, much: Float) {
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 5, 0.5f)
        val axes = Array(2) { upperArm.axis(points, it) }
        fun bell(t: Float) = exp(-t * t)
        for (v in 0 until n) {
            if (asset.solid[v] > 0f || asset.armed[v] < 0.25f && !(asset.rest[v * 3 + 2] > 1.33f && abs(asset.rest[v * 3]) > 0.155f)) continue
            val arm = axes[if (asset.rest[v * 3] > 0f) 0 else 1]
            val s = along(axes, skin, v)
            if (s < 0.02f || s > 1.0f) continue
            var out = 0f
            var back = 0f
            for (k in 0..2) (skin[v * 3 + k] - arm.start[k]).let { out += it * arm.out[k]; back += it * arm.back[k] }
            // 0 is the outside of the arm, 90 the front, -90 the back
            val angle = atan2(-back, out) / PoseRig.RAD
            val r = sqrt(out * out + back * back)
            fun wide(from: Float) = (angle - from) * PoseRig.RAD * r
            val lean = exp(-max(0f, off[v] - OuterRelief.SKIN) / 0.0060f)
            // how near the point of the V is
            val down = ((s - 0.06f) / 0.46f).coerceIn(0f, 1f)
            val open = (1f - down) * (0.55f + 0.45f * (1f - down))
            val shown = ease((s - 0.10f) / 0.12f) * (1f - ease((s - 0.50f) / 0.08f))
            var by = 0f
            for (edge in floatArrayOf(wide(88f * open + 7f) * -1f, wide(-92f * open - 7f))) by += shown * (0.0010f * bell((edge - 0.015f) / 0.012f) - 0.0021f * bell((edge + 0.003f) / 0.0075f))
            by += 0.0024f * bell((s - 0.60f) / 0.17f) * bell(wide(100f) / 0.022f)
            by -= 0.0019f * bell(wide(50f) / 0.0075f) * ease((s - 0.46f) / 0.10f) * (1f - ease((s - 0.84f) / 0.10f))
            by -= 0.0019f * (if (angle > 0f) bell(wide(152f) / 0.0085f) else 0f) * ease((s - 0.34f) / 0.12f) * (1f - ease((s - 0.80f) / 0.12f))
            by += 0.0018f * bell((s - 0.46f) / 0.15f) * bell(wide(-48f) / 0.016f)
            by += 0.0014f * bell((s - 0.50f) / 0.17f) * bell(wide(-125f) / 0.016f)
            by -= 0.0022f * bell(wide(-86f) / 0.013f) * ease((s - 0.56f) / 0.12f) * (1f - ease((s - 0.92f) / 0.06f))
            for (k in 0 until 3) skin[v * 3 + k] += up[v * 3 + k] * 1.5f * by * lean * much * (1f - pit[v])
        }
    }

    /**
     * What a lean back shows: the channel of the spine between its two columns, the V of the lower trapezius, the edge under the shoulder blade where the round muscles
     * lie on the broad one, and where the broad one goes over into its sheet of tendon over the loins.
     */
    private fun backForms(skin: FloatArray, off: FloatArray, much: Float) {
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 5, 0.5f)
        fun bell(t: Float) = exp(-t * t)
        val by = FloatArray(n)
        for (v in 0 until n) {
            if (asset.armed[v] > 0.5f || asset.solid[v] > 0f) continue
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            if (y < 0.01f || z < 0.98f || z > 1.46f) continue
            // across the border from (ax, az) to (bx, bz): below it is negative, and nothing beyond its ends
            fun border(ax: Float, az: Float, bx: Float, bz: Float, deep: Float, high: Float): Float {
                val dx = bx - ax
                val dz = bz - az
                val l = sqrt(dx * dx + dz * dz)
                val t = ((x - ax) * dx + (z - az) * dz) / (l * l)
                val d = ((z - az) * dx - (x - ax) * dz) / l
                return ease((t + 0.05f) / 0.18f) * (1f - ease((t - 0.85f) / 0.2f)) * (high * bell((d - 0.014f) / 0.012f) - deep * bell((d + 0.002f) / 0.0075f))
            }
            val lean = exp(-max(0f, off[v] - OuterRelief.SKIN) / 0.0070f)
            val low = ease((z - 0.98f) / 0.05f)
            val spine = -0.0030f * bell(x / 0.010f) * low * (1f - ease((z - 1.40f) / 0.05f)) + 0.0022f * bell((x - 0.034f) / 0.017f) * low * (1f - ease((z - 1.12f) / 0.08f))
            val trapezius = border(0.012f, 1.165f, 0.125f, 1.365f, 0.0018f, 0.0012f)
            val blade = border(0.075f, 1.205f, 0.165f, 1.300f, 0.0022f, 0.0016f)
            val loins = border(0.035f, 1.030f, 0.128f, 1.135f, 0.0016f, 0.0010f)
            by[v] = (spine + trapezius + blade + loins) * lean * much * ease((y - 0.02f) / 0.03f)
        }
        val even = asset.fine.links.even(by, 1, 2, 0.5f)
        for (v in 0 until n) for (k in 0 until 3) skin[v * 3 + k] += up[v * 3 + k] * even[v] * 1.3f
    }

    /**
     * The two borders a lean trunk shows on its side: the lower edge of the chest, which runs in one curve from the breastbone up into the armpit, and the four
     * fingers of the serratus that come out from under it towards the front. [much] is how trained the body is; fat covers both.
     */
    private fun borders(skin: FloatArray, off: FloatArray, much: Float) {
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 5, 0.5f)
        fun bell(t: Float) = exp(-t * t)
        for (v in 0 until n) {
            if (asset.armed[v] > 0.5f || asset.solid[v] > 0f) continue
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            if (y > 0.03f || z < 1.08f || z > 1.36f) continue
            val lean = exp(-max(0f, off[v] - OuterRelief.SKIN) / 0.0055f)
            val edge = 1.234f + 4f * max(0f, 0.050f - x).let { it * it } + 11.8f * max(0f, x - 0.100f).let { it * it }
            val d = z - edge
            val along = ease((x - 0.012f) / 0.02f) * (1f - ease((x - 0.150f) / 0.025f)) * ease((-0.02f - y) / 0.03f)
            var by = along * (0.0018f * bell((d - 0.015f) / 0.013f) - 0.0027f * bell((d + 0.003f) / 0.0065f))
            // the fingers slope down to the front, each a little shorter than the one above it
            val side = ease((x - 0.105f) / 0.02f) * (1f - ease((d + 0.004f) / 0.01f))
            if (side > 0f) for (i in 0..3) {
                val line = 1.232f - 0.030f * i + 0.55f * (y + 0.040f)
                by += side * (0.0016f - 0.0002f * i) * bell((y + 0.046f - 0.004f * i) / 0.026f) * (bell((z - line) / 0.0085f) - 0.8f * bell((z - line + 0.0145f) / 0.0055f))
            }
            for (k in 0 until 3) skin[v * 3 + k] += up[v * 3 + k] * by * lean * much
        }
    }

    /**
     * Where the skin is one sheet over what is under it: the plate of the chest down to its edge, the side of the ribs, where thin strips of muscle lie with gaps between
     * them, the flat muscles of the upper back, and the end of the deltoid.
     */
    private val taut by lazy {
        asset.fine.links.even(FloatArray(n) { v ->
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            fun band(at: Float, from: Float, to: Float, soft: Float) = ease((at - from + soft) / soft) * (1f - ease((at - to) / soft))
            if (asset.armed[v] > 0.5f) max(0.75f * band(z, 1.225f, 1.285f, 0.03f) * ease((x - 0.205f) / 0.02f), 0.95f * band(z, 1.270f, 1.370f, 0.03f) * ease((y - 0.015f) / 0.03f)) else {
                val chest = 1f * band(z, 1.205f, 1.385f, 0.02f) * (1f - ease((x - 0.120f) / 0.02f)) * (1f - ease((y + 0.03f) / 0.02f))
                val ribs = band(z, 1.060f, 1.330f, 0.03f) * ease((x - 0.085f) / 0.025f) * band(y, -0.120f, 0.085f, 0.03f)
                val back = 0.15f * band(z, 1.200f, 1.420f, 0.04f) * ease((y - 0.03f) / 0.03f)
                max(chest, max(ribs, back))
            }
        }, 1, 6, 0.6f)
    }

    /** How far the form of the skin is that of muscles: not on the head, hands and feet, and less where joints and many small ends lie. */
    private val film by lazy { FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        val trunk = asset.armed[v] <= 0.5f
        val neck = if (trunk) ease((z - 1.385f) / 0.035f) else 0f
        // the end of the collarbone lies in the line from the neck to the shoulder
        val end = exp(-near(v, 0.165f, 0.005f, 1.435f, 0.050f).let { it * it })
        if (asset.eye[v] || asset.solid[v] > 0.5f) 0f else (1f - heads[v]) * (1f - 0.65f * neck) * (1f - 0.85f * end) * (1f - 0.5f * collar[v]) * (1f - 0.8f * wrist[v]) * (1f - 0.7f * pit[v]) * (1f - 0.8f * tangled[v]) * (1f - asset.solid[v])
    } }

    /**
     * The surface the light falls on. The net is too wide for the edges a lean body has, so the light sees the relief of the skin somewhat deeper than it stands
     * there; fat under it, [off] metres of it, takes that away.
     */
    private fun crisp(skin: FloatArray, off: FloatArray): FloatArray {
        val links = asset.fine.links
        val up = links.even(normals(skin, asset.fine), 3, 4, 0.5f)
        val near = links.even(skin, 3, 9, 0.6f)
        val out = skin.copyOf()
        for (v in 0 until n) {
            val much = film[v]
            if (much <= 0f) continue
            val thin = max(0f, off[v] - OuterRelief.SKIN)
            val form = (0 until 3).sumOf { ((skin[v * 3 + it] - near[v * 3 + it]) * up[v * 3 + it]).toDouble() }.toFloat().coerceIn(-0.004f, 0.003f)
            val by = CRISP * much * exp(-thin / 0.008f) * form
            for (k in 0 until 3) out[v * 3 + k] += up[v * 3 + k] * by
        }
        return out
    }

    /** The normals [to] where they are near [from], and less and less of the way to them the further off they are: light turns over an edge but does not break there. */
    private fun tilted(from: FloatArray, to: FloatArray): FloatArray {
        val moved = FloatArray(n * 3) { to[it] - from[it] }
        for (v in 0 until n) {
            val l = sqrt(moved[v * 3] * moved[v * 3] + moved[v * 3 + 1] * moved[v * 3 + 1] + moved[v * 3 + 2] * moved[v * 3 + 2])
            if (l > 1e-5f) (MOST_TILT * tanh(l / MOST_TILT) / l).let { f -> for (k in v * 3 until v * 3 + 3) moved[k] *= f }
        }
        for (v in 0 until n) {
            val x = from[v * 3] + moved[v * 3]
            val y = from[v * 3 + 1] + moved[v * 3 + 1]
            val z = from[v * 3 + 2] + moved[v * 3 + 2]
            val l = 1f / max(1e-6f, sqrt(x * x + y * y + z * z))
            to[v * 3] = x * l
            to[v * 3 + 1] = y * l
            to[v * 3 + 2] = z * l
        }
        return to
    }

    /** How far the muscles are beyond those of most people, 0 to 1. */
    private fun large(aims: Array<TapeAim>): Float {
        fun lean(i: Int) = (aims[i].whole - aims[i].fat) / (aims[i].usual - aims[i].usualFat)
        return ease((max(max(lean(1) * 1.25f, max(lean(4), lean(5))), max(lean(8), lean(9)) * 1.08f) - 1.25f) / 0.45f)
    }

    /** How clearly muscles stand out under fat: those nobody trained are soft and flat, a woman's more so. */
    private fun tone(aims: Array<TapeAim>, sex: Float, percent: Float): Float {
        val arm = (aims[4].whole - aims[4].fat) / (aims[4].usual - aims[4].usualFat)
        val trained = ease((arm - 0.95f) / 0.35f)
        val soft = 0.60f - 0.30f * sex
        return 1f - (1f - soft) * (1f - trained) * ease((percent - 10f - 5f * sex) / 8f)
    }

    /** Lays [skin] on the muscles of [points], [off] metres away, with all that shows through [cover] where [fine], [tone] of it on the limbs, and returns the way it was moved. */
    private fun follow(skin: FloatArray, points: FloatArray, off: FloatArray, cover: FloatArray, lies: FloatArray, outfit: SkinOutfit, large: Float, tone: Float, fine: Boolean): FloatArray {
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 2, 0.5f)
        val height = relief.height(skin, up, points, MIDDLE, large, if (fine) shown(outfit) else null)
        val wide = relief.settle(height, off)
        val forms = if (fine) relief.through(height, cover, large) else FloatArray(n)
        for (v in 0 until n) {
            val worn = if (outfit.woman) ease((-0.002f - asset.bra[v]) / 0.012f) else 1f
            val out = wide[v] * lies[v] + forms[v] * (if (laid[v] > 0f) lies[v] / laid[v] else 1f) * (tone + (1f - tone) * relief.belly[v]) * worn * (1f - pit[v] * (1f - 0.5f * large)) * (1f - ease((outfit.shorts[v] + 0.012f) / 0.014f))
            for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * out
        }
        return up
    }

    /** Where the relief under the skin can be seen beside [outfit]. */
    private fun shown(outfit: SkinOutfit) = FloatArray(n) { v ->
        if (outfit.shorts[v] > 0.005f || outfit.woman && asset.bra[v] > 0.005f || asset.solid[v] > 0.5f) 0f else 1f
    }

    private val limbs = arrayOfNulls<FloatArray>(2)

    /** What every vertex has of an arm or a leg: the same as the muscle under it, [of]. */
    private fun limb(of: FloatArray, sculpt: SculptAsset, arm: Boolean): FloatArray = limbs[if (arm) 0 else 1] ?: run {
        val first = if (arm) 2 else 5
        val own = asset.subdivision.apply(FloatArray(asset.cageCount * 3) { i ->
            val v = i / 3
            if (i % 3 != 0) 0f else (0..3).sumOf { k ->
                val b = sculpt.bone[v * 4 + k].toInt()
                val w = (sculpt.pull[v * 4 + k].toInt() and 0xFF) / 255.0
                if (b in first..first + 2) w else if (b in first + 6..first + 8) -w else 0.0
            }.toFloat()
        })
        val under = relief.filled(FloatArray(n) { v ->
            val a = hitOn[v * 3]
            if (a < 0 || asset.solid[v] > 0f) Float.NaN else of[a] * (1f - hitAt[v * 2] - hitAt[v * 2 + 1]) + of[hitOn[v * 3 + 1]] * hitAt[v * 2] + of[hitOn[v * 3 + 2]] * hitAt[v * 2 + 1]
        })
        asset.fine.links.even(FloatArray(n) { v -> if (asset.solid[v] > 0f || hitOn[v * 3] < 0) own[v * 3] else under[v] }, 1, 14, 0.5f)
    }.also { limbs[if (arm) 0 else 1] = it }

    /** A large belly comes over the waistband with a round edge and goes back under it. */
    private fun roll(skin: FloatArray, much: Float, size: Float) {
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 12, 0.5f)
        val out = FloatArray(n)
        val down = FloatArray(n)
        for (v in 0 until n) {
            if (asset.armed[v] > 0.5f || asset.eye[v]) continue
            val front = ease((0.055f - asset.rest[v * 3 + 1]) / 0.12f)
            val z = asset.rest[v * 3 + 2] - SkinOutfit.waist(asset.rest, v)
            val belly = exp(-((z - 0.050f) / 0.045f).let { it * it }) * front
            val under = exp(-((z + 0.018f) / 0.034f).let { it * it }) * (0.25f + 0.75f * front)
            out[v] = (0.016f * belly - 0.019f * under) * much * size
            down[v] = 0.020f * belly * much * size
        }
        val a = asset.fine.links.even(out, 1, 6, 0.6f)
        val b = asset.fine.links.even(down, 1, 6, 0.6f)
        for (v in 0 until n) {
            for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * a[v]
            skin[v * 3 + 2] -= b[v]
        }
    }

    /** Evens [skin] out by [much] of it: the forearm goes over into the hand without a ring, the chest into the arm without a curl. */
    private fun soften(skin: FloatArray, much: FloatArray) {
        val even = asset.fine.links.even(skin, 3, 40, 0.6f)
        for (v in 0 until n) if (much[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * much[v]
    }

    /** A very large belly is round where the navel is. */
    private fun round(skin: FloatArray, much: Float) {
        if (much <= 0f) return
        val even = asset.fine.links.even(skin, 3, 40, 0.6f)
        for (v in 0 until n) {
            if (asset.rest[v * 3 + 1] > 0f) continue
            val x = asset.rest[v * 3] / 0.075f
            val z = (asset.rest[v * 3 + 2] - 1.01f) / 0.060f
            val f = much * ease((1f - sqrt(x * x + z * z)) / 0.5f)
            for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * f
        }
    }

    /** The cloth over very large or heavy legs has no dents. */
    private fun calm(skin: FloatArray, outfit: SkinOutfit, much: Float) {
        val even = asset.fine.links.even(skin, 3, 30, 0.6f)
        for (v in 0 until n) (much * ease((outfit.shorts[v] - 0.01f) / 0.03f)).let { f -> if (f > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * f }
    }

    /** Thighs that touch leave no hole between them and the crotch: the [cloth] over them, whose places come after those of the skin, closes it halfway back. */
    private fun shut(cloth: FloatArray, outfit: SkinOutfit) {
        fun height(c: Int) = asset.rest[outfit.from[c] * 3 + 2] - CROTCH
        fun middle(c: Int) = 1f - ease((abs(asset.rest[outfit.from[c] * 3 + 1]) - 0.002f) / 0.012f)
        val gap = FloatArray(2) { 1f }
        for (c in 0 until outfit.rim) if (height(c) > -0.09f && height(c) < -0.03f && middle(c) > 0f) cloth[(n + c) * 3].let { x -> if (x > 0f) gap[0] = min(gap[0], x) else gap[1] = min(gap[1], -x) }
        val shut = 1f - ease((max(gap[0], gap[1]) - 0.0015f) / 0.0015f)
        if (shut <= 0f) return
        var by = FloatArray(outfit.rim) { c ->
            val x = cloth[(n + c) * 3]
            -x * 0.97f * shut * middle(c) * (1f - ease((abs(height(c) + 0.02f) - 0.022f) / 0.022f)) * (1f - ease((abs(x) - 0.024f) / 0.020f))
        }
        val most = by
        repeat(12) {
            by = FloatArray(outfit.rim) { c ->
                val from = outfit.clothStart[c]
                val until = outfit.clothStart[c + 1]
                if (from == until) 0f else {
                    var sum = 0f
                    for (e in from until until) sum += by[outfit.clothNext[e]]
                    val even = (by[c] + sum / (until - from)) / 2f
                    // the middle keeps closed
                    if (middle(c) > 0.9f) most[c] else even
                }
            }
        }
        for (c in 0 until outfit.rim) cloth[(n + c) * 3] += by[c]
    }

    /** How much every vertex belongs to the head: above a line that runs from under the chin to the nape. */
    private val heads = FloatArray(n) { v ->
        val y = asset.rest[v * 3 + 1]
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.4f) 0f else ease((z - 1.446f - 0.60f * (y + 0.05f).coerceIn(0f, 0.13f)) / 0.026f)
    }

    private val throat = (0 until n).filter { heads[it] < 1f && asset.armed[it] < 0.4f && asset.rest[it * 3 + 2] > 1.405f && abs(asset.rest[it * 3]) < 0.105f }.toIntArray()

    /** What lays the skin on muscles and bones knows only one skull: the head keeps the form [own] its face gave it, and the neck goes over into it. */
    private fun crown(skin: FloatArray, own: FloatArray, soft: Float) {
        val by = FloatArray(3)
        var count = 0
        for (v in 0 until n) if (heads[v] == 1f && asset.rest[v * 3 + 2] > 1.60f && !asset.eye[v]) {
            for (k in 0 until 3) by[k] += skin[v * 3 + k] - own[v * 3 + k]
            count++
        }
        for (k in 0 until 3) by[k] /= count.coerceAtLeast(1).toFloat()
        by[0] = 0f
        // what the head is off the neck by runs out over the whole length of the neck, whatever jaw is on it
        val links = asset.fine.links
        val even = FloatArray(n * 3) { if (heads[it / 3] == 1f) own[it] + by[it % 3] - skin[it] else 0f }
        repeat(NECKED) {
            for (v in throat) for (k in 0 until 3) {
                var sum = 0f
                for (e in links.start[v] until links.start[v + 1]) sum += even[links.next[e] * 3 + k]
                even[v * 3 + k] = sum / (links.start[v + 1] - links.start[v]).coerceAtLeast(1) * if (k == 0) 0.90f else 0.99f
            }
        }
        for (v in 0 until n) if (heads[v] > 0f || even[v * 3] != 0f) for (k in v * 3 until v * 3 + 3) skin[k] += even[k]
        // the lobe of the ear goes over into the jaw, and a double chin into the neck
        val near = asset.fine.links.even(skin, 3, 14, 0.6f)
        val far = asset.fine.links.even(near, 3, 34, 0.6f)
        for (v in 0 until n) if (heads[v] > 0f || even[v * 3] != 0f) {
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            val a = (x - 0.072f) / 0.012f
            val b = y / 0.018f
            val c = (z - 1.556f) / 0.009f
            val lobe = exp(-a * a - b * b - c * c)
            val moved2 = even[v * 3] * even[v * 3] + even[v * 3 + 1] * even[v * 3 + 1] + even[v * 3 + 2] * even[v * 3 + 2]
            // a neck that had to move far gets no folds from it
            val bunched = if (heads[v] == 1f) 0f else ease((sqrt(moved2) - 0.003f) / 0.007f) * ease((z - 1.410f) / 0.02f)
            val chin = soft * ease((0.005f - y) / 0.03f) * ease((z - 1.435f) / 0.02f) * (1f - ease((z - 1.488f) / 0.014f)) * (1f - ease((x - 0.05f) / 0.02f))
            for (k in v * 3 until v * 3 + 3) skin[k] += (near[k] - skin[k]) * lobe + (far[k] - skin[k]) * max(chin, bunched) * 0.9f
        }
    }

    /** The legs meet in the middle and go no further. */
    private fun part(skin: FloatArray) {
        for (v in 0 until n) if (abs(asset.rest[v * 3]) > 1e-4f && asset.rest[v * 3 + 2] < CROTCH) {
            val side = if (asset.rest[v * 3] > 0f) 1f else -1f
            val x = skin[v * 3] * side
            val f = ease((CROTCH - asset.rest[v * 3 + 2]) / 0.05f)
            if (x < 6f * SOFT) skin[v * 3] = side * (x + (SOFT * ln(1f + exp((x / SOFT).coerceAtLeast(-30f))) - x) * f)
        }
    }

    /** Metres of fat at every vertex of [skin] when the whole is what [mass] says. */
    private fun spreadOver(skin: FloatArray, mass: FatMass, sex: Float, fat: FatShape, bust: Float): FloatArray {
        val area = areas(skin)
        val whole = area.sum()
        val wanted = (mass.underSkin / FatModel.PURE / FatModel.TISSUE_KG - 2f * bust * FatModel.BUST_FAT).coerceAtLeast(0.3f)
        val part = FloatArray(FatSite.entries.size)
        for (v in 0 until n) for (k in 0 until SkinAsset.PLACES) part[asset.site[v * 6 + k].toInt()] += area[v] / whole * (asset.share[v * 6 + k].toInt() and 0xFF) / 255f * asset.held[v]
        var level = 1f
        repeat(30) {
            val t = FatModel.at(level, sex, fat)
            var sum = 0f
            // the area is that of the outside, so the layer is counted inwards
            FatSite.entries.forEachIndexed { i, s -> sum += part[i] * t[i] * (1f - t[i] / 2f / (s.round + t[i])) }
            level *= (wanted / whole / sum.coerceAtLeast(1e-6f)).pow(0.7f)
        }
        return spread(FatModel.at(level, sex, fat), n, shares(sex, fat))
    }

    /** Moves the fat to where the amounts and forms of [fat] put it, and lets what is between the organs push the belly out. */
    private fun shift(skin: FloatArray, layer: FloatArray, mass: FatMass, sex: Float, fat: FatShape): FloatArray {
        val plain = FatShape(fat.percent, bust = fat.bust)
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f)
        val moved = if (fat.amounts.isEmpty()) null else asset.fine.links.even(redistributed(skin, mass, sex, fat), 1, 24, 0.6f)
        val more = (mass.organs - FatModel.mass(sex, mass.lean, plain).organs) / FatModel.PURE / FatModel.TISSUE_KG / 1000f
        val belly = FloatArray(n)
        if (abs(more) > 1e-5f) {
            val area = areas(skin)
            var sum = 0f
            for (v in 0 until n) {
                if (asset.armed[v] > 0.5f || asset.eye[v]) continue
                val z = asset.rest[v * 3 + 2] - BELLY_Z
                val high = z / if (z > 0f) 0.165f else 0.125f
                // the front gives way, the sides a little, the back not at all
                val front = ((0.060f - asset.rest[v * 3 + 1]) / 0.17f).coerceIn(0f, 1f)
                belly[v] = exp(-high * high * 1.5f) * front * front * (3f - 2f * front)
                sum += belly[v] * area[v]
            }
            for (v in 0 until n) belly[v] *= more / sum
        }
        if (moved == null && abs(more) <= 1e-5f) return belly
        // the navel goes along with the belly and is not turned inside out by it
        val out = asset.fine.links.even(up, 3, 60, 0.6f)
        for (v in 0 until n) sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]).let { l -> for (k in v * 3 until v * 3 + 3) out[k] /= max(l, 1e-4f) }
        for (v in 0 until n) {
            for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * (moved?.get(v) ?: 0f) + out[k] * belly[v]
        }
        return belly
    }

    /** On a [belly] pushed out from within the navel is stretched to a shallow dent. */
    private fun shallow(skin: FloatArray, belly: FloatArray) {
        if (belly.all { it < 0.002f }) return
        val even = asset.fine.links.even(skin, 3, 90, 0.6f)
        val wide = asset.fine.links.even(belly, 1, 20, 0.6f)
        for (v in 0 until n) {
            if (asset.armed[v] > 0.5f || asset.rest[v * 3 + 1] > 0f) continue
            val x = asset.rest[v * 3]
            val z = asset.rest[v * 3 + 2] - NAVEL_Z
            val f = (1f - ease((sqrt(x * x + z * z) - 0.011f) / 0.020f)) * ease((wide[v] - 0.018f) / 0.018f)
            for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * f
        }
    }

    /** Metres more or less at every vertex where the amounts of [fat] put it than where it usually is. */
    private fun redistributed(skin: FloatArray, mass: FatMass, sex: Float, fat: FatShape): FloatArray {
        val plain = FatShape(fat.percent, bust = fat.bust)
        val amounts = FatShape(fat.percent, fat.amounts, 0f, fat.bust)
        val usual = spreadOver(skin, FatModel.mass(sex, mass.lean, plain), sex, plain, 0f)
        val own = spreadOver(skin, FatModel.mass(sex, mass.lean, amounts), sex, amounts, 0f)
        return FloatArray(n) { own[it] - usual[it] }
    }

    /**
     * Puts what the sliders of places and forms ask for on the finished [skin]. Where it lies on the muscles or follows the tapes a change of thickness is taken up,
     * so it is added here, and the tapes of the trunk are met again.
     */
    private fun place(skin: FloatArray, points: FloatArray, size: Float, aims: Array<TapeAim>, layer: FloatArray, mass: FatMass, sex: Float, fat: FatShape) {
        val forms = fat.forms.filter { !it.key.isBust }
        if (fat.amounts.isEmpty() && forms.isEmpty()) return
        val up = asset.fine.links.even(normals(skin, asset.fine), 3, 6, 0.5f)
        if (fat.amounts.isNotEmpty()) {
            val more = asset.fine.links.even(redistributed(skin, mass, sex, fat), 1, 8, 0.6f)
            val before = form.tapes(skin, points, size)
            for (v in 0 until n) {
                // under much fat the skin has moved with it already
                val taken = (1f - seat.limbs[v]) * (1f - ease((layer[v] - SeatNumbers.TAKEN) / SeatNumbers.TAKEN)) * (1f - asset.solid[v])
                for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * more[v] * taken
            }
            val after = form.tapes(skin, points, size)
            form.close(skin, up, aims, FloatArray(after.size) { if (it in LIMB_TAPES) aims[it].whole else aims[it].whole + after[it] - before[it] })
        }
        if (forms.isEmpty()) return
        val with = shares(sex, fat)
        val without = shares(sex, FatShape(fat.percent))
        val by = asset.fine.links.even(
            FloatArray(n) {
                // no more than the layer there could move, and little at the knee, on the arm and on the back
                val onArm = asset.armed[it] >= 0.5f
                val z = asset.rest[it * 3 + 2]
                val cap = when {
                    onArm -> SeatNumbers.ARM_FORM_MOST
                    abs(z - SeatNumbers.KNEE_POINT.z) < 0.07f -> SeatNumbers.KNEE_FORM_MOST
                    asset.rest[it * 3 + 1] > 0.05f && z > 1.08f && z < 1.26f -> SeatNumbers.BACK_FORM_MOST
                    else -> SeatNumbers.FORM_MOST
                }
                val most = min(cap, max(layer[it], SeatNumbers.FORM_LEAST))
                ((with[it] / without[it] - 1f) * max(layer[it], SeatNumbers.FORM_LEAST)).coerceIn(-most, most) * (1f - asset.solid[it])
            }, 1, 8, 0.6f
        )
        for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * by[v]
    }

    /**
     * The front of the shorts: the fabric goes level from one thigh to the other and straight down from the belly. Nothing under it shows, whoever wears it.
     */
    private fun lay(skin: FloatArray, size: Float) {
        val across = 49
        val rows = 60
        val wide = 0.150f * size
        val foot = skinLevel(skin) + 0.70f * size
        val step = 0.0055f * size
        val near = FloatArray(across * rows) { Float.NaN }
        val quads = asset.quads
        for (q in 0 until quads.size / 4) {
            val a = quads[q * 4]
            if (asset.rest[a * 3 + 2] < 0.66f || asset.rest[a * 3 + 2] > 1.08f || asset.armed[a] > 0.5f || abs(asset.rest[a * 3]) > 0.20f || asset.rest[a * 3 + 1] > 0.08f) continue
            for (i in 0..3) for (j in 0..3) {
                val f = i / 3f
                val g = j / 3f
                fun at(k: Int) = (skin[quads[q * 4] * 3 + k] * (1f - f) + skin[quads[q * 4 + 1] * 3 + k] * f) * (1f - g) + (skin[quads[q * 4 + 3] * 3 + k] * (1f - f) + skin[quads[q * 4 + 2] * 3 + k] * f) * g
                val c = ((at(0) + wide) / (2f * wide) * (across - 1)).roundToInt()
                val r = ((at(2) - foot) / step).roundToInt()
                if (c !in 0 until across || r !in 0 until rows) continue
                val y = -at(1)
                val o = r * across + c
                if (near[o].isNaN() || y > near[o]) near[o] = y
            }
        }
        val line = FloatArray(across)
        val net = FloatArray(across * rows)
        for (r in 0 until rows) {
            for (c in 0 until across) line[c] = near[r * across + c]
            val known = line.indices.filter { !line[it].isNaN() }
            if (known.isEmpty()) continue
            val hull = IntArray(known.size)
            var m = 0
            for (i in known) {
                while (m > 1 && (line[hull[m - 1]] - line[hull[m - 2]]) * (i - hull[m - 2]) <= (line[i] - line[hull[m - 2]]) * (hull[m - 1] - hull[m - 2])) m--
                hull[m++] = i
            }
            for (c in 0 until across) {
                val k = (0 until m).lastOrNull { hull[it] <= c } ?: 0
                val p = hull[k]
                val q = hull[min(k + 1, m - 1)]
                net[r * across + c] = if (p >= c || p == q) line[p] else line[p] + (line[q] - line[p]) * (c - p) / (q - p)
            }
        }
        var even = net
        repeat(14) {
            val old = even
            even = FloatArray(old.size) { o ->
                val r = o / across
                val c = o % across
                (old[o] * 2f + old[r * across + max(c - 1, 0)] + old[r * across + min(c + 1, across - 1)] + old[max(r - 1, 0) * across + c] + old[min(r + 1, rows - 1) * across + c]) / 6f
            }
        }
        val soft = FloatArray(n)
        for (v in 0 until n) {
            if (lap[v] <= 0f) continue
            val c = ((skin[v * 3] + wide) / (2f * wide) * (across - 1)).coerceIn(0f, across - 1.001f)
            val r = ((skin[v * 3 + 2] - foot) / step).coerceIn(0f, rows - 1.001f)
            val i = c.toInt()
            val j = r.toInt()
            val a = even[j * across + i] * (1f - c + i) + even[j * across + i + 1] * (c - i)
            val b = even[(j + 1) * across + i] * (1f - c + i) + even[(j + 1) * across + i + 1] * (c - i)
            val behind = skin[v * 3 + 1] + a * (1f - r + j) + b * (r - j)
            val f = lap[v] * ease((0.070f * size - behind) / (0.035f * size))
            skin[v * 3 + 1] -= behind * f
            soft[v] = lap[v]
        }
        // the places between keep up with those that moved
        val calm = asset.fine.links.even(skin, 3, 24, 0.6f)
        for (v in 0 until n) if (soft[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (calm[k] - skin[k]) * soft[v]
    }

    private fun skinLevel(skin: FloatArray): Float {
        var low = Float.MAX_VALUE
        for (v in 0 until n) low = min(low, skin[v * 3 + 2])
        return low
    }

    /** Looks from every vertex straight down for the first surface under it. The hit stays with its triangle, so it follows the muscle whatever that grows to. */
    private fun strike(body: BodyAsset) {
        val belongs = ByteArray(under.size / 3)
        for (p in body.parts) {
            val kind = if (p.name.startsWith("deltoid")) 2 else if (OuterMuscles.ARM.any { p.name.startsWith(it) }) 1 else 0
            belongs.fill(kind.toByte(), p.vertexStart, p.vertexStart + p.vertexCount)
        }
        fun cell(v: Float) = floor(v / STRIKE_CELL).toInt() + 512
        fun key(x: Int, y: Int, z: Int) = (x * 1024 + y) * 1024 + z
        val cells = HashMap<Int, IntList>()
        val tri = body.indices
        for (t in 0 until tri.size / 3) {
            val lo = IntArray(3)
            val hi = IntArray(3)
            for (k in 0 until 3) {
                val a = under[tri[t * 3] * 3 + k]
                val b = under[tri[t * 3 + 1] * 3 + k]
                val c = under[tri[t * 3 + 2] * 3 + k]
                lo[k] = cell(min(a, min(b, c)))
                hi[k] = cell(max(a, max(b, c)))
            }
            for (x in lo[0]..hi[0]) for (y in lo[1]..hi[1]) for (z in lo[2]..hi[2]) cells.getOrPut(key(x, y, z)) { IntList() }.add(t)
        }
        BodyWork.ranges(n) { from, to ->
            for (v in from until to) {
                if (asset.eye[v] || asset.solid[v] >= 1f) continue
                val onArm = asset.armed[v] >= 0.5f
                val dx = -restNormals[v * 3]
                val dy = -restNormals[v * 3 + 1]
                val dz = -restNormals[v * 3 + 2]
                val ox = asset.rest[v * 3] - dx * STRIKE_ABOVE
                val oy = asset.rest[v * 3 + 1] - dy * STRIKE_ABOVE
                val oz = asset.rest[v * 3 + 2] - dz * STRIKE_ABOVE
                var best = STRIKE_ABOVE + STRIKE_BELOW
                var step = 0f
                var last = -1
                while (step < best) {
                    val here = key(cell(ox + dx * step), cell(oy + dy * step), cell(oz + dz * step))
                    step += STRIKE_CELL * 0.4f
                    if (here == last) continue
                    last = here
                    val list = cells[here] ?: continue
                    for (e in 0 until list.size) {
                        val t = list[e]
                        val a = tri[t * 3]
                        val b = tri[t * 3 + 1]
                        val c = tri[t * 3 + 2]
                        val whose = belongs[a].toInt()
                        if (whose != 2 && (whose == 1) != onArm) continue
                        val ax = under[b * 3] - under[a * 3]
                        val ay = under[b * 3 + 1] - under[a * 3 + 1]
                        val az = under[b * 3 + 2] - under[a * 3 + 2]
                        val bx = under[c * 3] - under[a * 3]
                        val by = under[c * 3 + 1] - under[a * 3 + 1]
                        val bz = under[c * 3 + 2] - under[a * 3 + 2]
                        val px = dy * bz - dz * by
                        val py = dz * bx - dx * bz
                        val pz = dx * by - dy * bx
                        val det = ax * px + ay * py + az * pz
                        if (abs(det) < 1e-12f) continue
                        val sx = ox - under[a * 3]
                        val sy = oy - under[a * 3 + 1]
                        val sz = oz - under[a * 3 + 2]
                        val g = (sx * px + sy * py + sz * pz) / det
                        if (g < 0f || g > 1f) continue
                        val qx = sy * az - sz * ay
                        val qy = sz * ax - sx * az
                        val qz = sx * ay - sy * ax
                        val h = (dx * qx + dy * qy + dz * qz) / det
                        if (h < 0f || g + h > 1f) continue
                        val far = (bx * qx + by * qy + bz * qz) / det
                        if (far <= 0f || far >= best) continue
                        best = far
                        hitOn[v * 3] = a
                        hitOn[v * 3 + 1] = b
                        hitOn[v * 3 + 2] = c
                        hitAt[v * 2] = g
                        hitAt[v * 2 + 1] = h
                    }
                }
            }
        }
    }

    private class IntList {
        private var items = IntArray(8)
        var size = 0
            private set

        fun add(v: Int) {
            if (size == items.size) items = items.copyOf(size * 2)
            items[size++] = v
        }

        operator fun get(i: Int) = items[i]
    }

    /** The weight of every spot of a [FatForm], worked out when it is first asked for. */
    private val spots = HashMap<FatSpot, FloatArray>()

    private fun spot(s: FatSpot): FloatArray = spots.getOrPut(s) {
        FloatArray(n) { v ->
            if (asset.eye[v] || !s.all && (asset.kind[v].toInt() == 1) != s.arm) return@FloatArray 0f
            val x = (abs(asset.rest[v * 3]) - s.x) / s.wide
            val y = (asset.rest[v * 3 + 1] - s.y) / s.deep
            val z = (asset.rest[v * 3 + 2] - s.z) / s.high
            exp(-0.5f * (x * x + y * y + z * z))
        }
    }

    /** What the finer forms make of the thickness at every vertex. */
    private fun shares(sex: Float, fat: FatShape): FloatArray {
        val out = FloatArray(n) { 1f }
        fun put(s: FatSpot, by: Float) {
            if (by == 0f) return
            val g = spot(s)
            for (v in 0 until n) out[v] *= max(0.25f, 1f + by * g[v])
        }
        for (s in FatForm.usual) put(s, if (s.all) s.more else s.more * (0.5f + 0.5f * sex))
        for ((form, v) in fat.forms) for (s in form.spots) put(s, if (v > 0f) v * s.more else -v * s.less)
        return out
    }

    private fun spread(places: FloatArray, count: Int, shares: FloatArray): FloatArray {
        val out = FloatArray(count)
        for (v in 0 until count) {
            if (asset.eye[v]) continue
            var sum = 0f
            for (k in 0 until SkinAsset.PLACES) sum += places[asset.site[v * 6 + k].toInt()] * (asset.share[v * 6 + k].toInt() and 0xFF)
            out[v] = sum / 255f * asset.held[v] * shares[v] / 1000f
        }
        return out
    }

    /** Elastic edges press into soft fat, which comes up beside them. */
    private fun press(skin: FloatArray, layer: FloatArray, outfit: SkinOutfit) {
        val normal = normals(skin, asset.fine)
        val rest = asset.rest
        val deep = asset.fine.links.even(
            FloatArray(n) { v ->
                val z = rest[v * 3 + 2]
                // kilopascals of a band under the bust, a waistband, the hem of a leg, and the edges at neck and arms
                val tight = if (z < 0.8f) 0.6f else if (z < 1.08f) 0.5f else if (z < 1.24f) 2.7f else 0.6f
                (0.0004f * tight * layer[v] * 100f).coerceAtMost(0.004f)
            }, 1, 12, 0.5f
        )
        val into = FloatArray(n) { v ->
            val e = if (outfit.woman) max(outfit.shorts[v], asset.bra[v]) else outfit.shorts[v]
            deep[v] * when {
                e <= -0.016f || e >= 0.012f -> 0f
                e < -0.002f -> 0.8f * sin((e + 0.016f) / 0.014f * PI.toFloat())
                else -> -cos((e - 0.005f) / 0.007f * PI.toFloat() / 2f)
            }
        }
        // the dent runs along the edge and does not follow the net
        val even = asset.fine.links.even(into, 1, 2, 0.6f)
        for (v in 0 until n) if (!asset.eye[v]) for (k in v * 3 until v * 3 + 3) skin[k] += normal[k] * even[v]
    }

    /**
     * Pulls the fabric over the parts that are covered: a taut surface that touches the body only where that stands out and spans every hollow, as far off the skin
     * as it is thick; its edges are evened out [hemmed] times and lie [loose] times as far off its edges on limbs beyond those of people. Returns the skin with the clothes behind it, see [SkinOutfit].
     */
    private fun dress(skin: FloatArray, outfit: SkinOutfit, hemmed: Int, loose: Float, spans: Float): FloatArray {
        val inside = FloatArray(n) { v -> if (asset.eye[v]) -1f else if (outfit.woman) max(outfit.shorts[v], asset.bra[v]) else outfit.shorts[v] }
        fun pull(start: FloatArray, on: SkinLevel, body: FloatArray, up: FloatArray, hold: FloatArray, rounds: Int): FloatArray {
            var from = start
            repeat(rounds) {
                val even = on.links.even(from, 3, 1, 0.7f)
                BodyWork.ranges(on.count) { a, b ->
                    for (v in a until b) {
                        val h = hold[v]
                        for (k in v * 3 until v * 3 + 3) even[k] = from[k] + (even[k] - from[k]) * h
                        if (h <= 0f) continue
                        val above = (even[v * 3] - body[v * 3]) * up[v * 3] + (even[v * 3 + 1] - body[v * 3 + 1]) * up[v * 3 + 1] + (even[v * 3 + 2] - body[v * 3 + 2]) * up[v * 3 + 2]
                        if (above < 0f) for (k in 0 until 3) even[v * 3 + k] -= up[v * 3 + k] * above
                    }
                }
                from = even
            }
            return from
        }
        // room for the fabric between the thighs
        for (v in 0 until n) if (abs(asset.rest[v * 3]) > 1e-4f && asset.rest[v * 3 + 2] < CROTCH && inside[v] > -0.02f) {
            val side = if (asset.rest[v * 3] > 0f) 1f else -1f
            val room = 0.0026f * ((inside[v] + 0.02f) / 0.02f).coerceIn(0f, 1f)
            val f = ease((CROTCH - asset.rest[v * 3 + 2]) / 0.05f)
            val x = skin[v * 3] * side
            if (x < room + 6f * SOFT) skin[v * 3] = side * (x + (room + SOFT * ln(1f + exp(((x - room) / SOFT).coerceAtLeast(-30f))) - x) * f)
        }
        val coarse = asset.coarse
        val cage = skin.copyOf(coarse.count * 3)
        // the front of the bra came to rest under tension already
        val front = FloatArray(n) { v ->
            if (!outfit.woman || asset.kind[v].toInt() == 1 || asset.rest[v * 3 + 2] < 1.08f) 0f
            else ease((asset.bra[v] - 0.004f) / (if (asset.rest[v * 3 + 2] < 1.17f) 0.030f else 0.014f)) * ease((0.045f - asset.rest[v * 3 + 1]) / 0.03f) * ease((0.45f - asset.armed[v]) / 0.1f)
        }
        val wide = pull(cage, coarse, cage, normals(cage, coarse), FloatArray(coarse.count) { ((inside[it] + 0.004f) / 0.02f).coerceIn(0f, 1f) * (1f - front[it]) }, SPANS)
        for (i in wide.indices) wide[i] -= cage[i]
        // a span over a very deep furrow follows it a little
        for (v in 0 until coarse.count) {
            val far = sqrt(wide[v * 3] * wide[v * 3] + wide[v * 3 + 1] * wide[v * 3 + 1] + wide[v * 3 + 2] * wide[v * 3 + 2])
            val most = if (outfit.woman && asset.bra[v] > 0f) FREE + spans else FREE
            if (far > most) (most + (far - most) * 0.5f).let { for (k in v * 3 until v * 3 + 3) wide[k] *= it / far }
        }
        val moved = asset.subdivision.apply(wide)
        val links = asset.fine.links
        // the surface the fabric lies on, a little beyond its edge too
        val up = normals(skin, asset.fine)
        val ground = FloatArray(n * 3) { if (inside[it / 3] > -REACH) skin[it] + up[it] * FABRIC else skin[it] }
        val hold = FloatArray(n) { ((inside[it] + 0.010f) / 0.012f).coerceIn(0f, 1f) }
        val taut = pull(FloatArray(n * 3) { ground[it] + moved[it] * hold[it / 3] }, asset.fine, ground, up, hold, 8).copyOf()
        if (outfit.woman) {
            // what is soft gives way to the fabric and leaves no waves in it
            val much = FloatArray(n) { v -> front[v] * ease((asset.bra[v] - 0.008f) / 0.022f) * ease((1.335f - asset.rest[v * 3 + 2]) / 0.03f) }
            val even = links.even(taut, 3, 12, 0.6f)
            for (v in 0 until n) if (much[v] > 0f) for (k in v * 3 until v * 3 + 3) taut[k] += (even[k] - taut[k]) * much[v]
            slide(taut, much)
            // the valley in the middle stays, a seam holds the fabric down there
            span(taut, FloatArray(n) { v -> much[v] * ease((abs(asset.rest[v * 3]) - 0.030f) / 0.035f) })
            val fresh = links.even(taut, 3, 10, 0.6f)
            for (v in 0 until n) if (much[v] > 0f) for (k in v * 3 until v * 3 + 3) taut[k] += (fresh[k] - taut[k]) * much[v]
            slide(taut, much)
            // the ground of the valley is narrower than such a patch
            for (v in 0 until n) much[v] *= ease((abs(taut[v * 3]) - 0.012f) / 0.020f)
            repeat(3) { fair(taut, much) }
        }
        // between the legs it is a film from one thigh to the other, and over the cleft of the seat from one side to the other
        fun film(on: IntArray, much: FloatArray, times: Int) {
            val next = FloatArray(on.size * 3)
            repeat(times) {
                for ((i, v) in on.withIndex()) for (k in 0 until 3) {
                    var sum = 0f
                    for (e in links.start[v] until links.start[v + 1]) sum += taut[links.next[e] * 3 + k]
                    next[i * 3 + k] = taut[v * 3 + k] + (sum / (links.start[v + 1] - links.start[v]) - taut[v * 3 + k]) * 0.7f * much[v]
                }
                for ((i, v) in on.withIndex()) for (k in 0 until 3) taut[v * 3 + k] = next[i * 3 + k]
            }
        }
        film(forked, fork, FILM)
        film(cleaved, cleave, 4 * FILM)
        clothNormals = normals(taut, asset.fine)
        val out = skin.copyOf(outfit.count * 3)
        // the skin that is drawn under the fabric gives way to it, but not where it meets the hem
        for (v in 0 until n) if (inside[v] > 0f && (inside[v] > 0.004f || (links.start[v] until links.start[v + 1]).all { inside[links.next[it]] > 0f })) {
            for (k in v * 3 until v * 3 + 3) out[k] -= up[k] * TUCK * loose
        }
        fun between(from: FloatArray, c: Int, k: Int) = from[outfit.from[c] * 3 + k] * (1f - outfit.share[c]) + from[outfit.to[c] * 3 + k] * outfit.share[c]
        for (c in 0 until outfit.rim) for (k in 0 until 3) out[(n + c) * 3 + k] = between(taut, c, k)
        // a hem under tension runs straight: it slides along the skin, or comes off it over a furrow, until it does
        val hems = outfit.cut.size
        val way = FloatArray(hems * 3)
        val start = FloatArray(hems * 3)
        for (h in 0 until hems) {
            val c = outfit.cut[h]
            var l = 0f
            for (k in 0 until 3) {
                start[h * 3 + k] = out[(n + c) * 3 + k]
                way[h * 3 + k] = between(up, c, k).also { l += it * it }
            }
            for (k in h * 3 until h * 3 + 3) way[k] /= sqrt(l).coerceAtLeast(1e-6f)
        }
        var line = start
        repeat(STRAIGHTENED) {
            val next = FloatArray(line.size)
            for (h in 0 until hems) {
                val a = outfit.before[h] * 3
                val b = outfit.after[h] * 3
                var off = 0f
                for (k in 0 until 3) {
                    next[h * 3 + k] = (line[h * 3 + k] * 2f + line[a + k] + line[b + k]) / 4f
                    off += (next[h * 3 + k] - start[h * 3 + k]) * way[h * 3 + k]
                }
                if (off < 0f) for (k in 0 until 3) next[h * 3 + k] -= way[h * 3 + k] * off
            }
            line = next
        }
        // the fabric behind the hem goes along with it, less and less
        var shift = FloatArray(outfit.rim * 3)
        val fixed = BooleanArray(outfit.rim)
        for (h in 0 until hems) {
            var far = 0f
            for (k in h * 3 until h * 3 + 3) far += (line[k] - start[k]) * (line[k] - start[k])
            val keep = min(1f, SLIDES / sqrt(far).coerceAtLeast(1e-9f))
            val c = outfit.cut[h]
            fixed[c] = true
            for (k in 0 until 3) shift[c * 3 + k] = (line[h * 3 + k] - start[h * 3 + k]) * keep
        }
        repeat(12) {
            val next = shift.copyOf()
            for (c in 0 until outfit.rim) {
                if (fixed[c]) continue
                val count = outfit.clothStart[c + 1] - outfit.clothStart[c]
                if (count == 0) continue
                for (k in 0 until 3) {
                    var sum = 0f
                    for (e in outfit.clothStart[c] until outfit.clothStart[c + 1]) sum += shift[outfit.clothNext[e] * 3 + k]
                    next[c * 3 + k] = sum / count * 0.98f
                }
            }
            shift = next
        }
        for (c in 0 until outfit.rim) {
            val f = if (fixed[c]) 1f else (1f - outfit.edge[n + c] / 0.025f).coerceIn(0f, 1f)
            if (f <= 0f) continue
            var off = 0f
            for (k in 0 until 3) off += shift[c * 3 + k] * between(up, c, k)
            for (k in 0 until 3) out[(n + c) * 3 + k] += (shift[c * 3 + k] - between(up, c, k) * min(0f, off)) * f
        }
        // once more along the hem, now that it is where it belongs
        var even = FloatArray(hems * 3) { out[(n + outfit.cut[it / 3]) * 3 + it % 3] }
        repeat(hemmed) {
            even = FloatArray(even.size) { i -> (even[i] * 2f + even[outfit.before[i / 3] * 3 + i % 3] + even[outfit.after[i / 3] * 3 + i % 3]) / 4f }
        }
        for (h in 0 until hems) {
            val c = outfit.cut[h]
            var above = 0f
            for (k in 0 until 3) above += (even[h * 3 + k] - between(skin, c, k)) * way[h * 3 + k]
            for (k in 0 until 3) out[(n + c) * 3 + k] = even[h * 3 + k] + way[h * 3 + k] * max(0f, HEM_LEAST * loose - above)
        }
        // the foot of the rim stands on the skin
        for (h in 0 until hems) {
            val c = outfit.cut[h]
            var high = 0f
            for (k in 0 until 3) high += (out[(n + c) * 3 + k] - between(skin, c, k)) * way[h * 3 + k]
            for (k in 0 until 3) {
                val p = out[(n + c) * 3 + k]
                out[(n + outfit.rim + h) * 3 + k] = p
                out[(n + outfit.rim + hems + h) * 3 + k] = p - way[h * 3 + k] * (high + 0.0008f)
            }
        }
        return out
    }

    /** Spaces the places of [x] evenly where [much] is more than 0: they move along the surface only, so its form stays and small cells open up. */
    private fun slide(x: FloatArray, much: FloatArray) {
        val links = asset.fine.links
        val at = (0 until n).filter { much[it] > 0f }.toIntArray()
        val next = FloatArray(at.size * 3)
        var up = FloatArray(0)
        repeat(110) { round ->
            if (round % 10 == 0) up = links.even(normals(x, asset.fine), 3, 5, 0.6f)
            val now = up
            BodyWork.ranges(at.size) { from, to ->
                for (i in from until to) {
                    val v = at[i]
                    val o = v * 3
                    var a = 0f
                    var b = 0f
                    var c = 0f
                    for (e in links.start[v] until links.start[v + 1]) {
                        val u = links.next[e] * 3
                        a += x[u] - x[o]
                        b += x[u + 1] - x[o + 1]
                        c += x[u + 2] - x[o + 2]
                    }
                    val high = (a * now[o] + b * now[o + 1] + c * now[o + 2]) / (now[o] * now[o] + now[o + 1] * now[o + 1] + now[o + 2] * now[o + 2]).coerceAtLeast(1e-6f)
                    val by = 0.6f * much[v] / (links.start[v + 1] - links.start[v]).coerceAtLeast(1)
                    next[i * 3] = (a - now[o] * high) * by
                    next[i * 3 + 1] = (b - now[o + 1] * high) * by
                    next[i * 3 + 2] = (c - now[o + 2] * high) * by
                }
            }
            for ((i, v) in at.withIndex()) for (k in 0 until 3) x[v * 3 + k] += next[i * 3 + k]
        }
    }

    /**
     * Takes the fabric [x] straight over every hollow where [much] is more than 0. It is enough that a place is hollow in one direction: it comes up to the line
     * between the two neighbours across it, one that stands out stays.
     */
    private fun span(x: FloatArray, much: FloatArray) {
        val links = asset.fine.links
        val at = (0 until n).filter { much[it] > 0f }.toIntArray()
        // the neighbours that lie across from each other
        val across = Array(at.size) { i ->
            val o = at[i] * 3
            val out = ArrayList<Int>()
            val from = links.start[at[i]]
            val to = links.start[at[i] + 1]
            for (e in from until to) for (g in e + 1 until to) {
                val p = links.next[e] * 3
                val q = links.next[g] * 3
                var dot = 0f
                var a = 0f
                var b = 0f
                for (k in 0 until 3) {
                    val c = x[p + k] - x[o + k]
                    val d = x[q + k] - x[o + k]
                    dot += c * d
                    a += c * c
                    b += d * d
                }
                if (dot < -0.75f * sqrt(a * b)) {
                    out += p
                    out += q
                }
            }
            out.toIntArray()
        }
        val next = FloatArray(at.size)
        var up = FloatArray(0)
        repeat(SPANNED) { round ->
            if (round % 40 == 0) up = normals(x, asset.fine)
            val now = up
            BodyWork.ranges(at.size) { from, to ->
                for (i in from until to) {
                    val o = at[i] * 3
                    val pair = across[i]
                    var most = 0f
                    for (g in pair.indices step 2) {
                        var a = 0f
                        var b = 0f
                        var high = 0f
                        var other = 0f
                        for (k in 0 until 3) {
                            val c = x[pair[g] + k] - x[o + k]
                            val d = x[pair[g + 1] + k] - x[o + k]
                            a += c * c
                            b += d * d
                            high += c * now[o + k]
                            other += d * now[o + k]
                        }
                        a = sqrt(a)
                        b = sqrt(b)
                        // where the net is very fine it takes small steps
                        most = max(most, min((high * b + other * a) / (a + b).coerceAtLeast(1e-6f), 0.2f * min(a, b)))
                    }
                    next[i] = most * much[at[i]]
                }
            }
            for ((i, v) in at.withIndex()) for (k in v * 3 until v * 3 + 3) x[k] += now[k] * next[i]
        }
    }

    /**
     * Lays every place of [x] where [much] is more than 0 on the smooth curved patch that fits all round it best. That goes by distance and not by the net, whose
     * cells are small and uneven in places and very long in others.
     */
    private fun fair(x: FloatArray, much: FloatArray) {
        val near = (0 until n).filter { front(it) }.toIntArray()
        val at = near.filter { much[it] > 0f }.toIntArray()
        val up = normals(x, asset.fine)
        val area = areas(x)
        val cells = HashMap<Long, ArrayList<Int>>()
        fun cell(a: Float) = floor(a / PATCH).toLong() + 512L
        fun key(a: Long, b: Long, c: Long) = (a shl 40) or (b shl 20) or c
        for (v in near) cells.getOrPut(key(cell(x[v * 3]), cell(x[v * 3 + 1]), cell(x[v * 3 + 2]))) { ArrayList() } += v
        val far = FloatArray(at.size)
        BodyWork.ranges(at.size) { from, to ->
            val m = Array(6) { DoubleArray(7) }
            val row = DoubleArray(6)
            for (i in from until to) {
                val v = at[i] * 3
                val nx = up[v]
                val ny = up[v + 1]
                val nz = up[v + 2]
                // two directions along the surface
                val l = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f)
                val ax = -ny / l
                val ay = nx / l
                val bx = -nz * ay
                val by = nz * ax
                val bz = nx * ay - ny * ax
                for (r in m) r.fill(0.0)
                val cx = cell(x[v])
                val cy = cell(x[v + 1])
                val cz = cell(x[v + 2])
                for (p in cx - 1..cx + 1) for (q in cy - 1..cy + 1) for (r in cz - 1..cz + 1) for (u in cells[key(p, q, r)] ?: continue) {
                    val dx = x[u * 3] - x[v]
                    val dy = x[u * 3 + 1] - x[v + 1]
                    val dz = x[u * 3 + 2] - x[v + 2]
                    val d = dx * dx + dy * dy + dz * dz
                    val facing = up[u * 3] * nx + up[u * 3 + 1] * ny + up[u * 3 + 2] * nz
                    if (d > PATCH * PATCH || facing < 0.4f) continue
                    val w = (1f - d / (PATCH * PATCH)).let { it * it } * area[u].toDouble()
                    val a = ((dx * ax + dy * ay) / PATCH).toDouble()
                    val b = ((dx * bx + dy * by + dz * bz) / PATCH).toDouble()
                    row[0] = 1.0
                    row[1] = a
                    row[2] = b
                    row[3] = a * a
                    row[4] = a * b
                    row[5] = b * b
                    val h = (dx * nx + dy * ny + dz * nz).toDouble()
                    for (g in 0..5) {
                        for (k in 0..5) m[g][k] += w * row[g] * row[k]
                        m[g][6] += w * row[g] * h
                    }
                }
                far[i] = middle(m)
            }
        }
        for ((i, v) in at.withIndex()) for (k in 0 until 3) x[v * 3 + k] += up[v * 3 + k] * far[i] * much[v]
    }

    private fun front(v: Int): Boolean = asset.bra[v] > -0.01f && asset.rest[v * 3 + 1] < 0.06f && asset.kind[v].toInt() != 1

    /** The first unknown of the six equations [m], 0 where they do not say enough. */
    private fun middle(m: Array<DoubleArray>): Float {
        val whole = m[0][0]
        if (whole <= 0.0) return 0f
        for (i in 0..5) m[i][i] += whole * 1e-6
        for (i in 5 downTo 1) for (r in 0 until i) {
            val f = m[r][i] / m[i][i]
            for (k in 0 until i) m[r][k] -= f * m[i][k]
            m[r][6] -= f * m[i][6]
        }
        return (m[0][6] / m[0][0]).toFloat()
    }

    /** The normals of the skin and of the clothes on it. */
    private fun normals(skin: FloatArray, all: FloatArray, outfit: SkinOutfit): FloatArray {
        val out = normals(skin, asset.fine).copyOf(all.size)
        val t = outfit.triangles
        val rims = n + outfit.rim
        // the fabric is lit as the whole surface it was cut from
        for (c in 0 until outfit.rim) for (k in 0 until 3) {
            out[(n + c) * 3 + k] = clothNormals[outfit.from[c] * 3 + k] * (1f - outfit.share[c]) + clothNormals[outfit.to[c] * 3 + k] * outfit.share[c]
        }
        for (i in 0 until t.size / 3) {
            val a = t[i * 3] * 3
            if (a < rims * 3) continue
            val b = t[i * 3 + 1] * 3
            val c = t[i * 3 + 2] * 3
            val ux = all[b] - all[a]
            val uy = all[b + 1] - all[a + 1]
            val uz = all[b + 2] - all[a + 2]
            val vx = all[c] - all[a]
            val vy = all[c + 1] - all[a + 1]
            val vz = all[c + 2] - all[a + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            for (k in 0 until 3) {
                val at = t[i * 3 + k] * 3
                out[at] += x
                out[at + 1] += y
                out[at + 2] += z
            }
        }
        for (v in n until all.size / 3) {
            val l = sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]).coerceAtLeast(1e-12f)
            for (k in v * 3 until v * 3 + 3) out[k] /= l
        }
        return out
    }

    private fun report(fat: FatShape, mass: FatMass, layer: FloatArray, area: FloatArray, sex: Float, bust: Float): FatReport {
        val by = FloatArray(4)
        by[2] = 2f * bust * FatModel.BUST_FAT / 1000f
        val places = FloatArray(FatSite.entries.size)
        val counted = FloatArray(places.size)
        for (v in 0 until n) {
            val volume = layer[v] * area[v]
            for (k in 0 until SkinAsset.PLACES) {
                val s = asset.site[v * 6 + k].toInt()
                val own = (asset.share[v * 6 + k].toInt() and 0xFF) / 255f
                val w = volume * own
                // the thickness of a place is taken where it is nothing else
                val core = area[v] * own * own * own
                places[s] += layer[v] * 1000f * core
                counted[s] += core
                val place = FatSite.entries[s]
                val rest = SPLIT[place]
                if (rest == null) by[region(place)] += w else {
                    by[region(place)] += w * rest
                    by[2] += w * (1f - rest)
                }
            }
        }
        for (s in places.indices) places[s] /= counted[s].coerceAtLeast(1e-12f)
        val all = by.sum().coerceAtLeast(1e-9f)
        for (i in by.indices) by[i] = by[i] / all * mass.underSkin + WITHIN[i] * mass.within
        by[2] += mass.organs
        val lean = FloatArray(4) { i -> (LEAN_MAN[i] + (LEAN_WOMAN[i] - LEAN_MAN[i]) * sex) * mass.lean }
        return FatReport(fat, mass, places, by, lean, bust)
    }

    private fun region(s: FatSite): Int = when (s) {
        FatSite.SHOULDER, FatSite.TRICEPS, FatSite.BICEPS, FatSite.FOREARM, FatSite.HAND -> 0
        FatSite.BUTTOCK, FatSite.HIP, FatSite.FRONT_THIGH, FatSite.INNER_THIGH, FatSite.BACK_THIGH, FatSite.KNEE, FatSite.CALF, FatSite.SHIN, FatSite.FOOT -> 1
        FatSite.CHEEK, FatSite.CHIN, FatSite.HEAD -> 3
        else -> 2
    }

    private fun normals(p: FloatArray, on: SkinLevel): FloatArray {
        val out = FloatArray(p.size)
        val quads = on.quads
        for (q in 0 until quads.size / 4) {
            val a = quads[q * 4] * 3
            val b = quads[q * 4 + 1] * 3
            val c = quads[q * 4 + 2] * 3
            val d = quads[q * 4 + 3] * 3
            val ux = p[c] - p[a]
            val uy = p[c + 1] - p[a + 1]
            val uz = p[c + 2] - p[a + 2]
            val vx = p[d] - p[b]
            val vy = p[d + 1] - p[b + 1]
            val vz = p[d + 2] - p[b + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            for (k in 0 until 4) {
                val at = quads[q * 4 + k] * 3
                out[at] += x
                out[at + 1] += y
                out[at + 2] += z
            }
        }
        for (v in 0 until p.size / 3) {
            val l = sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]).coerceAtLeast(1e-12f)
            for (k in v * 3 until v * 3 + 3) out[k] /= l
        }
        return out
    }

    /** The part of the surface that belongs to each vertex, in square metres. */
    private fun areas(p: FloatArray): FloatArray {
        val out = FloatArray(n)
        val quads = asset.quads
        for (q in 0 until quads.size / 4) {
            val a = quads[q * 4] * 3
            val b = quads[q * 4 + 1] * 3
            val c = quads[q * 4 + 2] * 3
            val d = quads[q * 4 + 3] * 3
            val ux = p[c] - p[a]
            val uy = p[c + 1] - p[a + 1]
            val uz = p[c + 2] - p[a + 2]
            val vx = p[d] - p[b]
            val vy = p[d + 1] - p[b + 1]
            val vz = p[d + 2] - p[b + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            val s = sqrt(x * x + y * y + z * z) / 8f
            for (k in 0 until 4) if (!asset.eye[quads[q * 4 + k]]) out[quads[q * 4 + k]] += s
        }
        return out
    }

    /** Cubic metres inside the surface. */
    private fun volume(p: FloatArray, on: SkinLevel): Float {
        val quads = on.quads
        return BodyWork.parts(quads.size / 4) { _, from, to ->
            var sum = 0.0
            for (q in from until to) {
                val a = quads[q * 4] * 3
                val c = quads[q * 4 + 2] * 3
                for (o in 1..3 step 2) {
                    // both halves share the diagonal from a to c
                    val b = quads[q * 4 + o] * 3
                    val cx = p[b + 1] * p[c + 2] - p[b + 2] * p[c + 1]
                    val cy = p[b + 2] * p[c] - p[b] * p[c + 2]
                    val cz = p[b] * p[c + 1] - p[b + 1] * p[c]
                    val six = p[a] * cx + p[a + 1] * cy + p[a + 2] * cz
                    sum += if (o == 1) six else -six
                }
            }
            sum
        }.sum().toFloat() / 6f
    }

    private companion object {
        /** How often the whole is gone through to have the tapes on the outside, and the litres of air in it. */
        const val PASSES = 2
        const val AIR = 1.2f

        /** Half the breadth of the level front of the shorts. */
        const val LAP_WIDE = 0.125f

        /** From how far outside the skin the muscles are looked for: first, when it lies on them, and when it is done, metres. */
        const val FAR = 0.070f
        const val MIDDLE = 0.030f
        const val NEAR = 0.014f

        /** The cells the resting model is looked through in, and how far outside and inside the skin, metres. */
        const val STRIKE_CELL = 0.012f
        const val STRIKE_ABOVE = 0.012f
        const val STRIKE_BELOW = 0.026f

        /** How gently the legs meet, and below what height, metres. */
        const val SOFT = 0.002f
        const val CROTCH = 0.79f

        /** Rounds of pulling the fabric taut, its thickness, and how far beyond its edge that is given to the skin, metres. */
        const val SPANS = 120
        const val FREE = 0.012f
        const val FILM = 60

        /** How much of the cuts between the muscles the light sees. */
        /** How often the relief is evened out along the muscles: about 15 mm, which leaves a belly as it is. */
        const val GRAIN = 17
        const val CRISP = 0.8f

        /** What of a cut is only grit, m, and how far light may turn over an edge. */
        const val GRIT = 0.00025f
        const val MOST_TILT = 0.45f

        /** How much of the small forms goes where they are only a tangle. */
        const val EVEN = 0.9f
        const val NECKED = 160
        const val FABRIC = 0.0022f
        const val REACH = 0.014f

        /** Rounds of straightening a hem and how far it may slide for that, metres. */
        const val STRAIGHTENED = 60
        const val SLIDES = 0.008f
        const val HEMMED = 10

        /** The rounds of taking the fabric over hollows. */
        const val SPANNED = 180

        /** How far round it a place of the bra looks for the form it belongs to, metres. */
        const val PATCH = 0.026f

        /** From this waist or hips on the surface gets more vertices, centimetres for the average man's height. */
        const val STRETCHED = 125f
        const val HEM_LEAST = 0.0012f

        /** How far the skin gives way under the fabric, metres. */
        const val TUCK = 0.005f

        /** Rounds that even the cloth over limbs beyond people, how often their legs are brought to the tape, and where the knee is. */
        const val SPREAD = 60f
        const val REACHES = 3
        const val KNEE = 0.48f

        /** Where the belly is roundest. */
        const val BELLY_Z = 1.03f
        const val NAVEL_Z = 1.022f

        /** Held off the muscles this far by what is between the organs, the skin no longer goes by them, metres. */
        const val HELD_OFF = 0.012f

        /** A scan cuts the leg off at a slant through the hip: this much of these places is leg, the rest trunk. */
        val SPLIT = mapOf(FatSite.BUTTOCK to 0.55f, FatSite.HIP to 0.7f)

        /** Arms, legs, trunk, head: where the fat within muscles and organs is, and the lean weight of men and women in the scans of NHANES. */
        val WITHIN = floatArrayOf(0.13f, 0.40f, 0.41f, 0.06f)
        val LEAN_MAN = floatArrayOf(0.127f, 0.317f, 0.496f, 0.060f)
        val LEAN_WOMAN = floatArrayOf(0.103f, 0.317f, 0.510f, 0.070f)
    }
}
