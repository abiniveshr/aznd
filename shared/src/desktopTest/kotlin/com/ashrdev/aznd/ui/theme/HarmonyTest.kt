package com.ashrdev.aznd.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HarmonyTest {

    private val blue = 0xFF2E7DFF.toInt()
    private val tolerance = 8.0

    private fun hue(c: Int) = Harmony.hueOf(c)

    private fun gen(strategy: HarmonyStrategy, count: Int = 6, locked: List<Int> = listOf(blue), v: MonoVariation = MonoVariation.LIGHTNESS) =
        Harmony.generate(locked, locked.map { true }, count, strategy, v)

    private fun near(h: Double, offsets: List<Double>, anchor: Double) =
        offsets.any { Harmony.hueDistance(h, anchor + it) <= tolerance }

    @Test fun countIsHonoured() {
        for (n in 1..8) for (s in HarmonyStrategy.entries) assertEquals(n, gen(s, n).size)
        assertEquals(8, gen(HarmonyStrategy.TRIADIC, 20).size)
        assertEquals(1, gen(HarmonyStrategy.TRIADIC, 0).size)
    }

    @Test fun lockedSlotsAreUntouched() {
        val cur = listOf(blue, 0xFFAA3366.toInt(), 0xFF112233.toInt(), 0xFF00FF00.toInt())
        val locked = listOf(true, false, true, false)
        for (s in HarmonyStrategy.entries) {
            val out = Harmony.generate(cur, locked, 6, s, MonoVariation.OPACITY)
            assertEquals(cur[0], out[0]); assertEquals(cur[2], out[2])
        }
    }

    @Test fun anchorIsFirstLockedWhenPrimaryIsFree() {
        val cur = listOf(0xFF000000.toInt(), 0xFFE53935.toInt(), 0xFF000000.toInt())
        val out = Harmony.generate(cur, listOf(false, true, false), 3, HarmonyStrategy.COMPLEMENTARY)
        assertEquals(cur[1], out[1])
        val red = hue(cur[1])
        assertTrue(out.filterIndexed { i, _ -> i != 1 }.all { near(hue(it), listOf(0.0, 180.0), red) })
    }

    @Test fun hueRelationsPerStrategy() {
        val a = hue(blue)
        val cases = mapOf(
            HarmonyStrategy.MONOCHROMATIC to listOf(0.0),
            HarmonyStrategy.ANALOGOUS to listOf(0.0, 30.0, -30.0, 60.0, -60.0),
            HarmonyStrategy.COMPLEMENTARY to listOf(0.0, 180.0),
            HarmonyStrategy.SPLIT_COMPLEMENTARY to listOf(0.0, 150.0, 210.0),
            HarmonyStrategy.TRIADIC to listOf(0.0, 120.0, 240.0),
            HarmonyStrategy.SQUARE to listOf(0.0, 90.0, 180.0, 270.0)
        )
        for ((s, offsets) in cases) {
            val out = gen(s, 8)
            for (c in out) assertTrue(near(hue(c), offsets, a), "$s: hue ${hue(c)} not in $offsets of $a")
            // Every hue of the strategy is used once there are enough colours.
            if (s != HarmonyStrategy.MONOCHROMATIC) for (o in offsets) assertTrue(out.any { Harmony.hueDistance(hue(it), a + o) <= tolerance }, "$s misses $o")
        }
    }

    @Test fun monochromaticVariationsChangeWhatTheySay() {
        val l = gen(HarmonyStrategy.MONOCHROMATIC, 6, v = MonoVariation.LIGHTNESS).map { ColorEngine.toOklch(it) }
        assertTrue(l.map { it[0] }.zipWithNext().all { (x, y) -> y != x })
        assertTrue(l.drop(1).all { Harmony.hueDistance(it[2], l[0][2]) <= tolerance })
        val s = gen(HarmonyStrategy.MONOCHROMATIC, 6, v = MonoVariation.SATURATION).map { ColorEngine.toOklch(it) }
        assertTrue(s.last()[1] < s.first()[1])
        val o = gen(HarmonyStrategy.MONOCHROMATIC, 6, v = MonoVariation.OPACITY).map { ColorEngine.lightness(it) }
        assertTrue(o.last() < o.first())
        val ls = gen(HarmonyStrategy.MONOCHROMATIC, 6, v = MonoVariation.LIGHTNESS_SATURATION).map { ColorEngine.toOklch(it) }
        assertTrue(ls.last()[1] < ls.first()[1] && ls.last()[0] != ls.first()[0])
    }

    @Test fun existingMonoBehaviourIsAVariant() {
        assertEquals(ColorEngine.monoShade(blue, 0.32, false), Harmony.monoShade(blue, 0.32, MonoVariation.OPACITY))
        assertEquals(ColorEngine.monoShade(blue, 0.55, true), Harmony.monoShade(blue, 0.55, MonoVariation.SATURATION))
    }

    @Test fun deterministic() {
        for (s in HarmonyStrategy.entries) assertEquals(gen(s), gen(s))
    }

    @Test fun paletteModel() {
        val p = ColourPalette.around(blue, HarmonyStrategy.TRIADIC)
        assertEquals(6, p.size)
        assertEquals(listOf("Primary", "Secondary", "Tertiary", "Accent 1", "Accent 2", "Accent 3"), p.slots.map { it.name })
        assertEquals(blue, p.primary)
        val more = p.withCount(8)
        assertEquals("Accent 5", more.slots.last().name)
        assertEquals(p.slots.map { it.argb }, more.slots.take(6).map { it.argb })
        assertEquals(1, p.withCount(1).size)
        val picked = p.withColour(2, 0xFFFF8800.toInt())
        assertEquals(0xFFFF8800.toInt(), picked.generated().slots[2].argb)
        assertEquals(p, ColourPalette.fromJson(p.toJson()))
    }

    @Test fun references() {
        val p = ColourPalette.around(blue)
        val r = ColourRef.slot(2)
        assertTrue(ColourRef.isRef(r)); assertTrue(!ColourRef.isRef(0xFF123456.toInt()))
        assertEquals(p.slots[2].argb, ColourRef.resolve(r, p))
        assertEquals("Tertiary", ColourRef.name(r, p))
    }

    @Test fun heatRampRunsDarkToLight() {
        val ramp = Harmony.ramp(ColourPalette.around(blue).slots.map { it.argb }, 4)
        assertEquals(4, ramp.size)
        assertTrue(ColorEngine.lightness(ramp.first()) < ColorEngine.lightness(ramp.last()))
    }

    private val seeds = listOf(0xFF2E7DFF, 0xFFE53935, 0xFFFF8A1F, 0xFFFFD21F, 0xFF2EAD4F, 0xFF18B5A8, 0xFF8A4DFF, 0xFFF0508C, 0xFF8A8A92, 0xFF14161F, 0xFFF2EFE6)
        .map { it.toInt() }

    @Test fun generatedColoursAreDistinctFromEachOther() {
        for (seed in seeds) for (s in HarmonyStrategy.entries) {
            val out = gen(s, 6, listOf(seed))
            for (i in out.indices) for (j in i + 1 until out.size) {
                assertTrue(ColorEngine.deltaE(out[i], out[j]) >= 0.04, "$s seed ${seed.toString(16)}: slots $i and $j are near copies")
            }
        }
    }

    @Test fun generatedColoursAreNeitherNeonNorOlive() {
        for (seed in seeds) for (s in HarmonyStrategy.entries) {
            if (s == HarmonyStrategy.MONOCHROMATIC) continue
            for (c in gen(s, 8, listOf(seed)).drop(1)) {
                val lch = ColorEngine.toOklch(c)
                assertTrue(lch[1] <= 0.17, "$s seed ${seed.toString(16)}: chroma ${lch[1]} is neon")
                if (lch[2] in 80.0..145.0 && lch[1] > 0.04) assertTrue(lch[0] >= 0.5, "$s seed ${seed.toString(16)}: a dark yellow-green turns olive")
            }
        }
    }

    @Test fun neutralAnchorsGetSoftAccents() {
        val grey = 0xFF8A8A92.toInt()
        val out = gen(HarmonyStrategy.TRIADIC, 6, listOf(grey))
        assertEquals(grey, out[0])
        assertTrue(out.drop(1).any { ColorEngine.toOklch(it)[1] > 0.03 })
    }

    @Test fun monochromeSpreadsAcrossLightnessInsteadOfOneEnd() {
        val ls = gen(HarmonyStrategy.MONOCHROMATIC, 6).map { ColorEngine.lightness(it) }
        assertTrue(ls.any { it > ls[0] + 0.1 } && ls.any { it < ls[0] - 0.1 })
    }
}
