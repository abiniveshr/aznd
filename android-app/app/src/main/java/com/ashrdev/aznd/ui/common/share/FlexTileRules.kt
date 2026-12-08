package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.tiling.AlignItem
import com.ashrdev.aznd.ui.common.tiling.AlignSpace
import com.ashrdev.aznd.ui.common.tiling.TileFit
import com.ashrdev.aznd.ui.common.tiling.TileFitter
import com.ashrdev.aznd.ui.common.tiling.TileKind
import com.ashrdev.aznd.ui.common.tiling.TileRules
import com.ashrdev.aznd.ui.common.tiling.TileSlots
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
 *  - Cards in slots (see [slotted]): a cell is a slot on a column grid ([gridShares]: whole, halves, thirds, and on a Wide card quarters); a text or
 *    statistic card is no wider than about [MEASURE] characters of body text and a panel keeps its shape, a picture its own shape (cropped
 *    at most [PICTURE_CROP]); a card reaches a slot's edge only when the room left is small ([TileSlots.slack]), otherwise it sits in the slot
 *    centred. The spare height of a column is spread evenly between its cards ([evenGaps]), and gutters that nearly line up are priced
 *    ([gutterCost]). How readily a card is split from its neighbours depends on the card's shape ([forShape]).
 *  - Priorities: drawables win spare room (their area is rewarded, and they are the ones to grow when there is
 *    slack and the last to shrink when there is none); titles are never shrunk, never wrapped when avoidable, and
 *    like the top edge.
 */
object FlexTileRules : TileRules {
    override val minTile = 140f
    override val resizeSnap = 0.03f
    override val dropGapReach = 40f
    override val swapShare = 0.18f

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
    override val spreadGap = 0f
    // Nothing grows to fill a card: no sparse-card boost, no growth past the role size (zoom.max 1), the rows keep their card's size.
    override val sparseBoost = 1f
    // The content budget (level 1) is the smallest step: a card only loses cards when they cannot fit at the least size.
    override val zoom = TileZoom(min = FlexRole.STEPS.first(), limit = FlexRole.STEPS.first(), max = 1f, steps = FlexRole.STEPS, absorb = true)

    // Cards in slots on a column grid (see the note above). The dashboard never sets these, so its tiling is as it was.
    override val slotted = true
    override val gridShares = floatArrayOf(1f / 2f, 1f / 3f, 2f / 3f)
    override val gridReach = 0.1f
    override val evenGaps = true
    override val expand = true
    override val wrapStepDown = true
    override val gapTiers = true
    override val wrapFloor = TITLE_FLOOR
    override val gutterCost = GUTTER
    override val gutterReach = 0.08f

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

    /**
     * The least scale running text keeps while a heavy list can show fewer entries instead (a list card then ends in "+ N more"): the
     * text of every card stays as big as this, about, however long one list is. One of the poster's steps (see [FlexRole.STEPS]).
     */
    const val SHARED_FLOOR = 0.8f

    /**
     * The poster stepping down for a heavy list never takes the title with it: a title is drawn at its own size (its own steps, see
     * [FlexRole.TITLE_STEPS]) and only a narrow tile may take it below this.
     */
    const val TITLE_FLOOR = 0.85f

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
    override val hugShare = 0.25f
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

    /** Gutters that nearly line up from one row to the next, per full reach of mismatch (see [TileRules.gutterCost]): enough to prefer one straight line to a waterfall. */
    const val GUTTER = 2.5

    /** The share of the poster's content area no card covers, per unit (a layout of small cards in big slots is empty, whatever they are). */
    const val EMPTY = 4.0

    /** Each gutter line beyond what the widest row needs (rows cutting at different places instead of one grid): per line. */
    const val LINES = 0.8

    /** Story's clear zones (the top and bottom 250 of 1920, see FlexPainter.clearZones) are occupied space for the layout when true. Off: they stay guides in the quick-share preview only. */
    const val CLEAR_ZONES = false

    /** The widest a text or statistic card is: this many characters of body text (about 40, the measure of a comfortable line). */
    const val MEASURE = 40

    /** The share of a photo that may be cropped to fit its slot (15 %); beyond that the photo keeps its shape and the rest of the slot is space. */
    const val PICTURE_CROP = 0.15f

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

    /** A picture narrower than this (width / height) is a tall one, and what the room round it costs (per share of the area, against 4 for the others). */
    const val TALL_PICTURE = 0.95f
    const val TALL_WASTE = 14.0

    /**
     * A text or statistic card that leaves its slot's width empty (beyond [TileSlots.slack]), per share of the slot: a card at its widest in a slot much
     * wider than it is has air beside it that a narrower slot would not (the card cannot grow past its measure, see [MEASURE]).
     */
    const val SLOT_EMPTY = 10.0

    /** A text card that wraps into more lines than it has across the poster, per extra share of its height (a sentence is read on one line where it can be). */
    const val WRAP = 2.0

    /** A graph is at least this share of the poster's short side tall, and its width / height is between [GRAPH_RATIO_MIN] and [GRAPH_RATIO_MAX]. */
    const val GRAPH_MIN_HEIGHT = 0.22f

    /** The least sizes relaxed step by step when a poster cannot hold them (see FlexPainter.planRelaxed): the photo's side and the graph's height, as shares of the short side. */
    val PHOTO_SIDES = floatArrayOf(PHOTO_SIDE, 0.30f, 0.25f, 0.25f)
    val GRAPH_MIN_HEIGHTS = floatArrayOf(GRAPH_MIN_HEIGHT, 0.20f, 0.18f, 0.15f)
    const val GRAPH_RATIO_MIN = 1.2f
    const val GRAPH_RATIO_MAX = 3f

    /** A photo is at least this share of the content area (one photo: [PHOTO_ALONE]), and never less than [PHOTO_SIDE] of the short side in its smaller dimension. */
    const val PHOTO_SHARE = 0.18f
    const val PHOTO_ALONE = 0.30f
    const val PHOTO_SIDE = 0.35f

    /** A calendar's day cell is at least this many body text heights across. */
    const val CALENDAR_CELL = 1.6f

    /** A picture, graph or calendar that leaves room empty in its slot beyond the slack, per share of the slot's side. */
    const val VOID = 8.0

    /** Photos side by side (one row or one column) that are not equally big, per share of the bigger one's area. */
    const val PHOTO_EQUAL = 3.0

    /** What each share a drawable is short of its least visible size costs (strong: a tiny graph or photo is worse than most other flaws). */
    const val VISIBLE = 14.0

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
    const val TITLE_WRAP = 22.0

    /**
     * A text or title whose last line is a few words alone (a runt), per unit of its runt price (1 for one word, 0.7 for
     * two, 0.4 for three; see FlexPainter's Lines.runt): 1.5 for a single word. A tile that is a little smaller or a
     * little wider and wraps cleanly wins over it, but never one that would be cut.
     */
    const val RUNT = 1.5

    /** A title that does not run across the whole card (a share of the width it gives up): the shipped presets put it above what it names, full width. */
    const val TITLE_SIDE = 3.0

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
    override fun groupCost(stacked: Boolean, sizes: FloatArray, used: FloatArray): Double = priced(stacked, sizes, used, SPLIT, 0.0)

    /** [groupCost] with the price of a split ([split], per extra part side by side) and of a stack ([stack], per extra part one under the other) given. */
    internal fun priced(stacked: Boolean, sizes: FloatArray, used: FloatArray, split: Double, stack: Double): Double {
        var c = GROUP
        if (stacked) return c + stack * (sizes.size - 1).coerceAtLeast(0)
        if (sizes.size < 2) return c
        val m = sizes.size
        val total = sizes.sum().toDouble().coerceAtLeast(1.0)
        var off = 0.0
        for (s in sizes) off += abs(s / total - 1.0 / m)
        c += split * (m - 1) + OFF_CENTRE * off / 2.0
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

    /** The price of the width a card leaves empty in its slot (see [SLOT_EMPTY]); nothing unless the ruleset puts cards in slots. */
    private fun slotEmpty(cw: Float, fit: TileFit, price: Double, item: AlignItem): Double {
        if (!slotted) return 0.0
        // The cards are drawn as wide as their slots; the slot is too wide when it is beyond the card's measure (at the scale it is drawn at) by more than the slack.
        val left = cw - min(fit.w, item.maxW * min(1f, fit.scale)) - TileSlots.slack(FLEX_CARD_SHORT.toFloat())
        return if (left > 0f) price * left / cw else 0.0
    }

    /**
     * What a drawable costs for being too small to read: a photo under its share of the content area or [PHOTO_SIDE] of the short side across, a graph
     * or calendar under [GRAPH_MIN_HEIGHT] of the short side tall or outside the shapes [GRAPH_RATIO_MIN]..[GRAPH_RATIO_MAX]. Per share short of the least.
     */
    private fun visibility(item: AlignItem, fit: TileFit, space: AlignSpace): Double {
        val short = min(space.width, space.height + 0f).coerceAtLeast(1f)
        val side = min(FLEX_CARD_SHORT.toFloat(), short)
        val shape = item.drawable ?: return 0.0
        if (shape.crops) {
            val frac = fit.w.toDouble() * fit.h / (space.width.toDouble() * space.height).coerceAtLeast(1.0)
            val across = min(fit.w, fit.h)
            val least = if (item.minShare > 0f) item.minShare else PHOTO_SHARE
            return VISIBLE * (max(0.0, least - frac) / least + max(0.0, (PHOTO_SIDE * side - across).toDouble()) / (PHOTO_SIDE * side))
        }
        if (fit.h <= 0f) return 0.0
        val ratio = fit.w / fit.h
        val low = max(0.0, (GRAPH_MIN_HEIGHT * side - fit.h).toDouble()) / (GRAPH_MIN_HEIGHT * side)
        val shapeOff = max(0f, GRAPH_RATIO_MIN - ratio) / GRAPH_RATIO_MIN + max(0f, ratio - GRAPH_RATIO_MAX) / GRAPH_RATIO_MAX
        return VISIBLE * (low + 0.5 * shapeOff)
    }

    /** [top]: the tile touches the top edge; [air]: it runs across the top (a title there is owed its air). */
    override fun tileCost(item: AlignItem, space: AlignSpace, cw: Float, ch: Float, fit: TileFit, top: Boolean, air: Boolean): Double =
        tileCostAt(item, space, cw, ch, fit, top, air, SLOT_EMPTY)

    /** [tileCost] with the price of a card that leaves room empty in its slot given ([empty], see [SLOT_EMPTY]). */
    internal fun tileCostAt(item: AlignItem, space: AlignSpace, cw: Float, ch: Float, fit: TileFit, top: Boolean, air: Boolean, empty: Double): Double {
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
                c += slotEmpty(cw, fit, empty, item)
                val at = fit.scale.coerceAtLeast(0.3f)
                val full = item.height(space.width / at).toDouble().coerceAtLeast(1.0)
                val wrapped = item.height(cw / at) / full
                c += WRAP * min(max(0.0, wrapped - 1.05), 5.0)
                c += RUNT * item.runt(cw / at)
            }
            TileKind.STATISTIC -> {
                // Shrunk as one unit: the same price as text, but nothing wraps, so fewer columns is the price instead.
                c += 5.0 * (1.0 - s) + 9.0 * max(0.0, 0.85 - s)
                c += 3.0 * waste
                c += HOLLOW * hollow(item, area, fit)
                c += 4.0 * max(0.0, 0.30 - cw.toDouble() / space.width)
                c += slotEmpty(cw, fit, empty, item)
                val designed = item.stat?.designed ?: 1
                if (fit.columns in 1 until designed) c += REFLOW * (designed - fit.columns)
            }
            TileKind.TITLE -> {
                c += 6.0 * (1.0 - s) + 9.0 * max(0.0, 0.85 - s)
                val at = fit.scale.coerceAtLeast(0.3f)
                val full = item.height(space.width / at).toDouble().coerceAtLeast(1.0)
                val wrapped = item.height(cw / at) / full
                c += TITLE_WRAP * min(max(0.0, wrapped - 1.0), 3.0)
                c += RUNT * item.runt(cw / at)
                c += 2.0 * waste
                // A title runs across the card, over what it names: one in a narrow column, with other cards beside it, costs by how much of the width it gives up.
                c += TITLE_SIDE * (1.0 - (cw.toDouble() / space.width).coerceIn(0.0, 1.0))
                // A title has no preferred place (a photo may come above it); only at the top edge is it owed its air.
                if (top && air && item.inset > 0f) c += NO_AIR * (1.0 - fit.inset / item.inset).coerceIn(0.0, 1.0)
            }
            TileKind.DRAWABLE -> {
                // A drawable is rewarded for every bit of the card it covers, up to about half of it: pictures are what a
                // card is for, so a tiling that shows one bigger is worth a little shrinking elsewhere.
                val frac = fit.w.toDouble() * fit.h / area
                // A tall picture (9:16, 3:4, 4:5) in a wide cell leaves its sides empty: that room is charged more, so a column beside the other cards wins.
                val tall = item.drawable?.let { it.ratioMax <= 1f && it.ratio < TALL_PICTURE } == true
                c += (if (tall) TALL_WASTE else 4.0) * waste
                c -= PICTURE * min(frac, 0.5)
                c += visibility(item, fit, space)
                // A picture that does not reach the sides of its slot (past the slack) leaves a void a column of the right width would not.
                val slack = TileSlots.slack(FLEX_CARD_SHORT.toFloat())
                if (item.drawable?.hasContent == true) {
                    c += VOID * (max(0f, cw - fit.w - slack) / cw + max(0f, ch - fit.h - slack) / ch)
                }
            }
        }
        return c
    }
}

/**
 * [FlexTileRules] for a poster of one shape: how readily its cards are split (side by side) or stacked, and which fractions of the width its
 * columns snap to. A Wide poster is cheap to split and pays for a tall stack; a Story poster pays more to split; Square and Post are between.
 * Everything else is [FlexTileRules]'s (the object is the delegate). Get it with [FlexTileRules.forShape]: one instance per shape, so a search
 * that is handed it twice sees the same rules.
 */
class FlexShapeRules internal constructor(
    /** The most columns the poster's default tiling has (see [FlexTileRules.columnsFor]). */
    val columns: Int,
    private val split: Double,
    private val stack: Double,
    override val gridShares: FloatArray,
    /** The price of a text or statistic card narrower than its slot (see [FlexTileRules.SLOT_EMPTY]): low where one column is the shape (Story), where the slot is the poster's width. */
    private val empty: Double = FlexTileRules.SLOT_EMPTY
) : TileRules by FlexTileRules {
    override fun tileCost(item: AlignItem, space: AlignSpace, cw: Float, ch: Float, fit: TileFit, top: Boolean, air: Boolean): Double =
        FlexTileRules.tileCostAt(item, space, cw, ch, fit, top, air, empty)

    override fun groupCost(stacked: Boolean, sizes: FloatArray, used: FloatArray): Double = FlexTileRules.priced(stacked, sizes, used, split, stack)
}

/** The shapes a poster has, as the rules tell them apart. */
enum class FlexShape { STORY, POST, SQUARE, WIDE, FREE }

private val SHAPE_RULES = mapOf(
    // A Story pays more to split: one column is the shape, and a split halves the width of a tall poster.
    FlexShape.STORY to FlexShapeRules(1, 15.0, 0.0, floatArrayOf(1f / 2f, 1f / 3f, 2f / 3f), 2.0),
    FlexShape.POST to FlexShapeRules(2, 0.45, 0.0, floatArrayOf(1f / 2f, 1f / 3f, 2f / 3f), 6.0),
    FlexShape.SQUARE to FlexShapeRules(2, 0.35, 0.0, floatArrayOf(1f / 2f, 1f / 3f, 2f / 3f)),
    // A Wide poster is cheap to split, pays for a tall stack on it, and also has quarters.
    FlexShape.WIDE to FlexShapeRules(3, 0.1, 0.2, floatArrayOf(1f / 2f, 1f / 3f, 2f / 3f, 1f / 4f, 3f / 4f)),
    FlexShape.FREE to FlexShapeRules(1, 0.5, 0.0, floatArrayOf(1f / 2f, 1f / 3f, 2f / 3f))
)

/** The rules for a poster of [shape]. */
fun FlexTileRules.forShape(shape: FlexShape): TileRules = SHAPE_RULES.getValue(shape)

/**
 * How many columns the default tiling of [cards] cards (not counting a title that runs across the top) has on a poster of [shape]: Wide two
 * or three, Square and Post one or two (two once there are enough cards to fill them), Story one.
 */
fun FlexTileRules.columnsFor(shape: FlexShape, cards: Int): Int = when (shape) {
    FlexShape.WIDE -> if (cards <= 1) 1 else if (cards <= 5) 2 else 3
    FlexShape.SQUARE -> if (cards <= 3) 1 else 2
    FlexShape.POST -> if (cards <= 4) 1 else 2
    FlexShape.STORY, FlexShape.FREE -> 1
}

/** The most columns Best fit tries on a poster of [shape]: Wide three, Square and Post two, Story one. */
fun FlexTileRules.maxColumns(shape: FlexShape): Int = (forShape(shape) as FlexShapeRules).columns

/**
 * The widest a text or statistic card is at scale 1, card pixels: [FlexTileRules.MEASURE] characters of body text ([bodyPx] a body line's
 * size, an average character about half of it) plus the padding of its panel on both sides ([panelPad], 0 without a panel).
 */
fun FlexTileRules.measureOf(bodyPx: Float, panelPad: Float): Float = MEASURE * 0.5f * bodyPx + 2f * panelPad

/**
 * The most a photo's shape may be cropped to fit a slot (see [FlexTileRules.PICTURE_CROP]), as the range of shapes (width / height) around its
 * own shape [own]: cropping a share [crop] of one side changes the shape by that much, either way.
 */
fun FlexTileRules.croppedRange(own: Float, crop: Float = FlexTileRules.PICTURE_CROP): ClosedFloatingPointRange<Float> =
    (own * (1f - crop))..(own / (1f - crop))

/**
 * The three text sizes of a poster, in card pixels (the short side of a card is 1080, so they hold on every shape). The
 * painter draws a title at [TITLE], a statistic's value at [STAT] and everything else (body text, labels, list rows,
 * captions, the kicker) at [BODY], each at the Module size and Text size the person set.
 */
object FlexRole {
    const val TITLE = 104f
    const val STAT = 80f
    const val BODY = 36f

    /** A single big number (a streak's days, a 1RM) in a card of its own: between the title and the statistics. */
    const val HERO = 112f

    /** What the painter passes to a text paint to get [px] on the card at the standard module size ([FLEX_MODULE_SCALE]). */
    fun design(px: Float): Float = px / FLEX_MODULE_SCALE

    /** The sizes the whole poster steps between (a share of the role sizes), biggest last; the least is the floor of text. */
    val STEPS = floatArrayOf(0.6f, 0.7f, 0.8f, 0.85f, 0.9f, 1f)

    /** The sizes a title steps between on its own, biggest first (104, 96, 88 and 80 px at the standard size). */
    val TITLE_STEPS = floatArrayOf(1f, 0.92f, 0.85f, STAT / TITLE)
}

internal val FlexFit = TileFitter(FlexTileRules)
