package com.ashrdev.aznd.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** How a palette's colours relate to each other. */
enum class HarmonyStrategy(val label: String) {
    MONOCHROMATIC("Monochromatic"),
    ANALOGOUS("Analogous"),
    COMPLEMENTARY("Complementary"),
    SPLIT_COMPLEMENTARY("Split-complementary"),
    TRIADIC("Triadic"),
    SQUARE("Square / tetradic")
}

/** What changes from colour to colour in a monochromatic palette. [OPACITY] and [SATURATION] are the old Mono theme's two shadings. */
enum class MonoVariation(val label: String) {
    LIGHTNESS("Lightness"),
    SATURATION("Saturation"),
    OPACITY("Opacity"),
    LIGHTNESS_SATURATION("Lightness + saturation")
}

/**
 * The palette generator: pure maths in OKLCH (even lightness), no Compose. Locked colours are kept as they are and the rest are
 * placed so the whole set follows the [HarmonyStrategy]. Deterministic: the same input always gives the same palette.
 */
object Harmony {
    const val MIN_COLOURS = 1
    const val MAX_COLOURS = 8
    const val DEFAULT_SEED = 0xFF3F7CE0.toInt()

    private const val OPAQUE = -0x1000000
    private const val NEUTRAL = 0.03
    private const val NEUTRAL_HUE = 262.0
    private const val ACCENT_CHROMA = 0.82

    /** Two generated colours closer than this (OKLab distance) read as one colour; the later one is moved. */
    private const val MIN_APART = 0.075

    /** What the 2nd, 3rd... use of the same hue does: lightness change, and the share of chroma kept. */
    private val VARIANTS = listOf(0.0 to 1.0, 0.16 to 0.62, -0.16 to 0.9, 0.26 to 0.4, -0.26 to 0.7, 0.08 to 0.5)

    /** The hue offsets (degrees from the anchor) of a strategy. */
    fun hueOffsets(s: HarmonyStrategy): List<Double> = when (s) {
        HarmonyStrategy.MONOCHROMATIC -> listOf(0.0)
        HarmonyStrategy.ANALOGOUS -> listOf(0.0, 30.0, -30.0, 60.0, -60.0)
        HarmonyStrategy.COMPLEMENTARY -> listOf(0.0, 180.0)
        HarmonyStrategy.SPLIT_COMPLEMENTARY -> listOf(0.0, 150.0, 210.0)
        HarmonyStrategy.TRIADIC -> listOf(0.0, 120.0, 240.0)
        HarmonyStrategy.SQUARE -> listOf(0.0, 90.0, 180.0, 270.0)
    }

    /** The smallest angle between two hues, 0..180. */
    fun hueDistance(a: Double, b: Double): Double {
        val d = abs(((a - b) % 360.0 + 360.0) % 360.0)
        return if (d > 180.0) 360.0 - d else d
    }

    fun hueOf(argb: Int): Double = ColorEngine.toOklch(argb or OPAQUE)[2]

    /**
     * One shade of a monochrome colour at strength [k] (1 = the base itself, less = further from it). [MonoVariation.OPACITY] and
     * [MonoVariation.SATURATION] are what the Mono theme always did; the lightness ones work in OKLCH.
     */
    fun monoShade(base: Int, k: Double, v: MonoVariation): Int = when (v) {
        MonoVariation.OPACITY -> ColorEngine.monoShade(base, k, false)
        MonoVariation.SATURATION -> ColorEngine.monoShade(base, k, true)
        MonoVariation.LIGHTNESS -> lightnessShade(base, ((1.0 - k) / 0.75).coerceIn(0.0, 1.0), 0.0)
        MonoVariation.LIGHTNESS_SATURATION -> lightnessShade(base, ((1.0 - k) / 0.75).coerceIn(0.0, 1.0), 0.6)
    }

    /** Chroma is never pushed past this share of what the screen can show at that lightness and hue: the last bit is what looks neon. */
    private const val CHROMA_SHARE_MAX = 0.82
    private const val CHROMA_SHARE_MIN = 0.30
    private const val CHROMA_ABS_MAX = 0.16

    /** The most chroma sRGB can show at lightness [l] and hue [h]. */
    private fun maxChroma(l: Double, h: Double): Double =
        ColorEngine.toOklch(ColorEngine.fromOklch(l.coerceIn(0.05, 0.97), 0.4, h))[1]

    /** The lightness at which hue [h] is at its most vivid (yellow is light, blue is dark): the natural home of that hue. */
    private fun cuspLightness(h: Double): Double {
        var bestL = 0.6
        var best = -1.0
        var l = 0.3
        while (l <= 0.96) {
            val c = maxChroma(l, h)
            if (c > best) { best = c; bestL = l }
            l += 0.02
        }
        return bestL
    }

    /** How much of the available chroma [argb] uses, 0..1. */
    private fun chromaShare(argb: Int): Double {
        val c = ColorEngine.toOklch(argb)
        val m = maxChroma(c[0], c[2])
        return if (m < 1e-4) 0.0 else (c[1] / m).coerceIn(0.0, 1.0)
    }

    /** Yellows and yellow-greens turn olive and brown when dark, so they are not taken below mid lightness. */
    private fun lowestLightness(h: Double): Double = if (h in 80.0..145.0) 0.55 else 0.2

    /** A colour at lightness [l] and hue [h] using [share] of the chroma available there, so dark blues and light yellows stay clean. */
    private fun at(l: Double, share: Double, h: Double): Int {
        val ll = l.coerceIn(lowestLightness(h), 0.94)
        val cap = if (h in 80.0..145.0) 0.125 else CHROMA_ABS_MAX
        val c = min(cap, share.coerceIn(0.0, CHROMA_SHARE_MAX) * maxChroma(ll, h))
        return ColorEngine.fromOklch(ll, c, h)
    }

    /**
     * Shade [t] (0 = the base, 1 = the far end of the lightness range) of a monochrome colour. It keeps the base's share of the
     * available chroma, so the dark end is a deep clean colour rather than a neon one.
     */
    private fun lightnessShade(base: Int, t: Double, chromaLoss: Double): Int {
        val c = ColorEngine.toOklch(base or OPAQUE)
        val dir = if (c[0] > 0.6) -1.0 else 1.0
        val room = if (dir > 0) 0.94 - c[0] else c[0] - 0.22
        return shadeAt(c, dir * t * room, chromaLoss * t)
    }

    private fun shadeAt(c: DoubleArray, dl: Double, chromaLoss: Double): Int {
        val l = (c[0] + dl).coerceIn(min(c[0], lowestLightness(c[2])), 0.96)
        val m0 = maxChroma(c[0], c[2])
        val share = if (m0 < 1e-4) 0.0 else c[1] / m0
        val ch = min(c[1] * 1.0001, share * maxChroma(l, c[2])) * (1.0 - chromaLoss)
        return ColorEngine.fromOklch(l, max(0.0, ch), c[2])
    }

    /**
     * [n] lightness steps of one colour: the base first, then tints and shades alternating outwards (the roomier side first) so
     * the set spreads across the lightness range instead of piling up at one end. A base near an end of the range steps one way only.
     */
    private fun monoRamp(anchor: Int, n: Int, chromaLoss: Double): List<Int> {
        val c = ColorEngine.toOklch(anchor)
        val up = max(0.0, 0.94 - c[0])
        val down = max(0.0, c[0] - max(0.22, lowestLightness(c[2])))
        val others = n - 1
        val downFirst = down >= up
        val roomyIsDown = downFirst
        val thin = min(up, down) < 0.12
        val roomyCount = if (thin) others else (others + 1) / 2
        val otherCount = others - roomyCount
        var doneRoomy = 0
        var doneOther = 0
        val out = ArrayList<Int>()
        out += anchor
        for (i in 1 until n) {
            val useRoomy = (i % 2 == 1 && doneRoomy < roomyCount) || doneOther >= otherCount
            val goDown = if (useRoomy) roomyIsDown else !roomyIsDown
            val m = if (useRoomy) ++doneRoomy else ++doneOther
            val count = if (useRoomy) roomyCount else otherCount
            val reach = (if (goDown) down else up) * 0.75
            val dl = (if (goDown) -1.0 else 1.0) * reach * m / max(1, count)
            out += shadeAt(c, dl, chromaLoss * i / max(1, others))
        }
        return out
    }

    /**
     * Fills the unlocked slots. [colours] are the current slots, [locked] says which ones stay. Slots past [colours] are new.
     * The anchor is slot 0 when it is locked, else the first locked slot; with nothing locked slot 0 is kept and anchors.
     */
    fun generate(
        colours: List<Int>,
        locked: List<Boolean>,
        count: Int,
        strategy: HarmonyStrategy,
        variation: MonoVariation = MonoVariation.LIGHTNESS
    ): List<Int> {
        val n = count.coerceIn(MIN_COLOURS, MAX_COLOURS)
        val out = IntArray(n) { (colours.getOrNull(it) ?: DEFAULT_SEED) or OPAQUE }
        val fixed = BooleanArray(n) { i -> i < colours.size && locked.getOrNull(i) == true }
        val anchorIdx = when {
            fixed[0] -> 0
            fixed.any { it } -> fixed.indexOfFirst { it }
            else -> 0
        }
        fixed[anchorIdx] = true
        val anchor = out[anchorIdx]
        val lch = ColorEngine.toOklch(anchor)

        if (strategy == HarmonyStrategy.MONOCHROMATIC) {
            val ramp = when (variation) {
                MonoVariation.LIGHTNESS -> monoRamp(anchor, n, 0.0)
                MonoVariation.LIGHTNESS_SATURATION -> monoRamp(anchor, n, 0.6)
                else -> null
            }
            for (i in 0 until n) if (!fixed[i]) {
                val t = i.toDouble() / max(1, n - 1)
                out[i] = ramp?.get(i)?.or(OPAQUE) ?: if (t == 0.0) anchor else monoShade(anchor, 1.0 - 0.75 * t, variation) or OPAQUE
            }
            return out.toList()
        }

        // Neutral anchors (greys, near-blacks) have no hue to build on: the harmony is laid on a calm default blue and kept soft.
        val neutral = lch[1] < NEUTRAL
        val hue0 = if (neutral || lch[1] < 0.008) NEUTRAL_HUE else lch[2]
        val share0 = if (neutral) 0.5 else chromaShare(anchor).coerceIn(0.45, 0.8)
        val workL = lch[0].coerceIn(0.58, 0.74)
        val hues = hueOffsets(strategy).map { (hue0 + it + 360.0) % 360.0 }
        val counts = IntArray(hues.size)
        for (i in 0 until n) if (fixed[i]) {
            if (i == anchorIdx) { counts[0]++; continue }
            val c = ColorEngine.toOklch(out[i])
            if (c[1] < 0.02) continue
            val k = hues.indices.minByOrNull { hueDistance(hues[it], c[2]) }!!
            if (hueDistance(hues[k], c[2]) <= 25.0) counts[k]++
        }
        for (i in 0 until n) if (!fixed[i]) {
            var k = 0
            for (j in counts.indices) if (counts[j] < counts[k]) k = j
            val j = counts[k]++
            val h = hues[k]
            // Another hue sits where it looks best (halfway to its own most vivid lightness) and takes a little less chroma than the
            // anchor, so the anchor leads. A repeat of a hue is a softer tint or a deeper shade of it, never a near copy.
            val home = if (k == 0) (if (neutral) workL else lch[0]) else workL + (if (h in 80.0..145.0) 0.8 else 0.4) * (cuspLightness(h) - workL)
            val hueShift = if (k == 0) 0.0 else (if (k % 2 == 1) 1.0 else -1.0) * 0.04 * ((k + 1) / 2)
            val (dl, sh) = VARIANTS[min(j, VARIANTS.lastIndex)]
            val flip = (home > 0.8 && dl > 0) || (home < 0.4 && dl < 0)
            val room = if (flip) -1.0 else 1.0
            val share = share0 * (if (k == 0) 1.0 else ACCENT_CHROMA) * (if (flip) 1.0 else sh)
            var l = home + hueShift + dl * room
            fun gap(x: Int) = out.indices.filter { it != i && (fixed[it] || it < i) }.minOfOrNull { ColorEngine.deltaE(x, out[it]) } ?: 1.0
            var cand = at(l, share, h)
            if (gap(cand) < MIN_APART) {
                val lean = if (l >= 0.6) -1.0 else 1.0
                var best = cand
                var bestGap = gap(cand)
                for (step in 1..4) for (dir in doubleArrayOf(lean, -lean)) {
                    val x = at(l + dir * 0.05 * step, share, h)
                    val g = gap(x)
                    if (g > bestGap) { best = x; bestGap = g }
                }
                cand = best
            }
            out[i] = cand
        }
        return out.toList()
    }

    /**
     * A [steps]-colour ramp low -> high through a palette's colours, dark to light, blended: the calendar heatmap's
     * "harmonised gradient". A monochrome palette gives one hue's shades, a triadic one runs through its hues.
     */
    fun ramp(colours: List<Int>, steps: Int = 5): List<Int> {
        val sorted = colours.map { it or OPAQUE }.distinct().sortedBy { ColorEngine.lightness(it) }
        if (sorted.size == 1) return List(steps) { ColorEngine.mixToward(OPAQUE, sorted[0], 0.35 + 0.65 * it / max(1, steps - 1)) }
        return List(steps) { i ->
            val pos = i.toDouble() / max(1, steps - 1) * (sorted.size - 1)
            val a = min(pos.toInt(), sorted.size - 2)
            ColorEngine.mixToward(sorted[a], sorted[a + 1], pos - a)
        }
    }
}
