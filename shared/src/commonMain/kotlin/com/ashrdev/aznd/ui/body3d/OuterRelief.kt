package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * What the muscles make of the skin over them. The skin lies on the deformed model itself, as far off as skin and fat are thick there; a layer of fat lets of every
 * form through what a layer of its thickness does: wide ones nearly whole, narrow ones hardly.
 */
internal class OuterRelief(private val asset: SkinAsset, private val muscles: OuterMuscles, private val open: FloatArray, private val bare: FloatArray) {
    private val n = asset.count
    private val fine = Blur(asset.rest, asset.fine)
    private val coarse = Blur(asset.cage, asset.coarse)

    /** The front of the belly, where the sheath draws the skin into every cut. */
    val belly = FloatArray(n) { v ->
        (0 until SkinAsset.PLACES).sumOf { k ->
            val site = FatSite.entries[asset.site[v * SkinAsset.PLACES + k].toInt()]
            if (site == FatSite.UPPER_ABDOMEN || site == FatSite.LOWER_ABDOMEN) (asset.share[v * SkinAsset.PLACES + k].toInt() and 0xFF) / 255.0 else 0.0
        }.toFloat()
    }

    /** The back between the shoulder blades and beside them, where flat muscles end in steps on each other. */
    private val back = FloatArray(n) { v ->
        if (asset.armed[v] > 0.5f) 0f else {
            val x = abs(asset.rest[v * 3])
            val z = asset.rest[v * 3 + 2]
            0.75f * OuterBody.ease((asset.rest[v * 3 + 1] - 0.03f) / 0.03f) * OuterBody.ease((x - 0.025f) / 0.03f) * OuterBody.ease((z - 1.16f) / 0.05f) * OuterBody.ease((1.40f - z) / 0.05f)
        }
    }

    /** Evens out over a distance whatever the spacing of the vertices is. */
    private class Blur(rest: FloatArray, level: SkinLevel) {
        private val links = level.links
        private val spacing = FloatArray(level.count) { v ->
            var sum = 0f
            for (e in links.start[v] until links.start[v + 1]) {
                val u = links.next[e] * 3
                val x = rest[u] - rest[v * 3]
                val y = rest[u + 1] - rest[v * 3 + 1]
                val z = rest[u + 2] - rest[v * 3 + 2]
                sum += sqrt(x * x + y * y + z * z)
            }
            sum / max(1, links.start[v + 1] - links.start[v])
        }
        private val usual = if (level.detail == 1) 0.0112f else 0.0056f
        private val share = FloatArray(level.count) { 0.5f * (max(spacing[it], 1e-4f) / usual).pow(-2f).coerceIn(0.05f, 1.6f) }

        /** [x] evened out over [far] metres. */
        fun over(x: FloatArray, far: Float): FloatArray {
            var from = x
            var to = FloatArray(x.size)
            repeat(ceil((far / usual) * (far / usual) * 2f).toInt()) { round ->
                val old = from
                val new = to
                BodyWork.ranges(x.size) { a, b ->
                    for (v in a until b) {
                        val end = links.start[v + 1]
                        val start = links.start[v]
                        if (end == start) {
                            new[v] = old[v]
                            continue
                        }
                        var sum = 0f
                        for (e in start until end) sum += old[links.next[e]]
                        new[v] = old[v] + (sum / (end - start) - old[v]) * share[v]
                    }
                }
                from = new
                to = if (round == 0) FloatArray(x.size) else old
            }
            return from
        }
    }

    /**
     * How far the first muscle is above every vertex of [skin] along [up], seen from [above] metres outside, NaN where there is none; one that is far from all round it
     * belongs to something else. The cuts between muscles are deeper the more [large] these are, from 0 for those of most people to 1. [whole] is where every bit of
     * the place counts, not its middle alone.
     */
    fun height(skin: FloatArray, up: FloatArray, points: FloatArray, above: Float, large: Float = 0f, whole: FloatArray? = null): FloatArray {
        val out = muscles.height(skin, up, points, above, whole, CUT * (1f + 1.2f * large))
        val even = fine.over(filled(out), 0.012f)
        return FloatArray(n) { if (abs(out[it] - even[it]) > ODD * (1f + 2f * large)) Float.NaN else out[it] }
    }

    /** What the skin has to go out where a bone or muscle [height] above it comes nearer than the thickness of skin. */
    fun clear(height: FloatArray): FloatArray =
        fine.over(FloatArray(n) { if (height[it].isNaN()) 0f else (height[it] + LEAST).coerceIn(0f, 0.012f) }, 0.004f).let { FloatArray(n) { v -> if (height[v].isNaN()) it[v] else max(it[v], height[v] + LEAST) } }.let { fine.over(it, 0.004f) }

    /** Of the muscles [height] above the skin only what is narrow: their bellies and the cuts between them, without the form of the body. */
    fun cuts(height: FloatArray): FloatArray {
        val whole = filled(height)
        val near = fine.over(whole, 0.0035f)
        val far = fine.over(near, 0.016f)
        return FloatArray(n) { (near[it] - far[it]).coerceIn(-0.006f, 0.004f) }
    }

    /**
     * What the skin still lacks of the muscles [height] above it to lie on them like a film: it goes over every belly, down between them as far as a ball of skin fits,
     * and [fat] takes the edges off. Where it is [taut] it spans the gaps between thin strips and shows only what is wide. Without the form of the body, which the skin has already.
     */
    fun wrapped(height: FloatArray, fat: FloatArray, taut: FloatArray): FloatArray {
        val links = asset.fine.links
        var x = filled(height)
        fun reach(sign: Float) = repeat(FITS) {
            val old = x
            val new = FloatArray(n)
            BodyWork.ranges(n) { a, b ->
                for (v in a until b) {
                    var most = old[v] * sign
                    for (e in links.start[v] until links.start[v + 1]) {
                        val u = links.next[e]
                        val dx = asset.rest[u * 3] - asset.rest[v * 3]
                        val dy = asset.rest[u * 3 + 1] - asset.rest[v * 3 + 1]
                        val dz = asset.rest[u * 3 + 2] - asset.rest[v * 3 + 2]
                        most = max(most, old[u] * sign - (dx * dx + dy * dy + dz * dz) / BALL)
                    }
                    new[v] = most * sign
                }
            }
            x = new
        }
        reach(1f)
        reach(-1f)
        val near = fine.over(x, 0.0042f)
        val soft = fine.over(near, 0.010f)
        val far = fine.over(near, 0.034f)
        // over strips the skin goes from one top to the next
        var tops = soft
        repeat(3) { val even = fine.over(tops, 0.012f); tops = FloatArray(n) { max(even[it], tops[it] - 0.0004f) } }
        val sheet = fine.over(tops, 0.014f)
        return FloatArray(n) { v ->
            val lean = exp(-fat[v] / 0.0060f)
            val wide = soft[v] + (sheet[v] - soft[v]) * taut[v]
            ((near[v] - soft[v]) * lean * (1f - taut[v]) + (wide - far[v]) * exp(-fat[v] / 0.0140f)).coerceIn(-0.008f, 0.006f)
        }
    }

    /** The heights with the gaps filled from what is beside them. */
    fun filled(height: FloatArray): FloatArray {
        var x = FloatArray(n) { if (height[it].isNaN()) 0f else height[it] }
        val known = FloatArray(n) { if (height[it].isNaN()) 0f else 1f }
        var w = known
        val links = asset.fine.links
        repeat(12) {
            val a = links.even(FloatArray(n) { v -> x[v] * w[v] }, 1, 1, 0.8f)
            val b = links.even(w, 1, 1, 0.8f)
            x = FloatArray(n) { v -> if (known[v] == 1f) height[v] else if (b[v] > 1e-4f) a[v] / b[v] else 0f }
            w = FloatArray(n) { v -> if (known[v] == 1f) 1f else b[v] }
        }
        return x
    }

    /** How far the skin goes out, or in, to lie [thick] metres over the muscles [height] above it, as far as only the wide forms of the body go. */
    fun settle(height: FloatArray, thick: FloatArray): FloatArray {
        val known = FloatArray(n) { if (height[it].isNaN()) 0f else 1f }
        val sum = coarseOf(fine.over(FloatArray(n) { if (known[it] == 0f) 0f else height[it] + thick[it] }, 0.006f), WIDE)
        val all = coarseOf(fine.over(known, 0.006f), WIDE)
        return FloatArray(n) { sum[it] / max(all[it], 0.25f) * exp(TURN * thick[it] / BROAD) * (1f - OuterBody.ease((thick[it] - DEEP) / DEEP)) }
    }

    /**
     * What the finer forms of the muscles, [height] above the skin, come to on the outside of [cover] metres of skin and fat. Between [large] ones the skin goes down
     * into the cuts instead of over them, as far as fat does not fill them.
     */
    fun through(height: FloatArray, cover: FloatArray, large: Float): FloatArray {
        // skin is under tension: it goes over a furrow in a soft curve and spans a pit where many ends meet
        val whole = filled(height)
        val span = fine.over(whole, 0.011f)
        val wider = fine.over(span, 0.022f)
        val shown = FloatArray(n) { open[it] + (1f - open[it]) * 0.75f * large * bare[it] }
        val level = FloatArray(n) { back[it] * (1f - 0.8f * large) }
        val deepest = DEEPEST * (1f + 1.2f * large)
        val taut = FloatArray(n) { v ->
            val full = OuterBody.ease((cover[v] - OuterRelief.SKIN) / FILLED)
            val spans = BRIDGES * (1f - 0.8f * belly[v]) * (1f - (1f - full) * (0.55f + 0.40f * large))
            val deep = max(0f, span[v] - whole[v])
            // the skin turns back before it reaches the ground of a gap
            val x = span[v] + max(0f, whole[v] - span[v]) - deepest * (1f - exp(-(1f - spans) * deep / deepest))
            // and fat fills them
            x + max(max(1f - shown[v], level[v]), full * (1f - 0.5f * belly[v])) * max(0f, wider[v] - x)
        }
        val fresh = fine.over(taut, 0.005f - 0.0012f * large)
        val calm = fine.over(fresh, 0.010f)
        val a = FloatArray(n) { fresh[it] + (calm[it] - fresh[it]) * level[it] }
        val b = fine.over(a, 0.008f)
        val c = coarseOf(b, WIDE)
        return FloatArray(n) { v ->
            // the skin itself bends into a cut as wide as those between large muscles
            val t = cover[v] - 0.8f * SKIN * large
            val x = a[v] - b[v]
            // a cut is narrower than the mesh and loses most of its depth on it, which it gets back here
            val fine = if (x >= 0f) x else -deepest * (1f - exp(x * (1f + CUTS * (0.45f + 0.55f * large) * (1f - belly[v])) / deepest))
            fine * shown[v] * exp(TURN * t / NARROW) + (b[v] - c[v]).let { if (it < 0f) it * (1f + 0.6f * large) else it } * sqrt(shown[v]) * exp(TURN * t / MIDDLE)
        }
    }

    private fun coarseOf(x: FloatArray, far: Float): FloatArray {
        val even = coarse.over(x.copyOf(asset.cageCount), far)
        val three = asset.subdivision.apply(FloatArray(asset.cageCount * 3) { if (it % 3 == 0) even[it / 3] else 0f })
        return FloatArray(n) { three[it * 3] }
    }

    companion object {
        /** The skin itself, metres. */
        const val SKIN = 0.0015f

        /** The ball that has to fit between two muscles for the skin to go in there: its size, m, and in how many steps over the mesh it is laid. */
        private const val BALL = 0.040f
        private const val FITS = 3

        /** A hit that is this far from what is round it says nothing, metres. */
        private const val ODD = 0.012f

        /** Skin at its thinnest and what is right under it, metres. */
        private const val LEAST = 0.0025f

        /** How much of a narrow furrow the skin leaves empty. */
        private const val BRIDGES = 0.8f

        /** How deep a cut between two muscles counts, metres. */
        private const val CUT = 0.009f

        /** What a cut lost on the mesh. */
        private const val CUTS = 3.5f

        /** As far as skin goes down between two muscles, metres. */
        private const val DEEPEST = 0.008f

        /** Fat this thick levels the furrows between the muscles, metres. */
        private const val FILLED = 0.008f

        /** Under more fat than this the muscles say less and less about the form, and under twice as much nothing, metres. */
        private const val DEEP = 0.018f

        /** From where on a form is one of the body and no relief, and the lengths of the forms in the three bands, metres. */
        private const val WIDE = 0.030f
        private const val NARROW = 0.044f
        private const val MIDDLE = 0.090f
        private const val BROAD = 0.200f
        private const val TURN = -2f * PI.toFloat()
    }
}
