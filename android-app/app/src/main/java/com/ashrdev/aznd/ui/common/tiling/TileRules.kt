package com.ashrdev.aznd.ui.common.tiling

import kotlin.math.floor

enum class TileKind { TITLE, DRAWABLE, STATISTIC, TEXT }

/**
 * How a tiling's level (q) turns into the scale content is drawn at (z). [steps], when given, are the only scales there
 * are: z is rounded down to the nearest of them, so the whole card steps between a few sizes instead of drifting (null
 * keeps z continuous). [absorb]: a picture stays at its least size until the text is at its natural size (q 3); only then does it
 * grow, into the room the text leaves (see [pOf]); off, it grows and shrinks along with the text.
 */
class TileZoom(val min: Float, val limit: Float, val max: Float, val steps: FloatArray? = null, val absorb: Boolean = false) {

    fun zOf(q: Float): Float {
        val z = when {
            q <= 1f -> min + (limit - min) * q.coerceAtLeast(0f)
            q <= 3f -> limit + (1f - limit) * (q - 1f) / 2f
            q <= 4f -> 1f
            else -> 1f + (max - 1f) * (q - 4f).coerceAtMost(1f)
        }
        val fine = floor(z * STEPS) / STEPS
        val s = steps ?: return fine
        var best = s.min()
        for (v in s) if (v <= fine + 0.0001f && v > best) best = v
        return best
    }

    /** [s] snapped down to the nearest allowed step; unchanged without steps, at 1 or more, or below the least step: for a size that is found rather than asked for. */
    fun snap(s: Float): Float {
        val list = steps ?: return s
        if (s >= 1f) return s
        var best = -1f
        for (v in list) if (v <= s + 0.0001f && v > best) best = v
        return if (best < 0f) s else best
    }

    fun pOf(q: Float): Float = if (absorb) when {
        q <= Q_NATURAL -> -1f
        q <= Q_TOP -> q - 4f
        else -> 1f
    } else when {
        q <= 1f -> -1f
        q <= 3f -> (q - 1f) / 2f - 1f
        q <= 4f -> q - 3f
        else -> 1f
    }

    companion object {
        const val Q_BUDGET = 1f
        const val Q_NATURAL = 3f
        const val Q_TOP = 5f
        private const val STEPS = 400f
    }
}

interface TileRules {
    val minTile: Float
    val resizeSnap: Float
    val dropGapReach: Float
    val swapShare: Float

    val splitLow: Float
    val splitHigh: Float
    val rowGrow: Float

    /**
     * Side by side, a picture takes the width its row leaves after the other parts have what they need at natural size
     * (within its own cap and least width), instead of the width that makes the parts equally tall. Off keeps the
     * equal-height split.
     */
    val pictureFirstRows: Boolean get() = false

    /**
     * How far past its own height cap a picture may be drawn when its cell has room nobody else can use: the cap
     * keeps a picture from growing while other content shrinks, but room left over at the end is better spent on it
     * than left empty. 1 keeps the cap hard.
     */
    val pictureOverflow: Float get() = 1f

    /** Whether the automatic stack may pair a small block beside its neighbour (see [TileFlow]). Off leaves it a plain stack. */
    val pairsSmall: Boolean get() = false

    /**
     * When a stack ends above the bottom of its room and nothing can grow into what is left, that room is spread: half
     * of it widens the gaps (each by at most this share of the stack's room), the rest is an equal margin above and
     * below, so the content sits centred instead of at the top over a hole. 0 keeps the stack at the top.
     */
    val spreadGap: Float get() = 0f

    /**
     * A card that would leave more than [sparseMargin] of its room as spread margin lets titles, text and statistics
     * grow past their caps by this factor (together, so their size relation stays), as far as the width allows, before
     * the margin is spread. 1 keeps the caps.
     */
    val sparseBoost: Float get() = 1f
    val sparseMargin: Float get() = 0.25f

    /**
     * Side by side, the two parts of an automatic row are split where the taller of them is shortest (so the row needs the
     * least height), and the split stays at the width the parts ask for unless that gains clearly. Off (the default) splits
     * where the two parts are equally tall, which can flip between splits as text wraps.
     */
    val splitByTallest: Boolean get() = false

    /**
     * The room of a stack that nothing can grow into, after the widened gaps (see [spreadGap]), stays below the content
     * (the content starts at the top) instead of being split into an equal margin above and below.
     */
    val spareBelow: Boolean get() = false

    /** A stack whose weights the user set gives each cell exactly its share: a cell is not held to the height its content can use (room it cannot use stays empty). A cell that is too small for its content takes what it needs from the others, so the weights are a request and the least sizes win. */
    val weightsExact: Boolean get() = false

    /**
     * [reflowKeep] is a size, not a share: a statistic keeps its columns while they fit at that scale or more, and takes
     * fewer columns only below it (so the layout never flips back as the card steps down, and is not a share of what
     * the other layout would give). Off, [reflowKeep] is the share of the bigger layout's scale.
     */
    val reflowIsFloor: Boolean get() = false

    /** A row's content may not grow past its card's own level (see [rowGrow]): the row's parts keep the card's scale at most. */
    val rowKeepsLevel: Boolean get() = false

    /** Side by side, a statistic is not squeezed below the width of its narrowest layout at full size while the row has room for it. */
    val statKeepsSize: Boolean get() = false
    val zoom: TileZoom

    /**
     * Cards sit in slots (see [TileSlots]): a cell is a slot on the column grid, and the card in it has its natural size within its limits
     * ([TileItem.maxW], the picture's shape range) instead of always taking the whole cell. A card reaches a cell's edge only when the
     * room left is small ([TileSlots.slack]); the rest stays as space, spread evenly between the cards of a column ([evenGaps]).
     * Off (the default) keeps every tile as wide as its cell.
     */
    val slotted: Boolean get() = false

    /**
     * Side by side, the split of a two part row moves to the nearest of these shares of the row (the first part's share) when that costs the
     * row little height, so the edges of columns line up from row to row (see [TileSolver]); three or more equal parts snap to equal shares.
     * Null keeps the engine's own list of simple shares (1:1, 1:2, 2:1 ...).
     */
    val gridShares: FloatArray? get() = null

    /** How far (a share of the row) a split may be from a grid share and still move to it; the default is the engine's own reach. */
    val gridReach: Float get() = 0.05f

    /**
     * A stack whose parts leave room nothing can grow into spreads it evenly: the gaps between the parts and the margin below (and above,
     * unless the stack starts with a title) are all the same size, instead of one hole at the end. Off keeps the room where it is.
     */
    val evenGaps: Boolean get() = false

    /**
     * Cards grow to the edges of their slots and the content area: spare height of a stack goes to its pictures first, then to lists, panels and
     * statistics (at most [expandMax] times their height), and only what none of them can take is spread as gaps ([evenGaps]).
     */
    val expand: Boolean get() = false

    /**
     * With [expand], the most a stack's most stretchable card (a picture, else a list, panel or statistic, else the last card) is grown to when the cards
     * could not take the room up to [expandMax], as a multiple of its natural height: columns of a row then end on one line instead of in gaps.
     */
    val expandHard: Float get() = 3f

    /**
     * A title that would wrap in its cell is first drawn one poster step smaller (the largest step in [TileZoom.steps] at which it does not wrap, not
     * below its least scale) before the wrap is accepted.
     */
    val wrapStepDown: Boolean get() = false

    /** The smallest scale a wrap is avoided at by stepping down (see [wrapStepDown]): below it the wrap is accepted rather than make the title jarringly small. */
    val wrapFloor: Float get() = 0f

    /** Related cards (equal [TileItem.bond]) next to each other in a stack sit at half the gap, rounded to the 4 px grid. */
    val gapTiers: Boolean get() = false

    /** With [expand], the most a list, panel or statistic is grown to, as a multiple of its natural height. */
    val expandMax: Float get() = 2f

    /**
     * With [evenGaps], the most a gap between the cards of a stack is widened, as a multiple of the normal gap (2 = up to three times the gap);
     * room beyond that is split above and below the stack, 40 % above and 60 % below.
     */
    val evenGapMax: Float get() = 2f

    /**
     * The aligner prices gutters that nearly line up from one row of a stack to the next but not quite (a waterfall): per unit of the
     * mismatch, a share of [gutterReach] of the row's width. 0 (the default) does not look at them.
     */
    val gutterCost: Double get() = 0.0

    /** Gutters of neighbouring rows closer than this share of the width are meant to be one straight line: any gap between them is a mismatch. */
    val gutterReach: Float get() = 0.08f

    /**
     * A statistic whose layout would cover less than this share of its cell, grown as far as [fillMax] lets it, takes
     * the layout that covers the most when that is clearly more (see [TileFitter.statistic]): beside a tall picture a
     * statistic reflows into fewer columns and grows to the picture's height instead of sitting in a hole. 0 keeps
     * the layout the reflow rule picked.
     */
    val statFillShare: Float get() = 0f

    val textMinScale: Float
    val statMinScale: Float
    val fillMax: Float
    val fillTitle: Float
    val hugShare: Float
    val hugPx: Float
    val hugSlack: Float
    val titleKeep: Float
    val reflowKeep: Float

    val drawableLeastTiles: Float
    val drawableLeastShare: Float

    val cutCost: Double
    val hiddenCost: Double
    val raggedCost: Double
    val edgesCost: Double
    val leftOverCost: Double

    fun minScale(kind: TileKind): Float
    fun priority(kind: TileKind): Float
    fun appetite(kind: TileKind): Float

    fun tileCost(item: AlignItem, space: AlignSpace, cw: Float, ch: Float, fit: TileFit, top: Boolean, air: Boolean = top): Double

    /**
     * The least [tileCost] can ever be for a tile of [kind], whatever its cell (0 unless the kind earns a reward, as
     * pictures do for the area they cover). [groupCost] is never negative. The search uses this to drop a split as soon
     * as the parts it has priced, plus the least the rest could cost, cannot beat the best split it already has.
     */
    fun tileCostFloor(kind: TileKind): Double
    fun groupCost(stacked: Boolean, sizes: FloatArray, used: FloatArray): Double
}
