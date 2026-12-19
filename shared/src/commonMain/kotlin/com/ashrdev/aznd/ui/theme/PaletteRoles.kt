package com.ashrdev.aznd.ui.theme

/**
 * Which palette colour each part of a theme takes when the palette drives the theme ("Assign colours from the palette"). Pure
 * maths, no Compose.
 *
 * The rule is the one that held up when every built-in theme was tried with every harmony: big surfaces (background, cards, bars)
 * always keep Primary's hue, so a theme keeps its identity; the medium ones (highlight cards, outlines) take Secondary and
 * Tertiary only while those sit close to Primary on the colour wheel (a neighbour or a shade, never an opposite, which turned a
 * blue theme's highlight cards brown); small marks (the calendar's today ring, the graph series) take the whole palette.
 */
object PaletteRoles {
    /** The widest hue distance from Primary, in degrees, at which a colour may tint a highlight card or an outline. */
    const val NEAR_HUE = 60.0

    /** Below this chroma a colour is grey and has no hue worth comparing. */
    private const val GREYISH = 0.03

    /** Graphs show at most this many palette colours as series. */
    const val SERIES_MAX = 6

    private const val OPAQUE = -0x1000000
    private const val PRIMARY = 0
    private const val SECONDARY = 1
    private const val TERTIARY = 2

    /** Whether [other] is close enough to [primary] in hue to tint a large surface without clashing. */
    fun isNear(primary: Int, other: Int): Boolean {
        val o = ColorEngine.toOklch(other or OPAQUE)
        if (o[1] < GREYISH) return true
        val p = ColorEngine.toOklch(primary or OPAQUE)
        if (p[1] < GREYISH) return false // a grey theme stays grey
        return Harmony.hueDistance(p[2], o[2]) <= NEAR_HUE
    }

    private fun nearSlot(colours: List<Int>, slot: Int): Int =
        if (slot < colours.size && isNear(colours[PRIMARY], colours[slot])) slot else -1

    /** The palette slot the highlight cards are tinted with, or -1 to leave them on Primary. */
    fun highlightSlot(colours: List<Int>): Int = nearSlot(colours, SECONDARY)

    /** The palette slot the outlines and borders are tinted with, or -1 to leave them on Primary. */
    fun outlineSlot(colours: List<Int>): Int = nearSlot(colours, TERTIARY)

    /** The slot of the calendar's today marker: Secondary, so it stands out from the Primary day colour. */
    fun todaySlot(count: Int): Int = if (count > 1) SECONDARY else PRIMARY

    /** The graph series, Primary first; empty for a one-colour palette, where the graph keeps its own derived series. */
    fun series(colours: List<Int>): List<Int> =
        if (colours.size < 2) emptyList() else colours.take(SERIES_MAX).map { it or OPAQUE }
}
