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
        MonoVariation.LIGHTNESS -> lightnessShade(base, 1.0 - k, 0.0)
        MonoVariation.LIGHTNESS_SATURATION -> lightnessShade(base, 1.0 - k, 0.6)
    }

    private fun lightnessShade(base: Int, t: Double, chromaLoss: Double): Int {
        val c = ColorEngine.toOklch(base or OPAQUE)
        val dir = if (c[0] > 0.6) -1.0 else 1.0
        val room = if (dir > 0) 0.95 - c[0] else c[0] - 0.2
        val l = (c[0] + dir * t * room * 0.85).coerceIn(0.15, 0.95)
        return ColorEngine.fromOklch(l, c[1] * (1.0 - chromaLoss * t), c[2])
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
            for (i in 0 until n) if (!fixed[i]) {
                val t = i.toDouble() / max(1, n - 1)
                out[i] = if (t == 0.0) anchor else monoShade(anchor, 1.0 - 0.75 * t, variation) or OPAQUE
            }
            return out.toList()
        }

        val hues = hueOffsets(strategy).map { (lch[2] + it + 360.0) % 360.0 }
        val counts = IntArray(hues.size)
        for (i in 0 until n) if (fixed[i]) {
            if (i == anchorIdx) { counts[0]++; continue }
            val c = ColorEngine.toOklch(out[i])
            if (c[1] < 0.02) continue
            val k = hues.indices.minByOrNull { hueDistance(hues[it], c[2]) }!!
            if (hueDistance(hues[k], c[2]) <= 25.0) counts[k]++
        }
        val baseL = lch[0].coerceIn(0.45, 0.85)
        val chroma = max(lch[1], 0.10)
        for (i in 0 until n) if (!fixed[i]) {
            var k = 0
            for (j in counts.indices) if (counts[j] < counts[k]) k = j
            val j = counts[k]++
            val shift = if (j == 0) 0.0 else (if (j % 2 == 1) 1.0 else -1.0) * 0.12 * ((j + 1) / 2)
            out[i] = ColorEngine.fromOklch((baseL + shift).coerceIn(0.3, 0.92), chroma, hues[k])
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
