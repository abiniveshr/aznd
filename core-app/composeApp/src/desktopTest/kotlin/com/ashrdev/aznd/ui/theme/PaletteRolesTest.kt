package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.graphics.toArgb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PaletteRolesTest {

    private val blue = 0xFF4A86FF.toInt()
    private val orange = 0xFFE07A1F.toInt()
    private val teal = 0xFF18B5A8.toInt()
    private val grey = 0xFF808080.toInt()

    private fun colours(s: HarmonyStrategy, primary: Int = blue) =
        Harmony.generate(listOf(primary), listOf(true), 6, s, MonoVariation.LIGHTNESS)

    private fun theme(id: String) = ThemePresets.builtIns.first { it.id == id }

    @Test fun nearMeansCloseOnTheColourWheel() {
        assertTrue(PaletteRoles.isNear(blue, teal))
        assertTrue(!PaletteRoles.isNear(blue, orange))
        assertTrue(PaletteRoles.isNear(blue, grey)) // a grey has no hue to clash with
        assertTrue(!PaletteRoles.isNear(grey, orange)) // a grey theme stays grey
        assertTrue(PaletteRoles.isNear(grey, grey))
    }

    @Test fun wideHarmoniesLeaveTheHighlightAndOutlineOnPrimary() {
        for (s in listOf(HarmonyStrategy.COMPLEMENTARY, HarmonyStrategy.SPLIT_COMPLEMENTARY, HarmonyStrategy.TRIADIC, HarmonyStrategy.SQUARE)) {
            val c = colours(s)
            assertEquals(-1, PaletteRoles.highlightSlot(c), "$s highlight")
        }
    }

    @Test fun closeHarmoniesTintThem() {
        for (s in listOf(HarmonyStrategy.MONOCHROMATIC, HarmonyStrategy.ANALOGOUS)) {
            val c = colours(s)
            assertEquals(1, PaletteRoles.highlightSlot(c), "$s highlight")
            assertEquals(2, PaletteRoles.outlineSlot(c), "$s outline")
        }
        assertEquals(-1, PaletteRoles.highlightSlot(listOf(blue))) // no Secondary to take
    }

    @Test fun seriesAndTodayUseTheWholePalette() {
        val c = colours(HarmonyStrategy.TRIADIC)
        assertEquals(PaletteRoles.SERIES_MAX, PaletteRoles.series(c).size)
        assertEquals(c[0], PaletteRoles.series(c)[0])
        assertEquals(emptyList(), PaletteRoles.series(listOf(blue)))
        assertEquals(1, PaletteRoles.todaySlot(6))
        assertEquals(0, PaletteRoles.todaySlot(1))
    }

    @Test fun refsAreAssignedAutomaticallyAndHandPickedOnesWin() {
        val carbon = theme("carbon") // analogous: Secondary and Tertiary are neighbours
        val refs = ThemeDerive.effectiveRefs(carbon)
        assertTrue(ColourRef.isToned(refs.getValue(ThemeColor.HIGHLIGHT)))
        assertEquals(1, ColourRef.indexOf(refs.getValue(ThemeColor.HIGHLIGHT)))
        assertEquals(2, ColourRef.indexOf(refs.getValue(ThemeColor.OUTLINE)))
        assertEquals(ColourRef.slot(0), refs[ThemeColor.BUTTON])

        val picked = carbon.copy(refs = carbon.refs + (ThemeColor.HIGHLIGHT to ColourRef.slot(4)))
        assertEquals(ColourRef.slot(4), ThemeDerive.effectiveRefs(picked)[ThemeColor.HIGHLIGHT])

        assertTrue(ThemeColor.HIGHLIGHT !in ThemeDerive.effectiveRefs(carbon.copy(autoOff = setOf(ThemeColor.HIGHLIGHT))))
        assertTrue(ThemeColor.HIGHLIGHT !in ThemeDerive.effectiveRefs(carbon.copy(excluded = setOf(ThemeColor.HIGHLIGHT))))
        assertEquals(carbon.refs, ThemeDerive.effectiveRefs(carbon.copy(autoRoles = false)))
        assertTrue(ThemeDerive.effectiveRefs(theme("map")).keys == setOf(ThemeColor.BUTTON)) // split-complementary: nothing tinted
    }

    @Test fun editingThePaletteRecoloursTheTheme() {
        val mist = theme("mist")
        val before = ThemeDerive.dark(mist, mist.refBase, ContrastShade.ALPHA)
        // an olive-yellow Secondary: a neighbour of Mist's green, so it tints the highlight cards (a magenta one would be left out)
        val moved = mist.copy(colours = mist.colours.withColour(1, 0xFFA3B82A.toInt()))
        val after = ThemeDerive.dark(moved, mist.refBase, ContrastShade.ALPHA)
        assertNotEquals(before.highlight, after.highlight)
        // and with the assignment off, Secondary changes nothing
        val offBefore = ThemeDerive.dark(mist.copy(autoRoles = false), mist.refBase, ContrastShade.ALPHA)
        val offAfter = ThemeDerive.dark(moved.copy(autoRoles = false), mist.refBase, ContrastShade.ALPHA)
        assertEquals(offBefore.highlight, offAfter.highlight)
    }

    @Test fun everyBuiltInStaysReadableWithEveryHarmony() {
        for (def in ThemePresets.builtIns) {
            if (def.kind != ThemeKind.TEMPLATE) continue
            for (s in HarmonyStrategy.entries) {
                val d = def.copy(colours = def.colours.withStrategy(s))
                val p = ThemeDerive.dark(d, d.refBase, ContrastShade.ALPHA)
                val bg = p.background.toArgb()
                for (surface in listOf(p.card, p.topBar, p.highlight)) {
                    assertTrue(ColorEngine.contrast(p.text.toArgb(), surface.toArgb()) >= ColorEngine.TEXT_CONTRAST, "${def.id}/$s text on a surface")
                }
                assertTrue(ColorEngine.contrast(p.outline.toArgb(), bg) >= ColorEngine.ACCENT_CONTRAST - 0.05, "${def.id}/$s outline")
                assertTrue(ColorEngine.deltaE(p.highlight.toArgb(), p.card.toArgb()) >= ColorEngine.MIN_ROLE_STEP * 0.5, "${def.id}/$s highlight apart from cards")
            }
        }
    }
}
