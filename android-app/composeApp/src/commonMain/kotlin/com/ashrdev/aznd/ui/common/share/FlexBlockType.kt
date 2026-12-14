package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.tiling.TileKind

/**
 * How a block takes its tile: the rules it is measured, scaled, fitted and priced by ([kind], under [FlexTileRules]).
 * The painter's plan and the auto aligner both go through [FlexFit] with one function per kind, so the two never disagree.
 *
 *  - [TITLE]      read first; never shrunk if it can help it, wraps only when it must; at the top edge of the card
 *                 it keeps a little air above it (see [FlexStyle.titleInset]).
 *  - [DRAWABLE]   a picture of some kind: a photo the person added, a graph, a calendar, a snapshot of the 3D body
 *                 model. No text scale; it has a shape (a range of aspect ratios), min / max sizes and a least size at
 *                 which it still reads as a picture ([FlexPainter.VISIBLE_AREA]). It fills its cell edge to edge within
 *                 them, hugs the cell's sides when it nearly reaches them, and sits in the middle when it does not.
 *  - [STATISTIC]  numbers with units and labels: nothing ever wraps; the block scales as one unit (one scale for
 *                 every number in it) and reflows its columns (3 → 2 → 1) before it shrinks by more than a little.
 *  - [TEXT]       running text: wraps on whole words only (never mid-word, never an ellipsis), and when the cell is
 *                 narrower than its longest word it scales down until that word fits.
 */
enum class FlexBlockClass(val kind: TileKind) {
    TITLE(TileKind.TITLE),
    DRAWABLE(TileKind.DRAWABLE),
    STATISTIC(TileKind.STATISTIC),
    TEXT(TileKind.TEXT)
}

/** What a block shows. Each type reads its own part of [FlexContent]; [blockClass] says how its tile behaves. */
enum class FlexBlockType(
    val label: String,
    val variants: List<String>,
    /** Label of the block's on/off detail switch, null when it has none. */
    val flagLabel: String?,
    /** True for blocks that show a list of items (so "max items" and item picking make sense). */
    val listy: Boolean,
    val blockClass: FlexBlockClass
) {
    HEADER("Title", listOf("Standard", "Huge", "Compact"), "Show date", false, FlexBlockClass.TITLE),
    STREAKS("Streaks", listOf("Cards", "Grid", "Hero number"), "Show longest run", true, FlexBlockClass.STATISTIC),
    // WORKOUT_STATS shows a top set, a one rep max or the session's totals, chosen by [FlexBlock.stat]; its variants and
    // detail switch depend on that choice, so use [FlexBlock.variantLabels] and [FlexBlock.flagText] for what to offer.
    WORKOUT_STATS("Workout stats", listOf("Hero", "Rows", "Tiles"), "Show details", true, FlexBlockClass.STATISTIC),
    // Lists of names: they wrap like text (on whole words).
    EXERCISES("Exercises", listOf("Detailed", "Compact", "Best set only"), "Show RPE", true, FlexBlockClass.TEXT),
    WORKOUT_PLAN("Workout plan", listOf("Detailed", "Compact"), "Show targets", true, FlexBlockClass.TEXT),
    GRAPH("Graph", listOf("Standard"), "Show axis labels", false, FlexBlockClass.DRAWABLE),
    DAY_NOTE("Day note", listOf("Quote", "Plain"), "Show date", false, FlexBlockClass.TEXT),
    PHOTO("Photo", listOf("Rounded", "Circle", "Full width", "Background"), null, false, FlexBlockClass.DRAWABLE),
    TEXT("Text", listOf("Plain", "Quote", "Big"), null, false, FlexBlockClass.TEXT),
    CALENDAR("Calendar", listOf("Numbers", "Dots"), "Show weekdays", false, FlexBlockClass.DRAWABLE),
    MODEL("3D model", listOf("Plain", "On a panel"), null, false, FlexBlockClass.DRAWABLE),
    /**
     * Before / after: a container card. The cards inside it ([FlexBlock.parent] = its id) are drawn twice in its one tile,
     * for the before and the after window of its own [FlexBlock.time] / [FlexBlock.pair] rules, never as tiles of their own.
     */
    COMPARE("Before / after", listOf("Standard"), "Show change", false, FlexBlockClass.STATISTIC)
}
