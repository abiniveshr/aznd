package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Skin is stretched over the front of the belly and held by a layer of tissue: it does not go down to the bottom of the gaps between the blocks of the abs. What sinks in
 * there eases in from far out, and how deep it can go follows the fat over it, the height on the belly and the lines that were chosen.
 */
internal class SkinTension(private val asset: SkinAsset) {
    private val n = asset.count

    /** How much every vertex belongs to the front of the belly. */
    private val front = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.4f || asset.rest[v * 3 + 1] > 0f || asset.solid[v] > 0f) 0f
        else (1f - ease((x - AbRelief.edge(z) - 0.012f) / 0.022f)) * ease((z - 0.87f) / 0.03f) * (1f - ease((z - 1.205f) / 0.035f))
    }

    private val belly = (0 until n).filter { front[it] > 0f }.toIntArray()

    /** What of the full depth the line in the middle and the lines across keep at every height. */
    private val middle = FloatArray(n) { v -> high(asset.rest[v * 3 + 2]) * (1f - ease((abs(asset.rest[v * 3]) - 0.012f) / 0.016f)) }
    private val across = FloatArray(n) { v -> (0.10f + 0.90f * ease((asset.rest[v * 3 + 2] - 0.985f) / 0.11f)) * ease((abs(asset.rest[v * 3]) - 0.010f) / 0.016f) }

    /** The wide soft hollow beside the abs, where their sheath goes over into that of the flank, and the one in the middle round the white line, metres. */
    private val hollow = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        val beside = (x - AbRelief.edge(z) - 0.004f) / 0.013f
        val middle = x / 0.013f
        front[v] * (SIDE * exp(-beside * beside) * ease((z - 0.955f) / 0.10f) * (1f - ease((z - 1.13f) / 0.07f)) +
            CENTRE * exp(-middle * middle) * ease((z - 1.00f) / 0.09f) * (1f - ease((z - 1.17f) / 0.05f)))
    }
    private val navel = FloatArray(n) { v ->
        val x = asset.rest[v * 3] / 0.0085f
        val z = (asset.rest[v * 3 + 2] - NAVEL_Z) / 0.0110f
        if (front[v] <= 0f) 0f else exp(-x * x - z * z)
    }

    /** A thin layer takes little of the blocks, then they are lost within a few millimetres. */
    private fun seen(layer: Float): Float = (max(0f, layer - OuterRelief.SKIN) / FADE).let { exp(-it * it) }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** The white line is widest and deepest a little above the navel and narrows to nothing under it. */
    private fun high(z: Float): Float = ease((z - 1.015f) / 0.12f)

    /** Takes the [skin] out of the gaps, along the [normals] of the same surface with everything small evened out, [wide]. [layer] is the fat over the muscles in metres, [definition] how clearly the blocks are to show. */
    fun over(skin: FloatArray, wide: FloatArray, normals: FloatArray, layer: FloatArray, definition: Float, sex: Float) {
        val links = asset.fine.links
        val low = FloatArray(n) { v ->
            if (front[v] <= 0f) 0f
            else (skin[v * 3] - wide[v * 3]) * normals[v * 3] + (skin[v * 3 + 1] - wide[v * 3 + 1]) * normals[v * 3 + 1] + (skin[v * 3 + 2] - wide[v * 3 + 2]) * normals[v * 3 + 2]
        }
        // a sheet that lies on the tops of the blocks and is drawn tight between them
        val top = low.copyOf()
        repeat(TIGHT) {
            for (v in belly) {
                var sum = 0f
                for (e in links.start[v] until links.start[v + 1]) sum += top[links.next[e]]
                val even = sum / (links.start[v + 1] - links.start[v]).coerceAtLeast(1)
                top[v] = max(low[v], top[v] + EAGER * (even - top[v]))
            }
        }
        val sunk = FloatArray(n) { v -> max(0f, top[v] - low[v]) }
        // how deep the hollow round a vertex is where it is deepest: all of it is made that much shallower, and its sides with it
        var deep = sunk
        repeat(ROUND) { deep = most(deep) }
        deep = links.even(deep, 1, 4, 0.6f)
        val full = definition.coerceIn(0.2f, 2f) * (1f - 0.3f * sex)
        // what is left of the hollow, eased out over the skin beside it
        val crisp = links.even(FloatArray(n) { v ->
            if (sunk[v] <= 0f) return@FloatArray 0f
            val limit = full * seen(layer[v]) * (MIDDLE * middle[v] + ACROSS * across[v] * (deep[v] / 0.008f).coerceIn(0.8f, 1.7f))
            val share = limit / max(limit + deep[v], 1e-5f)
            // a shallow one stays as it is, a deep one goes towards the limit
            sunk[v] * minOf(1f, share * (1f + share))
        }, 1, 2, 0.5f)
        val broad = links.even(crisp, 1, 9, 0.6f)
        for (v in belly) {
            val left = crisp[v] + (broad[v] - crisp[v]) * middle[v].coerceAtMost(1f)
            val thin = full * exp(-max(0f, layer[v] - OuterRelief.SKIN) / WIDE_FADE)
            val by = (top[v] - left - low[v]) * front[v] - thin * hollow[v] - NAVEL * navel[v]
            for (k in 0 until 3) skin[v * 3 + k] += normals[v * 3 + k] * by
        }
    }

    /** How much of the fat above the waistband hangs at every vertex, in front and at the side. */
    private val hangs = FloatArray(n) { v ->
        val x = asset.rest[v * 3] / 0.085f
        val z = (asset.rest[v * 3 + 2] - 0.997f) / 0.052f
        if (asset.armed[v] > 0.4f || asset.solid[v] > 0f) 0f else exp(-x * x / 2f - z * z / 2f) * ease(-asset.rest[v * 3 + 1] / 0.05f)
    }
    private val beside = FloatArray(n) { v ->
        val z = (asset.rest[v * 3 + 2] - 1.000f) / 0.030f
        if (asset.armed[v] > 0.4f || asset.solid[v] > 0f) 0f else exp(-z * z / 2f) * ease((abs(asset.rest[v * 3]) - 0.075f) / 0.05f)
    }

    /** Fat of a middling thickness is soft and settles over the waistband; a thick one has the form of its own belly already. */
    fun settle(skin: FloatArray, layer: FloatArray) {
        var sum = 0f
        var thick = 0f
        for (v in 0 until n) if (hangs[v] > 0.5f) thick += layer[v].also { sum++ }
        if (sum == 0f) return
        thick /= sum
        val much = ease((thick - 0.012f) / 0.016f) * (1f - ease((thick - 0.036f) / 0.020f))
        if (much <= 0f) return
        for (v in 0 until n) {
            skin[v * 3 + 1] -= FORWARD * much * hangs[v]
            if (beside[v] > 0f) skin[v * 3] += OUTWARD * much * beside[v] * (if (asset.rest[v * 3] < 0f) -1f else 1f)
        }
    }

    /** How much every vertex belongs to the chest, from under the collarbones to the arch of the ribs, and to the strip over the breastbone. */
    private val chest = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.4f || asset.solid[v] > 0f) 0f
        else ease((0.01f - asset.rest[v * 3 + 1]) / 0.03f) * ease((z - 1.165f) / 0.05f) * (1f - ease((z - 1.40f) / 0.04f)) * (1f - ease((x - 0.165f) / 0.03f))
    }
    private val bone = FloatArray(n) { v -> chest[v] * (1f - ease((abs(asset.rest[v * 3]) - 0.012f) / 0.02f)) }

    /** A pectoral is one broad form under the skin: its borders go over into what lies beside them without an edge, and nothing of the net shows on it. */
    fun calm(skin: FloatArray) {
        val links = asset.fine.links
        val soft = links.even(skin, 3, 14, 0.6f)
        val softer = links.even(soft, 3, 22, 0.6f)
        for (v in 0 until n) if (chest[v] > 0f) for (k in v * 3 until v * 3 + 3) {
            val to = soft[k] + (softer[k] - soft[k]) * bone[v]
            skin[k] += (to - skin[k]) * chest[v] * 0.92f
        }
    }

    /** How much every vertex belongs to the back, from the shoulders to the waistband. */
    private val back = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.4f || asset.solid[v] > 0f) 0f
        else ease((asset.rest[v * 3 + 1] + 0.005f) / 0.045f) * ease((z - 0.94f) / 0.06f) * (1f - ease((z - 1.42f) / 0.07f)) * (1f - ease((abs(asset.rest[v * 3]) - 0.155f) / 0.035f))
    }
    private val behind = (0 until n).filter { back[it] > 0f }.toIntArray()

    /** The furrow over the spine: deepest over the loins, shallower between the shoulder blades, metres. */
    private val furrow = FloatArray(n) { v ->
        val x = asset.rest[v * 3] / 0.015f
        val z = asset.rest[v * 3 + 2]
        back[v] * SPINE * exp(-x * x) * ease((z - 0.95f) / 0.05f) * (1f - 0.55f * ease((z - 1.12f) / 0.10f)) * (1f - ease((z - 1.34f) / 0.07f))
    }

    /** On a lean back the shoulder blades, the sheets of muscle and the columns beside the spine stand out: what of them the skin has is made that much clearer. */
    fun carve(skin: FloatArray, wide: FloatArray, normals: FloatArray, layer: FloatArray, sex: Float) {
        val links = asset.fine.links
        val near = links.even(skin, 3, 7, 0.6f)
        val far = links.even(wide, 3, 40, 0.6f)
        val clear = links.even(FloatArray(n) { v -> if (back[v] <= 0f) 0f else back[v] * exp(-max(0f, layer[v] - OuterRelief.SKIN) / BACK_FADE) * (1f - 0.35f * sex) }, 1, 3, 0.5f)
        val by = FloatArray(n)
        val fill = FloatArray(n)
        for (v in behind) {
            fun along(a: FloatArray, b: FloatArray) = (0 until 3).sumOf { ((a[v * 3 + it] - b[v * 3 + it]) * normals[v * 3 + it]).toDouble() }.toFloat()
            // the smallest of it is the unrest of the net and stays as it is
            val more = 0.45f * along(near, wide) + 0.22f * along(wide, far)
            // under the point of the shoulder blade the sheet of the latissimus goes straight on
            val z = asset.rest[v * 3 + 2]
            val under = ease((z - 1.13f) / 0.04f) * (1f - ease((z - 1.27f) / 0.05f)) * ease((abs(asset.rest[v * 3]) - 0.030f) / 0.03f)
            fill[v] = back[v] * under * max(0f, -along(near, far))
            // a hollow is filled by what lies under the skin sooner than a mound is flattened
            by[v] = clear[v] * ((if (more < 0f) more * 0.25f else more).coerceIn(-MOST_IN, MOST_OUT) - furrow[v])
        }
        for (v in behind) by[v] += fill[v]
        val even = links.even(by, 1, 3, 0.5f)
        for (v in behind) for (k in 0 until 3) skin[v * 3 + k] += normals[v * 3 + k] * even[v]
    }

    /** What the sheath round the thigh covers, from under the seat to above the knee, and the cleft of the seat, which is closed more the higher up it is. */
    private val sheath = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.4f || asset.solid[v] > 0f) 0f else ease((z - 0.485f) / 0.06f) * (1f - ease((z - 0.76f) / 0.06f)) * ease((abs(asset.rest[v * 3]) - 0.03f) / 0.03f)
    }
    private val cleft = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.4f || asset.solid[v] > 0f) 0f
        else ease((asset.rest[v * 3 + 1] - 0.02f) / 0.03f) * (1f - ease((abs(asset.rest[v * 3]) - 0.045f) / 0.03f)) * (0.5f * ease((z - 0.85f) / 0.04f) + 0.4f * ease((z - 0.92f) / 0.04f)) * (1f - ease((z - 1.00f) / 0.05f))
    }
    private val bound = (0 until n).filter { sheath[it] > 0f || cleft[it] > 0f }.toIntArray()

    /** The muscles of the thigh lie in a tight sheath: the skin spans the corners between them and keeps a soft valley there, a shallower one the more fat is over it. */
    fun bind(skin: FloatArray, normals: FloatArray, layer: FloatArray) {
        val links = asset.fine.links
        val off = FloatArray(n)
        repeat(SPANNED) {
            for (v in bound) {
                val from = links.start[v]
                val until = links.start[v + 1]
                var sum = 0f
                for (e in from until until) {
                    val u = links.next[e]
                    for (k in 0 until 3) sum += (skin[u * 3 + k] + normals[u * 3 + k] * off[u] - skin[v * 3 + k] - normals[v * 3 + k] * off[v]) * normals[v * 3 + k]
                }
                off[v] = max(0f, off[v] + EAGER * 0.8f * sum / (until - from).coerceAtLeast(1))
            }
        }
        // what is left of the corner is a wide valley
        val left = links.even(FloatArray(n) { v -> off[v] * 0.30f * exp(-max(0f, layer[v] - OuterRelief.SKIN) / 0.007f) }, 1, 8, 0.6f)
        val by = links.even(FloatArray(n) { v -> max(0f, off[v] - left[v]) * max(sheath[v], cleft[v]) }, 1, 1, 0.5f)
        for (v in 0 until n) if (by[v] > 0f) for (k in 0 until 3) skin[v * 3 + k] += normals[v * 3 + k] * by[v]
    }

    private fun bare(v: Int) = asset.armed[v] <= 0.4f && asset.solid[v] <= 0f

    /** Over the breastbone and under the points of the shoulder blades the skin is tight: it goes from one bank of a hollow to the other and lies no deeper than this. */
    private val valley = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        if (!bare(v)) 0f else ease((-asset.rest[v * 3 + 1]) / 0.03f) * ease((0.050f - x) / 0.018f) * ease((z - 1.17f) / 0.03f) * (1f - ease((z - 1.355f) / 0.03f))
    }
    private val blade = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val z = asset.rest[v * 3 + 2]
        if (!bare(v)) 0f else ease((asset.rest[v * 3 + 1] - 0.02f) / 0.03f) * ease((x - 0.016f) / 0.018f) * (1f - ease((x - 0.135f) / 0.03f)) * ease((z - 1.09f) / 0.04f) * (1f - ease((z - 1.27f) / 0.04f))
    }

    fun span(skin: FloatArray, normals: FloatArray) {
        tighten(skin, normals, valley, 0.0035f)
        tighten(skin, normals, blade, 0.0012f)
    }

    private val line = FloatArray(n) { v ->
        val x = asset.rest[v * 3]
        val z = asset.rest[v * 3 + 2]
        if (!bare(v)) 0f else {
            val pit = (x / 0.012f).let { it * it } + ((z - NAVEL_Z) / 0.016f).let { it * it }
            ease((-asset.rest[v * 3 + 1] - 0.02f) / 0.03f) * (1f - ease((abs(x) - 0.010f) / 0.016f)) * ease((z - 0.90f) / 0.04f) *
                (1f - 0.35f * ease((z - 1.035f) / 0.05f)) * (1f - ease((z - 1.14f) / 0.05f)) * (1f - exp(-pit * pit))
        }
    }

    /** The line down the middle of the belly is a shallow valley above the navel and is gone below it. */
    fun level(skin: FloatArray) {
        val even = asset.fine.links.even(skin, 3, 40, 0.6f)
        for (v in 0 until n) if (line[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * line[v]
    }

    private fun tighten(skin: FloatArray, normals: FloatArray, weight: FloatArray, keep: Float) {
        val links = asset.fine.links
        val on = (0 until n).filter { weight[it] > 0f }.toIntArray()
        val off = FloatArray(n)
        repeat(SPANNED) {
            for (v in on) {
                val from = links.start[v]
                val until = links.start[v + 1]
                var sum = 0f
                for (e in from until until) {
                    val u = links.next[e]
                    for (k in 0 until 3) sum += (skin[u * 3 + k] + normals[u * 3 + k] * off[u] - skin[v * 3 + k] - normals[v * 3 + k] * off[v]) * normals[v * 3 + k]
                }
                off[v] = max(0f, off[v] + EAGER * 0.8f * sum / (until - from).coerceAtLeast(1))
            }
        }
        val by = links.even(FloatArray(n) { v -> max(0f, off[v] - keep) * weight[v] }, 1, 4, 0.5f)
        for (v in on) for (k in 0 until 3) skin[v * 3 + k] += normals[v * 3 + k] * by[v]
    }

    /** Bone right under the skin: the collarbones with the pit between them, and the kneecaps with the soft hollows beside them. Fat buries them. */
    fun bones(skin: FloatArray, normals: FloatArray, layer: FloatArray) {
        val links = asset.fine.links
        val knees = FloatArray(n) { v ->
            val z = asset.rest[v * 3 + 2]
            if (!bare(v)) 0f else ease((0.01f - asset.rest[v * 3 + 1]) / 0.03f) * ease((z - 0.42f) / 0.04f) * (1f - ease((z - 0.54f) / 0.04f))
        }
        val even = links.even(skin, 3, 10, 0.6f)
        for (v in 0 until n) if (knees[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * 0.6f * knees[v]
        for (v in 0 until n) {
            if (!bare(v) || asset.rest[v * 3 + 1] > 0.035f) continue
            val x = abs(asset.rest[v * 3])
            val z = asset.rest[v * 3 + 2]
            fun at(cx: Float, cz: Float, wide: Float, high: Float): Float {
                val a = (x - cx) / wide
                val b = (z - cz) / high
                return exp(-a * a - b * b)
            }
            var by = 0f
            if (z > 1.38f) {
                val along = ease((x - 0.012f) / 0.016f) * (1f - ease((x - 0.125f) / 0.05f))
                val line = z - 1.438f - 0.06f * x
                fun band(c: Float, w: Float) = ((line - c) / w).let { exp(-it * it) }
                by = along * (0.0030f * band(0f, 0.0085f) - 0.0026f * band(0.022f, 0.014f) - 0.0011f * band(-0.020f, 0.012f)) - 0.0040f * at(0f, 1.432f, 0.012f, 0.013f)
                by *= ease((0.02f - asset.rest[v * 3 + 1]) / 0.03f)
            } else if (z > 0.40f && z < 0.57f) {
                val cap = ((x - 0.077f) / 0.026f).let { it * it } + ((z - 0.500f) / 0.028f).let { it * it }
                by = 0.0062f * exp(-cap * cap) - 0.0032f * at(0.044f, 0.492f, 0.014f, 0.026f) - 0.0028f * at(0.110f, 0.492f, 0.014f, 0.026f) +
                    0.0018f * at(0.077f, 0.462f, 0.010f, 0.022f) - 0.0018f * at(0.058f, 0.462f, 0.011f, 0.014f) - 0.0018f * at(0.096f, 0.462f, 0.011f, 0.014f)
                by *= ease((0.005f - asset.rest[v * 3 + 1]) / 0.02f)
            }
            if (by == 0f) continue
            by *= exp(-max(0f, layer[v] - OuterRelief.SKIN) / BONE_FADE)
            for (k in 0 until 3) skin[v * 3 + k] += normals[v * 3 + k] * by
        }
    }

    /** How much of the widening of the waist, the narrowing of the hips and the drawing in of the back sheets every vertex takes. */
    private val arm = FloatArray(n) { v -> ease(asset.armed[v] / 0.6f) }

    /**
     * Seen from the front a man's trunk runs in one long line from the armpit to the hip: his waist is not much narrower than his hips. Where it is, the waist is made
     * wider and flatter and the hips narrower, which leaves their tapes about as they were, and a back that flares far beyond the waist is drawn in.
     */
    fun outline(skin: FloatArray, sex: Float) {
        fun widest(from: Float, to: Float): Float {
            var most = 0f
            for (v in 0 until n) if (bare(v) && asset.rest[v * 3 + 2] > from && asset.rest[v * 3 + 2] < to) most = max(most, abs(skin[v * 3]))
            return most
        }
        val waist = widest(1.05f, 1.09f)
        val hips = widest(0.87f, 0.91f)
        if (waist <= 0f || hips <= 0f) return
        val short = ((0.86f - 0.08f * sex) * hips / waist - 1f).coerceIn(0f, 0.18f)
        var front = 0f
        var rear = 0f
        for (v in 0 until n) if (bare(v) && abs(asset.rest[v * 3 + 2] - 1.07f) < 0.02f) {
            front = minOf(front, skin[v * 3 + 1])
            rear = max(rear, skin[v * 3 + 1])
        }
        val centre = (front + rear) / 2f
        val wide = widest(1.22f, 1.27f)
        val from = waist * (1f + 0.55f * short) * 1.18f
        val most = waist * (1f + 0.55f * short) * 1.55f
        val drawn = if (wide > most && wide > from) ((wide - most) / (wide - from)).coerceAtMost(0.45f) * (1f - sex) else 0f
        for (v in 0 until n) {
            if (asset.solid[v] > 0f) continue
            val z = asset.rest[v * 3 + 2]
            if (z < 0.78f || z > 1.34f) continue
            val free = 1f - arm[v]
            val w = ((z - 1.075f) / 0.085f).let { exp(-it * it) } * free
            val h = ((z - 0.895f) / 0.085f).let { exp(-it * it) } * ease((z - 0.79f) / 0.07f) * free
            val x = skin[v * 3]
            var to = abs(x) * (1f + 0.55f * short * w - 0.45f * short * h)
            val back = drawn * ease((z - 1.08f) / 0.09f) * (1f - ease((z - 1.26f) / 0.07f)) * free
            val less = if (back > 0f && to > from) back * (to - from) else 0f
            to -= less
            skin[v * 3] = if (x < 0f) -to else to
            // what goes from its width goes to its depth, or the tape round it would be lost
            skin[v * 3 + 1] = centre + (skin[v * 3 + 1] - centre) * (1f - 0.65f * short * w + less / HALF_DEPTH)
            // seen from the side a man's seat does not stand far behind the small of his back
            val over = skin[v * 3 + 1] - rear - SEAT
            if (over > 0f) skin[v * 3 + 1] -= 0.45f * (1f - sex) * over * free * (1f - ease((z - 0.97f) / 0.07f))
        }
    }

    private fun most(x: FloatArray): FloatArray {
        val links = asset.fine.links
        return FloatArray(n) { v ->
            var best = x[v]
            if (front[v] > 0f) for (e in links.start[v] until links.start[v + 1]) best = max(best, x[links.next[e]])
            best
        }
    }

    private companion object {
        /** How often the sheet is drawn tight and how eagerly, and how many edges round a vertex its hollow reaches. */
        const val TIGHT = 140
        const val EAGER = 1.7f
        const val ROUND = 5
        const val SPANNED = 160
        const val BONE_FADE = 0.0080f
        const val HALF_DEPTH = 0.14f
        const val SEAT = 0.022f

        /** How deep the line in the middle and those across can be on the leanest, and over what thickness of fat they are lost, metres. */
        const val MIDDLE = 0.0040f
        const val ACROSS = 0.0068f
        const val FADE = 0.0065f

        /** The wide hollows beside the abs and in the middle, which show through more fat than a line does. */
        const val SIDE = 0.0036f
        const val CENTRE = 0.0012f
        const val WIDE_FADE = 0.0090f
        const val NAVEL = 0.0065f

        /** The back: the furrow over the spine, over what thickness of fat its forms are lost, and how far they are taken in and out at most. */
        const val SPINE = 0.0028f
        const val BACK_FADE = 0.0065f
        const val MOST_IN = 0.0015f
        const val MOST_OUT = 0.0040f
        const val NAVEL_Z = 1.017f

        /** Soft fat over the waistband: how far it comes forward under the navel and out at the sides, metres. */
        const val FORWARD = 0.019f
        const val OUTWARD = 0.010f
    }
}
