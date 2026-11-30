package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.tiling.AlignItem
import com.ashrdev.aznd.ui.common.tiling.AlignSpace
import com.ashrdev.aznd.ui.common.tiling.TileFit
import com.ashrdev.aznd.ui.common.tiling.TileFitter
import com.ashrdev.aznd.ui.common.tiling.TileKind
import com.ashrdev.aznd.ui.common.tiling.TileRules
import com.ashrdev.aznd.ui.common.tiling.TileZoom
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Flex's ruleset for the common tiling engine (ui/common/tiling).
 *
 *  - Sizes follow roles, not room: a title is drawn at [FlexRole.TITLE], a statistic's value at [FlexRole.STAT], everything
 *    else at [FlexRole.BODY] (the painter draws each at that size at scale 1). Nothing grows past that to fill a card
 *    ([zoom] stops at 1): spare room stays empty (below the content), or goes to a picture, which stays small until the text
 *    has its natural size (see [TileZoom.absorb]). When the content does not fit, the whole poster steps
 *    down together between a few sizes ([FlexRole.STEPS]); a title may also step down on its own ([FlexRole.TITLE_STEPS]).
 *    The Module size and Text size sliders scale the roles (they are part of the drawn size, see [FlexPainter]).
 *  - Full width: a card is stacked, one module under the other and edge to edge, unless splitting pays for itself.
 *    A split (side by side) costs [SPLIT]; it is kept centred ([OFF_CENTRE]) unless a part needs more room, and its
 *    parts are kept equally tall ([UNEVEN]), so the modules in a row shrink together. Statistics are the best
 *    partners there: their height at a width is their reflowed height, so a row can even them out.
 *  - Priorities: drawables win spare room (their area is rewarded, and they are the ones to grow when there is
 *    slack and the last to shrink when there is none); titles are never shrunk, never wrapped when avoidable, and
 *    like the top edge.
 */
object FlexTileRules : TileRules {
    override val minTile = 140f
    override val resizeSnap = 0.03f
    override val dropGapReach = 40f
    override val swapShare = 0.18f
    override val snapReach = 14f

    /**
     * Side by side, how unequal the parts' widths may be chosen (a share of the row): a picture next to text is kept
     * from being squeezed to the height of its neighbour's text, and [rowGrow] lets a row's content grow past the card's
     * zoom by this much when its cell is taller than it needs.
     */
    override val splitLow = 0.28f
    override val splitHigh = 0.72f
    override val rowGrow = 2.0f
    override val pictureFirstRows = true
    override val pictureOverflow = 1.6f
    override val pairsSmall = true
    override val spreadGap = 0.05f
    // Nothing grows to fill a card: no sparse-card boost, no growth past the role size (zoom.max 1), the rows keep their card's size.
    override val sparseBoost = 1f
    // The content budget (level 1) is the smallest step: a card only loses cards when they cannot fit at the least size.
    override val zoom = TileZoom(min = FlexRole.STEPS.first(), limit = FlexRole.STEPS.first(), max = 1f, steps = FlexRole.STEPS, absorb = true)

    override val rowKeepsLevel = true
    override val spareBelow = true
    override val weightsExact = true
    override val splitByTallest = true
    override val statKeepsSize = true

    /** Titles and text are never shrunk below this. Same as [FlexPainter.MIN_TILE_SCALE]. */
    override val textMinScale = 0.6f

    /**
     * The least scale the content budget lets a card's content be drawn at (the content keeps at least this of its
     * size, less when its longest word needs it): the same as [textMinScale], so a card is refused only when it cannot
     * be shown at the smallest text the rules allow.
     */
    const val BUDGET_SCALE = 0.6f

    /** Statistics are not shrunk below this either: the same floor as text, so every role has the least size of the poster's smallest step. */
    override val statMinScale = 0.6f

    /**
     * A tile's content could take up its cell, drawn bigger than its size (the block's own and the module size) when
     * the cell has room, up to this. Flex keeps the role sizes instead: 1 (no growth).
     */
    override val fillMax = 1f

    /** A title does not grow either: it is drawn at its role size ([FlexRole.TITLE]). */
    override val fillTitle = 1f

    /**
     * A picture hugs a side of its cell it nearly reaches: when the room left beside it (or above and below it) is at
     * most this share of the cell's side (and at least [hugPx]), it stretches to fill it, its shape going up to
     * [hugSlack] past its range (a photo is re-cropped, a chart or calendar stretched). Further away, it sits in the
     * middle of the cell.
     */
    override val hugShare = 0.2f
    override val hugPx = 40f
    override val hugSlack = 1.3f

    /** A title gives up the air above it before it would be shrunk below this. */
    override val titleKeep = 0.92f

    /**
     * A statistic keeps the columns it has while they fit at this scale or more (a poster step: 0.8 is two steps
     * down); below it, fewer columns come first. Three statistics that fit in one row at a smaller size stay in one row
     * instead of leaving an empty slot in a 2 + 1 grid.
     */
    override val reflowKeep = 0.8f
    override val reflowIsFloor = true

    override val drawableLeastTiles = 1.5f
    override val drawableLeastShare = 0.2f

    const val CUT = 60.0
    const val GROUP = 0.05
    const val HIDDEN = 25.0

    /** Putting modules side by side instead of one under the other (per extra part): a card stays stacked unless the height it saves pays for it. */
    const val SPLIT = 0.5

    /** Side by side, a part's share off the equal share (0 = all equal, 1 = the most it can be): centre is preferred. */
    const val OFF_CENTRE = 1.2

    /** Side by side, how unequal the parts' heights are (0 = equal, 1 = one is empty): the modules of a row are as tall as each other. */
    const val UNEVEN = 2.0

    /** Rows of columns whose edges do not line up (0 = all rows cut at the same places). */
    const val RAGGED = 1.0

    /**
     * Side by side, how far apart the visible bottoms of the parts are, as a share of the row's height: a picture that
     * cannot be cropped tall enough to fill its cell next to a panel that stretches to the bottom of its own.
     */
    const val EDGES = 2.0

    /** A statistic reflowed into fewer columns than it is designed with, per column. */
    const val REFLOW = 0.2

    /** What a picture earns per share of the card it covers (up to half the card). */
    const val PICTURE = 3.5

    /** Card height no cell was given (a share of the content height): wasted like room inside a cell. */
    const val LEFT_OVER = 1.2

    /**
     * Room inside a tile that its content leaves empty (a share of the area), per unit: a line of text much shorter
     * than its cell, or the empty slots of a statistics grid. A cell's own waste ([tileCost]'s `waste`) cannot see it,
     * because text and statistics take the whole width of their cell. Without it a full-width stack of short modules
     * looks free on a wide card, however little of the cell it draws.
     */
    const val HOLLOW = 3.0

    /**
     * A title that wraps into more lines in its cell than across the card, per extra share of its height: a title keeps to
     * the two lines it has across the card (it steps down in size before it takes a third, see [FlexRole.TITLE_STEPS]).
     */
    const val TITLE_WRAP = 14.0

    /** A title at the top that had to give up the air above it (all of it). */
    const val NO_AIR = 0.6

    override val cutCost = CUT
    override val hiddenCost = HIDDEN
    override val raggedCost = RAGGED
    override val edgesCost = EDGES
    override val leftOverCost = LEFT_OVER

    override fun minScale(kind: TileKind): Float = when (kind) {
        TileKind.STATISTIC -> statMinScale
        TileKind.DRAWABLE -> 1f
        TileKind.TITLE, TileKind.TEXT -> textMinScale
    }

    /** How much of a shortage a block of this kind is spared (the higher, the later it shrinks). */
    override fun priority(kind: TileKind): Float = when (kind) {
        TileKind.DRAWABLE -> 3f
        TileKind.TITLE -> 2f
        TileKind.STATISTIC -> 1.5f
        TileKind.TEXT -> 1f
    }

    /** How much of the spare room a block of this kind takes: drawables most, titles hardly any (a title with air round it looks lost). */
    override fun appetite(kind: TileKind): Float = when (kind) {
        TileKind.DRAWABLE -> 3f
        TileKind.TITLE -> 0.2f
        TileKind.STATISTIC -> 1f
        TileKind.TEXT -> 1f
    }

    /** Only a picture's cost can go below zero: its reward for the area it covers, at most [PICTURE] x 0.5 (see [tileCost]). */
    override fun tileCostFloor(kind: TileKind): Double = if (kind == TileKind.DRAWABLE) -PICTURE * 0.5 else 0.0

    /**
     * What a group costs beyond its tiles. [sizes] is what each part got along the split and [used] how far each
     * reaches across it (for side by side parts, how tall the tile or stack in it is).
     */
    override fun groupCost(stacked: Boolean, sizes: FloatArray, used: FloatArray): Double {
        var c = GROUP
        if (stacked || sizes.size < 2) return c
        val m = sizes.size
        val total = sizes.sum().toDouble().coerceAtLeast(1.0)
        var off = 0.0
        for (s in sizes) off += abs(s / total - 1.0 / m)
        c += SPLIT * (m - 1) + OFF_CENTRE * off / 2.0
        val tall = used.maxOrNull() ?: 0f
        val short = used.minOrNull() ?: 0f
        if (tall > 0f) c += UNEVEN * (tall - short) / tall
        return c
    }

    /**
     * The share of the area that [fit]'s tile leaves empty inside itself. Text is as wide as its widest line
     * ([AlignItem.hug], measured at scale 1, times the scale it is drawn at, never more than the tile); a statistics
     * grid is empty where its last row has no cell. Titles are not counted (a title with air around it is meant to be),
     * and neither are drawables (they fill their shape).
     */
    private fun hollow(item: AlignItem, area: Double, fit: TileFit): Double = when (item.kind) {
        TileKind.TEXT -> if (item.hug > 0f) (fit.w - min(fit.w, item.hug * fit.scale)).toDouble() * fit.h / area else 0.0
        TileKind.STATISTIC -> (item.stat?.emptyShare(fit.columns) ?: 0f).toDouble() * fit.w * fit.h / area
        else -> 0.0
    }

    /** [top]: the tile touches the top edge; [air]: it runs across the top (a title there is owed its air). */
    override fun tileCost(item: AlignItem, space: AlignSpace, cw: Float, ch: Float, fit: TileFit, top: Boolean, air: Boolean): Double {
        val area = (space.width * space.height).toDouble().coerceAtLeast(1.0)
        val waste = (cw.toDouble() * ch - fit.w.toDouble() * fit.h) / area
        // Content grown into its cell is not rewarded or charged for its scale (only shrinking is), and its wrapping
        // is judged at its own size.
        val s = min(1.0, fit.scale.toDouble())
        var c = if (fit.cut) CUT else 0.0
        when (item.kind) {
            TileKind.TEXT -> {
                c += 5.0 * (1.0 - s) + 9.0 * max(0.0, 0.85 - s)
                c += 3.0 * waste
                c += HOLLOW * hollow(item, area, fit)
                c += 4.0 * max(0.0, 0.30 - cw.toDouble() / space.width)
                val at = fit.scale.coerceAtLeast(0.3f)
                val full = item.height(space.width / at).toDouble().coerceAtLeast(1.0)
                val wrapped = item.height(cw / at) / full
                c += 0.8 * min(max(0.0, wrapped - 1.3), 5.0)
            }
            TileKind.STATISTIC -> {
                // Shrunk as one unit: the same price as text, but nothing wraps, so fewer columns is the price instead.
                c += 5.0 * (1.0 - s) + 9.0 * max(0.0, 0.85 - s)
                c += 3.0 * waste
                c += HOLLOW * hollow(item, area, fit)
                c += 4.0 * max(0.0, 0.30 - cw.toDouble() / space.width)
                val designed = item.stat?.designed ?: 1
                if (fit.columns in 1 until designed) c += REFLOW * (designed - fit.columns)
            }
            TileKind.TITLE -> {
                c += 6.0 * (1.0 - s) + 9.0 * max(0.0, 0.85 - s)
                val at = fit.scale.coerceAtLeast(0.3f)
                val full = item.height(space.width / at).toDouble().coerceAtLeast(1.0)
                val wrapped = item.height(cw / at) / full
                c += TITLE_WRAP * min(max(0.0, wrapped - 1.0), 3.0)
                c += 2.0 * waste
                if (!top) c += 0.5
                else if (air && item.inset > 0f) c += NO_AIR * (1.0 - fit.inset / item.inset).coerceIn(0.0, 1.0)
            }
            TileKind.DRAWABLE -> {
                // A drawable is rewarded for every bit of the card it covers, up to about half of it: pictures are what a
                // card is for, so a tiling that shows one bigger is worth a little shrinking elsewhere.
                val frac = fit.w.toDouble() * fit.h / area
                c += 4.0 * waste
                c -= PICTURE * min(frac, 0.5)
                if (frac < 0.12) c += 3.0 * (0.12 - frac)
            }
        }
        return c
    }
}

/**
 * The three text sizes of a poster, in card pixels (the short side of a card is 1080, so they hold on every shape). The
 * painter draws a title at [TITLE], a statistic's value at [STAT] and everything else (body text, labels, list rows,
 * captions, the kicker) at [BODY], each at the Module size and Text size the person set.
 */
object FlexRole {
    const val TITLE = 144f
    const val STAT = 80f
    const val BODY = 36f

    /** A single big number (a streak's days, a 1RM) in a card of its own: between the title and the statistics. */
    const val HERO = 112f

    /** What the painter passes to a text paint to get [px] on the card at the standard module size ([FLEX_MODULE_SCALE]). */
    fun design(px: Float): Float = px / FLEX_MODULE_SCALE

    /** The sizes the whole poster steps between (a share of the role sizes), biggest last; the least is the floor of text. */
    val STEPS = floatArrayOf(0.6f, 0.7f, 0.8f, 0.9f, 1f)

    /** The sizes a title steps between on its own, biggest first (the poster's steps: 144, 130, 115, 101 and 86 px). */
    val TITLE_STEPS = floatArrayOf(1f, 0.9f, 0.8f, 0.7f, 0.6f, STAT / TITLE)
}

internal val FlexFit = TileFitter(FlexTileRules)
