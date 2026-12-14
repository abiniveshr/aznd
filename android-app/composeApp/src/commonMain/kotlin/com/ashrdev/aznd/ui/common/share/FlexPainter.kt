package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import com.ashrdev.aznd.platform.AColor
import com.ashrdev.aznd.platform.ConcurrentMap
import com.ashrdev.aznd.platform.ParallelPool
import com.ashrdev.aznd.platform.ThreadLocalValue
import com.ashrdev.aznd.platform.availableProcessors
import com.ashrdev.aznd.platform.drawImageInRect
import com.ashrdev.aznd.platform.drawImageRegion
import com.ashrdev.aznd.platform.drawImageWithMatrix
import com.ashrdev.aznd.platform.identityHashCode
import com.ashrdev.aznd.platform.restoreToCount
import com.ashrdev.aznd.platform.saveCount
import com.ashrdev.aznd.platform.saveForRestore
import com.ashrdev.aznd.platform.withLocalMatrix
import com.ashrdev.aznd.ui.theme.Affine
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.platform.formatLocal
import com.ashrdev.aznd.ui.calendar.CalendarGridPlan
import com.ashrdev.aznd.ui.calendar.CalendarView
import com.ashrdev.aznd.ui.calendar.MonthKey
import com.ashrdev.aznd.ui.calendar.calendarCellSide
import com.ashrdev.aznd.ui.calendar.title
import com.ashrdev.aznd.ui.theme.BorderKind
import com.ashrdev.aznd.ui.theme.FillRender
import com.ashrdev.aznd.ui.common.tiling.AlignItem
import com.ashrdev.aznd.ui.common.tiling.AlignSpace
import com.ashrdev.aznd.ui.common.tiling.DrawableShape
import com.ashrdev.aznd.ui.common.tiling.DropZone
import com.ashrdev.aznd.ui.common.tiling.StatShape
import com.ashrdev.aznd.ui.common.tiling.TileAligner
import com.ashrdev.aznd.ui.common.tiling.TileBudget
import com.ashrdev.aznd.ui.common.tiling.TileArea
import com.ashrdev.aznd.ui.common.tiling.TileCell
import com.ashrdev.aznd.ui.common.tiling.TileDivider
import com.ashrdev.aznd.ui.common.tiling.TileFit
import com.ashrdev.aznd.ui.common.tiling.TileFlow
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileHide
import com.ashrdev.aznd.ui.common.tiling.TileLock
import com.ashrdev.aznd.ui.common.tiling.TileItem
import com.ashrdev.aznd.ui.common.tiling.TileKind
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.common.tiling.TileRules
import com.ashrdev.aznd.ui.common.tiling.TileSlots
import com.ashrdev.aznd.ui.common.tiling.TileSolved
import com.ashrdev.aznd.ui.common.tiling.TileSolver
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.common.tiling.TileZoom
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A block's tile on the card, in card pixels (see [FLEX_CARD_SHORT]): only as big as its content needs, so this is also
 * what can be tapped and grabbed. [scale] is how far its content had to shrink to fit (1 = natural size) and
 * [drawn] the height that content takes at that scale. The tile sits inside its cell, the space the tiling
 * gave it, which can be bigger.
 */
class FlexBlockBox(
    override val id: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val scale: Float = 1f,
    val drawn: Float = height,
    override val cellLeft: Float = left,
    override val cellTop: Float = top,
    override val cellWidth: Float = width,
    override val cellHeight: Float = height,
    /** A statistic: the number of columns its layout took (0 for the other classes). */
    val columns: Int = 0,
    /** The room above the content, part of [height] (and not of [drawn]): a banner title's air and the band a poster style reserves at the top of the tile. */
    val inset: Float = 0f,
    /** The tile was stretched to its cell's height (its panel fills the cell); its content takes [contentHeight]. */
    val stretched: Boolean = false,
    /** The band a poster style reserves at the bottom of the tile, part of [height] (and not of [drawn]). */
    val tail: Float = 0f,
    /** The id of the photo card this card is laid on (see [FlexBlock.overlay]); -1 for a card with a tile of its own. Such a box lies inside the photo's tile. */
    val onPhoto: Int = -1,
    /** A before / after housing (see [FlexBlock.pair]): how its two sides sit in this tile, as the layout engine chose (side by side or stacked, never Auto); null for any other card. */
    val pairLink: FlexPairLink? = null,
    /** A Before / after container ([FlexBlockType.COMPARE]): where each card inside it sits in this tile, card pixels (see [FlexPlan.childAt]); empty for any other card. */
    val kids: List<FlexKidBox> = emptyList()
) : TileCell {
    /** How tall the tile's content is, its bands included: [height] unless the tile was stretched. */
    val contentHeight: Float get() = if (stretched) drawn + inset + tail else height

    fun contains(x: Float, y: Float) = x >= left && x <= left + width && y >= top && y <= top + height
}

/**
 * A card inside a Before / after container, as the container's tile lays it out: [rects] are the places it takes on the card, in card pixels. Side by
 * side it is one rectangle across both sides (its row, change chip included); stacked it is one for each side's block.
 */
class FlexKidBox(val id: Int, val rects: List<Rect>) {
    /** The smallest rectangle that holds every place of the card. */
    val bounds: Rect get() = Rect(rects.minOf { it.left }, rects.minOf { it.top }, rects.maxOf { it.right }, rects.maxOf { it.bottom })

    fun contains(x: Float, y: Float): Boolean = rects.any { x >= it.left && x <= it.right && y >= it.top && y <= it.bottom }
}

/** A block drawn this far (card pixels) from where the layout put it: used to glide blocks to new places. */
class FlexPose(val dx: Float, val dy: Float)

/**
 * Transient state of the View page while blocks are being moved: how far each block currently is from its
 * place, and the block that is held (floating under the finger, drawn on top, lifted by [lift] 0..1) at
 * ([heldLeft], [heldTop]) in card pixels.
 */
class FlexPoses(
    val offsets: Map<Int, FlexPose> = emptyMap(),
    val heldId: Int? = null,
    val heldLeft: Float = 0f,
    val heldTop: Float = 0f,
    val lift: Float = 0f,
    /** The size the held block floats at (its tile where it was picked up); null: its tile in the plan drawn. */
    val heldBox: FlexBlockBox? = null,
    /**
     * Above 0: the held block is also drawn in its own place in the plan, this opaque (0..1): where it will land, when
     * the plan drawn is the card as the drop would leave it. 0: its place is left empty.
     */
    val landing: Float = 0f
)

/**
 * The result of laying a card out, without drawing it: the card's height (fixed by the size, or taken from
 * the content for Free size), the tiles, how far the content in them had to shrink, and what did not fit.
 * Compute it once per change ([FlexPainter.plan]) and hand it to [FlexPainter.draw] and to the UI.
 */
class FlexPlan(
    /** The card's size in card pixels: 1080 along its shorter side (see [FLEX_CARD_SHORT]). */
    val width: Float,
    val height: Float,
    val boxes: List<FlexBlockBox>,
    /** The tiling actually drawn: the saved layout with the blocks that are not on the card left out and new ones added. */
    override val tree: TileNode?,
    /** The borders between neighbouring tiles, for resizing. */
    val dividers: List<TileDivider>,
    /** How much room each child of each group has along the split, by the group's path in [tree]. */
    val groupSizes: Map<List<Int>, List<Float>>,
    /** The area the tiles fill, in card pixels, and the gap between tiles. */
    override val contentLeft: Float,
    override val contentTop: Float,
    override val contentWidth: Float,
    override val contentHeight: Float,
    override val gap: Float,
    /** The blocks that are on the card (enabled, have something to show, within the size's limit), in order. */
    val shownIds: List<Int>,
    /** Enabled blocks left out because this size only fits [limit] of them. */
    val hidden: List<Int>,
    /** Some content is still too big for its tile at the smallest scale, so it is cut off at the tile's edge. */
    val clipped: Boolean,
    /** The smallest scale any tile's content was shrunk to (1 = none shrunk). */
    val minScale: Float,
    val limit: Int,
    /** Free size only: a card taller than most apps handle well. */
    val tooTall: Boolean,
    /** How the blocks were placed. In [FlexLayoutMode.FREE] every box is where it was put, the later on top; [tree] is null. */
    val mode: FlexLayoutMode = FlexLayoutMode.SPLIT,
    val zoom: Float = 1f,
    val crowded: Boolean = false,
    val rules: List<TileDivider> = dividers,
    /** The biggest step the header's title may be drawn at (see [FlexRole.TITLE_STEPS]): 1 unless a crowded card shrank its title before stepping everything down. */
    val titleCap: Float = 1f,
    /** The Module size the boxes were laid out at: the style's, unless the card was held at an earlier size so its text does not shrink as the slider grows (see [FlexPainter.plan]); 0 when the style's applies. */
    val moduleScale: Float = 0f,
    /** How many entries each list card keeps (by block id) so the poster's text could stay at its shared size; the rest is shown as "+ N more". Empty when nothing was trimmed. */
    val trims: Map<Int, Int> = emptyMap(),
    /** The photo card drawn as the poster's backdrop (see [FLEX_PHOTO_BACKGROUND_VARIANT]): the whole card, edge to edge; it takes no tile, so it is not in [boxes]. Null when the poster has none. */
    val backdrop: FlexBlockBox? = null,
    /** The cards that float (see [FlexBlock.placement]): boxes of the plan that are not tiles of the tiling, drawn above the others. */
    val floating: Set<Int> = emptySet()
) : TileArea {
    /** This plan with the floating cards' boxes [extra] added on top of its tiles. */
    internal fun withFloating(extra: List<FlexBlockBox>): FlexPlan = FlexPlan(
        width, height, boxes + extra, tree, dividers, groupSizes, contentLeft, contentTop, contentWidth, contentHeight, gap,
        shownIds + extra.map { it.id }, hidden, clipped, minScale, limit, tooTall, mode, zoom, crowded, rules, titleCap, moduleScale, trims, backdrop,
        extra.map { it.id }.toSet()
    ).also { it.suggestedAspect = suggestedAspect }

    /**
     * A smaller poster size that this card's content fills better (see [FlexPainter.suggestedAspect]), or null when the size it has is fine. Not set by
     * [FlexPainter.plan] (it is a few more plans): [FlexPainter.planSuggesting] sets it.
     */
    var suggestedAspect: FlexAspect? = null

    /** The tiles the tiling placed: the cards laid on a photo (see [FlexBlockBox.onPhoto]) are inside one of them, not cells of their own. */
    override val cells: List<TileCell> get() = boxes.filter { it.onPhoto < 0 && it.id !in floating }

    /** The block under a point: its tile; in free mode its whole box, the topmost one. */
    fun hit(x: Float, y: Float, locked: Set<Int> = emptySet()): FlexBlockBox? {
        // A locked card is not there for a touch: what lies beneath it (another card, the backdrop) gets it.
        val live = if (locked.isEmpty()) boxes else boxes.filter { it.id !in locked }
        return if (mode == FlexLayoutMode.FREE) live.lastOrNull { it.cellContains(x, y) }
        // A card on a photo is above the photo's tile, and a point on no tile is on the backdrop photo, when there is one.
        // A floating card is above everything (the later, the higher).
        else live.lastOrNull { it.id in floating && it.cellContains(x, y) }
            ?: live.firstOrNull { it.onPhoto >= 0 && it.contains(x, y) } ?: live.firstOrNull { it.id !in floating && it.contains(x, y) }
            ?: backdrop?.takeIf { it.id !in locked && it.contains(x, y) }
    }
    fun box(id: Int): FlexBlockBox? = boxes.firstOrNull { it.id == id } ?: backdrop?.takeIf { it.id == id }

    /** How the before / after housing [id] sits on this plan: [FlexPairLink.SIDE_BY_SIDE] or [FlexPairLink.STACKED] (the choice behind Auto); null when the card is not a housing. */
    fun pairLink(id: Int): FlexPairLink? = box(id)?.pairLink

    /** The cards inside Before / after container [containerId] that the plan drew, in the container's order (ids). */
    fun childrenOf(containerId: Int): List<Int> = box(containerId)?.kids?.map { it.id }.orEmpty()

    /**
     * The card inside container [containerId] under a point (card pixels), or null when the point is on the container's own parts (its headings, the
     * gaps) or off it. [hit] returns the container; the View page asks this to select a card inside an already selected container.
     */
    fun childAt(containerId: Int, x: Float, y: Float): Int? = box(containerId)?.kids?.firstOrNull { it.contains(x, y) }?.id

    /** The smallest rectangle (card pixels) that holds card [id] inside its container; null when it is not drawn inside one. Stacked it spans both sides: see [childBoxes]. */
    fun childBox(id: Int): Rect? = kidOf(id)?.bounds

    /** Every place card [id] takes inside its container (side by side: one; stacked: one for each side), card pixels. */
    fun childBoxes(id: Int): List<Rect> = kidOf(id)?.rects.orEmpty()

    private fun kidOf(id: Int): FlexKidBox? {
        for (b in boxes) b.kids.firstOrNull { it.id == id }?.let { return it }
        return null
    }
    /** The borders the tile of block [id] touches. */
    fun dividersOf(id: Int): List<TileDivider> = dividers.filter { id in it.adjacent }

    /**
     * The resize bars of block [id]'s tile: for each side of its cell that is a border with other tiles, the border
     * ([TileDivider], what a drag moves) and the bar along that side, as long as the cell's side (not the whole
     * border, which can run past it beside other tiles). At most one per side: the border that lies on it.
     */
    fun edgesOf(id: Int): List<FlexEdge> {
        val b = box(id) ?: return emptyList()
        val out = ArrayList<FlexEdge>(4)
        for (side in FlexSide.entries) {
            // Where the border along that side runs: in the middle of the gap next to the cell.
            val at = when (side) {
                FlexSide.LEFT -> b.cellLeft - gap / 2f
                FlexSide.RIGHT -> b.cellLeft + b.cellWidth + gap / 2f
                FlexSide.TOP -> b.cellTop - gap / 2f
                FlexSide.BOTTOM -> b.cellTop + b.cellHeight + gap / 2f
            }
            val across = side == FlexSide.TOP || side == FlexSide.BOTTOM
            val d = dividersOf(id)
                // A border between stacked tiles is a line across: the top or bottom side.
                .filter { it.vertical == across }
                .minByOrNull { abs((if (across) it.cy else it.cx) - at) }
                ?.takeIf { abs((if (across) it.cy else it.cx) - at) <= gap / 2f + 2f }
                ?: continue
            out += if (across) FlexEdge(d, side, b.cellLeft, at, b.cellLeft + b.cellWidth, at)
            else FlexEdge(d, side, at, b.cellTop, at, b.cellTop + b.cellHeight)
        }
        return out
    }
}

/** A side of a tile's cell. */
enum class FlexSide { LEFT, TOP, RIGHT, BOTTOM }

/**
 * A resize bar on side [side] of a selected tile: dragging it moves [divider] (as [TileTree.resized] does), so the tile
 * and the tiles on the other side of it share the space differently. [x0], [y0] to [x1], [y1]: the bar (card pixels),
 * along the middle of the gap.
 */
class FlexEdge(val divider: TileDivider, val side: FlexSide, val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    /** How far point [x], [y] is from the bar (0 on it). */
    fun distance(x: Float, y: Float): Float {
        val dx = max(0f, max(min(x0, x1) - x, x - max(x0, x1)))
        val dy = max(0f, max(min(y0, y1) - y, y - max(y0, y1)))
        return sqrt(dx * dx + dy * dy)
    }
}

/**
 * What best fit came to: the card ([changed] false when it already was the best fit) and a few other good tilings of
 * the same blocks, best first ([alternatives], for "Another layout").
 */
class FlexAutoResult(val spec: FlexSpec, val changed: Boolean, val message: String, val alternatives: List<FlexSpec> = emptyList())

/**
 * The size limits of one block's box (card pixels), from what its content needs: never so small that the content
 * would have to shrink below [FlexPainter.LIMIT_SCALE] (text keeps its longest word, a statistic a readable layout,
 * a chart room for its labels), never bigger than the card's content area, and a picture within its shape range.
 * Free mode holds every box to them.
 */
class FlexBoxLimits(
    val minW: Float,
    val maxW: Float,
    val maxH: Float,
    /** Pictures: the box's width / height stays within these (0 and infinity for the others). */
    val ratioMin: Float,
    val ratioMax: Float,
    private val least: (Float) -> Float
) {
    /** The least height at the width [w]. */
    fun minH(w: Float): Float = least(w)

    /** [w] by [h] brought within the limits: the width first, then the height for that width. */
    fun clamp(w: Float, h: Float): Pair<Float, Float> {
        val cw = w.coerceIn(minW, max(minW, maxW))
        val lo = max(minH(cw), if (ratioMax.isFinite()) cw / ratioMax else 0f)
        val hi = max(lo, min(maxH, if (ratioMin > 0f) cw / ratioMin else Float.MAX_VALUE))
        return cw to h.coerceIn(lo, hi)
    }
}

/**
 * Draws a Flex card with plain android.graphics, in a design space 1080 along its shorter side that is scaled to
 * whatever width it is asked for. The editor preview (a Compose Canvas) and the exported PNG both
 * call [FlexPainter.draw], so what you see is what you share.
 *
 * Layout is a tiling (see ui/common/tiling, under [FlexTileRules]): every block gets a tile, and how it takes that tile
 * depends on its class ([FlexBlockClass], fitted by [FlexFit], the same code the auto aligner prices with): titles and text are drawn at
 * their natural size, or smaller when the tile is too small, wrapping on whole words; statistics are single lines in
 * a grid that reflows before it shrinks; drawables (photos, charts) take the shape that fills their cell. The tile
 * is placed in its cell by the block's own alignment. Every text-like block function takes its box (x, y, width),
 * draws itself and returns its height; while [Ctx.dry] is set nothing is drawn, so the same code also measures.
 * That is what lets [plan] fit the content, find what is hidden or clipped, and what lets panels wrap their content.
 */
object FlexPainter {

    /** A tile's content is never shrunk below this (text would turn tiny): past it blocks are left off the card and the editor warns. */
    const val MIN_TILE_SCALE = 0.6f

    private const val MIN_FREE_HEIGHT = 480f
    private const val NO_CAP = 1e9f
    private const val TOO_TALL = 4000f

    /** Pixels per dp the patterns are drawn at: the card is 1080 wide, about a phone screen's width in pixels. */
    private const val PATTERN_DENSITY = 2.7f

    private class Arranged(
        val tree: TileNode?,
        val boxes: List<FlexBlockBox>,
        val solved: TileSolved,
        val height: Float,
        val availH: Float,
        val cuts: Int,
        val minScale: Float,
        /** The cards laid on a photo's tile (see [FlexBlockBox.onPhoto]); not tiles of the tiling. */
        val over: List<FlexBlockBox> = emptyList(),
        /** Where the tiles start (below the clear zone at the top, when a text tile is at the top edge). */
        val top: Float = 0f
    ) {
        val clipped: Boolean get() = cuts > 0
    }

    /**
     * How the cards of a poster take part in its layout: the [backdrop] photo (drawn edge to edge, no tile), the cards that are laid on a
     * photo's tile ([overlays], by that photo's id) and the [tiles], which the tiling places.
     */
    private class Roles(val backdrop: FlexBlock?, val overlays: Map<Int, List<FlexBlock>>, val tiles: List<FlexBlock>)

    /** [blocks] (the cards that have something to show, in card order) split by what they do: see [Roles]. */
    private fun rolesOf(blocks: List<FlexBlock>): Roles {
        val backdrop = blocks.firstOrNull { it.type == FlexBlockType.PHOTO && it.variant == FLEX_PHOTO_BACKGROUND_VARIANT && !it.isEmptyPhoto() }
        val overlays = LinkedHashMap<Int, MutableList<FlexBlock>>()
        val tiles = ArrayList<FlexBlock>()
        var host: FlexBlock? = null
        val photos = blocks.filter { it.type == FlexBlockType.PHOTO && it !== backdrop }.map { it.id }.toSet()
        for (b in blocks) {
            if (b === backdrop) continue
            // The photo the card chose ([FlexBlock.hostId]) wherever it sits in the order; else the nearest photo before it.
            val into = host?.id?.takeIf { b.hostId == 0 || b.hostId !in photos } ?: b.hostId.takeIf { it in photos }
            if (b.overlay && into != null && b.type.blockClass != FlexBlockClass.DRAWABLE) {
                overlays.getOrPut(into) { ArrayList() } += b
                continue
            }
            tiles += b
            if (b.type == FlexBlockType.PHOTO) host = b
        }
        return Roles(backdrop, overlays, tiles)
    }

    /** The edge room of the cards laid on a photo, and the gap between them (card pixels). */
    private const val OVERLAY_INSET = 32f
    private const val OVERLAY_GAP = 16f

    /** The tiling rules of a card of [st]'s shape: [FlexTileRules] with that shape's split and stack prices and column grid (see [FlexTileRules.forShape]). */
    private fun rulesOf(st: FlexStyle): TileRules = FlexTileRules.forShape(shapeOfAspect(st.aspect))

    /** The shape the tiling rules know [aspect] by. */
    private fun shapeOfAspect(aspect: FlexAspect): FlexShape = when (aspect) {
        FlexAspect.STORY -> FlexShape.STORY
        FlexAspect.PORTRAIT -> FlexShape.POST
        FlexAspect.SQUARE -> FlexShape.SQUARE
        FlexAspect.WIDE -> FlexShape.WIDE
        FlexAspect.FREE -> FlexShape.FREE
    }

    /** The most columns Best fit tries on a card of [st]'s shape (see [FlexTileRules.maxColumns]); Free size has no grid. Snapping lines up to its columns. */
    internal fun gridColumns(st: FlexStyle): Int = when (st.aspect) {
        FlexAspect.FREE -> 1
        else -> FlexTileRules.maxColumns(shapeOfAspect(st.aspect))
    }

    /** A poster whose cards keep their natural height and leave more than this much (card pixels) empty under them has its cards centred instead: the spare room is an equal margin above and below, never only below. */
    private const val CENTRE_SPARE = 8f

    /**
     * [solved] with every tile moved down by half the room left under the last one when that is a big share of the content area ([y], [h]): the
     * spare room is split above and below the cards, not left as one band at the foot.
     */
    private fun centred(solved: TileSolved, y: Float, h: Float): TileSolved {
        if (solved.rects.isEmpty()) return solved
        val spare = y + h - solved.rects.values.maxOf { it[1] + it[3] }
        if (spare <= CENTRE_SPARE) return solved
        val dy = ((spare / 2f) / 4f).toInt() * 4f
        val rects = LinkedHashMap<Int, FloatArray>()
        for ((id, r) in solved.rects) rects[id] = floatArrayOf(r[0], r[1] + dy, r[2], r[3])
        val dividers = solved.dividers.map { TileDivider(it.path, it.index, it.vertical, it.cx, it.cy + dy, it.sizes, it.adjacent, it.span) }
        val spread = solved.spread.map { floatArrayOf(it[0], it[1] + dy, it[2], it[3]) }
        return TileSolved(rects, dividers, solved.groupSizes, solved.levels, solved.zoom, spread)
    }

    /**
     * The height at the foot of the card that no tile may use: the watermark's line, and the room the poster's style
     * reserves at the top and bottom ([FlexPosterStyle.insetTop], [FlexPosterStyle.insetBottom]; 0 for Plain). The top part is
     * counted here too (it takes height from the tiles like the footer does), but the tiles start below it: see [insetTopOf].
     */
    private fun footerOf(st: FlexStyle): Float =
        (if (st.watermark && st.watermarkText.isNotBlank()) FLEX_FOOTER else 0f) + flexPosterStyleInsets(st.posterStyleId)

    /**
     * Story's clear zones: the top and bottom [STORY_SAFE] px (250 of 1920) are where the apps put their own bars, so they are occupied space for the
     * layout (no card goes there; the background still runs through). How much of each the poster's own margins do not already cover, card pixels.
     */
    private const val STORY_SAFE = 250f

    private fun zoneTopOf(st: FlexStyle): Float =
        if (FlexTileRules.CLEAR_ZONES && st.aspect == FlexAspect.STORY && st.layoutMode != FlexLayoutMode.FREE) max(0f, STORY_SAFE - (st.paddingV + insetTopOf(st))) else 0f

    private fun zoneBottomOf(st: FlexStyle): Float =
        if (FlexTileRules.CLEAR_ZONES && st.aspect == FlexAspect.STORY && st.layoutMode != FlexLayoutMode.FREE) max(0f, STORY_SAFE - (st.paddingV + footerOf(st) - insetTopOf(st))) else 0f

    /**
     * The clear zones a tiling [tree] keeps: only text stays out of Story's bands (see [STORY_SAFE]), so a band is kept when a text tile (a title,
     * statistic, list or note) sits at that edge; a photo, graph or calendar there may run into it, and a band with nothing at it stays margin.
     */
    private fun clearZones(st: FlexStyle, tree: TileNode?, byId: Map<Int, FlexBlock>): Pair<Float, Float> {
        val top = zoneTopOf(st)
        val bottom = zoneBottomOf(st)
        if (top <= 0f && bottom <= 0f) return 0f to 0f
        if (tree == null) return top to bottom
        fun edge(n: TileNode, first: Boolean): List<Int> = when (n) {
            is TileLeaf -> listOf(n.id)
            is TileGroup -> if (n.vertical) edge(if (first) n.children.first() else n.children.last(), first) else n.children.flatMap { edge(it, first) }
        }
        fun text(ids: List<Int>) = ids.any { id -> byId[id]?.let { it.type.blockClass != FlexBlockClass.DRAWABLE } ?: false }
        return (if (text(edge(tree, true))) top else 0f) to (if (text(edge(tree, false))) bottom else 0f)
    }

    /** The extra margin the poster's style reserves above the tiles, card pixels (0 for Plain). */
    private fun insetTopOf(st: FlexStyle): Float = FlexPosterStyleRuntime.of(st.posterStyleId)?.insetTop ?: 0f

    /** The extra margin the poster's style reserves under the tiles, card pixels (0 for Plain). */
    private fun insetBottomOf(st: FlexStyle): Float = FlexPosterStyleRuntime.of(st.posterStyleId)?.insetBottom ?: 0f

    /** The design size of a hero number: the hero role, but no bigger than the smallest title on the poster (a Compact title is the statistic role). */
    private fun heroSize(c: Ctx): Float = roleSize(min(FlexRole.HERO, c.kit.heroCap))

    private fun heroCapOf(spec: FlexSpec): Float =
        spec.blocks.filter { it.enabled && it.type == FlexBlockType.HEADER }.minOfOrNull { titleRole(it) } ?: Float.MAX_VALUE

    /** [FlexRole.HERO] when a card on the poster shows a hero number (no title is then drawn smaller than it), else 0. */
    private fun heroFloorOf(spec: FlexSpec): Float {
        val hero = spec.blocks.any { b ->
            b.enabled && b.parent == 0 && when (b.type) {
                FlexBlockType.STREAKS -> b.variant == 2
                FlexBlockType.WORKOUT_STATS -> when (b.stat) {
                    FlexWorkoutStat.TOP_SET, FlexWorkoutStat.ONE_RM -> b.variant == 0
                    FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> b.variant == 2
                    FlexWorkoutStat.SESSION -> false
                }
                else -> false
            }
        }
        return if (hero) FlexRole.HERO else 0f
    }

    /**
     * The layout of [spec]. When the card is crowded (everything steps down a poster step), the title gives way first:
     * the poster step is the one the card gets with the title at its smallest, and the title is then the biggest step at
     * which the poster keeps that step. So typing a longer title shrinks the title before it shrinks the rest, and the
     * poster step never comes back up because the title got smaller.
     */
    /** The share of the content area the cards of [p] cover. */
    private fun coverOf(p: FlexPlan): Float = (p.boxes.sumOf { it.width.toDouble() * it.height } / (p.contentWidth.toDouble() * p.contentHeight).coerceAtLeast(1.0)).toFloat()

    /** A card that covers less of its content area than this is sparse: a smaller poster size may suit it better. */
    private const val SPARSE_COVER = 0.62f

    /** A poster size suits the content when the cards (laid out as the size would by default) cover at least this much of its content area. */
    private const val SUITS_COVER = 0.72f

    /**
     * The smallest poster size (by area, among Story, Post, Square and Wide) where [spec]'s content fills well, when the card is sparse at the size it
     * has and that size is not the one it has; null otherwise (and always in Free layout mode and Free size). Each candidate is laid out by the default
     * tiling of its shape, with nothing hidden or cut. The UI shows it as a quiet dot on that size's chip.
     */
    fun suggestedAspect(spec: FlexSpec, content: FlexContent, assets: FlexAssets, now: FlexPlan = plan(spec, content, assets)): FlexAspect? {
        val st = spec.style
        if (st.layoutMode == FlexLayoutMode.FREE || st.aspect == FlexAspect.FREE || now.mode == FlexLayoutMode.FREE) return null
        if (coverOf(now) >= SPARSE_COVER) return null
        val smaller = FlexAspect.entries.filter { it != FlexAspect.FREE && it != st.aspect && it.width.toLong() * it.height < st.aspect.width.toLong() * st.aspect.height }
            .sortedBy { it.width.toLong() * it.height }
        for (a in smaller) {
            val p = plan(spec.copy(layout = null, style = st.copy(aspect = a)), content, assets)
            if (p.hidden.isEmpty() && !p.clipped && p.shownIds.size >= now.shownIds.size && coverOf(p) >= SUITS_COVER) return a
        }
        return null
    }

    /** [plan] with [FlexPlan.suggestedAspect] set. */
    fun planSuggesting(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexPlan =
        plan(spec, content, assets).also { it.suggestedAspect = suggestedAspect(spec, content, assets, it) }

    fun plan(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexPlan {
        if (spec.style.layoutMode == FlexLayoutMode.FREE || spec.blocks.none { it.enabled && it.floats }) return planRuled(spec, content, assets, null)
        return planFloating(spec, content, assets)
    }

    /**
     * Tiles mode with floating cards ([FlexBlock.placement]): the floating cards sit in their own boxes (as in Free mode, laid on top), and
     * the other cards are tiled in the part of the content area they leave: of the four bands round the floating cards' bounding rectangle
     * (above, below, left of it, right of it; the whole width or the whole height), the biggest in which they all fit with nothing cut or
     * hidden. The rest of the poster stays as the floating cards' room. When no band holds them (or the poster has Free size, whose height
     * follows its content), the tiles keep the whole area and the floating cards lie over them.
     */
    private fun planFloating(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexPlan {
        val st = spec.style
        val floats = spec.blocks.filter { it.enabled && it.floats }.flatMap { f -> listOf(f.id) + spec.blocks.filter { it.parent == f.id }.map { it.id } }.toSet()
        val ruledSpec = spec.copy(blocks = spec.blocks.filter { it.id !in floats })
        val floatSpec = spec.copy(blocks = spec.blocks.filter { it.id in floats })
        val full = planRuled(ruledSpec, content, assets, null)
        val own = planFree(floatSpec, content, assets).boxes
        if (own.isEmpty()) return full
        if (st.aspect == FlexAspect.FREE) return full.withFloating(own)
        val g = full.gap
        // The floating cards' bounding rectangle, with a gap round it, within the content area.
        val cl = full.contentLeft
        val ct = full.contentTop
        val cr = cl + full.contentWidth
        val cb = ct + full.contentHeight
        val rl = own.minOf { it.cellLeft } - g
        val rt = own.minOf { it.cellTop } - g
        val rr = own.maxOf { it.cellLeft + it.cellWidth } + g
        val rb = own.maxOf { it.cellTop + it.cellHeight } + g
        val bands = listOf(
            floatArrayOf(cl, ct, full.contentWidth, rt - ct),
            floatArrayOf(cl, rb, full.contentWidth, cb - rb),
            floatArrayOf(cl, ct, rl - cl, full.contentHeight),
            floatArrayOf(rr, ct, cr - rr, full.contentHeight)
        ).filter { it[2] >= FLOAT_BAND_LEAST && it[3] >= FLOAT_BAND_LEAST }.sortedByDescending { it[2] * it[3] }
        if (ruledSpec.blocks.none { it.enabled }) return full.withFloating(own)
        for (band in bands) {
            val p = planRuled(ruledSpec, content, assets, band)
            if (p.hidden.isEmpty() && !p.clipped && p.shownIds.size >= full.shownIds.size) return p.withFloating(own)
        }
        return full.withFloating(own)
    }

    /** The least width and height, card pixels, of the band round the floating cards that the other cards are tiled in. */
    private const val FLOAT_BAND_LEAST = 200f

    /**
     * [plan] for the tiled cards of [spec]; [region] (x, y, width, height, card pixels) is the part of the poster they are tiled in instead
     * of its whole content area (see [planFloating]).
     */
    private fun planRuled(spec: FlexSpec, content: FlexContent, assets: FlexAssets, region: FloatArray?): FlexPlan {
        val st = spec.style
        val base = planRelaxed(spec, content, assets, region)
        // A card that is full steps down a poster step as the Card size grows, which would make its text smaller for a
        // bigger setting. The size then stays at the biggest the sizes just below give (text is never smaller for a
        // bigger setting), and no card is dropped for growing it. This holds at any Card size, set by the person or not.
        if (st.layoutMode == FlexLayoutMode.FREE || base.zoom >= 1f) return base
        var best = base
        fun size(p: FlexPlan) = (if (p.moduleScale > 0f) p.moduleScale else st.moduleScale) * p.zoom
        fun better(p: FlexPlan) = when {
            p.hidden.size != best.hidden.size -> p.hidden.size < best.hidden.size
            p.clipped != best.clipped -> !p.clipped
            else -> size(p) > size(best) + 0.001f
        }
        for (i in 1..HOLD_TRIES) {
            val m = st.moduleScale - i * HOLD_STEP
            if (m < FLEX_MODULE_MIN) break
            val p = planRelaxed(spec.copy(style = st.copy(moduleScale = m)), content, assets, region)
            if (better(p)) best = p
        }
        return best
    }

    /**
     * [planTitled] with the least sizes of pictures and graphs relaxed a step at a time ([FlexTileRules.PHOTO_SIDES], [FlexTileRules.GRAPH_MIN_HEIGHTS]) while the
     * card has a cut tile or hides a card: a layout with a small photo beats one that cuts or drops something.
     */
    private fun planRelaxed(spec: FlexSpec, content: FlexContent, assets: FlexAssets, region: FloatArray? = null): FlexPlan {
        var best = planTitled(spec, content, assets, 0, region)
        if (spec.style.layoutMode == FlexLayoutMode.FREE || spec.blocks.none { it.enabled && (it.type == FlexBlockType.PHOTO || it.type == FlexBlockType.GRAPH) }) return best
        for (level in 1 until FlexTileRules.PHOTO_SIDES.size) {
            if (!best.clipped && best.hidden.isEmpty()) break
            val next = planTitled(spec, content, assets, level, region)
            if (next.hidden.size < best.hidden.size || (next.hidden.size == best.hidden.size && best.clipped && !next.clipped)) best = next
        }
        return best
    }

    private fun planTitled(spec: FlexSpec, content: FlexContent, assets: FlexAssets, floors: Int = 0, region: FloatArray? = null): FlexPlan {
        if (spec.style.layoutMode == FlexLayoutMode.FREE) return planFree(spec, content, assets)
        val first = planAt(spec, content, assets, 1f, floors, region)
        if (first.zoom >= 1f || spec.blocks.none { it.enabled && it.type == FlexBlockType.HEADER }) return first
        val caps = FlexRole.TITLE_STEPS.filter { it >= TITLE_PRESSURE_LEAST }
        val least = planAt(spec, content, assets, caps.last(), floors, region)
        if (least.zoom <= first.zoom + 0.001f) return first
        fun holds(p: FlexPlan) = p.zoom >= least.zoom - 0.001f && p.hidden.size <= least.hidden.size && (least.clipped || !p.clipped)
        var lo = 0
        var hi = caps.size - 1
        var best = least
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            val p = planAt(spec, content, assets, caps[mid], floors, region)
            if (holds(p)) { hi = mid; best = p } else lo = mid
        }
        return best
    }

    /**
     * [planCore] with long lists kept from shrinking the poster: when the text would have to step below [FlexTileRules.SHARED_FLOOR]
     * because a list card is long, that card (the tallest first) keeps fewer entries and shows "+ N more" instead, as many entries as
     * still let the poster hold the floor. Only when even the shortest lists cannot hold it does the poster shrink.
     */
    private fun planAt(spec: FlexSpec, content: FlexContent, assets: FlexAssets, titleCap: Float, floors: Int = 0, region: FloatArray? = null): FlexPlan {
        val first = planCore(spec, content, assets, titleCap, emptyMap(), floors, region)
        val floor = FlexTileRules.SHARED_FLOOR
        if (first.zoom >= floor - 0.001f || spec.style.layoutMode == FlexLayoutMode.FREE) return first
        val byId = spec.blocks.associateBy { it.id }
        val lists = first.boxes.mapNotNull { box -> byId[box.id]?.takeIf { it.type.trimmable }?.let { b -> box to entryCount(b, content.forBlock(b.id)) } }
            .filter { it.second > 1 }
            .sortedByDescending { it.first.height }
        if (lists.isEmpty()) return first
        var trims = emptyMap<Int, Int>()
        var best = first
        for ((box, count) in lists) {
            fun at(keep: Int) = planCore(spec, content, assets, titleCap, trims + (box.id to keep), floors, region)
            val least = minOf(count, TRIM_LEAST)
            val shortest = at(least)
            if (shortest.zoom < floor - 0.001f) {
                // Not enough alone: this list goes to its least and the next one is tried too.
                trims = trims + (box.id to least)
                if (shortest.zoom > best.zoom) best = shortest
                continue
            }
            // The most entries that still hold the floor (the plan only gets shorter as entries go: a binary search).
            var lo = least
            var hi = count - 1
            var found = shortest
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                val p = at(mid)
                if (p.zoom >= floor - 0.001f) { lo = mid; found = p } else hi = mid - 1
            }
            return found
        }
        return best
    }

    /** How many entries a list card has to show: all its items up to its limit. */
    private fun entryCount(b: FlexBlock, ct: FlexContent): Int = when (b.type) {
        FlexBlockType.EXERCISES -> pick(ct.exercises, b.keys, b.limit) { it.name }.size
        FlexBlockType.WORKOUT_PLAN -> ct.workoutPlan.take(b.limit.coerceAtLeast(1)).size
        else -> 0
    }

    private val FlexBlockType.trimmable: Boolean get() = this == FlexBlockType.EXERCISES || this == FlexBlockType.WORKOUT_PLAN

    /** A list card is never trimmed below this many entries (when it has that many). */
    private const val TRIM_LEAST = 2

    private fun planCore(spec: FlexSpec, content: FlexContent, assets: FlexAssets, titleCap: Float, trims: Map<Int, Int>, floors: Int = 0, region: FloatArray? = null): FlexPlan {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets)
        c.floors = floors
        c.trims = trims
        c.dry = true
        c.kit.heroFloor = heroFloorOf(spec)
        c.kit.heroCap = heroCapOf(spec)
        c.kit.titleCap = titleCap
        // In a [region] the tiles fill that rectangle (no margins, clear zones or watermark band of their own: the poster's are outside it).
        val pad = region?.get(0) ?: st.padding.toFloat()
        val padV = if (region != null) 0f else st.paddingV.toFloat()
        val originBase = if (region != null) region[1] else padV + insetTopOf(st)
        val footerBase = if (region != null) st.aspect.height - region[3] else footerOf(st)
        val zoneTop0 = if (region != null) 0f else zoneTopOf(st)
        // For the plan as a whole (a flow tiling, the content budget): the clear zones in full at the top; the tiling's own settle them (see [clearZones]).
        val originY = originBase + zoneTop0
        val footer = footerBase + zoneTop0
        val availW = region?.get(2) ?: (st.aspect.width - 2 * pad)
        val gap = st.spacing.toFloat()
        val free = st.aspect == FlexAspect.FREE
        val m = Metrics(c, content, availW, spec.blocks)
        m.leadPhoto = spec.layout?.let { TileTree.leaves(it).firstOrNull() }
            ?.takeIf { id -> spec.blocks.any { it.id == id && it.type == FlexBlockType.PHOTO } } ?: -1

        val everything = spec.blocks
            .filter { it.enabled && shows(content, it) }
            .filter { m.heightOf(it, availW) > 0f }
        val roles = if (free) Roles(null, emptyMap(), everything) else rolesOf(everything)
        m.hosts = roles.overlays
        val drawable = roles.tiles
        val admitted = admit(m, st, drawable, spec.layout)
        val limit = admitted.size
        val hidden = ArrayList(drawable.filter { it !in admitted }.map { it.id })
        var live = admitted

        fun lay(shown: List<FlexBlock>, laid: TileNode?): Arranged {
            val byId = shown.associateBy { it.id }
            val tree = laid
            val banner = TileTree.banner(tree)
            val tiler = m.tiler(shown, banner, byContent = free)
            val height: Float = if (free) {
                val wanted = if (tree != null) tiler.height(tree, availW, TileZoom.Q_NATURAL) else 0f
                (wanted + 2 * padV + footer).coerceAtLeast(MIN_FREE_HEIGHT)
            } else {
                st.aspect.height.toFloat()
            }
            // Story's clear zones are only for text: a tile of text at the top or bottom edge keeps out of its band, a picture or graph may run into it.
            val (zoneTop, zoneBottom) = if (region != null) 0f to 0f else clearZones(st, tree, byId)
            val originY = originBase + zoneTop
            val availH = height - 2 * padV - footerBase - zoneTop - zoneBottom
            // A stack of automatic parts spreads its spare height itself (evenly between the cards, the rest 40 % above and 60 % below), so only other
            // tilings are centred after the fact.
            val evens = rulesOf(st).evenGaps && (tree as? TileGroup)?.let { it.vertical && it.isAuto } == true
            fun solveBy(by: TileSolver): TileSolved = by.solve(tree, pad, originY, availW, availH).let { if (free || evens) it else centred(it, originY, availH) }
            var solved = solveBy(tiler)
            fun seatsOf(at: TileSolved, by: TileSolver): List<Seat> = at.rects.mapNotNull { (id, r) ->
                val b = byId[id] ?: return@mapNotNull null
                val air = if (b.type.blockClass == FlexBlockClass.TITLE && id == banner) st.titleInset else 0f
                Seat(b, r[0], r[1], r[2], r[3], air, by.leaf(id, r[2], at.levels[id] ?: TileZoom.Q_NATURAL).scale)
            }
            var seats = seatsOf(solved, tiler)
            var fits = Array(seats.size) { m.fitAt(seats[it].b, seats[it].cw, seats[it].ch, seats[it].air, seats[it].top) }
            // Running text is drawn at one scale on the whole card: when the tiles came out at different ones, the tiling is solved
            // again with the text held to the least of them, so the room the others do not need goes to the other tiles.
            val common = sharedScaleOf(m, seats, fits)
            if (fits.indices.any { m.runsText(seats[it].b) && fits[it].scale > common + SHARE_EPS }) {
                m.shareCap = common
                val again = m.tiler(shown, banner, byContent = free)
                solved = solveBy(again)
                seats = seatsOf(solved, again)
                fits = Array(seats.size) { m.fitAt(seats[it].b, seats[it].cw, seats[it].ch, seats[it].air, seats[it].top) }
                m.shareCap = Float.MAX_VALUE
            }
            shareScale(m, seats, fits)
            var cuts = 0
            var minScale = 1f
            val boxes = ArrayList<FlexBlockBox>()
            for (i in seats.indices) {
                val sd = seats[i]
                val fit = fits[i]
                if (fit.cut) cuts++
                minScale = min(minScale, fit.scale)
                boxes += boxFor(m, sd, fit)
            }
            val over = if (roles.overlays.isEmpty()) emptyList() else {
                val shared = seats.indices.filter { m.runsText(seats[it].b) }.minOfOrNull { fits[it].scale } ?: 1f
                overlayBoxes(m, roles.overlays, boxes, min(1f, min(shared, solved.zoom)))
            }
            return Arranged(tree, boxes, solved, height, availH, cuts, minScale, over, originY)
        }

        fun arrangeWith(shown: List<FlexBlock>): Arranged {
            val groups = flexGroups(shown)
            // With no tiling of the person's own, the cards go in the columns the shape has by default (Story one, Post and Square one or two, Wide two or three).
            val lead = shown.firstOrNull()?.type?.blockClass == FlexBlockClass.TITLE
            val columns = if (spec.layout == null && !free) FlexTileRules.columnsFor(shapeOfAspect(st.aspect), shown.size - (if (lead) 1 else 0)) else 0
            val stack = TileTree.effective(spec.layout, shown.map { it.id }, st.aspect == FlexAspect.WIDE, kinOf(shown), columns, lead)
            // Flow with no tiling of the person's own may pair small blocks where that clearly saves room (see TileFlow).
            val tree = if (spec.layout == null && !free && st.aspect != FlexAspect.WIDE && columns < 2) {
                val stackBanner = TileTree.banner(stack)
                TileFlow.paired(
                    stack, shown.associate { it.id to m.item(it, stackBanner) }, gap, rulesOf(st), pad, originY, availW, region?.get(3) ?: roomOf(st),
                    allowed = { TileLock.holdsAll(it, groups) }
                )
            } else stack
            if (tree == null || TileLock.holdsAll(tree, groups)) return lay(shown, tree)
            // A tiling that parts a locked group: each group goes back into a row or a column, whichever lays out best
            // (nothing cut, then the shorter card, the larger content, the less empty room).
            fun covered(a: Arranged): Double = a.boxes.sumOf { it.width.toDouble() * it.height }
            return TileLock.repairs(tree, groups).map { lay(shown, it) }.minWithOrNull(
                compareBy<Arranged> { it.cuts }.thenBy { it.height }.thenByDescending { it.minScale }.thenByDescending { covered(it) }
            ) ?: lay(shown, tree)
        }

        fun arrange(shown: List<FlexBlock>): Arranged {
            val first = arrangeWith(shown)
            if ((!first.clipped && first.solved.zoom >= FlexTileRules.SHARED_FLOOR - 0.001f) || m.leadPhoto < 0) return first
            // The photo's share of the height gives way before anything is cut, and before the text steps down below its floor.
            val lead = m.leadPhoto
            m.leadPhoto = -1
            val without = arrangeWith(shown)
            m.leadPhoto = lead
            return if (without.clipped && !first.clipped) first else if (without.solved.zoom > first.solved.zoom || first.clipped) without else first
        }

        val laidOut = HashMap<Set<Int>, Arranged>()
        fun arrangedFor(ids: Collection<Int>): Arranged {
            val key = ids.toSet()
            return laidOut.getOrPut(key) { arrange(admitted.filter { it.id in key }) }
        }
        var arranged = arrangedFor(live.map { it.id })
        if (arranged.clipped && !free && live.size > 1) {
            val kinds = live.associate { it.id to it.type.blockClass.kind }
            val order = TileTree.leaves(arranged.tree).filter { it in kinds }
            // The card's first title is never given up, wherever it sits: a layout without it counts as worse than any layout with it.
            val opening = order.firstOrNull { kinds.getValue(it) == TileKind.TITLE }
            val gone = TileHide.choose(order, { kinds.getValue(it) }, { ids -> if (opening != null && opening !in ids) HIDE_TITLE_COST else arrangedFor(ids).cuts })
            if (gone.isNotEmpty()) {
                live = live.filter { it.id !in gone }
                hidden.addAll(gone)
                arranged = arrangedFor(live.map { it.id })
            }
        }
        return FlexPlan(
            width = st.aspect.width.toFloat(),
            height = arranged.height,
            boxes = arranged.boxes + arranged.over,
            tree = arranged.tree,
            dividers = if (free) arranged.solved.dividers.filter { !it.vertical } else arranged.solved.dividers,
            rules = arranged.solved.dividers,
            groupSizes = arranged.solved.groupSizes,
            contentLeft = pad,
            contentTop = arranged.top,
            contentWidth = availW,
            contentHeight = arranged.availH,
            gap = gap,
            shownIds = listOfNotNull(roles.backdrop?.id) + live.flatMap { listOf(it.id) + (roles.overlays[it.id]?.map { o -> o.id } ?: emptyList()) },
            hidden = hidden,
            clipped = arranged.clipped,
            minScale = arranged.minScale,
            limit = limit,
            tooTall = free && arranged.height > TOO_TALL,
            zoom = arranged.solved.zoom,
            crowded = arranged.boxes.any { box -> drawable.firstOrNull { it.id == box.id }?.let { m.short(it, box) } == true },
            titleCap = titleCap,
            moduleScale = st.moduleScale,
            trims = trims,
            backdrop = roles.backdrop?.let { FlexBlockBox(it.id, 0f, 0f, st.aspect.width.toFloat(), arranged.height) }
        )
    }

    // -----------------------------------------------------------------------------------------
    // One text size across the tiles
    // -----------------------------------------------------------------------------------------

    /** A tile as the tiling left it: its cell ([cx], [cy], [cw], [ch]), the air above it and the scale its content may take at most. */
    private class Seat(val b: FlexBlock, val cx: Float, val cy: Float, val cw: Float, val ch: Float, val air: Float, val top: Float)

    /** Scales closer than this are the same scale. */
    private const val SHARE_EPS = 0.01f

    /** How many times the fits are repeated at the shared scale (a tile that cannot take it lowers it for all). */
    private const val SHARE_PASSES = 3

    /** The least scale among the tiles that carry running text (see [Metrics.runsText]): the one all of them are drawn at. */
    private fun sharedScaleOf(m: Metrics, seats: List<Seat>, fits: Array<TileFit>): Float =
        seats.indices.filter { m.runsText(seats[it].b) }.minOfOrNull { fits[it].scale } ?: Float.MAX_VALUE

    /**
     * Brings the running text of every tile to the least scale any of them was fitted to, so the same kind of text (list rows,
     * stat labels, notes) is the same size everywhere on the card; a block's own size multiplies on top of it. A tile keeps
     * its cell and sits in it by its alignment; its height follows its content at the shared scale. [fits] is changed in place.
     */
    private fun shareScale(m: Metrics, seats: List<Seat>, fits: Array<TileFit>) {
        val runs = seats.indices.filter { m.runsText(seats[it].b) }
        if (runs.size < 2) return
        repeat(SHARE_PASSES) {
            val least = runs.minOf { fits[it].scale }
            var moved = false
            for (i in runs) {
                if (fits[i].scale <= least + SHARE_EPS / 10f) continue
                val sd = seats[i]
                fits[i] = m.fitAt(sd.b, sd.cw, sd.ch, sd.air, least)
                moved = true
            }
            if (!moved) return
        }
    }

    /** The tile of [sd] for [fit]: where its content sits in the cell by the block's alignment, and the bands the style reserves on it. */
    private fun boxFor(m: Metrics, sd: Seat, fit: TileFit, onPhoto: Int = -1): FlexBlockBox {
        val st = m.c.st
        val b = sd.b
        // A text or statistic card in a cell wider than its measure (see [Metrics.widestOf]) fills the cell when what is left is a few pixels (the
        // slack of [TileSlots]); otherwise it keeps its width and, unless it was aligned by hand, sits in the middle of the cell.
        val blockClass = b.type.blockClass
        val measured = !rulesOf(st).expand && (blockClass == FlexBlockClass.TEXT || blockClass == FlexBlockClass.STATISTIC) && sd.cw > m.widestOf(b) * sd.top + 0.5f
        val tw = if (!b.isHousing && panelledPicture(st, b) && !fit.cut) sd.cw
        else if (measured && sd.cw - fit.w <= TileSlots.slack(FLEX_CARD_SHORT.toFloat())) sd.cw
        else fit.w
        // A tile takes up the whole height of its cell only when that is a little more than it needs; a small card in a much taller cell keeps its own
        // height (stretched, it would be a huge panel around a few lines) and sits in the cell where the person dropped it, else where the engine puts it.
        val extra = sd.ch - fit.h
        val grows = m.compareGrows(b)
        val room = (if (grows) STRETCH_ROOM_CMP else if (spreads(b)) STRETCH_ROOM_EVEN else STRETCH_ROOM).let { if (rulesOf(st).expand) max(it, rulesOf(st).expandMax - 1f) else it }
        val fills = (stretches(st, b) || grows) && !fit.cut && extra > 0.5f && extra <= max(room * fit.h, STRETCH_ROOM_LEAST)
        // A calendar or chart on a panel takes its whole cell: the panel is what the layout sees (margins and gutters stay equal), and what is drawn in it
        // scales up to use it (a chart's plot grows, a calendar's grid keeps its shape and sits in the middle).
        val fillsCell = !b.isHousing && panelledPicture(st, b) && !fit.cut
        val th = if (fillsCell) sd.ch else if (fills) sd.ch else fit.h
        val picture = b.type.blockClass == FlexBlockClass.DRAWABLE
        val hAlign = if ((picture || measured) && b.hAlign == FlexAlign.START) FlexAlign.CENTER else b.hAlign
        // Where the tile sits in the room above it: the drop's, else the card's alignment. Top is the default, so for a picture or a panel that kept its own
        // height in a taller cell it means the engine's choice, the middle (a margin above and below, as the solver leaves around other cards).
        val settled = if (b.cellY >= 0f) b.cellY.coerceIn(0f, 1f) else when (b.vAlign) {
            FlexVAlign.BOTTOM -> 1f
            FlexVAlign.CENTER -> 0.5f
            FlexVAlign.TOP -> if (picture || stretches(st, b) && extra > 0.5f && !fills) 0.5f else 0f
        }
        val tx = sd.cx + if (fillsCell) 0f else when (hAlign) {
            FlexAlign.START -> 0f
            FlexAlign.CENTER -> (sd.cw - tw) / 2f
            FlexAlign.END -> sd.cw - tw
        }
        val ty = sd.cy + settled * (sd.ch - th).coerceAtLeast(0f)
        val tail = m.reserveBottom(b)
        return FlexBlockBox(
            b.id, tx, ty, tw, th, fit.scale, fit.h - fit.inset - tail, sd.cx, sd.cy, sd.cw, sd.ch, fit.columns, fit.inset,
            stretched = th > fit.h + 0.5f, tail = tail, onPhoto = onPhoto, pairLink = m.pairLinkOf(b, tw, th - fit.inset - tail, fit.scale, fit.columns),
            kids = m.kidBoxes(b, tx, ty, tw, th, fit, tail)
        )
    }

    /**
     * How much taller than it needs a cell may be for its tile to fill it: a panel or a statistic stretches to its cell only while the cell is at most
     * this share (or [STRETCH_ROOM_LEAST]) more than the card's own height, and a card set to spread its entries evenly while it is at most [STRETCH_ROOM_EVEN] more.
     */
    private const val STRETCH_ROOM = 0.6f
    private const val STRETCH_ROOM_EVEN = 1.2f
    private const val STRETCH_ROOM_LEAST = 80f

    /** A Before / after container with a chart, calendar or picture in it stretches to its cell while the cell is at most this share more than the container needs: the rows of those cards take the room. */
    private const val STRETCH_ROOM_CMP = 1f

    /**
     * The room the cards laid on a photo are fitted in (they take their natural height, so the room is never what limits them), and how
     * they take it: stacked from the bottom of the photo's tile, or from its top or middle when the card is pinned there ([FlexBlock.pin]).
     */
    private const val OVERLAY_ROOM = 4000f

    private fun overlayBoxes(m: Metrics, hosts: Map<Int, List<FlexBlock>>, tiles: List<FlexBlockBox>, scale: Float): List<FlexBlockBox> {
        val out = ArrayList<FlexBlockBox>()
        for (host in tiles) {
            val list = hosts[host.id] ?: continue
            val iw = (host.width - 2f * OVERLAY_INSET).coerceAtLeast(60f)
            val x = host.left + OVERLAY_INSET
            val fits = list.map { it to m.fitAt(it, iw, OVERLAY_ROOM, 0f, scale) }
            fun height(l: List<Pair<FlexBlock, TileFit>>): Float = if (l.isEmpty()) 0f else l.sumOf { it.second.h.toDouble() }.toFloat() + OVERLAY_GAP * (l.size - 1)
            // The cards stack inside the photo: from the bottom unless pinned to the top or the middle (the person's drop put them there).
            val first = host.top + OVERLAY_INSET
            val last = host.top + host.height - OVERLAY_INSET
            val upper = fits.filter { it.first.pin == FlexPin.TOP }
            val middle = fits.filter { it.first.pin == FlexPin.MIDDLE }
            val lower = fits.filter { it.first.pin != FlexPin.TOP && it.first.pin != FlexPin.MIDDLE }
            val tops = HashMap<Int, Float>()
            fun stack(l: List<Pair<FlexBlock, TileFit>>, from: Float) {
                var y = from
                for ((b, fit) in l) {
                    tops[b.id] = y
                    y += fit.h + OVERLAY_GAP
                }
            }
            stack(upper, first)
            stack(middle, ((first + last - height(middle)) / 2f).coerceIn(first, max(first, last - height(middle))))
            stack(lower, (last - height(lower)).coerceAtLeast(first))
            for ((b, fit) in fits) out += boxFor(m, Seat(b, x, tops.getValue(b.id), iw, fit.h, 0f, scale), fit, host.id)
        }
        return out
    }

    // -----------------------------------------------------------------------------------------
    // Free mode: boxes placed by hand
    // -----------------------------------------------------------------------------------------

    /** Free mode: the least a box can be sized to, in card pixels. */
    const val FREE_MIN = 60f

    /** Content is never made to shrink below this to fit its tile or box while the card is within its budget. */
    const val LIMIT_SCALE = FlexTileRules.BUDGET_SCALE

    /**
     * A picture is never shown smaller than this share of the card's content area (times its block's size): a photo or
     * a 3D snapshot. Charts and calendars, whose labels set their own least size, [VISIBLE_AREA_PLOT].
     */
    const val VISIBLE_AREA = 0.12f
    const val VISIBLE_AREA_PLOT = 0.10f

    internal fun visibleArea(type: FlexBlockType): Float = when (type) {
        FlexBlockType.GRAPH, FlexBlockType.CALENDAR -> VISIBLE_AREA_PLOT
        else -> VISIBLE_AREA
    }

    /**
     * The resize bars to show on block [id]'s tile ([FlexPlan.edgesOf] of [now], the plan of [spec]): those whose
     * border can move at least one way without cutting content off or pushing a block off the card. A border between
     * tiles that are all at their least (or a picture at its cap) cannot move, and a bar that does nothing would only
     * confuse.
     */
    fun resizeBars(spec: FlexSpec, content: FlexContent, assets: FlexAssets, now: FlexPlan, id: Int): List<FlexEdge> {
        if (spec.style.layoutMode == FlexLayoutMode.FREE) return emptyList()
        val b = now.box(id) ?: return emptyList()
        val keep = keeper(spec, content, assets)
        return now.edgesOf(id).filter { e ->
            val wide = e.side == FlexSide.LEFT || e.side == FlexSide.RIGHT
            listOf(BAR_PROBE, -BAR_PROBE).any { t ->
                val next = spec.copy(layout = TileTree.resized(now.tree, e.divider, t, rulesOf(spec.style)))
                val q = plan(next, content, assets)
                val box = q.box(id)
                box != null && (if (wide) abs(box.cellWidth - b.cellWidth) else abs(box.cellHeight - b.cellHeight)) > 2f && keep.holds(next, q)
            }
        }
    }

    private const val BAR_PROBE = 24f

    class FlexLoad(
        val costs: Map<Int, Float>,
        val used: Float,
        val budget: Float,
        val admitted: List<Int>
    ) {
        val over: Boolean get() = admitted.size < costs.size
    }

    fun load(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexLoad {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets).also { it.dry = true }
        val availW = st.aspect.width - 2f * st.padding
        val m = Metrics(c, content, availW, spec.blocks)
        val roles = rolesOf(spec.blocks.filter { it.enabled && shows(content, it) && m.heightOf(it, availW) > 0f })
        m.hosts = roles.overlays
        val shown = roles.tiles
        val tree = budgetLayout(spec, m, shown)
        val held = admitOn(m, st, shown, tree, strict = true)
        return FlexLoad(shown.associate { it.id to m.cost(it) }, m.leastOf(shown, tree) + st.spacing, roomOf(st) * (1f - BUDGET_SLACK) + st.spacing, held.map { it.id })
    }

    internal fun costOf(spec: FlexSpec, content: FlexContent, assets: FlexAssets, b: FlexBlock): Float {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets).also { it.dry = true }
        return Metrics(c, content, st.aspect.width - 2f * st.padding, spec.blocks).cost(b.copy(enabled = true))
    }

    internal fun visibleAreaOf(spec: FlexSpec, content: FlexContent, assets: FlexAssets, b: FlexBlock): Float {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets).also { it.dry = true }
        return Metrics(c, content, st.aspect.width - 2f * st.padding, spec.blocks).visibleArea(b)
    }

    private const val BUDGET_SLACK = 0f

    /** How far below the Module size [plan] looks for a size at which the text is bigger (a step is a slider notch). */
    private const val HOLD_TRIES = 4
    private const val HOLD_STEP = 0.05f

    /** A crowded card shrinks its title to this step at most before the poster steps down (below it the title would grow back when the poster steps down). */
    private const val TITLE_PRESSURE_LEAST = 0.7f

    /** A photo that opens the poster keeps this much of the card's height before the text steps down. */
    private const val LEAD_PHOTO_SHARE = 0.35f

    /** The clipped count [plan] gives a layout that hides the card's first title, so the search never picks it. */
    private const val HIDE_TITLE_COST = 1000

    private fun roomOf(st: FlexStyle): Float {
        val height = if (st.aspect == FlexAspect.FREE) TOO_TALL else st.aspect.height.toFloat()
        return height - 2f * st.paddingV - footerOf(st) - zoneTopOf(st)
    }

    private fun budgetLayout(spec: FlexSpec, m: Metrics, shown: List<FlexBlock>): TileNode? {
        val st = spec.style
        val safe = budgetTree(m, st, shown)
        if (st.layoutMode == FlexLayoutMode.FREE) return safe
        val now = TileTree.effective(spec.layout, shown.map { it.id }, st.aspect == FlexAspect.WIDE, kinOf(shown))
        return if (m.leastOf(shown, safe) < m.leastOf(shown, now)) safe else now
    }

    private fun admitOn(m: Metrics, st: FlexStyle, shown: List<FlexBlock>, tree: TileNode?, strict: Boolean = false): List<FlexBlock> {
        if (shown.isEmpty()) return shown
        val room = roomOf(st) * (if (strict) 1f - BUDGET_SLACK else 1f) + 0.5f
        val full = tree ?: budgetTree(m, st, shown)
        fun fits(keep: Collection<Int>): Boolean {
            val t = TileTree.prune(full, keep.toSet()) ?: return true
            val kept = shown.filter { it.id in keep }
            if (m.leastOf(kept, t, strict) <= room) return true
            return strict && kept.size > 1 && budgetFits(m, st, kept, room)
        }
        if (fits(shown.map { it.id })) return shown
        val held = ArrayList<FlexBlock>()
        // The card's first title is always kept, wherever it sits (a photo may come above it), even where it alone is taller
        // than the room (it then steps down as far as it can). The blocks before it are admitted with its room held back.
        val title = shown.firstOrNull { it.type.blockClass == FlexBlockClass.TITLE }
        for (b in shown) {
            val owed = if (title != null && b !== title && title !in held) listOf(title.id) else emptyList()
            if (b === title || fits(held.map { it.id } + b.id + owed)) held += b
        }
        return held
    }

    /**
     * Whether [kept] can be shown whole in [room] by some tiling, not only the card's own: the engine's answer for a
     * stack and for columns, and for the best tilings of a quick aligner run (see [TileBudget]).
     */
    private fun budgetFits(m: Metrics, st: FlexStyle, kept: List<FlexBlock>, room: Float): Boolean {
        val banner = kept.firstOrNull()?.takeIf { it.type.blockClass == FlexBlockClass.TITLE }?.id
        val items = kept.associate { it.id to m.item(it, banner) }
        val align = flexKeptTogether(kept).map { autoItem(m.c, m, it, m.availW) }
        val trees = listOf(budgetTree(m, st, kept), budgetTree(m, st, kept, columns = true))
        return TileBudget.fits(items, align, trees, m.availW, st.spacing.toFloat(), room, rulesOf(st))
    }

    private fun admit(m: Metrics, st: FlexStyle, shown: List<FlexBlock>, layout: TileNode?): List<FlexBlock> =
        admitOn(m, st, shown, TileTree.effective(layout, shown.map { it.id }, st.aspect == FlexAspect.WIDE, kinOf(shown)))

    private fun admitAny(m: Metrics, st: FlexStyle, shown: List<FlexBlock>, layout: TileNode?): List<FlexBlock> {
        val now = admit(m, st, shown, layout)
        if (now.size == shown.size) return now
        val safe = admitOn(m, st, shown, budgetTree(m, st, shown))
        // A banner over two columns holds more than a stack does: a card is not cut short while it has that room.
        val columns = if (st.aspect == FlexAspect.WIDE) safe else admitOn(m, st, shown, budgetTree(m, st, shown, columns = true))
        val most = if (columns.size > safe.size) columns else safe
        return if (most.size > now.size) most else now
    }

    private fun budgetTree(m: Metrics, st: FlexStyle, blocks: List<FlexBlock>, columns: Boolean = false): TileNode? {
        val shown = flexKeptTogether(blocks)
        fun stack(l: List<FlexBlock>): TileNode? = when (l.size) {
            0 -> null
            1 -> TileLeaf(l[0].id)
            else -> TileGroup(true, l.map { TileLeaf(it.id) }, List(l.size) { 0f })
        }
        if ((st.aspect != FlexAspect.WIDE && !columns) || shown.size < 3) return stack(shown)
        val banner = shown.first().takeIf { it.type.blockClass == FlexBlockClass.TITLE }
        val rest = if (banner != null) shown.drop(1) else shown
        val colW = (m.availW - st.spacing) / 2f
        val costs = rest.map { m.cost(it, colW) }
        // The two columns are never parted in the middle of a locked group.
        val cutAt = (1 until rest.size).filter { k -> rest[k].group == 0 || rest[k].group != rest[k - 1].group }
        if (cutAt.isEmpty()) return stack(shown)
        val half = cutAt.minByOrNull { k -> max(costs.take(k).sum(), costs.drop(k).sum()) } ?: 1
        val cols = listOfNotNull(stack(rest.take(half)), stack(rest.drop(half)))
        val body: TileNode = if (cols.size == 1) cols[0] else TileGroup(false, cols, List(cols.size) { 0f })
        return if (banner == null) body else TileGroup(true, listOf(TileLeaf(banner.id), body), listOf(0f, 0f))
    }

    fun refuses(before: FlexSpec?, next: FlexSpec, content: FlexContent, assets: FlexAssets): Boolean {
        if (before == null) return false
        val after = load(next, content, assets)
        if (!after.over) return false
        val was = load(before, content, assets)
        if (after.costs.size - after.admitted.size > was.costs.size - was.admitted.size) return true
        return after.used / after.budget.coerceAtLeast(1f) > was.used / was.budget.coerceAtLeast(1f) + 0.001f
    }

    fun boxLimits(spec: FlexSpec, content: FlexContent, assets: FlexAssets, id: Int): FlexBoxLimits? {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets)
        c.dry = true
        val pad = st.padding.toFloat()
        val availW = st.aspect.width - 2 * pad
        val b = spec.blocks.firstOrNull { it.id == id } ?: return null
        return Metrics(c, content, availW, spec.blocks).limits(b, maxBoxH(st, st.paddingV.toFloat(), footerOf(st)))
    }

    private fun maxBoxH(st: FlexStyle, padV: Float, footer: Float): Float =
        if (st.aspect == FlexAspect.FREE) Float.MAX_VALUE else st.aspect.height - 2 * padV - footer

    /**
     * Free mode ([FlexLayoutMode.FREE]): every block is drawn in its own box ([FlexBlock.freeX] ...), in list order, so a
     * later block covers an earlier one. A block without a box yet gets one below the lowest box, as wide as the
     * card's content and as tall as its content there (see [placeBoxes], which keeps those). The content fits its box
     * by its class's rules, as a tile fits its cell: text takes the box's width and shrinks to keep its words whole,
     * a statistic reflows, a panel fills the box; a picture is cropped to the box. Free size is as tall as the lowest
     * box (plus the margin and the watermark); a fixed size keeps its height, and what is off the card is cut.
     */
    private fun planFree(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexPlan {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets)
        c.dry = true
        c.kit.heroFloor = heroFloorOf(spec)
        c.kit.heroCap = heroCapOf(spec)
        val pad = st.padding.toFloat()
        val padV = st.paddingV.toFloat()
        val originY = padV + insetTopOf(st)
        val footer = footerOf(st)
        val availW = st.aspect.width - 2 * pad
        val gap = st.spacing.toFloat()
        val m = Metrics(c, content, availW, spec.blocks)
        val shown = spec.blocks.filter { it.enabled && shows(content, it) }.filter { m.heightOf(it, availW) > 0f }
        val maxH = maxBoxH(st, padV, footer)
        val rects = freeRects(shown, m, pad, originY, availW, gap, maxH)
        val bottom = rects.values.maxOfOrNull { it[1] + it[3] } ?: originY
        // The boxes already start below the top inset, so only the bottom one is added here.
        val height = if (st.aspect == FlexAspect.FREE) max(bottom + padV + footer - insetTopOf(st), MIN_FREE_HEIGHT) else st.aspect.height.toFloat()
        var clipped = false
        var minScale = 1f
        val boxes = ArrayList<FlexBlockBox>()
        val seats = shown.map { b ->
            val r = rects.getValue(b.id)
            Seat(b, r[0], r[1], r[2], r[3], 0f, 1f)
        }
        val fits = Array(seats.size) { i ->
            val sd = seats[i]
            if (sd.b.type.blockClass == FlexBlockClass.DRAWABLE) TileFit(sd.cw, sd.ch, 1f, false, 0, m.reserveTop(sd.b))
            else m.fitAt(sd.b, sd.cw, sd.ch, 0f, 1f)
        }
        shareScale(m, seats, fits)
        for (i in seats.indices) {
            val sd = seats[i]
            val b = sd.b
            val fit = fits[i]
            if (fit.cut) clipped = true
            minScale = min(minScale, fit.scale)
            // The box is the tile: a panel fills it, bare text sits in it by the block's alignment.
            val stretch = stretches(st, b) && !fit.cut
            val tail = m.reserveBottom(b)
            boxes += FlexBlockBox(
                b.id, sd.cx, sd.cy, sd.cw, sd.ch, fit.scale, fit.h - fit.inset - tail, sd.cx, sd.cy, sd.cw, sd.ch, fit.columns, fit.inset,
                stretched = stretch, tail = tail, pairLink = m.pairLinkOf(b, sd.cw, sd.ch - fit.inset - tail, fit.scale, fit.columns),
                kids = m.kidBoxes(b, sd.cx, sd.cy, sd.cw, sd.ch, fit, tail)
            )
        }
        return FlexPlan(
            width = st.aspect.width.toFloat(),
            height = height,
            boxes = boxes,
            tree = null,
            dividers = emptyList(),
            groupSizes = emptyMap(),
            contentLeft = pad,
            contentTop = originY,
            contentWidth = availW,
            contentHeight = height - 2 * padV - footer,
            gap = gap,
            shownIds = shown.map { it.id },
            hidden = emptyList(),
            clipped = clipped,
            minScale = minScale,
            limit = Int.MAX_VALUE,
            tooTall = st.aspect == FlexAspect.FREE && height > TOO_TALL,
            mode = FlexLayoutMode.FREE
        )
    }

    /**
     * The free boxes of [shown]: their own, held to the block's size limits (a box made when its content was smaller
     * grows to fit it), and for the ones without, one each below the lowest box (x, y, w, h).
     */
    private fun freeRects(shown: List<FlexBlock>, m: Metrics, pad: Float, padV: Float, availW: Float, gap: Float, maxH: Float): Map<Int, FloatArray> {
        val out = LinkedHashMap<Int, FloatArray>()
        var below = padV
        for (b in shown) {
            if (!b.placed) continue
            val limits = m.limits(b, maxH)
            val (w, clamped) = limits.clamp(b.freeW, b.freeH)
            // The person's box wins over the content's least height: text steps down to fit it, down to its floor, then is cut.
            val h = if (b.type.blockClass == FlexBlockClass.DRAWABLE) clamped else b.freeH.coerceIn(FREE_MIN, max(FREE_MIN, maxH))
            out[b.id] = floatArrayOf(b.freeX, b.freeY, w, h)
            below = max(below, b.freeY + h + gap)
        }
        for (b in shown) {
            if (b.placed) continue
            val own = m.heightOf(b, availW) + m.reserveOf(b)
            val (w, h) = m.limits(b, maxH).clamp(availW, max(FREE_MIN, own))
            out[b.id] = floatArrayOf(pad, below, w, h)
            below += h + gap
        }
        return shown.associate { it.id to out.getValue(it.id) }
    }

    /** Free mode: [spec] with a box for every block on the card that has none yet (where [plan] puts it), so it stays there. */
    fun placeBoxes(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexSpec {
        if (spec.style.layoutMode != FlexLayoutMode.FREE) return spec
        val p = planFree(spec, content, assets)
        if (spec.blocks.all { b -> b.placed || p.box(b.id) == null }) return spec
        return spec.copy(blocks = spec.blocks.map { b ->
            val box = p.box(b.id)
            if (b.placed || box == null) b else b.copy(freeX = box.cellLeft, freeY = box.cellTop, freeW = box.cellWidth, freeH = box.cellHeight)
        })
    }

    fun withMode(spec: FlexSpec, content: FlexContent, assets: FlexAssets, mode: FlexLayoutMode): FlexSpec {
        if (spec.style.layoutMode == mode) return spec
        val before = plan(spec, content, assets)
        val switched = spec.copy(style = spec.style.copy(layoutMode = mode))
        return when (mode) {
            FlexLayoutMode.FREE -> {
                val cells = before.boxes.associateBy { it.id }
                val order = before.boxes.map { it.id }
                // A card that already has a box of its own (from an earlier time in Free) keeps it, and so does the order the person layered the
                // cards in; only the cards without a box are put where the tiles have them.
                val kept = switched.blocks.any { it.placed && it.placement != FlexPlacement.FREE_FLOAT }
                val ordered = if (kept) switched.blocks else switched.blocks.sortedBy { b -> order.indexOf(b.id).let { if (it < 0) Int.MAX_VALUE else it } }
                val blocks = ordered.map { b ->
                    val box = cells[b.id]?.takeUnless { b.placed } ?: return@map b
                    b.copy(freeX = box.cellLeft, freeY = box.cellTop, freeW = box.cellWidth, freeH = box.cellHeight)
                }
                switched.copy(blocks = blocks)
            }
            FlexLayoutMode.SPLIT -> switched
        }
    }

    /** A block measured at one width: its height, how much wider it would need to be, and the runt price of its wrapped text (see [Lines.runt]). */
    private class Measured(val height: Float, val overflow: Float, val runt: Float = 0f)

    private data class MeasureKey(
        val type: FlexBlockType,
        val variant: Int,
        val keys: List<String>?,
        val limit: Int,
        val text: String,
        val flag: Boolean,
        val font: FlexFont,
        val scales: FlexTextScales,
        val moduleScale: Float,
        val panel: Boolean,
        /** The panels' inner padding: it changes how tall a panelled block is. */
        val panelPad: Int,
        val content: Int,
        val width: Long,
        /** The poster style the text is drawn in (identity of its prepared form; 0 for Plain). */
        val posterStyle: Int,
        /** What a header's title is limited by (see [Kit.titleCap] and [Kit.heroFloor]). */
        val titleCap: Float,
        val heroFloor: Float,
        val heroCap: Float,
        /** The entries a list card keeps (see [Ctx.trims]). */
        val keep: Int,
        /** A before / after housing: its settings and the content of its before side. */
        val pair: FlexPair?,
        val before: Int
    )

    private val measures = ConcurrentMap<MeasureKey, Measured>()

    private class Metrics(val c: Ctx, val ct: FlexContent, val availW: Float, blocks: List<FlexBlock> = emptyList()) {
        init {
            c.whole = ct
            c.housing = houseRoles(blocks, ct)
            c.kids = kidsOf(blocks)
            c.tokens = flexTitleTokens(blocks, ct.anchor())
        }

        private val compares = HashMap<Int, CmpStat?>()

        /** The Before / after container [b] as it is laid out (null when nothing inside it has anything to show). */
        fun compareOf(b: FlexBlock): CmpStat? = compares.getOrPut(b.id) { compareStat(c, b, ct.forBlock(b.id)) }

        /** The photo that opens the poster (the tiling's first card), kept at least [LEAD_PHOTO_SHARE] of the card's height; -1 when none. */
        var leadPhoto = -1

        /** The cards laid on a photo's tile, by that photo's id (see [Roles]): the tile has to be as tall as they need. */
        var hosts: Map<Int, List<FlexBlock>> = emptyMap()

        /** The height a photo tile of width [w] needs for the cards laid on it ([list]), at their natural size. */
        fun overlayNeed(list: List<FlexBlock>, w: Float): Float {
            val inner = (w - 2f * OVERLAY_INSET).coerceAtLeast(60f)
            return list.sumOf { heightOf(it, inner).toDouble() }.toFloat() + OVERLAY_GAP * (list.size - 1) + 2f * OVERLAY_INSET
        }

        /** While a card is solved again for one text size (see [shareScale]): the most scale running text may take. */
        var shareCap = Float.MAX_VALUE

        /** Whether [b] carries running text (statistics, lists, notes, streaks, plan): the title banner, photos and drawables keep their own sizes. */
        fun runsText(b: FlexBlock): Boolean = b.type.blockClass.let { it == FlexBlockClass.STATISTIC || it == FlexBlockClass.TEXT }

        private val needs = HashMap<Int, Float>()
        private val stats = HashMap<Int, StatShape?>()
        private val shapes = HashMap<Int, DrawableShape>()
        
        private fun laidOut(b: FlexBlock, w: Float): Measured {
            val st = c.st
            val key = MeasureKey(
                b.type, b.variant, b.keys, b.limit, c.tokens.resolve(b.text), b.flag, st.font, st.text, st.moduleScale,
                st.panel != FlexPanel.NONE, if (st.panel == FlexPanel.NONE) 0 else st.panelPadding, identityHashCode(ct.forBlock(b.id)), (w * 100).roundToLong(),
                identityHashCode(c.runtime), c.kit.titleCap, c.kit.heroFloor, c.kit.heroCap, c.trims[b.id] ?: Int.MAX_VALUE,
                b.pair, identityHashCode(ct.beforeFor(b.id))
            )
            measures[key]?.let { return it }
            if (measures.size > MEASURE_CACHE) measures.clear()
            c.overflow = 0f
            c.runt = 0f
            val h = block(c, b, ct.forBlock(b.id), 0f, 0f, w)
            val out = Measured(h, c.overflow, c.runt)
            measures[key] = out
            return out
        }

        /** The runt price of the wrapped text of a title or text block at width [w]: 0 when no text of it leaves a few words alone on its last line. */
        fun runtOf(b: FlexBlock, w: Float): Float = when (b.type.blockClass) {
            FlexBlockClass.TITLE, FlexBlockClass.TEXT -> laidOut(b, w).runt
            else -> 0f
        }

        fun heightOf(b: FlexBlock, w: Float): Float = when (b.type.blockClass) {
            FlexBlockClass.DRAWABLE -> {
                val shape = shape(b)
                if (shape.hasContent) FlexFit.drawableAsk(shape, w, NO_CAP).h else 0f
            }
            FlexBlockClass.STATISTIC -> stat(b)?.let { FlexFit.statistic(it, w, NO_CAP, true).h } ?: 0f
            FlexBlockClass.TITLE, FlexBlockClass.TEXT -> laidOut(b, w).height
        }

        fun tileHeight(b: FlexBlock, w: Float, s: Float): Float = heightOf(b, w / s) * s

        fun needOf(b: FlexBlock): Float = needs.getOrPut(b.id) {
            when (b.type.blockClass) {
                FlexBlockClass.DRAWABLE -> 0f
                FlexBlockClass.STATISTIC -> stat(b)?.need ?: 0f
                FlexBlockClass.TITLE, FlexBlockClass.TEXT -> {
                    val k = scaleOf(c, b)
                    val most = availW * NEED_REACH
                    var w = 60f
                    for (i in 0 until 24) {
                        val o = laidOut(b, w).overflow
                        if (o <= 0.5f) break
                        w += o * k + 1f
                        if (w >= most) {
                            w = most
                            break
                        }
                    }
                    w.coerceAtMost(most)
                }
            }
        }

        fun leastScale(b: FlexBlock): Float {
            val cls = b.type.blockClass
            if (cls == FlexBlockClass.DRAWABLE) return 1f
            val need = needOf(b)
            val fits = if (need > 0f) availW / need else FlexTileRules.BUDGET_SCALE
            return min(FlexTileRules.BUDGET_SCALE, fits).coerceAtLeast(FlexFit.minScale(cls.kind))
        }

        private val houses = HashMap<Int, House>()

        /** Whether [b] is a Before / after container with a chart, calendar or picture inside, whose rows can take spare height. */
        fun compareGrows(b: FlexBlock): Boolean = b.type == FlexBlockType.COMPARE && compareOf(b)?.kids?.any { it.cls == FlexBlockClass.DRAWABLE } == true

        /** Where the cards inside container [b] sit in its tile (card pixels); empty for any other card. */
        fun kidBoxes(b: FlexBlock, tx: Float, ty: Float, tw: Float, th: Float, fit: TileFit, tail: Float): List<FlexKidBox> {
            if (b.type != FlexBlockType.COMPARE) return emptyList()
            val cs = compareOf(b) ?: return emptyList()
            return cmpKidBoxes(c, cs, b, tx, ty, tw, th, fit, tail)
        }

        /** How the housing [b] sits in a tile [w] by [h] drawn at [scale] with the statistic layout [columns]: the choice behind Auto. Null for a card that is not a housing. */
        fun pairLinkOf(b: FlexBlock, w: Float, h: Float, scale: Float, columns: Int): FlexPairLink? {
            // A container: the layout code its tile took says it (see [cmpColumns]).
            if (b.type == FlexBlockType.COMPARE) return if (compareOf(b) == null) null else if (columns in 1 until HOUSE_SIDE) FlexPairLink.STACKED else FlexPairLink.SIDE_BY_SIDE
            if (!b.isHousing) return null
            val house = houses.getOrPut(b.id) { houseOf(c, b, ct.forBlock(b.id)) }
            val stacked = when (b.type.blockClass) {
                FlexBlockClass.STATISTIC -> columns in 1 until HOUSE_SIDE
                FlexBlockClass.DRAWABLE -> {
                    val k = scaleOf(c, b)
                    houseDrawStacked(c, b, house, houseInnerShape(c, house, ct.forBlock(b.id)), w / k, h / k)
                }
                else -> houseTextStacked(c, house, w / scale)
            }
            return if (stacked) FlexPairLink.STACKED else FlexPairLink.SIDE_BY_SIDE
        }

        fun short(b: FlexBlock, box: FlexBlockBox): Boolean =
            if (b.type.blockClass == FlexBlockClass.DRAWABLE) box.width * (box.height - box.inset - box.tail) < 0.9f * visibleArea(b)
            else box.scale < leastScale(b) - 0.012f

        fun hugOf(b: FlexBlock): Float = when (b.type.blockClass) {
            FlexBlockClass.DRAWABLE -> FlexFit.drawableAsk(shape(b), availW, NO_CAP).w
            FlexBlockClass.STATISTIC -> min(stat(b)?.hug ?: availW, availW)
            FlexBlockClass.TITLE, FlexBlockClass.TEXT -> hugWidth(b, availW, 1f, heightOf(b, availW))
        }

        /**
         * The widest a text or statistic card of [b] is at scale 1: about [FlexTileRules.MEASURE] characters of body text and its panel's padding
         * (see [FlexTileRules.measureOf]). A card that is a container or a comparison keeps its room: no limit.
         */
        fun widestOf(b: FlexBlock): Float {
            if (b.isHousing || b.type == FlexBlockType.COMPARE) return Float.MAX_VALUE
            val k = scaleOf(c, b)
            return FlexTileRules.measureOf(roleSize(FlexRole.BODY) * c.st.text.body * k, if (panelled(b)) c.panelPad() * k else 0f)
        }

        /**
         * Which cards are related, for the gap between them (see [TileRules.gapTiers]): statistics of the workout (the cards that tell about the
         * session) one after the other; 0 for every other card.
         */
        fun bondOf(b: FlexBlock): Int = if (b.type == FlexBlockType.WORKOUT_STATS && !b.isHousing) 1 else 0

        fun item(b: FlexBlock, banner: Int?): TileItem = when (b.type.blockClass) {
            FlexBlockClass.DRAWABLE -> TileItem(
                b.id, TileKind.DRAWABLE, 0f, 1f, 1f,
                pic = shape(b), least = { w -> leastH(b, w) }, picArea = visibleArea(b), extra = reserveOf(b)
            )
            FlexBlockClass.STATISTIC -> {
                val sh = stat(b)
                TileItem(b.id, TileKind.STATISTIC, sh?.need ?: 0f, min(FlexTileRules.statMinScale, shareCap), min(FlexTileRules.zoom.max, shareCap), stat = sh, stretchy = stretches(c.st, b) || compareGrows(b), leastScale = leastScale(b), extra = reserveOf(b), maxW = widestOf(b), bond = bondOf(b))
            }
            FlexBlockClass.TITLE -> TileItem(
                b.id, TileKind.TITLE, needOf(b), FlexTileRules.textMinScale, FlexTileRules.zoom.max,
                text = { w, s -> tileHeight(b, w, s) }, air = if (b.id == banner) c.st.titleInset else 0f, hug = hugOf(b), leastScale = leastScale(b), extra = reserveOf(b), keep = FlexTileRules.TITLE_FLOOR
            )
            FlexBlockClass.TEXT -> TileItem(
                b.id, TileKind.TEXT, needOf(b), min(FlexTileRules.textMinScale, shareCap), min(FlexTileRules.zoom.max, shareCap),
                text = { w, s -> tileHeight(b, w, s) }, stretchy = stretches(c.st, b), leastScale = leastScale(b), extra = reserveOf(b), maxW = widestOf(b), bond = bondOf(b)
            )
        }

        fun tiler(shown: List<FlexBlock>, banner: Int?, byContent: Boolean = false, strict: Boolean = false): TileSolver =
            TileSolver(shown.associate { it.id to item(it, banner) }, c.st.spacing.toFloat(), rulesOf(c.st), byContent, strict)

        fun leastOf(shown: List<FlexBlock>, tree: TileNode?, strict: Boolean = true): Float {
            if (tree == null) return 0f
            // Whether a card fits is asked of the photo's least size, not of its share of the height.
            val lead = leadPhoto
            leadPhoto = -1
            val least = tiler(shown, TileTree.banner(tree), strict = strict).height(tree, availW, TileZoom.Q_BUDGET)
            leadPhoto = lead
            return least
        }

        /** The band a poster style reserves at the top of a card of [b]'s type, card pixels (0 for Plain). */
        fun reserveTop(b: FlexBlock): Float = c.runtime?.reservedTop(b.type) ?: 0f

        /** The band a poster style reserves at the bottom of a card of [b]'s type, card pixels (0 for Plain). */
        fun reserveBottom(b: FlexBlock): Float = c.runtime?.reservedBottom(b.type) ?: 0f

        fun reserveOf(b: FlexBlock): Float = reserveTop(b) + reserveBottom(b)

        /**
         * [fitIn] for a cell [ch] tall with the style's reserved bands taken off the top and the bottom: the content is fitted
         * to what is left, and the bands are added back to the tile (the top one counts as its inset, see [FlexBlockBox.inset]).
         */
        fun fitAt(b: FlexBlock, cw: Float, ch: Float, air: Float, top: Float): TileFit {
            val rt = reserveTop(b)
            val r = rt + reserveBottom(b)
            if (r <= 0f) return fitIn(b, cw, ch, air, top)
            val f = fitIn(b, cw, (ch - r).coerceAtLeast(1f), air, top)
            return TileFit(f.w, f.h + r, f.scale, f.cut || ch < r + 1f, f.columns, f.inset + rt)
        }

        private fun fitIn(b: FlexBlock, cell: Float, ch: Float, air: Float, top: Float): TileFit {
            // A text or statistic card is no wider than its measure (see [widestOf]) unless the rules expand cards to their cells, where the measure only steers the tiling.
            val cw = if (!rulesOf(c.st).expand && (b.type.blockClass == FlexBlockClass.TEXT || b.type.blockClass == FlexBlockClass.STATISTIC)) min(cell, widestOf(b) * top) else cell
            val hugAt: (Float, Float) -> Float = { _, _ -> cw }
            return when (b.type.blockClass) {
                FlexBlockClass.DRAWABLE -> FlexFit.drawable(shape(b), cw, ch)
                FlexBlockClass.STATISTIC -> {
                    val shape = stat(b) ?: return TileFit(cw, 0f, 1f, false)
                    val f = FlexFit.statAt(shape, cw, ch, top, FlexTileRules.statMinScale)
                    TileFit(cw, min(f.height, ch), f.scale, f.narrow || f.height > ch + 1f, f.columns)
                }
                FlexBlockClass.TITLE -> snap(b, cw, ch, FlexFit.title(cw, ch, min(needOf(b), cw / FlexTileRules.textMinScale), air, { w -> heightOf(b, w) }, hugAt, top))
                FlexBlockClass.TEXT -> snap(b, cw, ch, FlexFit.text(cw, ch, needOf(b), { w -> heightOf(b, w) }, hugAt, maxScale = top))
            }
        }

        private fun snap(b: FlexBlock, cw: Float, ch: Float, f: TileFit): TileFit {
            if (f.cut) return f
            val least = FlexFit.minScale(b.type.blockClass.kind)
            var s = f.scale
            var broken = false
            for (i in 0 until 4) {
                val o = laidOut(b, cw / s).overflow
                if (o <= 0.5f) break
                val next = cw / (cw / s + o + 1f)
                if (next < least) {
                    // A title keeps its least size and breaks the long word across lines; other text is cut.
                    if (b.type.blockClass != FlexBlockClass.TITLE) return f
                    s = max(least, min(s, f.scale))
                    broken = true
                    break
                }
                s = next
            }
            if (s >= f.scale && !broken) return f
            val room = ch - f.inset
            val dh = heightOf(b, cw / s) * s
            val cut = dh > room + 1f || (!broken && laidOut(b, cw / s).overflow > 0.5f)
            return TileFit(cw, min(dh, room) + f.inset, s, cut, 0, f.inset)
        }

        fun hugWidth(b: FlexBlock, cw: Float, s: Float, dh: Float): Float {
            var lo = min(cw, needOf(b) * s)
            var hi = cw
            var i = 0
            while (hi - lo > 3f && i++ < 8) {
                val mid = (lo + hi) / 2f
                val at = laidOut(b, mid / s)
                if (at.overflow <= 0.5f && abs(at.height * s - dh) <= 1.5f) hi = mid else lo = mid
            }
            return min(cw, hi + 2f)
        }

        fun cost(b: FlexBlock, w: Float = availW): Float = leastH(b, w) + c.st.spacing

        val availH: Float = run {
            val st = c.st
            (if (st.aspect.height > 0) st.aspect.height else FlexAspect.PORTRAIT.height) - 2f * st.paddingV - footerOf(st)
        }

        fun leastH(b: FlexBlock, w: Float): Float = contentLeastH(b, w) + reserveOf(b)

        private fun contentLeastH(b: FlexBlock, w: Float): Float {
            val s = FlexTileRules.BUDGET_SCALE
            return when (b.type.blockClass) {
                FlexBlockClass.DRAWABLE -> {
                    val sh = shape(b)
                    val most = max(visibleH(b), min(sh.maxH, availH))
                    val own = max(visibleH(b), visibleArea(b) / min(w, sh.maxW).coerceAtLeast(1f))
                    val room = hosts[b.id]?.let { max(own, overlayNeed(it, w)) } ?: own
                    (if (b.id == leadPhoto) max(room, LEAD_PHOTO_SHARE * availH) else room).coerceAtMost(max(most, room))
                }
                FlexBlockClass.STATISTIC -> {
                    val st = stat(b) ?: return 0f
                    var best = Float.MAX_VALUE
                    for (j in st.widths.indices) if (st.widths[j] * s <= w + 0.5f) best = min(best, st.heights[j] * s)
                    if (best == Float.MAX_VALUE) st.heights.last() * s else best
                }
                FlexBlockClass.TITLE, FlexBlockClass.TEXT -> heightOf(b, w / s) * s
            }
        }

        fun visibleArea(b: FlexBlock): Float = visibleArea(b.type) * availW * availH

        fun visibleH(b: FlexBlock): Float {
            val sh = shape(b)
            val area = visibleArea(b)
            val ratio = sh.ratioMax.coerceIn(0.4f, 4f)
            var h = sqrt(area / ratio)
            if (h * ratio > availW) h = availW / ratio
            return h.coerceAtLeast(max(sh.minH, FREE_MIN)).coerceAtMost(min(availH, max(sh.maxH, sh.minH)))
        }

        fun shape(b: FlexBlock): DrawableShape = shapes.getOrPut(b.id) { drawableShape(c, b, ct.forBlock(b.id)) }

        fun stat(b: FlexBlock): StatShape? = stats.getOrPut(b.id) { statShape(c, b, ct.forBlock(b.id)) }

        fun limits(b: FlexBlock, maxH: Float): FlexBoxLimits {
            val own = contentLimits(b, maxH)
            val r = reserveOf(b)
            if (r <= 0f) return own
            // The bands the style reserves are part of the least a box can be.
            return FlexBoxLimits(own.minW, own.maxW, own.maxH, own.ratioMin, own.ratioMax) { w -> own.minH(w) + r }
        }

        private fun contentLimits(b: FlexBlock, maxH: Float): FlexBoxLimits {
            val s = LIMIT_SCALE
            return when (b.type.blockClass) {
                FlexBlockClass.DRAWABLE -> {
                    val sh = shape(b)
                    val least = max(FREE_MIN, sh.minH)
                    FlexBoxLimits(
                        minW = min(availW, max(sh.minW, FREE_MIN)), maxW = availW, maxH = maxH,
                        ratioMin = if (sh.hasContent) sh.ratioMin else 0f,
                        ratioMax = if (sh.hasContent) sh.ratioMax else Float.POSITIVE_INFINITY
                    ) { least }
                }
                FlexBlockClass.STATISTIC -> {
                    val st = stat(b)
                    if (st == null) FlexBoxLimits(FREE_MIN, availW, maxH, 0f, Float.POSITIVE_INFINITY) { FREE_MIN }
                    else {
                        val k = st.widths.size - 1
                        FlexBoxLimits(min(availW, st.widths[k] * s), availW, maxH, 0f, Float.POSITIVE_INFINITY) { w ->
                            var best = Float.MAX_VALUE
                            for (j in st.widths.indices) if (st.widths[j] * s <= w + 0.5f) best = min(best, st.heights[j] * min(1f, w / st.widths[j]))
                            if (best == Float.MAX_VALUE) st.heights.last() * s else best
                        }
                    }
                }
                FlexBlockClass.TITLE, FlexBlockClass.TEXT -> {
                    val need = needOf(b)
                    FlexBoxLimits(min(availW, need * s), availW, maxH, 0f, Float.POSITIVE_INFINITY) { w ->
                        max(24f, heightOf(b, w / s) * s)
                    }
                }
            }
        }
    }

    private const val NEED_REACH = 4f

    /** Best fit's workers: one core is left to the screen. Null on a phone with two cores or fewer, where it runs in turn. */
    private val fitPool by lazy {
        val n = availableProcessors() - 1
        if (n < 2) null else ParallelPool("flex-fit", n)
    }

    private const val MEASURE_CACHE = 200_000

    /** A block as the auto aligner sees it: its class, its least and its hugging width, and how its height goes with its width. */
    private fun autoItem(c: Ctx, m: Metrics, b: FlexBlock, availW: Float, photos: Int = 2): AlignItem = when (b.type.blockClass) {
        FlexBlockClass.DRAWABLE -> AlignItem(
            b.id, TileKind.DRAWABLE, 0f, availW, drawable = m.shape(b).planned(), lock = b.group,
            minShare = if (photos == 1) FlexTileRules.PHOTO_ALONE else FlexTileRules.PHOTO_SHARE
        )
        FlexBlockClass.STATISTIC -> {
            val shape = m.stat(b) ?: StatShape(intArrayOf(1), floatArrayOf(1f), floatArrayOf(0f), 1, FlexTileRules.reflowKeep)
            AlignItem(b.id, TileKind.STATISTIC, shape.need, min(shape.hug, availW), stat = shape, lock = b.group, maxW = m.widestOf(b))
        }
        FlexBlockClass.TITLE, FlexBlockClass.TEXT -> {
            val minScale = FlexFit.minScale(b.type.blockClass.kind)
            val widths = AlignItem.sampleWidths(availW / minScale)
            // The bands a poster style reserves on the card's type are part of its height (they are not scaled with the text, so this is a close guess for the search; the fit itself is exact).
            val band = m.reserveOf(b)
            val heights = FloatArray(widths.size) { m.heightOf(b, widths[it]) + band }
            val runts = FloatArray(widths.size) { m.runtOf(b, widths[it]) }
            val inset = if (b.type.blockClass == FlexBlockClass.TITLE) c.st.titleInset else 0f
            val full = m.heightOf(b, availW)
            AlignItem(b.id, b.type.blockClass.kind, m.needOf(b), m.hugWidth(b, availW, 1f, full), heights, inset = inset, exactW = availW, exactH = full + band, runts = runts, exactRunt = m.runtOf(b, availW), lock = b.group, maxW = if (b.type.blockClass == FlexBlockClass.TEXT) m.widestOf(b) else Float.MAX_VALUE)
        }
    }

    /**
     * Which cards are alike, for [TileTree.effective]: a card's kinds from the most specific to the most general (the type and, for statistics,
     * what they show; the type; the class). A title is alike to none: a second title does not join the first.
     */
    private fun kinOf(blocks: List<FlexBlock>): (Int) -> List<Any> {
        val byId = blocks.associateBy { it.id }
        return { id ->
            val b = byId[id]
            when {
                b == null || b.type.blockClass == FlexBlockClass.TITLE -> emptyList()
                b.type == FlexBlockType.WORKOUT_STATS -> listOf(b.type to b.stat, b.type, b.type.blockClass)
                else -> listOf(b.type, b.type.blockClass)
            }
        }
    }

    private fun withLayout(spec: FlexSpec, drawable: List<FlexBlock>, live: List<FlexBlock>, tree: TileNode): FlexSpec {
        val tiles = TileTree.leaves(tree).mapNotNull { id -> live.firstOrNull { it.id == id } }
        val rest = drawable.filter { d -> tiles.none { it.id == d.id } }
        val order = tiles + rest
        val blocks = spec.blocks.toMutableList()
        var next = 0
        spec.blocks.forEachIndexed { i, b -> if (drawable.any { it.id == b.id }) blocks[i] = order[next++] }
        return spec.copy(blocks = blocks, layout = tree)
    }

    fun withTree(spec: FlexSpec, tree: TileNode?): FlexSpec {
        if (tree == null) return spec.copy(layout = null)
        val tiles = TileTree.leaves(tree).distinct()
        val byId = spec.blocks.associateBy { it.id }
        val ordered = tiles.mapNotNull { byId[it] }
        val blocks = spec.blocks.toMutableList()
        var next = 0
        spec.blocks.forEachIndexed { i, b -> if (b.id in tiles) blocks[i] = ordered[next++] }
        return spec.copy(blocks = blocks, layout = tree)
    }

    /**
     * [spec] after a card was moved to make the tiling [tree]. When that parts a locked group, the group comes together
     * again where the moved card [lead] is (or where the group starts, when [lead] is not in it), in the row or column
     * the tiling engine scores best.
     */
    fun moved(spec: FlexSpec, tree: TileNode, lead: Int, content: FlexContent, assets: FlexAssets): FlexSpec {
        val groups = flexGroups(spec.blocks)
        if (TileLock.holdsAll(tree, groups)) return withTree(spec, tree)
        val choices = TileLock.repairs(tree, groups, lead).map { withTree(spec, it) }
        return choices.minByOrNull { scoreOf(it, content, assets) } ?: withTree(spec, tree)
    }

    class Keeper internal constructor(private val content: FlexContent, private val assets: FlexAssets, private val was: FlexPlan, private val least: Int) {
        private val shown = was.shownIds.toSet()

        fun holds(after: FlexSpec, now: FlexPlan = plan(after, content, assets)): Boolean {
            if (!now.shownIds.toSet().containsAll(shown) || (now.clipped && !was.clipped)) return false
            return belowLeast(after, content, assets, now) <= least
        }
    }

    fun keeper(before: FlexSpec, content: FlexContent, assets: FlexAssets): Keeper {
        val was = plan(before, content, assets)
        return Keeper(content, assets, was, belowLeast(before, content, assets, was))
    }

    fun holdsAsMuch(before: FlexSpec, after: FlexSpec, content: FlexContent, assets: FlexAssets): Boolean =
        keeper(before, content, assets).holds(after)

    internal fun belowLeast(spec: FlexSpec, content: FlexContent, assets: FlexAssets, p: FlexPlan = plan(spec, content, assets)): Int {
        val st = spec.style
        val m = Metrics(Ctx(scratchCanvas(), st, assets).also { it.dry = true }, content, st.aspect.width - 2f * st.padding, spec.blocks)
        val byId = spec.blocks.associateBy { it.id }
        return p.boxes.count { box ->
            val b = byId[box.id] ?: return@count false
            m.short(b, box)
        }
    }

    private fun guarded(spec: FlexSpec, fitted: FlexSpec, content: FlexContent, assets: FlexAssets): FlexSpec {
        val held = load(spec, content, assets).admitted
        fun bad(s: FlexSpec): Boolean {
            val p = plan(s, content, assets)
            return !p.shownIds.containsAll(held) || belowLeast(s, content, assets, p) > 0
        }
        if (!bad(fitted)) return fitted
        val search = Search(spec, content, assets, emptyList())
        val live = held.mapNotNull { search.byId[it] }
        val safe = budgetTree(search.m, spec.style, live) ?: return fitted
        val card = withLayout(spec, search.drawable, live, safe)
        return if (!bad(card)) card else fitted
    }

    /**
     * [spec] arranged again where something is broken (a card hidden or cut, a tile below its least, and, with [holds], text drawn smaller than
     * those plans draw it), or null when nothing is broken or no arrangement mends it better than the one it has.
     */
    fun rescue(spec: FlexSpec, content: FlexContent, assets: FlexAssets, reference: TileNode? = spec.layout, holds: List<FlexPlan> = emptyList()): FlexSpec? {
        if (spec.style.layoutMode != FlexLayoutMode.SPLIT) return null
        val p = plan(spec, content, assets)
        val held = load(spec, content, assets).admitted
        val m = Metrics(Ctx(scratchCanvas(), spec.style, assets).also { it.dry = true }, content, spec.style.aspect.width - 2f * spec.style.padding, spec.blocks)
        val byId = spec.blocks.associateBy { it.id }
        fun small(q: FlexPlan): List<Int> = q.boxes.filter { box ->
            val b = byId[box.id] ?: return@filter false
            m.short(b, box)
        }.map { it.id }
        fun broken(q: FlexPlan): List<Int> = q.hidden.filter { it in held } + small(q) + (if (q.clipped) listOf(CLIPPED) else emptyList()) +
            (if (holds.isNotEmpty() && holds.none { noSmaller(q, it) }) listOf(SHRUNK) else emptyList())
        val bad = broken(p)
        if (bad.isEmpty()) return null
        var best: FlexSpec? = null
        var least = bad.size
        fun better(s: FlexSpec?): Boolean {
            if (s == null || s == spec) return false
            val n = broken(plan(s, content, assets)).size
            if (n < least) {
                best = s
                least = n
            }
            return n == 0
        }
        var tree = p.tree
        for (id in bad) {
            val root = tree ?: break
            if (id !in TileTree.leaves(root)) continue
            val top = (root as? TileGroup)?.takeIf { it.vertical }?.children?.firstOrNull { id in TileTree.leaves(it) }
            if (top == null || top is TileLeaf) continue
            val anchor = TileTree.leaves(top).toSet()
            tree = TileTree.moveBeside(root, id, anchor, DropZone.BOTTOM) ?: tree
        }
        if (tree != p.tree && better(withTree(spec, tree))) return best
        val probe = Search(spec, content, assets, emptyList())
        val seen = TileTree.leaves(p.tree).filter { it in probe.byId }
        val reading = seen + probe.drawable.map { it.id }.filter { it !in seen }
        val quick = Search(spec, content, assets, reading, fixedOrder = true, effort = TileAligner.QUICK_EFFORT, reference = reference)
        quick.run(drop = false)
        for (found in quick.tried.sortedBy { it.score }) if (better(found.spec)) return best
        val live = held.mapNotNull { probe.byId[it] }
        budgetTree(probe.m, spec.style, live)?.let { better(withLayout(spec, probe.drawable, live, it)) }
        if (best == null && better(autoAlign(spec, content, assets, reference).spec)) return best
        return best
    }

    private const val CLIPPED = -1
    private const val SHRUNK = -2

    /** Text sizes are held to a plan to within this much (a hundredth of a step). */
    private const val TEXT_EPS = 0.001f

    /**
     * Whether [p] draws nothing smaller than [ref] does because of a size change: the same or a bigger poster step, title step, least tile
     * scale and list entries, no card dropped or cut that [ref] still had.
     */
    private fun noSmaller(p: FlexPlan, ref: FlexPlan): Boolean =
        p.zoom >= ref.zoom - TEXT_EPS && p.titleCap >= ref.titleCap - TEXT_EPS && p.minScale >= ref.minScale - TEXT_EPS &&
            p.hidden.all { it in ref.hidden } && (!p.clipped || ref.clipped) &&
            p.trims.all { (id, n) -> (ref.trims[id] ?: return@all false) <= n }

    /**
     * The plans a text-size change to [before] is held to: the poster as [before] draws it, and as its design (every text at 100 %) would, so a
     * size that was pulled down and is put back is not held to the room the smaller size left over.
     */
    fun textReferences(before: FlexSpec, content: FlexContent, assets: FlexAssets): List<FlexPlan> {
        val now = plan(before, content, assets)
        if (before.style.text.isDefault) return listOf(now)
        return listOf(now, plan(before.copy(style = before.style.copy(text = FlexTextScales())), content, assets))
    }

    /** Whether the poster [spec] holds, as it is, against [refs] (see [textReferences]): nothing smaller, nothing hidden, cut or below its least. */
    fun textHolds(spec: FlexSpec, refs: List<FlexPlan>, content: FlexContent, assets: FlexAssets): Boolean {
        val p = plan(spec, content, assets)
        return refs.any { noSmaller(p, it) } && belowLeast(spec, content, assets, p) == 0
    }

    /**
     * The poster [after], a text-size request, as the poster that grants it: [after] itself when it holds against [refs], else the arrangement
     * [rescue] finds (other cards give up room, rows split again, cells grow); null when no arrangement holds.
     */
    fun fitText(after: FlexSpec, refs: List<FlexPlan>, content: FlexContent, assets: FlexAssets): FlexSpec? {
        if (textHolds(after, refs, content, assets)) return after
        val found = rescue(after, content, assets, after.layout, refs) ?: return null
        return found.takeIf { textHolds(it, refs, content, assets) }
    }

    /**
     * The most a size may be asked for: the biggest value of [lo] to [hi] for which [make] gives a poster that holds against [refs]. First by
     * the plan alone (a few cheap plans), then a few tries with arrangement for what lies above. [lo] is taken to fit (it is the size now).
     */
    fun textRoom(refs: List<FlexPlan>, make: (Float) -> FlexSpec, lo: Float, hi: Float, content: FlexContent, assets: FlexAssets): Float {
        if (hi <= lo) return lo
        if (fitText(make(hi), refs, content, assets) != null) return hi
        var good = lo
        var bad = hi
        repeat(TEXT_BISECT) {
            val mid = (good + bad) / 2f
            if (textHolds(make(mid), refs, content, assets)) good = mid else bad = mid
        }
        var up = bad
        repeat(TEXT_REARRANGE) {
            val mid = (good + up) / 2f
            if (fitText(make(mid), refs, content, assets) != null) good = mid else up = mid
        }
        return (floor(good * 100f) / 100f).coerceAtLeast(lo)
    }

    private const val TEXT_BISECT = 6
    private const val TEXT_REARRANGE = 3

    private const val ORDER_SWAP = 0.2

    /** Gutters of different rows within this share of the width (3 %) are one line. */
    private const val GUTTER_SAME = 0.03f

    /** The most column-grid tilings (see [FlexGrid]) Best fit lays out and prices per round, and the most re-cut variants of the best of them. */
    private const val GRID_TREES = 48
    private const val GRID_VARIANTS = 24
    private const val GRID_RISEN = 8

    private const val ZOOM_GAIN = 1.2

    private const val BELOW_LEAST = 15.0

    private fun inversions(order: List<Int>, reading: List<Int>): Int {
        val rank = reading.withIndex().associate { it.value to it.index }
        val r = order.mapNotNull { rank[it] }
        var n = 0
        for (i in r.indices) for (j in i + 1 until r.size) if (r[i] > r[j]) n++
        return n
    }

    /**
     * Whether a card that comes after a title in the card order ([order]: the blocks' ids in card order) sits above that title in [tree]: some
     * card after a title is placed entirely above it (stacked above it, in the same column). Cards before a title may be above it, and
     * cards beside it are not above it. This is a hard rule of every tiling the engine makes itself (flow and best fit): see [titleFirst].
     */
    internal fun cardAboveItsTitle(tree: TileNode?, order: List<Int>, titles: Set<Int>, rising: Set<Int> = emptySet()): Boolean {
        if (tree == null || titles.isEmpty()) return false
        val at = order.withIndex().associate { it.value to it.index }
        fun above(node: TileNode, a: Int, b: Int): Boolean {
            if (node !is TileGroup) return false
            val ia = node.children.indexOfFirst { a in TileTree.leaves(it) }
            val ib = node.children.indexOfFirst { b in TileTree.leaves(it) }
            if (ia < 0 || ib < 0) return false
            if (ia == ib) return above(node.children[ia], a, b)
            return node.vertical && ia < ib
        }
        val leaves = TileTree.leaves(tree).toSet()
        for (t in titles) {
            val ti = at[t] ?: continue
            if (t !in leaves) continue
            for ((x, xi) in at) if (xi > ti && x in leaves && x !in rising && above(tree, x, t)) return true
        }
        return false
    }

    /**
     * The same rule on a laid out card: some tile of a card after a title starts higher than that title's tile ([FlexBlockBox.cellTop], a few
     * pixels allowed), so a card beside a title is held to it as well.
     */
    internal fun cardAboveItsTitle(p: FlexPlan, order: List<Int>, titles: Set<Int>, rising: Set<Int> = emptySet()): Boolean {
        if (titles.isEmpty()) return false
        val at = order.withIndex().associate { it.value to it.index }
        val tiles = p.boxes.filter { it.onPhoto < 0 }.associateBy { it.id }
        for (t in titles) {
            val tb = tiles[t] ?: continue
            val ti = at[t] ?: continue
            for ((id, box) in tiles) if (id != t && id !in rising && (at[id] ?: -1) > ti && box.cellTop < tb.cellTop - TITLE_ORDER_SLACK) return true
        }
        return false
    }

    private const val TITLE_ORDER_SLACK = 4f

    /** The "card above its title" price of a tiling that breaks the rule: more than any other cost, so a tiling that keeps it always wins. */
    private const val TITLE_ORDER_COST = 1000.0

    /** A card laid out by best fit and what it scored. */
    internal var scoreTrace: StringBuilder? = null

    private class Found(val spec: FlexSpec, val plan: FlexPlan, val score: Double)

    /**
     * One search of best fit, for the card as [spec] has it (its module size, best fit's growth included): measures
     * the blocks for the optimiser, finds tilings, lays them out for real and scores them. [reading] is the order the
     * blocks read in now: tilings that read in another order pay [ORDER_SWAP] per swapped pair.
     */
    private class Search(
        val spec: FlexSpec,
        val content: FlexContent,
        val assets: FlexAssets,
        val reading: List<Int>,
        val fixedOrder: Boolean = false,
        val effort: Int = TileAligner.FULL_EFFORT,
        /** The arrangement the card should stay close to: tilings that differ from it pay [AFFINITY] (see [score]). Null: none. */
        val reference: TileNode? = spec.layout
    ) {
        val st = spec.style
        val c = Ctx(scratchCanvas(), st, assets).also { it.dry = true }
        val pad = st.padding.toFloat()
        val footer = footerOf(st) + zoneTopOf(st)
        val availW = st.aspect.width - 2 * pad
        val gap = st.spacing.toFloat()
        val free = st.aspect == FlexAspect.FREE
        val availH = st.aspect.height - 2f * st.paddingV - footer
        val m = Metrics(c, content, availW, spec.blocks)

        /** The tiling rules of this card's shape (see [rulesOf]). */
        private val rules = rulesOf(st)

        /** The blocks that can be on the card. */
        private val roles = rolesOf(spec.blocks.filter { it.enabled && shows(content, it) }.filter { m.heightOf(it, availW) > 0f }).also { m.hosts = it.overlays }
        val drawable = roles.tiles
        val byId = drawable.associateBy { it.id }
        val items: Map<Int, AlignItem> by lazy { HashMap<Int, AlignItem>().also { map -> for (b in drawable) map[b.id] = autoItem(c, m, b, availW, drawable.count { it.type == FlexBlockType.PHOTO }) } }
        private val stackSpace = AlignSpace(availW, 1f, gap)
        /** The photo cards of a fixed shape narrower than [TALL_PHOTO] (see [besideTall]). */
        val tallPhotoIds: Set<Int> = drawable.filter { b ->
            b.type == FlexBlockType.PHOTO && b.variant != 1 && items[b.id]?.drawable?.let { d -> d.hasContent && d.ratioMax <= 1f && d.ratioMin >= d.ratioMax - 0.001f && d.ratio < TALL_PHOTO } == true
        }.map { it.id }.toSet()
        val isTitle: (FlexBlock) -> Boolean = { it.type.blockClass == FlexBlockClass.TITLE }

        /**
         * How many modules of [p] are below their least: content drawn smaller than [LIMIT_SCALE] of the person's size,
         * a picture smaller than its least visible area. A card within its budget never needs one (its budget's tiling
         * has none), so a fit that comes to one is not taken ([guarded]).
         */
        fun belowLeast(p: FlexPlan): Int = p.boxes.count { box ->
            val b = byId[box.id] ?: return@count false
            m.short(b, box)
        }

        /** The blocks of [list] (in that order) the card can hold, by its content budget. */
        fun admitted(list: List<FlexBlock>): List<FlexBlock> = admitAny(m, st, list, spec.layout)

        /** The cards in the order of the card's list, and its titles: a card after a title never goes above it (see [cardAboveItsTitle]). */
        private val ruleOrder = spec.blocks.map { it.id }.toMutableList()

        /**
         * The titles of the rule: the card's own titles, and the photo tile a title is laid on ([FlexBlock.overlay]) stands for it (the title has no
         * tile of its own), taking the title's place in the card order.
         */
        val titleIds: Set<Int> = drawable.filter { it.type.blockClass == FlexBlockClass.TITLE }.map { it.id }.toMutableSet().also { out ->
            for ((host, list) in roles.overlays) {
                val title = list.firstOrNull { it.type.blockClass == FlexBlockClass.TITLE } ?: continue
                val at = ruleOrder.indexOf(title.id)
                if (at < 0 || host !in ruleOrder) continue
                ruleOrder.removeAt(ruleOrder.indexOf(host))
                ruleOrder.add(ruleOrder.indexOf(title.id).coerceAtLeast(0), host)
                out += host
            }
        }
        /** Drawables (photo, graph, calendar) may sit above the title; the title keeps the top for every other card (see [cardAboveItsTitle]). Photos a title is laid on stand for the title and are not here. */
        val rising: Set<Int> = drawable.filter { it.type.blockClass == FlexBlockClass.DRAWABLE && it.id !in titleIds }.map { it.id }.toSet()

        val cardOrder: List<Int> = ruleOrder

        /** The blocks in reading order, as the card has them: a title goes where the card puts it, not first. */
        val ordered: List<FlexBlock> = flexKeptTogether(reading.mapNotNull { byId[it] })
        private val stacked = TileAligner.stackedHeight(ordered.map { items.getValue(it.id) }, stackSpace, rules).coerceAtLeast(1f)

        /** What a laid out card costs: the same prices the search uses, on the real tiles. */
        fun score(p: FlexPlan): Double {
            val space = AlignSpace(p.contentWidth, p.contentHeight, gap)
            var total = 0.0
            val boxes = p.boxes.associateBy { it.id }
            val banner = TileTree.banner(p.tree)
            val tr = scoreTrace
            for (box in p.boxes) {
                val item = items[box.id] ?: continue
                val fit = TileFit(box.width, box.contentHeight, box.scale, false, box.columns, box.inset)
                val tc = rules.tileCost(item, space, box.cellWidth, box.cellHeight, fit, box.cellTop <= p.contentTop + 1f, box.id == banner)
                total += tc
                tr?.append(formatLocal(" t${box.id}=%.2f", tc))
            }
            val tilesTotal = total
            // The structure: splits, how far they are from the middle, how unequal the modules of a row are, and rows whose columns do not line up.
            // Where a part visibly ends: its last tile's bottom (a stretched panel ends at its cell's bottom).
            fun bottom(node: TileNode): Float = when (node) {
                is TileLeaf -> boxes[node.id]?.let { it.top + it.height } ?: 0f
                is TileGroup -> if (node.vertical) bottom(node.children.last()) else node.children.maxOf { bottom(it) }
            }
            fun walk(node: TileNode, path: List<Int>): Float {
                if (node is TileLeaf) return boxes[node.id]?.contentHeight ?: 0f
                val g = node as TileGroup
                val used = FloatArray(g.children.size) { walk(g.children[it], path + it) }
                val sizes = p.groupSizes[path]?.toFloatArray() ?: FloatArray(used.size) { 1f }
                // A row with a tall photo in it is as tall as the photo: the cards beside it are not expected to end where it does, so their
                // heights are not held against the row (the photo's own wasted room is priced in its tile).
                val tallRow = !g.vertical && TileTree.leaves(g).any { id -> tallPhotoIds.contains(id) }
                total += rules.groupCost(g.vertical, sizes, if (tallRow) FloatArray(used.size) { used.max() } else used)
                // Photos sharing a row or a column are as big as each other.
                val photoAreas = TileTree.leaves(g).filter { id -> byId[id]?.type == FlexBlockType.PHOTO }.mapNotNull { id -> boxes[id]?.let { it.width * it.height } }
                if (photoAreas.size >= 2) total += FlexTileRules.PHOTO_EQUAL * (photoAreas.max() - photoAreas.min()) / photoAreas.max()
                if (!g.vertical && !tallRow) {
                    val ends = g.children.map { bottom(it) }
                    val ids = TileTree.leaves(g)
                    val rowTop = ids.minOf { boxes[it]?.cellTop ?: Float.MAX_VALUE }
                    val rowH = (ends.max() - rowTop).coerceAtLeast(1f)
                    total += FlexTileRules.EDGES * (ends.max() - ends.min()) / rowH
                }
                if (g.vertical) {
                    // The gutters of the rows under each other line up (one grid): a gutter that nearly lines up with the next row's costs by how far
                    // it misses, and every gutter line the widest row does not need costs too.
                    val cuts = ArrayList<List<Float>>()
                    g.children.forEachIndexed { i, kid ->
                        if (kid is TileGroup && !kid.vertical) {
                            val row = p.groupSizes[path + i]?.toList()
                            if (row != null && row.sum() > 0f) cuts += TileSlots.cuts(row, gap)
                        }
                    }
                    total += rules.gutterCost * TileSlots.waterfall(cuts, rules.gutterReach) + FlexTileRules.LINES * TileSlots.extraLines(cuts, GUTTER_SAME)
                }
                return if (g.vertical) used.sum() + gap * (used.size - 1) else (used.maxOrNull() ?: 0f)
            }
            p.tree?.let { walk(it, emptyList()) }
            tr?.append(formatLocal(" struct=%.2f", total - tilesTotal))
            val afterStruct = total
            // Room no cell was given (under a stack whose parts could not use it) is as wasted as room inside a cell.
            if (!free) {
                val bottom = p.boxes.maxOfOrNull { it.cellTop + it.cellHeight } ?: p.contentTop
                total += FlexTileRules.LEFT_OVER * (p.contentTop + p.contentHeight - bottom).coerceAtLeast(0f) / p.contentHeight.coerceAtLeast(1f)
            }
            // Room no card covers, wherever it is (a small card in a big slot, a hole beside a column): the share of the content area left bare.
            if (!free) total += FlexTileRules.EMPTY * (1.0 - p.boxes.sumOf { it.width.toDouble() * it.height } / (p.contentWidth.toDouble() * p.contentHeight).coerceAtLeast(1.0))
            tr?.append(formatLocal(" left=%.2f", total - afterStruct))
            if (p.clipped) total += FlexTileRules.CUT
            total += FlexTileRules.HIDDEN * p.hidden.size
            total += BELOW_LEAST * belowLeast(p)
            // A photo that leads the card takes the width (unless its own shape or a circle says otherwise): a narrow one costs.
            TileTree.leaves(p.tree).firstOrNull()?.let { id ->
                val lead = byId[id]
                val box = boxes[id]
                if (lead != null && box != null && lead.type == FlexBlockType.PHOTO && lead.variant != 1 && lead.photoRatio == 0f && !free && st.aspect != FlexAspect.WIDE) {
                    total += LEAD_NARROW * ((LEAD_WIDTH - box.width / p.contentWidth).coerceAtLeast(0f) / LEAD_WIDTH)
                }
            }
            total += ORDER_SWAP * inversions(TileTree.leaves(p.tree), reading)
            // The card stays as close to its reference as it fits: the reference as it would be for these cards (cards it lacks dropped, new ones put
            // by the ones they are alike to) is the arrangement that costs nothing.
            if (reference != null && p.tree != null) {
                val shown = TileTree.leaves(p.tree).mapNotNull { byId[it] }
                total += AFFINITY * TileTree.distance(TileTree.effective(reference, shown.map { it.id }, st.aspect == FlexAspect.WIDE, kinOf(shown)), p.tree)
            }
            if (cardAboveItsTitle(p, cardOrder, titleIds, rising)) total += TITLE_ORDER_COST
            if (free) total += 1.4 * (p.contentHeight / stacked)
            else total -= ZOOM_GAIN * ln(p.zoom.coerceIn(0.4f, FlexTileRules.zoom.max).toDouble())
            return total
        }

        /**
         * The orders worth trying for [live]: the reading order, and others that put blocks that pair well next to each
         * other. A title keeps the place the reading order gives it; the other blocks move around it. Up to four others:
         * every order; up to six: neighbours swapped, and each class kept together; more: the reading order only (each
         * order is a whole search).
         */
        fun ordersFor(live: List<FlexBlock>): List<List<FlexBlock>> = orders(live)

        private fun orders(live: List<FlexBlock>): List<List<FlexBlock>> {
            val rest = live.filterNot(isTitle)
            val titleAt = live.indices.filter { isTitle(live[it]) }
            val out = LinkedHashSet<List<FlexBlock>>()
            out += live
            // An order that puts a card of later in the card list above a title is not tried (the reading order always is).
            fun keepsTitles(order: List<FlexBlock>): Boolean = titleAt.isEmpty() || order.withIndex().none { (pos, b) ->
                pos > 0 && isTitle(b) && order.take(pos).any { cardOrder.indexOf(it.id) > cardOrder.indexOf(b.id) }
            }
            if (fixedOrder || rest.size > 6) return out.toList()
            fun add(r: List<FlexBlock>) {
                val placed = ArrayList<FlexBlock>(live.size)
                var next = 0
                for (i in live.indices) placed += if (i in titleAt) live[i] else r[next++]
                out += placed
            }
            // Same classes side by side, each class where it first appears.
            val firstAt = HashMap<FlexBlockClass, Int>()
            rest.forEachIndexed { i, b -> firstAt.getOrPut(b.type.blockClass) { i } }
            add(rest.sortedBy { firstAt.getValue(it.type.blockClass) })
            when {
                rest.size <= 4 -> permutations(rest).forEach { add(it) }
                else -> {
                    for (i in 0 until rest.size - 1) {
                        if (rest[i].type.blockClass == rest[i + 1].type.blockClass) continue
                        val r = rest.toMutableList()
                        r[i] = rest[i + 1]
                        r[i + 1] = rest[i]
                        add(r)
                    }
                }
            }
            // The optimiser can only keep a locked group together in an order that has its cards next to each other.
            return out.map { flexKeptTogether(it) }.distinct().filterIndexed { i, o -> i == 0 || keepsTitles(o) }
        }

        private fun <T> permutations(list: List<T>): List<List<T>> {
            if (list.size <= 1) return listOf(list)
            val out = ArrayList<List<T>>()
            for (i in list.indices) {
                val rest = list.toMutableList()
                val first = rest.removeAt(i)
                for (p in permutations(rest)) out += listOf(first) + p
            }
            return out
        }

        /**
         * Tilings worth laying out for [live]: the optimiser runs on every order from [orders] (and, for Free size, at a
         * few card heights), all side by side; the best few by its own price and the reading order's own pay come back,
         * each also with its rows' columns lined up and with every row cut in the middle.
         */
        private fun trees(live: List<FlexBlock>, explore: Boolean): List<TileNode> {
            val heights = if (free) {
                val base = TileAligner.stackedHeight(live.map { items.getValue(it.id) }, stackSpace, rules)
                val least = max(300f, MIN_FREE_HEIGHT - 2 * st.paddingV - footer)
                listOf(1f, 0.82f, 0.68f, 0.56f).map { max(least, it * base) }.distinct()
            } else {
                listOf(st.aspect.height - 2f * st.paddingV - footer)
            }
            val ids = live.map { it.id }
            val jobs = ArrayList<Pair<List<FlexBlock>, Float>>()
            for (order in if (explore) orders(live) else listOf(live)) for (h in heights) jobs += order to h
            class Hit(val tree: TileNode, val price: Double, val reading: Boolean)
            fun solveJob(job: Pair<List<FlexBlock>, Float>): List<Hit> {
                val (order, h) = job
                val list = order.map { items.getValue(it.id) }
                val swaps = inversions(order.map { it.id }, ids)
                val tall = if (free) 1.4 * h / stacked else 0.0
                return TileAligner(list, AlignSpace(availW, h, gap), rules, effort).solve()
                    .map { Hit(it.tree, it.cost + ORDER_SWAP * swaps + tall, swaps == 0) }
            }
            // The items are made here, so the workers only read them.
            for (job in jobs) for (b in job.first) items.getValue(b.id)
            val pool = fitPool
            val found: List<Hit> = if (pool == null || jobs.size < 2) {
                jobs.flatMap { solveJob(it) }
            } else {
                pool.runAll(jobs.map { job -> { solveJob(job) } }).flatten()
            }
            val keep = (found.filter { it.reading } + found.sortedBy { it.price }.take(TOP_ORDERS)).distinctBy { it.tree }
            val out = ArrayList<TileNode>()
            for (hit in keep) {
                TileTree.relaxed(hit.tree)?.let { tree -> if (tree !in out) out += tree }
            }
            return out
        }

        /**
         * The tilings on the card's column grid (see [FlexGrid]): the cards in order cut into bands, each a card across the width or a row of
         * columns, every row cut at the grid's halves. None for a card of one column (Story) and Free size.
         */
        private fun gridTrees(live: List<FlexBlock>): List<TileNode> {
            val columns = gridColumns(st)
            if (free || columns < 2 || live.size < 2) return emptyList()
            val ids = live.map { it.id }
            val lead = live.first().type.blockClass == FlexBlockClass.TITLE
            val out = ArrayList(FlexGrid.candidates(ids, lead, columns, GRID_TREES))
            // A drawable may also open the card, over the title and the rest.
            if (lead) for (d in ids.filter { it in rising }.take(2)) {
                for (rest in FlexGrid.candidates(ids - d, true, columns, GRID_RISEN)) out += TileGroup(true, listOf(TileLeaf(d), rest), listOf(0f, 0f))
            }
            return out
        }

        /**
         * [tree] with its first card, when that is a title that is not already a banner, lifted to a row of its own over the rest: the way the
         * presets open (the title across the top, the others below it as the tiling had them). The search prices it next to the tiling it came from.
         */
        private fun bannered(tree: TileNode): TileNode? {
            val first = TileTree.leaves(tree).firstOrNull() ?: return null
            if (first !in titleIds || TileTree.banner(tree) == first) return null
            val rest = TileTree.prune(tree, TileTree.leaves(tree).toSet() - first) ?: return null
            return TileGroup(true, listOf(TileLeaf(first), rest), listOf(0f, 0f))
        }

        /**
         * Tilings that put a tall photo (9:16, 3:4, 4:5 and portrait originals; its shape is fixed and narrower than it is high) in a column beside a stack
         * of the other cards, so the sides of the card are not left empty and the photo does not hide data. The photo's width is chosen so that its height
         * at that width is about the height the stack needs at the rest of the width (photo and stack end together), snapped to the 4 px grid; the
         * neighbouring widths are tried too, with and without the title across the top. The search prices them next to every other tiling.
         */
        private fun besideTall(live: List<FlexBlock>): List<TileNode> {
            if (free || live.size < 2) return emptyList()
            val photo = live.firstOrNull { b ->
                b.type == FlexBlockType.PHOTO && b.variant != 1 && items[b.id]?.drawable?.let { d -> d.hasContent && d.ratioMax <= 1f && d.ratioMin >= d.ratioMax - 0.001f && d.ratio < TALL_PHOTO } == true
            } ?: return emptyList()
            val shape = items.getValue(photo.id).drawable!!
            val rest = live.filter { it.id != photo.id }
            val banner = rest.firstOrNull()?.takeIf { isTitle(it) }
            val roomW = availW - gap
            fun column(blocks: List<FlexBlock>): TileNode? = when (blocks.size) {
                0 -> null
                1 -> TileLeaf(blocks[0].id)
                else -> TileGroup(true, blocks.map { TileLeaf(it.id) }, blocks.map { 0f })
            }
            val out = ArrayList<TileNode>()
            for (withBanner in listOf(true, false)) {
                if (withBanner && banner == null) continue
                val all = if (withBanner) rest.filter { it.id != banner!!.id } else rest
                if (all.isEmpty()) continue
                val bannerH = if (withBanner) items.getValue(banner!!.id).let { it.height(availW) + it.inset } + gap else 0f
                // The cards beside the photo are the first [k] of the others; the rest run across the card under both (a long list does not have to squeeze into the column).
                for (k in all.size downTo 1) {
                    val body = all.take(k)
                    val below = all.drop(k)
                    val col = column(body) ?: continue
                    val belowH = below.sumOf { b -> items.getValue(b.id).height(availW).toDouble() }.toFloat() + gap * below.size
                    // The column's height at a width, from the cards' own shape curves (a picture or chart in it has no curve here: only the fill width is tried).
                    val curved = body.all { items.getValue(it.id).kind != TileKind.DRAWABLE }
                    fun colH(w: Float): Float = body.sumOf { b -> items.getValue(b.id).height(w).toDouble() }.toFloat() + gap * (body.size - 1)
                    val shares = LinkedHashSet<Float>()
                    // The photo fills the height the card has for it (what is left under the title and above the cards that run under it): its width follows
                    // from its shape. Past [TALL_MAX_SHARE] of the width it stops growing (the room left over stays above and below), and the column keeps
                    // the least width its cards need.
                    val fillH = (availH - bannerH - belowH).coerceAtLeast(FlexTileRules.minTile)
                    val colNeed = body.maxOf { items.getValue(it.id).need } * FlexTileRules.statMinScale
                    val most = min(TALL_MAX_SHARE * roomW, roomW - max(colNeed, FlexTileRules.minTile))
                    shares += min(fillH * shape.ratio, most) / roomW
                    if (curved && below.isEmpty()) {
                        var lo = 0.25f
                        var hi = 0.6f
                        repeat(14) {
                            val mid = (lo + hi) / 2f
                            if (mid * roomW / shape.ratio > colH((1f - mid) * roomW)) hi = mid else lo = mid
                        }
                        shares += lo
                    }
                    for (sh in shares) {
                        val pw = (((sh * roomW) / 4f).roundToInt() * 4f).coerceIn(FlexTileRules.minTile, roomW - FlexTileRules.minTile)
                        val share = pw / roomW
                        val row = TileGroup(false, listOf(TileLeaf(photo.id), col), listOf(share, 1f - share))
                        val parts = ArrayList<TileNode>()
                        if (withBanner) parts += TileLeaf(banner!!.id)
                        parts += row
                        for (b in below) parts += TileLeaf(b.id)
                        out += if (parts.size == 1) row else TileGroup(true, parts, parts.map { 0f })
                    }
                }
            }
            return out
        }

        /** Every card the last [run] laid out. */
        val tried = ArrayList<Found>()

        /** Other good cards of the last [run] than [best], best first: different tilings that show as much, scoring within [ALT_RANGE]. */
        fun alternatives(best: Found): List<FlexSpec> = tried
            .filter { it.plan.shownIds.size >= best.plan.shownIds.size && it.score <= best.score + ALT_RANGE }
            .sortedBy { it.score }
            .distinctBy { it.spec.layout }
            .filter { it.spec.layout != best.spec.layout }
            .take(ALT_COUNT)
            .map { it.spec }

        /** The best card this search finds; [drop]: when the best cannot show every block, leave off the least important and try again. */
        fun run(drop: Boolean): Found? {
            tried.clear()
            var live = admitted(ordered)
            var best: Found? = null
            var first = true
            while (live.isNotEmpty()) {
                var round: Found? = null
                // Other orders are tried with every block; once blocks have to be left off, only the reading order.
                // The reference as it is for these cards comes first: it is kept when it fits.
                val kept = reference?.let { TileTree.effective(it, live.map { b -> b.id }, st.aspect == FlexAspect.WIDE, kinOf(live)) }
                val mine = trees(live, explore = first)
                val grid = gridTrees(live)
                // The tall photo's column keeps the width that fills its height, so those trees are not relaxed to automatic shares.
                val all = ((listOfNotNull(kept) + mine + mine.mapNotNull { bannered(it) } + listOfNotNull(budgetTree(m, st, live)))
                    .mapNotNull { TileTree.relaxed(it) } + besideTall(live) + grid).distinct()
                // Hard rule: no card that follows a title goes above it (when no tiling keeps it, the others are tried: the price in [score] still ranks them).
                val candidates = all.filterNot { cardAboveItsTitle(it, cardOrder, titleIds, rising) }.ifEmpty { all }
                for (tree in candidates) {
                    val candidate = withLayout(spec, drawable, live, tree)
                    val p = plan(candidate, content, assets)
                    val f = Found(candidate, p, score(p))
                    tried += f
                    if (round == null || f.score < round.score) round = f
                }
                // When a grid tiling wins, its rows are tried cut at the grid's other places (2:1, 1:2, thirds, on Wide quarters too).
                val lead = round?.spec?.layout
                if (lead != null && grid.isNotEmpty() && lead in grid) {
                    for (tree in FlexGrid.variants(lead, st.aspect == FlexAspect.WIDE, GRID_VARIANTS)) {
                        val candidate = withLayout(spec, drawable, live, tree)
                        val p = plan(candidate, content, assets)
                        val f = Found(candidate, p, score(p))
                        tried += f
                        if (f.score < (round?.score ?: Double.MAX_VALUE)) round = f
                    }
                }
                first = false
                val found = round ?: break
                if (best == null || found.score < best.score) best = found
                if (!drop || free || live.size == 1 || (found.plan.hidden.isEmpty() && found.score < TITLE_ORDER_COST / 2)) break
                // The least important block goes: the last of the lowest priority (text, then statistics, then drawables), never the title.
                val gone = live.indices.filter { !isTitle(live[it]) }
                    .minWithOrNull(compareBy<Int> { FlexTileRules.priority(live[it].type.blockClass.kind) }.thenByDescending { it })
                    ?: live.lastIndex
                live = live.filterIndexed { i, _ -> i != gone }
            }
            return best
        }
    }

    private const val TOP_ORDERS = 4

    /** A photo of a fixed shape narrower than this (width / height) is a tall one: it is tried in a column beside the other cards (see [Search.besideTall]). */
    private const val TALL_PHOTO = 0.95f

    /** A tall photo beside the other cards takes at most this share of the width (a taller crop would leave the stack too narrow). */
    private const val TALL_MAX_SHARE = 0.6f

    /** What a tiling that is wholly different from the card's reference arrangement costs (see [Search.score]); one that moves a card costs a part of it. */
    private const val AFFINITY = 8.0

    /** A leading photo narrower than this share of the content width is charged up to [LEAD_NARROW] (see [Search.score]). */
    private const val LEAD_WIDTH = 0.6f
    private const val LEAD_NARROW = 6.0

    private const val ALT_COUNT = 6
    private const val ALT_RANGE = 2.5

    internal fun scoreOf(spec: FlexSpec, content: FlexContent, assets: FlexAssets): Double {
        val p = plan(spec, content, assets)
        val reading = TileTree.leaves(p.tree).let { t -> t + spec.blocks.map { it.id }.filter { it !in t } }
        return Search(spec, content, assets, reading).score(p)
    }

    /** Best fit never changes the card's Module size: sizes follow roles (see [FlexRole]), and the poster steps down by itself when its content does not fit. */
    fun autoAlign(spec: FlexSpec, content: FlexContent, assets: FlexAssets, reference: TileNode? = spec.layout): FlexAutoResult {
        if (spec.style.layoutMode == FlexLayoutMode.FREE) return FlexAutoResult(spec, false, "Free mode is placed by hand")
        val before = plan(spec, content, assets)
        val probe = Search(spec, content, assets, emptyList())
        if (probe.drawable.isEmpty()) return FlexAutoResult(spec, false, "Nothing to align")
        val seen = TileTree.leaves(before.tree).filter { it in probe.byId }
        val reading = seen + probe.drawable.map { it.id }.filter { it !in seen }
        val search = Search(spec, content, assets, reading, reference = reference)
        var chosen = search.run(drop = true) ?: return FlexAutoResult(spec, false, "Too many blocks to align")
        val others = search.alternatives(chosen)
        guarded(spec, chosen.spec, content, assets).let { kept ->
            if (kept != chosen.spec) {
                val p = plan(kept, content, assets)
                chosen = Found(kept, p, search.score(p))
            }
        }
        if (chosen.spec == spec) return FlexAutoResult(spec, false, "Already the best fit", others)
        if (before.hidden.isEmpty() && !holdsAsMuch(spec, chosen.spec, content, assets)) return FlexAutoResult(spec, false, "Already the best fit", others)
        val now = search.score(before)
        if (now - chosen.score < 0.005 && before.hidden.size <= chosen.plan.hidden.size) return FlexAutoResult(spec, false, "Already the best fit", others)
        val message = when {
            chosen.plan.hidden.size > before.hidden.size -> "Aligned; ${chosen.plan.hidden.size} block(s) don't fit this size"
            chosen.plan.minScale < LIMIT_SCALE + 0.05f -> "Aligned; it's a tight fit"
            else -> "Aligned"
        }
        return FlexAutoResult(chosen.spec, true, message, others)
    }

    // -----------------------------------------------------------------------------------------
    // Drawables: one shape model for photos, charts and whatever picture comes next
    // -----------------------------------------------------------------------------------------

    /** A chart is not held to the half-card limit, but never taller than this (a stretched chart reads badly). */
    private const val CHART_MAX_H = 720f

    /**
     * Nor taller than this share of the card's height: a chart is the biggest thing a card can hold, and left alone it would take every
     * bit of spare room and squeeze the text next to it. The room it does not take stays empty (spare room is not filled).
     */
    private const val CHART_MAX_SHARE = 0.45f

    /** The shape a chart has when nothing limits it: about what it used to be drawn at across a card. */
    private const val CHART_RATIO = 1.85f

    /** The least room a chart's plot needs between its labels. */
    private const val CHART_PLOT_W = 160f
    private const val CHART_PLOT_H = 120f
    private const val CHART_AXIS_W = 84f
    private const val CHART_DATES_H = 40f
    private const val GRAPH_SWATCH = 32f

    private fun photoBitmap(c: Ctx, b: FlexBlock, ct: FlexContent): ImageBitmap? = when (b.type) {
        FlexBlockType.MODEL -> ct.modelUri?.let { c.assets.images[it] }
        FlexBlockType.PHOTO -> if (b.isEmptyPhoto()) null else (b.keys?.firstOrNull() ?: ct.photoUri)?.let { c.assets.images[it] }
        else -> (b.keys?.firstOrNull() ?: ct.photoUri)?.let { c.assets.images[it] }
    }

    /** The shapes (width / height) a picture or a crop may have on any card: from 1:5 to 6:1. */
    private val PHOTO_SHAPES = 0.2f..6f

    /** The shape an empty photo card (no picture yet) takes: a 4:3 placeholder unless the card has a fixed shape. */
    private const val EMPTY_PHOTO_RATIO = 4f / 3f

    /**
     * How a drawable block takes its cell. Adding a kind of drawable (a 3D snapshot, say) is a branch here and one
     * in [drawDrawable]. [free]: a cropping drawable (a photo) may take any crop within its range, else it keeps
     * the crop it has. Sizes are in the block's tile, so a block drawn bigger ([FlexBlock.size]) needs more room.
     */
    private fun drawableShape(c: Ctx, b: FlexBlock, ct: FlexContent, points: Int = FLEX_POINTS_MIN): DrawableShape = if (b.isHousing) houseShape(c, b, ct) else when (b.type.also { c.tile = it }) {
        FlexBlockType.PHOTO -> {
            val bmp = photoBitmap(c, b, ct)
            val lim = c.limits
            // A free crop takes the shape of the part of the photo the person framed; it is never "fill", so the tile
            // keeps that shape (within the card's limit) like a fixed ratio.
            val shown = bmp?.let { shownSize(b, it) }
            val cropShape = if (b.photoRatio == FLEX_PHOTO_FREE && shown != null) freeCropOf(b).let {
                FlexCrop.ratio(it.l, it.t, it.r, it.b, shown.first, shown.second)
            } else null
            val circle = b.variant == 1
            val fill = b.photoRatio == 0f && !circle
            // "Fill its tile" may take the whole card and any crop in the wide range; a fixed or free shape keeps the half-card limit.
            val box = lim
            val empty = b.isEmptyPhoto()
            val own = (cropShape ?: if (b.photoRatio > 0f) b.photoRatio else shown?.let { it.first / it.second } ?: if (empty) EMPTY_PHOTO_RATIO else 1f)
                .coerceIn(box.range.start, box.range.endInclusive)
            // A picture is cropped by at most [FlexTileRules.PICTURE_CROP] to fill its tile: past that it keeps its shape and the rest is space (see exact).
            val cropped = if (fill && !empty && shown != null) FlexTileRules.croppedRange(own) else null
            val lo = if (circle) 1f else if (cropped != null) max(cropped.start, box.range.start) else if (fill) box.range.start else own
            val hi = if (circle) 1f else if (cropped != null) min(cropped.endInclusive, box.range.endInclusive) else if (fill) box.range.endInclusive else own
            // A photo is at least [FlexTileRules.PHOTO_SIDE] of the short side across: a smaller slot is not a valid tile for it (it is cut, which the search prices very high).
            val floor = if (cropped != null && !circle) FlexTileRules.PHOTO_SIDES[c.floors] * FLEX_CARD_SHORT else 0f
            // An empty card keeps its tile (it is a placeholder the person fills in), unlike a picture still loading.
            DrawableShape(bmp != null || empty, if (circle) 1f else own, lo, hi, floor, floor, box.maxWidth, box.maxHeight, greedy = true, crops = fill && !empty, ownMaxW = lim.maxWidth, ownMaxH = lim.maxHeight, exact = cropped != null)
        }
        FlexBlockType.MODEL -> {
            val bmp = photoBitmap(c, b, ct)
            val lim = c.limits
            val own = (if (b.photoRatio > 0f) b.photoRatio else bmp?.let { it.width.toFloat() / it.height } ?: 0.75f)
                .coerceIn(lim.range.start, lim.range.endInclusive)
            val panel = b.variant == 1
            val fill = b.photoRatio == 0f || panel
            val lo = if (fill) lim.range.start else own
            val hi = if (fill) lim.range.endInclusive else own
            DrawableShape(bmp != null, own, lo, hi, 0f, 0f, lim.maxWidth, lim.maxHeight, greedy = true, crops = fill && !panel)
        }
        FlexBlockType.CALENDAR -> {
            // The menu calendar's grid: square day cells, weeks across and weekdays down, so its shape follows its view (a
            // month, a quadrant or a year) and its numbers keep their size: it has a least size at which they still read.
            val sz = FlexCalendarShape.of(calendarView(ct, b).zoom, c.panelPad(), calendarHead(c, b, ct), b.flag, scaleOf(c, b))
            // A day cell is at least [FlexTileRules.CALENDAR_CELL] body text heights: the least size grows by what that asks over the cell's own least.
            val grow = max(1f, FlexTileRules.CALENDAR_CELL * roleSize(FlexRole.BODY) * c.st.text.body / FlexCalendarShape.leastCell(calendarView(ct, b).zoom))
            val calW = sz.minW * grow
            val calH = sz.minH * grow
            DrawableShape(ct.calendars.isNotEmpty(), sz.ratio, sz.ratioMin, sz.ratioMax, calW, calH, NO_CAP, max(max(CHART_MAX_H * 1.2f, sz.naturalH * 1.3f), calH), greedy = false, crops = false)
        }
        FlexBlockType.GRAPH -> {
            // A graph stretches to its cell (within a sensible range of shapes) instead of being fitted by text scaling;
            // its labels keep their size, so it has a least size at which they still read. One that is not set up yet (or
            // has nothing in its range) is still a tile: it draws a muted note in the same room.
            val g = graphData(b, ct, pointCount = points)
            val k = scaleOf(c, b)
            val pad = c.panelPad()
            val head = graphHeadH(c, g.series.size)
            val labelW = graphHeadW(c, g)
            val axisW = if (b.flag) CHART_AXIS_W * (if (g.series.size > 1) 2 else 1) else 0f
            val datesH = if (b.flag) CHART_DATES_H else 0f
            // A graph is at least [FlexTileRules.GRAPH_MIN_HEIGHT] of the short side tall and between [FlexTileRules.GRAPH_RATIO_MIN] and [FlexTileRules.GRAPH_RATIO_MAX] wide for its height.
            val minH = max((head + CHART_PLOT_H + datesH + 2 * pad) * k, FlexTileRules.GRAPH_MIN_HEIGHTS[c.floors] * FLEX_CARD_SHORT)
            val minW = max((max(axisW + CHART_PLOT_W, labelW) + 2 * pad) * k, FlexTileRules.GRAPH_RATIO_MIN * minH)
            // A card of free size has no height to take a share of.
            val tallest = if (c.st.aspect.height > 0) min(CHART_MAX_H, c.st.aspect.height * CHART_MAX_SHARE) else CHART_MAX_H
            DrawableShape(true, CHART_RATIO.coerceIn(FlexTileRules.GRAPH_RATIO_MIN, FlexTileRules.GRAPH_RATIO_MAX), FlexTileRules.GRAPH_RATIO_MIN, FlexTileRules.GRAPH_RATIO_MAX, minW, minH, NO_CAP, max(tallest, minH), greedy = false, crops = false)
        }
        // Not a drawable: nothing to draw as one.
        else -> DrawableShape(false, 1f, 1f, 1f, 0f, 0f, NO_CAP, NO_CAP, greedy = false, crops = false)
    }

    /** The crop of a photo block in free crop mode, made valid (the block may come from older or hand-made data). */
    private fun freeCropOf(b: FlexBlock): FlexCropBox = FlexCrop.normalise(b.cropL, b.cropT, b.cropR, b.cropB)

    /** A drawable in its tile, [w] by [h] in the block's own units (its [FlexBlock.size] is applied around this). */
    private fun drawDrawable(c: Ctx, b: FlexBlock, ct: FlexContent, w: Float, h: Float) {
        c.tile = b.type
        if (b.isHousing) {
            drawHouseDrawable(c, b, ct, w, h)
            return
        }
        when (b.type) {
            FlexBlockType.PHOTO -> drawPhoto(c, b, ct, w, h)
            FlexBlockType.GRAPH -> graph(c, b, ct, w, h)
            FlexBlockType.CALENDAR -> calendar(c, b, ct, w, h)
            FlexBlockType.MODEL -> drawModel(c, b, ct, w, h)
            else -> Unit
        }
    }

    /** How far past the card the cut-out rectangle of the rounded corners reaches (it is clipped to the card anyway). */
    private const val OUTSIDE_MARGIN = 16f

    fun draw(
        canvas: Canvas,
        targetWidthPx: Float,
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        plan: FlexPlan = plan(spec, content, assets),
        poses: FlexPoses? = null
    ) {
        // A plan held at an earlier Module size (see [plan]) is drawn at that size.
        val st = if (plan.moduleScale > 0f && plan.moduleScale != spec.style.moduleScale) spec.style.copy(moduleScale = plan.moduleScale) else spec.style
        val w = plan.width
        val h = plan.height
        val outer = canvas.saveForRestore()
        val scale = targetWidthPx / w
        canvas.scale(scale, scale)
        canvas.clipRect(0f, 0f, w, h)

        // Rounded card corners are cut out of a layer so the edge is smooth and the corners are transparent.
        val rounded = st.cardRadius > 0
        val layer = if (rounded) canvas.saveCount() else -1
        if (rounded) canvas.saveLayer(Rect(0f, 0f, w, h), flexBarePaint())

        val ctx = Ctx(canvas, st, assets).also { it.fieldW = w; it.fieldH = h; it.cardW = w; it.cardH = h; it.whole = content; it.housing = houseRoles(spec.blocks, content); it.kids = kidsOf(spec.blocks); it.tokens = flexTitleTokens(spec.blocks, content.anchor()) }
        ctx.kit.heroFloor = heroFloorOf(spec)
        ctx.kit.heroCap = heroCapOf(spec)
        ctx.kit.titleCap = plan.titleCap
        ctx.trims = plan.trims
        val runtime = ctx.runtime
        if (runtime != null) {
            ctx.kit.backdrop.reset(st, assets.background, w, h)
            ctx.backdrop = ctx.kit.backdrop
        }
        drawBackground(ctx, w, h)
        plan.backdrop?.let { drawBackdrop(ctx, spec, content, plan, w, h) }
        if (runtime != null && runtime.below.isNotEmpty()) drawElements(ctx, runtime, runtime.below, spec, content, plan, poses)
        if (runtime?.decor != null) FlexDecorBridge.draw(canvas, runtime.decor, false, spec, plan, poses, FlexDecorBridge.env(ctx.theme(), FlexFonts.face(runtime.font ?: st.font, false)))
        drawContent(ctx, spec, content, plan, poses, w, h)
        drawBorder(ctx, w, h, plan)
        if (runtime != null && runtime.above.isNotEmpty()) drawElements(ctx, runtime, runtime.above, spec, content, plan, poses)
        if (runtime?.decor != null) FlexDecorBridge.draw(canvas, runtime.decor, true, spec, plan, poses, FlexDecorBridge.env(ctx.theme(), FlexFonts.face(runtime.font ?: st.font, false)))

        if (rounded) {
            val r = st.cardRadius.toFloat()
            val kit = ctx.kit
            val outside = kit.outside
            outside.rewind()
            // Everything outside the rounded rectangle: a rectangle bigger than the card with the rounded one cut out of it (even-odd).
            outside.addRect(Rect(-OUTSIDE_MARGIN, -OUTSIDE_MARGIN, w + OUTSIDE_MARGIN, h + OUTSIDE_MARGIN))
            outside.addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(r, r)))
            outside.fillType = PathFillType.EvenOdd
            canvas.drawPath(outside, kit.clear)
            canvas.restoreToCount(layer)
        }
        canvas.restoreToCount(outer)
    }

    // -----------------------------------------------------------------------------------------
    // Poster style elements (PNGs, texts, shapes)
    // -----------------------------------------------------------------------------------------

    /**
     * The boxes of the poster's style's elements on the card, in card pixels, in drawing order (so the last one
     * that contains a point is the one on top): for the editor to select and move them. An element attached to a card
     * type has one box per shown card of that type (a card the person is dragging is left out). [posterStyle] shows an unsaved
     * poster style (see [FlexPosterStyles.preview]); then [planned] must be the plan of `FlexPosterStyles.preview(spec, posterStyle)`, not of
     * [spec] (the poster style's insets change the plan); without it the plan is made here. Empty for Plain.
     */
    fun elementBoxes(
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        posterStyle: FlexPosterStyle? = null,
        planned: FlexPlan? = null
    ): List<FlexElementBox> {
        val shown = FlexPosterStyles.preview(spec, posterStyle)
        val runtime = FlexPosterStyleRuntime.of(shown.style.posterStyleId) ?: return emptyList()
        if (!runtime.hasElements) return emptyList()
        val p = planned ?: plan(shown, content, assets)
        val out = ArrayList<FlexElementBox>()
        fun add(list: Array<FlexElement>) {
            for (e in list) {
                when (val a = e.anchor) {
                    FlexAnchor.Poster -> {
                        val r = flexElementRect(e, 0f, 0f, p.width, p.height)
                        out += FlexElementBox(e.id, null, r, e.rotation, e.flipH)
                    }
                    is FlexAnchor.Tile -> for (box in p.boxes) {
                        val b = shown.blocks.firstOrNull { it.id == box.id } ?: continue
                        if (b.type != a.type) continue
                        val r = flexElementRect(e, box.left, box.top, box.width, box.height)
                        out += FlexElementBox(e.id, box.id, r, e.rotation, e.flipH)
                    }
                }
            }
        }
        add(runtime.below)
        add(runtime.above)
        return out
    }

    private fun drawElements(c: Ctx, runtime: PosterStyleRuntime, list: Array<FlexElement>, spec: FlexSpec, content: FlexContent, plan: FlexPlan, poses: FlexPoses?) {
        c.tile = null
        for (e in list) {
            when (val a = e.anchor) {
                FlexAnchor.Poster -> drawElement(c, runtime, e, content, 0f, 0f, plan.width, plan.height)
                is FlexAnchor.Tile -> for (box in plan.boxes) {
                    val b = spec.blocks.firstOrNull { it.id == box.id } ?: continue
                    if (b.type != a.type || box.id == poses?.heldId) continue
                    val o = poses?.offsets?.get(box.id)
                    drawElement(c, runtime, e, content.forBlock(box.id), box.left + (o?.dx ?: 0f), box.top + (o?.dy ?: 0f), box.width, box.height)
                }
            }
        }
    }

    /** [argb] with its alpha multiplied by [k]. */
    private fun fadedBy(argb: Int, k: Float): Int =
        (argb and 0xFFFFFF) or ((((argb ushr 24) * k).roundToInt()).coerceIn(0, 255) shl 24)

    private fun withTokens(c: Ctx, text: String, ct: FlexContent): String {
        if (text.indexOf('{') < 0) return text
        return text.replace("{title}", ct.title).replace("{date}", ct.dateText).replace("{watermark}", c.st.watermarkText)
    }

    /** One element in its anchor box ([ax], [ay], [aw], [ah]); drawn at the top level of the card, so its numbers are card pixels. */
    private fun drawElement(c: Ctx, runtime: PosterStyleRuntime, e: FlexElement, ct: FlexContent, ax: Float, ay: Float, aw: Float, ah: Float) {
        val r = flexElementRect(e, ax, ay, aw, ah)
        val isLine = e is FlexElement.Shape && e.kind == FlexShapeKind.LINE
        if (r.width <= 0f || (r.height <= 0f && !isLine)) return
        val canvas = c.canvas
        val opacity = e.opacity.coerceIn(0f, 1f)
        if (opacity <= 0f) return
        val theme = c.theme()
        val bg = c.backdrop?.colorAt(r.center.x, r.center.y) ?: (c.st.bgA or (0xFF shl 24))
        val saved = canvas.saveForRestore()
        if (e.rotation != 0f) canvas.rotateAbout(e.rotation, r.center.x, r.center.y)
        if (e.flipH) canvas.scaleAbout(-1f, 1f, r.center.x, r.center.y)
        when (e) {
            is FlexElement.Image -> {
                val bmp = FlexPosterStyleFiles.bitmap(runtime.posterStyle.id, e.path)
                if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                    val k = min(r.width / bmp.width, r.height / bmp.height)
                    val dw = bmp.width * k
                    val dh = bmp.height * k
                    val dst = Rect(r.center.x - dw / 2f, r.center.y - dh / 2f, r.center.x + dw / 2f, r.center.y + dh / 2f)
                    val paint = c.kit.imagePaint
                    paint.alpha255 = (opacity * 255f).roundToInt().coerceIn(0, 255)
                    canvas.drawImageInRect(bmp, dst.left, dst.top, dst.right, dst.bottom, paint)
                }
            }
            is FlexElement.Text -> {
                val color = e.color.resolve(theme, bg)
                val p = c.inkRaw(e.font ?: runtime.font ?: c.st.font, e.sizePx, e.bold, color, opacity, e.letterSpacing)
                val x = when (e.align) {
                    FlexAlign.START -> r.left
                    FlexAlign.CENTER -> r.center.x
                    FlexAlign.END -> r.right
                }
                val align = when (e.align) {
                    FlexAlign.START -> FlexTextAlign.LEFT
                    FlexAlign.CENTER -> FlexTextAlign.CENTER
                    FlexAlign.END -> FlexTextAlign.RIGHT
                }
                canvas.drawFlexText(withTokens(c, e.text, ct), x, r.center.y - (p.ascent() + p.descent()) / 2f, c.aligned(p, align))
            }
            is FlexElement.Shape -> {
                val fillColor = e.fill?.resolve(theme, bg)
                val strokeColor = e.stroke?.resolve(theme, bg)
                val corner = min(e.corner, min(r.width, r.height) / 2f).coerceAtLeast(0f)
                // A circle is a circle whatever the box: its diameter is the shorter side, centred in the box.
                val side = min(r.width, r.height)
                val round = Rect(r.center.x - side / 2f, r.center.y - side / 2f, r.center.x + side / 2f, r.center.y + side / 2f)
                if (e.kind != FlexShapeKind.LINE && fillColor != null) {
                    c.fill.argb = fadedBy(fillColor, opacity)
                    when (e.kind) {
                        FlexShapeKind.RECT -> canvas.drawRect(r, c.fill)
                        FlexShapeKind.ROUND_RECT -> canvas.drawRoundRect(r, corner, corner, c.fill)
                        else -> canvas.drawOval(round, c.fill)
                    }
                }
                val lineColor = if (e.kind == FlexShapeKind.LINE) (strokeColor ?: fillColor) else strokeColor
                if (lineColor != null && e.strokeWidth > 0f) {
                    c.stroke.argb = fadedBy(lineColor, opacity)
                    c.stroke.strokeWidth = e.strokeWidth
                    when (e.kind) {
                        FlexShapeKind.RECT -> canvas.drawRect(r, c.stroke)
                        FlexShapeKind.ROUND_RECT -> canvas.drawRoundRect(r, corner, corner, c.stroke)
                        FlexShapeKind.CIRCLE -> canvas.drawOval(round, c.stroke)
                        FlexShapeKind.LINE -> canvas.drawLine(r.left, r.center.y, r.right, r.center.y, c.stroke)
                    }
                }
            }
        }
        canvas.restoreToCount(saved)
    }

    // -----------------------------------------------------------------------------------------
    // Drawing context
    // -----------------------------------------------------------------------------------------

    /** Wrapped lines, and how far left of its box they are drawn (when a word made them wider than the box). */
    private class Lines(val layout: FlexTextLayout, val shift: Float, val fm: FormattedText? = null) {
        val height: Int get() = layout.height

        /**
         * How bad the last line is as a runt: 1 for a line of one word, [RUNT_PENALTY] for two and three words, 0 for
         * longer lines, one-line texts and a last line that a line break of the text itself starts. A title with its
         * tags in the corners has lines of its own and is not judged.
         */
        val runt: Float by lazy { runtPenalty(layout, fm) }
    }

    /** What a last line of 1, 2 and 3 words costs (1 word is the whole price, shorter is worse). */
    private val RUNT_PENALTY = floatArrayOf(1f, 0.7f, 0.4f)

    /** What a runt costs in title steps: a title takes this much of its size (a share of the role size) per unit of penalty, so one word is worth two steps down. */
    private const val RUNT_STEP = 0.2f

    /** The most runt price a block adds up from its texts. */
    private const val RUNT_CAP = 2f

    private fun runtPenalty(l: FlexTextLayout, fm: FormattedText?): Float {
        if (fm != null && fm.tagLines > 0) return 0f
        val n = l.lineCount
        if (n < 2) return 0f
        val start = l.getLineStart(n - 1)
        val end = l.getLineEnd(n - 1)
        val text = l.text
        if (start > 0 && text[start - 1] == '\n') return 0f
        var words = 0
        var inWord = false
        for (i in start until end) {
            val ch = text[i]
            if (ch.isWhitespace()) inWord = false else if (!inWord) {
                inWord = true
                words++
            }
        }
        return if (words in 1..RUNT_PENALTY.size) RUNT_PENALTY[words - 1] else 0f
    }

    /** What a text paint is made of: the same key gives the same paint. */
    private data class InkKey(
        val size: Float,
        val bold: Boolean,
        val color: Int,
        val alpha: Float,
        val letter: Float,
        val face: FlexTypeface,
        val textScale: Float
    )

    /** A wrapped text: what decides it. The paint is one of the shared ones, compared by identity, and is never changed. */
    private data class LayoutKey(
        val text: String,
        val paint: FlexTextPaint,
        val width: Float,
        val centered: Boolean,
        val rightAligned: Boolean,
        /** How its lines break ([FlexBreak.BALANCED] for titles). */
        val strategy: Int,
        /** A formatted text (compared by identity): its runs carry their colours, so two of them never share a layout. */
        val tag: Any? = null
    )

    private class Laid(val lines: Lines, val widest: Float)

    /**
     * Drawing resources kept between draws and plans. One set per thread (the editor, thumbnails and the export draw
     * at the same time), so nothing in it needs a lock.
     */
    private class Kit {
        /** The size (in card pixels) a title is kept at least at because a hero number is on the poster; 0 without one. Set by [plan], [planFree] and [draw]. */
        var heroFloor = 0f

        /** The most a hero number is drawn at, in card pixels at the standard module size: its title's size when that is smaller than the hero role. */
        var heroCap = Float.MAX_VALUE

        /** The biggest step a header's title is drawn at (see [FlexPlan.titleCap]). Set by [plan] and [draw]. */
        var titleCap = 1f
        val inks = HashMap<InkKey, FlexTextPaint>()
        val layouts = HashMap<LayoutKey, Laid>()
        val scratch = FlexTextPaint()
        val outside = Path()
        val clear = flexPaint().apply { blendMode = BlendMode.Clear }
        val bg = flexPaint()
        val rule = flexPaint()
        val rulePath = Path()

        /** The paint of dashed separator lines (stroked, the dash set per draw) and the dash patterns made so far, by length. */
        val ruleStroke = flexStrokePaint()
        val dashes = HashMap<Int, PathEffect>()

        /** Formatted texts made by the poster's style (see [PosterStyleRuntime.styled]), so a text is the same object on every draw. */
        val styledTexts = HashMap<Any, CharSequence>()
        val backdrop = FlexBackdrop()
        val imagePaint = flexBitmapPaint()
    }

    private const val KIT_PAINTS = 400
    private const val KIT_LAYOUTS = 600

    private val scratchCanvases = ThreadLocalValue { Canvas(ImageBitmap(1, 1)) }

    /** A canvas that is never looked at: dry runs (measuring, planning) are given it where a canvas is asked for. */
    private fun scratchCanvas(): Canvas = scratchCanvases.get()

    private val kits = ThreadLocalValue { Kit() }

    private class Ctx(val canvas: Canvas, look: FlexStyle, val assets: FlexAssets) {
        /** How far the least sizes of pictures and graphs are relaxed (an index into [FlexTileRules.PHOTO_SIDES]; see [planRelaxed]). */
        var floors = 0

        /** The look as it is drawn: its colours already moved to the base colour, when it has one. */
        var st: FlexStyle = look.shown()
            private set
        private val homeLook: FlexStyle = st

        /** Drawing only: the colour text over a photo is judged against (the photo under its scrim), while a card is drawn in the photo look; null otherwise. */
        private var photoBg: Int? = null

        /**
         * Draws what follows in [on]'s ink for text laid over a photo (see [photoLook]): its text and accent colours, read against [bg], the
         * photo as it shows under the scrim. null puts the poster's own look back.
         */
        fun lookOnPhoto(on: FlexStyle?, bg: Int) {
            st = on ?: homeLook
            photoBg = if (on == null) null else bg
            themeColors = null
        }

        val kit: Kit = kits.get()

        /** The poster's style, prepared for drawing; null is Plain (nothing below changes how text is measured or drawn). */
        val runtime: PosterStyleRuntime? = FlexPosterStyleRuntime.of(st.posterStyleId)

        /** The type of the card whose content is being measured or drawn (null: the poster's own, the watermark); set where a card's content starts. */
        var tile: FlexBlockType? = null

        /** Drawing only, and only with a poster style: what colour rules read to know the background behind a text. */
        var backdrop: FlexBackdrop? = null

        /** The card's size in card pixels, for turning a point of the canvas in use into a card point (drawing only). */
        var cardW = 0f
        var cardH = 0f
        private var themeColors: FlexThemeColors? = null

        fun theme(): FlexThemeColors = themeColors ?: FlexThemeColors(st).also { themeColors = it }

        /** The card point under ([x], [y]) of the canvas as it is now. */
        private fun cardX(x: Float): Float = if (fieldW > 0f && cardW > 0f) (x - fieldX) * (cardW / fieldW) else x
        private fun cardY(y: Float): Float = if (fieldH > 0f && cardH > 0f) (y - fieldY) * (cardH / fieldH) else y

        /** Chooses the colours of [f]'s runs for the place ([x], [y]) of the canvas as it is now. */
        fun bindColors(f: FormattedText, x: Float, y: Float) {
            val bg = photoBg ?: backdrop?.colorAt(cardX(x), cardY(y)) ?: (st.bgA or (0xFF shl 24))
            f.bind(theme(), bg)
        }

        /** [s] as the poster's style shows text of [role] on the card being drawn: its template, case and colours. Plain: [s]. */
        fun text(role: FlexTextRole, s: String): CharSequence {
            val g = glued(s)
            val f = runtime ?: return g
            if (kit.styledTexts.size > KIT_LAYOUTS) kit.styledTexts.clear()
            return f.styled(kit.styledTexts, role, tile, g, true, bodyPx())
        }

        /** The body text size in the units of the paints ([ink]): what a poster style's small tags are kept under. */
        private fun bodyPx(): Float = FlexRole.design(FlexRole.BODY) * st.text.body

        /** How wide [s] is on one line drawn with [p]: a formatted text's small tags count at their own size. */
        fun width(s: CharSequence, p: FlexTextPaint): Float = (s as? FormattedText)?.width(p) ?: p.measureText(s.toString())

        /** As [text] but without the template: only the poster style's case and text colour apply (labels that must stay as short as they are). */
        fun tone(role: FlexTextRole, s: String): CharSequence {
            val g = glued(s)
            val f = runtime ?: return g
            if (kit.styledTexts.size > KIT_LAYOUTS) kit.styledTexts.clear()
            return f.styled(kit.styledTexts, role, tile, g, false)
        }

        /** [a] and [b] (either may be null) with [sep] between, keeping any formatted colours. */
        fun join(sep: String, a: CharSequence?, b: CharSequence?): CharSequence = joinFormatted(kit.styledTexts, sep, a, b)

        /** A card point of the canvas as it is now recorded as covered by a panel of [argb]. */
        private fun notePanel(x: Float, y: Float, w: Float, h: Float, argb: Int) {
            val bd = backdrop ?: return
            val kx = if (fieldW > 0f && cardW > 0f) cardW / fieldW else 1f
            val ky = if (fieldH > 0f && cardH > 0f) cardH / fieldH else 1f
            bd.addPanel(cardX(x), cardY(y), cardX(x) + w * kx, cardY(y) + h * ky, argb)
        }

        /** The whole content being laid out or drawn: a before / after housing reads its before side from it (see [FlexContent.beforeFor]). */
        var whole: FlexContent? = null

        /** What `{gap}`, `{month}` and `{year}` stand for in a title or text card's words (see [flexTitleTokens]). */
        var tokens: FlexTitleTokens = FlexTitleTokens()

        /** What each before / after card of a group shows of the comparison (see [houseRoles]), by block id. */
        var housing: Map<Int, HouseRole> = emptyMap()

        /** The cards inside each Before / after container that is on, by the container's id (see [kidsOf]). */
        var kids: Map<Int, List<FlexBlock>> = emptyMap()

        /** While true, blocks only measure. */
        var dry = false

        /** How many entries each list card keeps, by block id (the rest is shown as "+ N more"): see [FlexPlan.trims]. */
        var trims: Map<Int, Int> = emptyMap()

        /** The entries the block being measured or drawn keeps (all of them when it has no trim). Set per block. */
        var keep = Int.MAX_VALUE

        /**
         * Dry runs only: how much wider (in the units of the box being measured) the content must be for no word
         * to be broken and nothing to run into what sits beside it. 0 = it is fine. The caller resets it, measures,
         * and reads it.
         */
        var overflow = 0f

        /** Dry runs: the runt price of the texts laid out since it was last cleared (see [Lines.runt]). */
        var runt = 0f

        /** How the block being drawn aligns its content across its tile. Set per block. */
        var align: FlexAlign = FlexAlign.START

        /** The number of columns the statistic being drawn takes (0 = the most that fit its width). Set per tile. */
        var columns: Int = 0
        /** While drawing a stretched tile: how tall it is, in the units of [block] (its panel is drawn that tall). */
        var fillTo: Float = 0f
        /** The same in the block's own content units; taken by the first panel drawn. */
        var target: Float = 0f

        /** The block being drawn spreads its entries evenly ([FlexSpacing.EVEN]). Set per block. */
        var even = false

        /**
         * While a panel's content is drawn (not measured): the height inside the panel that the tile gives it, in the block's
         * units; 0 when the tile is no taller than the content. Spread entries (see [entries]) share what the content leaves of it.
         */
        var room = 0f

        /**
         * Where the card's corner is in the units the canvas is drawing in now. A panel's pattern is anchored there, so
         * the panels and the card's background are windows onto one sheet of pattern. Moved by [enter] wherever the
         * canvas is translated or scaled for a block.
         */
        var fieldX: Float = 0f
        var fieldY: Float = 0f
        var fieldW: Float = 0f
        var fieldH: Float = 0f

        /** Call after translating the canvas by ([dx], [dy]) and then scaling it by [k]: the card's corner moves the other way. */
        fun enter(dx: Float, dy: Float, k: Float) {
            fieldX = (fieldX - dx) / k
            fieldY = (fieldY - dy) / k
            fieldW /= k
            fieldH /= k
        }
        val center: Boolean get() = align == FlexAlign.CENTER
        val right: Boolean get() = align == FlexAlign.END
        /** What a picture may take: the whole content area, in any shape (see [PHOTO_SHAPES]). */
        val limits: FlexPhotoLimit = st.photoFillLimit().let { FlexPhotoLimit(it.maxWidth, it.maxHeight, PHOTO_SHAPES) }

        /** The x a line of text is anchored at inside [x], [w]: left, middle or right edge, to go with [paintAlign]. */
        fun alignX(x: Float, w: Float): Float = when (align) {
            FlexAlign.START -> x
            FlexAlign.CENTER -> x + w / 2f
            FlexAlign.END -> x + w
        }

        fun paintAlign(): FlexTextAlign = when (align) {
            FlexAlign.START -> FlexTextAlign.LEFT
            FlexAlign.CENTER -> FlexTextAlign.CENTER
            FlexAlign.END -> FlexTextAlign.RIGHT
        }

        /** The left edge of something [d] wide placed in [x], [w]. */
        fun alignBox(x: Float, w: Float, d: Float): Float = when (align) {
            FlexAlign.START -> x
            FlexAlign.CENTER -> x + (w - d) / 2f
            FlexAlign.END -> x + w - d
        }

        val fill = flexPaint()
        val stroke = flexStrokePaint()
        private val bitmapPaint = flexBitmapPaint()

        /**
         * A cached text paint, shared by every draw on this thread: never change it (use [aligned] for another text align).
         * [size] is in card pixels before the card's text scale is applied.
         */
        fun ink(size: Float, bold: Boolean, color: Int, alpha: Float = 1f, letter: Float = 0f, role: FlexTextRole? = null): FlexTextPaint {
            // The face is in the key, so a font that failed to load once is picked up when it can.
            val face = FlexFonts.face(runtime?.fontFor(role, tile) ?: st.font, bold)
            val scale = st.text.of(role)
            val key = InkKey(size, bold, color, alpha, letter, face, scale)
            kit.inks[key]?.let { return it }
            if (kit.inks.size >= KIT_PAINTS) kit.inks.clear()
            val made = FlexTextPaint().apply {
                textSize = size * scale
                typeface = face
                this.color = color
                this.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
                letterSpacing = letter
            }
            kit.inks[key] = made
            return made
        }

        /**
         * A cached paint for a poster style's text element: [size] is in card pixels as it is (the poster's text size does
         * not apply), [color] carries its own alpha, which [alpha] (the element's opacity) multiplies.
         */
        fun inkRaw(font: FlexFont, size: Float, bold: Boolean, color: Int, alpha: Float, letter: Float): FlexTextPaint {
            val face = FlexFonts.face(font, bold)
            val key = InkKey(size, bold, color, alpha, letter, face, -1f)
            kit.inks[key]?.let { return it }
            if (kit.inks.size >= KIT_PAINTS) kit.inks.clear()
            val made = FlexTextPaint().apply {
                textSize = size
                typeface = face
                this.color = color
                this.alpha = (((color ushr 24) * alpha).roundToInt()).coerceIn(0, 255)
                letterSpacing = letter
            }
            kit.inks[key] = made
            return made
        }

        /** [p] with its text align set, on a scratch paint that is only good until the next call. */
        fun aligned(p: FlexTextPaint, align: FlexTextAlign): FlexTextPaint {
            val q = kit.scratch
            q.set(p)
            q.textAlign = align
            return q
        }

        /** The small accent line (a chart's heading, a stat card's kicker); [size] is a design size, pass [role] sizes through [roleSize]. */
        fun kicker(role: FlexTextRole = FlexTextRole.KICKER, size: Float = 28f): FlexTextPaint = ink(size, true, st.accent, 1f, 0.12f, role)

        fun lineH(p: FlexTextPaint): Float = p.descent() - p.ascent()

        /** The dash of the lines and outlines of the card ([FlexStyle.panelBorderDash]: dash and gap are that long), null when they are solid. */
        fun dash(): PathEffect? {
            val len = st.panelBorderDash
            if (len <= 0) return null
            return kit.dashes.getOrPut(len) { PathEffect.dashPathEffect(floatArrayOf(len.toFloat(), len.toFloat()), 0f) }
        }

        /**
         * Text wrapped in a box [width] wide, on whole words only: no hyphens, no ellipsis, no line limit (a tile that
         * is too small shrinks its content or is cut, it never drops words). A word is never broken: when the box is
         * narrower than the longest word, the text is laid out as wide as that word (and cut at the tile's edge),
         * and a dry run notes how much wider the box must be. Lines break for the best paragraph
         * ([FlexBreak.HIGH_QUALITY]); a title passes [FlexBreak.BALANCED] so its lines come out
         * about as long as each other.
         */
        fun layout(
            s: CharSequence, p: FlexTextPaint, width: Float, centered: Boolean, rightAligned: Boolean = right,
            strategy: Int = FlexBreak.HIGH_QUALITY
        ): Lines {
            val fm = s as? FormattedText
            val key = LayoutKey(s.toString(), p, width, centered, rightAligned, strategy, fm)
            kit.layouts[key]?.let { hit ->
                if (dry && hit.widest > width) overflow = max(overflow, hit.widest - width)
                if (dry) runt = min(RUNT_CAP, runt + hit.lines.runt)
                return hit.lines
            }
            var widest = 0f
            if (fm != null && fm.hasSmall) widest = fm.widestWord(p)
            else for (word in s.split(' ', '\n', '\t')) if (word.isNotEmpty()) widest = max(widest, p.measureText(word))
            if (dry && widest > width) overflow = max(overflow, widest - width)
            val lw = if (widest > width + 1f) width else max(width, widest + 0.5f)
            fun build(how: Int): FlexTextLayout = FlexTextLayout(
                s, fm, p, ceil(lw).toInt().coerceAtLeast(1),
                when {
                    centered -> FlexLayoutAlign.CENTER
                    rightAligned -> FlexLayoutAlign.OPPOSITE
                    else -> FlexLayoutAlign.NORMAL
                },
                how
            )
            var l = build(strategy)
            // A few words alone on the last line: the other break strategy is taken when it avoids that for free
            // (no more lines, so no more height) and leaves a fuller last line.
            var runtNow = runtPenalty(l, fm)
            if (runtNow > 0f) {
                for (other in intArrayOf(FlexBreak.BALANCED, FlexBreak.HIGH_QUALITY)) {
                    if (other == strategy) continue
                    val alt = build(other)
                    val altRunt = runtPenalty(alt, fm)
                    if (alt.lineCount <= l.lineCount && altRunt < runtNow) {
                        l = alt
                        runtNow = altRunt
                        if (runtNow == 0f) break
                    }
                }
            }
            // A layout wider than its box overflows on the side its alignment points away from.
            val extra = ceil(lw) - width
            val shift = when {
                extra <= 0.5f -> 0f
                centered -> -extra / 2f
                rightAligned -> -extra
                else -> 0f
            }
            val lines = Lines(l, shift, fm)
            if (kit.layouts.size >= KIT_LAYOUTS) kit.layouts.clear()
            kit.layouts[key] = Laid(lines, widest)
            if (dry) runt = min(RUNT_CAP, runt + lines.runt)
            return lines
        }

        fun drawLayout(l: Lines, x: Float, y: Float) {
            if (dry) return
            l.fm?.let { bindColors(it, x + l.layout.width / 2f, y + l.height / 2f) }
            canvas.save()
            canvas.translate(x + l.shift, y)
            l.layout.draw(canvas)
            canvas.restore()
        }

        /** Wrapped text in a box; returns its height. */
        fun para(
            s: CharSequence, p: FlexTextPaint, x: Float, y: Float, width: Float, centered: Boolean = center,
            strategy: Int = FlexBreak.HIGH_QUALITY
        ): Float {
            if (s.isBlank()) return 0f
            val l = layout(s, p, width, centered, right, strategy)
            drawLayout(l, x, y)
            return l.height.toFloat()
        }

        /** Content [w] wide that must sit beside something: notes, in a dry run, how much wider the box must be for it. */
        fun needs(w: Float, have: Float) {
            if (dry && w > have) overflow = max(overflow, w - have)
        }

        /** One line of text whose top edge is at [top]; [x] is its left, centre or right per [align]. */
        fun line(s: CharSequence, p: FlexTextPaint, x: Float, top: Float, align: FlexTextAlign): Float {
            if (!dry) textAt(s, p, x, top - p.ascent(), align)
            return lineH(p)
        }

        /**
         * One line of text with its baseline at [baseline]; [x] is its left, centre or right per [align]. A formatted
         * text is drawn run by run, each in its own colour (chosen for the place it is drawn at).
         */
        fun textAt(s: CharSequence, p: FlexTextPaint, x: Float, baseline: Float, align: FlexTextAlign) {
            if (dry) return
            if (s !is FormattedText) {
                canvas.drawFlexText(s.toString(), x, baseline, aligned(p, align))
                return
            }
            val total = s.width(p)
            val x0 = when (align) {
                FlexTextAlign.LEFT -> x
                FlexTextAlign.CENTER -> x - total / 2f
                FlexTextAlign.RIGHT -> x - total
            }
            bindColors(s, x0 + total / 2f, baseline + (p.ascent() + p.descent()) / 2f)
            val q = aligned(p, FlexTextAlign.LEFT)
            var off = 0f
            for (i in s.segs.indices) {
                val seg = s.segs[i]
                if (seg.text.isEmpty() || seg.para != 0 && seg.text == "\n") continue
                s.styleRun(i, q)
                s.sizeRun(i, q)
                canvas.drawFlexText(seg.text, x0 + off, baseline, q)
                off += q.measureText(seg.text)
                // Back to the paint's own colour for the next run.
                q.set(p)
                q.textAlign = FlexTextAlign.LEFT
            }
        }

        fun rule(x: Float, y: Float, w: Float) {
            if (dry) return
            stroke.argb = st.textColor
            stroke.alpha255 = 40
            stroke.strokeWidth = 2f
            canvas.drawLine(x, y, x + w, y, stroke)
        }

        fun measure(block: () -> Float): Float {
            val was = dry
            dry = true
            val h = block()
            dry = was
            return h
        }

        fun panelPad(): Float = if (st.panel == FlexPanel.NONE) 0f else st.panelPadding.toFloat()

        /** The blank tile of a photo card without a picture: the text colour at a low strength, [w] by [h] with round corners. */
        fun blankRect(w: Float, h: Float, radius: Float) {
            if (dry) return
            fill.argb = st.textColor
            fill.alpha255 = 28
            canvas.drawRoundRect(Rect(0f, 0f, w, h), radius, radius, fill)
        }

        fun panelRect(x: Float, y: Float, w: Float, h: Float) {
            if (dry || st.panel == FlexPanel.NONE) return
            if (backdrop != null) {
                when (st.panel) {
                    FlexPanel.FILLED -> notePanel(x, y, w, h, (st.panelColor and 0xFFFFFF) or ((st.panelAlpha * 255f).roundToInt().coerceIn(0, 255) shl 24))
                    FlexPanel.GLASS -> notePanel(x, y, w, h, (36 shl 24) or 0xFFFFFF)
                    else -> Unit
                }
            }
            val r = Rect(x, y, x + w, y + h)
            val rad = min(st.panelRadius.toFloat(), min(w, h) / 2f)
            when (st.panel) {
                FlexPanel.FILLED -> {
                    if (st.panelFill.isPlain) {
                        fill.argb = st.panelColor
                        fill.alpha255 = (st.panelAlpha * 255f).roundToInt().coerceIn(0, 255)
                        canvas.drawRoundRect(r, rad, rad, fill)
                    } else {
                        FillRender.drawRoundRect(canvas, st.panelFill, st.panelColor, r, rad, PATTERN_DENSITY, st.panelAlpha, fieldX, fieldY, fieldW, fieldH)
                    }
                }
                FlexPanel.OUTLINE -> if (st.panelBorderWidth <= 0 && st.panelBorderKind == BorderKind.OUTLINE) {
                    stroke.argb = st.panelColor
                    stroke.alpha255 = 150
                    stroke.strokeWidth = 3f
                    stroke.pathEffect = dash()
                    canvas.drawRoundRect(r, rad, rad, stroke)
                    stroke.pathEffect = null
                }
                FlexPanel.GLASS -> {
                    fill.argb = AColor.WHITE
                    fill.alpha255 = 36
                    canvas.drawRoundRect(r, rad, rad, fill)
                    if (st.panelBorderKind == BorderKind.OUTLINE) {
                        stroke.argb = AColor.WHITE
                        stroke.alpha255 = 70
                        stroke.strokeWidth = 2f
                        canvas.drawRoundRect(r, rad, rad, stroke)
                    }
                }
                FlexPanel.NONE -> Unit
            }
            if (st.panelBorderWidth > 0 && st.panelBorderKind == BorderKind.OUTLINE) {
                val half = st.panelBorderWidth / 2f
                stroke.argb = st.panelBorderColor
                stroke.alpha255 = 255
                stroke.strokeWidth = st.panelBorderWidth.toFloat()
                stroke.pathEffect = dash()
                canvas.drawRoundRect(
                    Rect(r.left + half, r.top + half, r.right - half, r.bottom - half),
                    max(0f, rad - half), max(0f, rad - half), stroke
                )
                stroke.pathEffect = null
            }
        }

        /**
         * Draws a panel around [inner] (which gets the padded box and returns its height) and returns the
         * panel's height, at least [minH]. With panels off it just calls [inner] without padding.
         */
        fun panel(x: Float, y: Float, w: Float, minH: Float = 0f, inner: (Float, Float, Float) -> Float): Float {
            val pad = panelPad()
            // A stretched tile's panel (the outermost one) is as tall as the tile.
            val stretchTo = target
            target = 0f
            val was = room
            room = 0f
            val innerH = measure { inner(x + pad, y + pad, w - 2 * pad) }
            val total = max(max(innerH + 2 * pad, minH), stretchTo)
            if (!dry) {
                panelRect(x, y, w, total)
                room = max(0f, total - 2 * pad)
                inner(x + pad, y + pad, w - 2 * pad)
            }
            room = was
            return total
        }

        /**
         * Crops [bmp] to fill [dst], with rounded corners of [radius]. [zoom] 1 to 3 crops in further; [fx] and
         * [fy] (0 to 1, 0.5 = centre) say where in the picture the crop sits. With a [crop] (free crop, fractions of the
         * picture) zoom and the position are not used: the framed part is drawn, trimmed to [dst]'s shape around its middle.
         * [adjust]: the picture's light, colour and effects (see [FlexPhotoFx]); the vignette and the grain are drawn over [dst].
         */
        fun image(
            source: ImageBitmap, dst: Rect, radius: Float, zoom: Float = 1f, fx: Float = 0.5f, fy: Float = 0.5f, crop: FlexCropBox? = null,
            turn: FlexTurn? = null, adjust: FlexPhotoAdjust? = null
        ) {
            if (dry || dst.width <= 0f || dst.height <= 0f) return
            // The picture as adjusted, then as turned and mirrored: the crop, the zoom and the move all work in its frame.
            val adjusted = FlexPhotoFx.baked(source, adjust)
            val bmp = if (turn != null && turn.needsBitmap) FlexBitmaps.turned(adjusted, turn.turns, turn.flipH) else adjusted
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            val tilt = turn?.straighten ?: 0f
            val dstAspect = dst.width / dst.height
            val src = if (crop != null) {
                // Free crop: the framed part of the picture, trimmed to the tile's shape around its middle.
                val s = FlexCrop.source(crop.l, crop.t, crop.r, crop.b, bw, bh, dstAspect)
                intArrayOf(s.l.toInt(), s.t.toInt(), s.r.toInt().coerceAtLeast(s.l.toInt() + 1), s.b.toInt().coerceAtLeast(s.t.toInt() + 1))
            } else {
                // The biggest crop of the picture with the shape of [dst], then zoomed in, then placed.
                val fullW = if (bw / bh > dstAspect) bh * dstAspect else bw
                val fullH = if (bw / bh > dstAspect) bh else bw / dstAspect
                val z = zoom.coerceIn(1f, 3f)
                val sw = fullW / z
                val sh = fullH / z
                val left = (bw - sw) * fx.coerceIn(0f, 1f)
                val top = (bh - sh) * fy.coerceIn(0f, 1f)
                intArrayOf(left.toInt(), top.toInt(), (left + sw).toInt(), (top + sh).toInt())
            }
            val save = canvas.saveForRestore()
            if (radius > 0f) {
                val clip = Path().apply { addRoundRect(RoundRect(dst, CornerRadius(radius, radius))) }
                canvas.clipPath(clip)
            }
            if (abs(tilt) < 0.01f) {
                canvas.drawImageRegion(bmp, src[0], src[1], src[2], src[3], dst.left, dst.top, dst.right, dst.bottom, bitmapPaint)
            } else {
                // Tilted: the picture is drawn through a matrix that tilts it in its own frame, zooms it until the frame is full,
                // then maps the framed part onto [dst]; the frame is the picture's, so any crop of it is covered.
                val m = FlexBitmaps.tiltMatrix(bw, bh, tilt, FlexCrop.straightenCover(bw, bh, bw, bh, tilt))
                    .postTranslate(-src[0].toFloat(), -src[1].toFloat())
                    .postScale(dst.width / (src[2] - src[0]).coerceAtLeast(1), dst.height / (src[3] - src[1]).coerceAtLeast(1))
                    .postTranslate(dst.left, dst.top)
                canvas.clipRect(dst)
                canvas.drawImageWithMatrix(bmp, m.toMatrix(), bitmapPaint)
            }
            FlexPhotoFx.drawOver(canvas, dst, adjust)
            canvas.restoreToCount(save)
        }
    }

    // -----------------------------------------------------------------------------------------
    // Background, border, overall layout
    // -----------------------------------------------------------------------------------------

    private fun drawBackground(c: Ctx, w: Float, h: Float) {
        val st = c.st
        val paint = c.kit.bg
        paint.resetPlain()
        val photo = c.assets.background
        when {
            st.bgMode == FlexBgMode.PHOTO && photo != null -> {
                // The photo as turned and mirrored, covering the card; tilted about the card's middle and zoomed until no corner is empty.
                val adjust = st.backgroundAdjust
                val shown = FlexBitmaps.turned(FlexPhotoFx.baked(photo, adjust), st.photoTurns, st.photoFlipH)
                val scale = max(w / shown.width, h / shown.height)
                val dw = shown.width * scale
                val dh = shown.height * scale
                val left = (w - dw) / 2f
                val top = (h - dh) / 2f
                paint.filterQuality = FilterQuality.Low
                val tilt = st.photoStraighten.coerceIn(-45f, 45f)
                if (abs(tilt) < 0.01f) {
                    c.canvas.drawImageInRect(shown, left, top, left + dw, top + dh, paint)
                } else {
                    val k = scale * FlexCrop.straightenCover(w, h, dw, dh, tilt)
                    val m = Affine.Identity
                        .postTranslate(-shown.width / 2f, -shown.height / 2f)
                        .postScale(k, k)
                        .postRotate(tilt)
                        .postTranslate(w / 2f, h / 2f)
                    c.canvas.drawImageWithMatrix(shown, m.toMatrix(), paint)
                }
                FlexPhotoFx.drawOver(c.canvas, Rect(0f, 0f, w, h), adjust)
                paint.argb = AColor.BLACK
                paint.alpha255 = (st.photoDim * 255f).roundToInt().coerceIn(0, 255)
                c.canvas.drawRect(0f, 0f, w, h, paint)
            }
            else -> {
                // Solid or gradient (two colours or advanced), with the pattern over it.
                FillRender.drawRoundRect(c.canvas, st.backgroundFill(), st.bgA, Rect(0f, 0f, w, h), 0f, PATTERN_DENSITY)
            }
        }
    }

    /** How far a scrim's fade reaches past the cards it is behind: on a photo tile, and on the backdrop photo (the least of it and a quarter of the card's height). */
    private const val OVERLAY_FADE = 120f
    private const val BACKDROP_FADE = 320f

    /**
     * The backdrop photo: edge to edge under the margins, cropped to cover the card (its crop, turn and straighten apply), with a scrim
     * behind the places where the cards sit.
     */
    private fun drawBackdrop(c: Ctx, spec: FlexSpec, content: FlexContent, plan: FlexPlan, w: Float, h: Float) {
        val id = plan.backdrop?.id ?: return
        val b = spec.blocks.firstOrNull { it.id == id } ?: return
        val ct = content.forBlock(id)
        c.dry = false
        c.tile = b.type
        val bmp = photoBitmap(c, b, ct) ?: return
        val crop = if (b.photoRatio == FLEX_PHOTO_FREE) freeCropOf(b) else null
        c.image(bmp, Rect(0f, 0f, w, h), 0f, b.photoZoom, b.photoX, b.photoY, crop, turnOf(b), b.photoAdjust)
        val tiles = plan.boxes.filter { it.onPhoto < 0 }
        if (tiles.isNotEmpty()) drawScrim(c, Rect(0f, 0f, w, h), tiles, plan.gap, min(BACKDROP_FADE, h * 0.25f), 0f)
    }

    /** The light ink of text over a photo. */
    private const val PHOTO_INK = 0xFFF7F7F7.toInt()

    /** The least contrast text over a photo keeps against the photo under its scrim. */
    private const val PHOTO_CONTRAST = 4.5f

    /**
     * [st] as cards laid over a photo (the backdrop, or a photo tile) draw their text: a light ink on the dark scrim, whatever the poster's
     * own colours, and the accent lightened until it holds [PHOTO_CONTRAST] on the photo as the scrim leaves it. Null for a card whose panel is
     * opaque: that card keeps the poster's colours (its text sits on its own panel). [bg] is set to the photo's colour as the scrim leaves it.
     */
    private fun photoLook(st: FlexStyle, out: IntArray): FlexStyle? {
        if (st.panel != FlexPanel.NONE && st.panelAlpha >= 0.85f) return null
        // A middle-bright photo under the scrim: the darkest the scrim makes the middle of the picture.
        val grey = (128f * (1f - st.scrim.coerceIn(0f, 1f))).roundToInt().coerceIn(0, 255)
        val bg = AColor.rgb(grey, grey, grey)
        out[0] = bg
        var accent = st.accent or (0xFF shl 24)
        var guard = 0
        while (FlexColors.contrast(accent, bg) < PHOTO_CONTRAST && guard++ < 12) {
            accent = AColor.rgb(
                (AColor.red(accent) + (255 - AColor.red(accent)) / 3), (AColor.green(accent) + (255 - AColor.green(accent)) / 3), (AColor.blue(accent) + (255 - AColor.blue(accent)) / 3)
            )
        }
        return st.copy(textColor = PHOTO_INK, accent = accent)
    }

    /**
     * A scrim over [area] behind [boxes] so their text reads on a photo: a gradient from [FlexStyle.scrim] opacity of a dark colour
     * to clear, bottom-heavy for cards in the lower half, top-heavy for cards in the upper half, both for both. It
     * covers the cards and [margin] around them, then fades out over [fade]; the rest of the photo is left as it is. [corner]: the radius
     * the area is clipped to.
     */
    private fun drawScrim(c: Ctx, area: Rect, boxes: List<FlexBlockBox>, margin: Float, fade: Float, corner: Float) {
        val alpha = c.st.scrim.coerceIn(0f, 1f)
        if (c.dry || alpha <= 0.001f || boxes.isEmpty()) return
        // Text over a photo is light on a dark scrim, whatever the poster's own colours are (see [photoLook]).
        val base = AColor.BLACK
        val mid = (area.top + area.bottom) / 2f
        val upper = boxes.filter { it.top + it.height / 2f < mid }
        val lower = boxes.filter { it.top + it.height / 2f >= mid }
        val canvas = c.canvas
        val save = canvas.saveForRestore()
        if (corner > 0f) canvas.clipPath(Path().apply { addRoundRect(RoundRect(area, CornerRadius(corner, corner))) }) else canvas.clipRect(area)
        val paint = c.kit.bg
        paint.resetPlain()
        fun band(from: Float, solidTo: Float, to: Float) {
            // Solid behind the cards, easing out to clear.
            val a = (alpha * 255f).roundToInt().coerceIn(0, 255)
            val clear = base and 0xFFFFFF
            val colors = intArrayOf((a shl 24) or clear, (a shl 24) or clear, ((a * 0.55f).roundToInt() shl 24) or clear, clear)
            val span = (to - from)
            if (abs(span) < 1f) return
            val at = floatArrayOf(0f, ((solidTo - from) / span).coerceIn(0f, 1f), (((solidTo - from) + (to - solidTo) * 0.45f) / span).coerceIn(0f, 1f), 1f)
            paint.shader = LinearGradientShader(Offset(0f, from), Offset(0f, to), colors.map { Color(it) }, at.toList(), TileMode.Clamp)
            canvas.drawRect(area.left, min(from, to), area.right, max(from, to), paint)
            paint.shader = null
        }
        if (upper.isNotEmpty()) {
            val edge = (upper.maxOf { it.top + it.height } + margin).coerceAtMost(area.bottom)
            band(area.top, edge, min(area.bottom, edge + fade))
        }
        if (lower.isNotEmpty()) {
            val edge = (lower.minOf { it.top } - margin).coerceAtLeast(area.top)
            band(area.bottom, edge, max(area.top, edge - fade))
        }
        canvas.restoreToCount(save)
    }

    /**
     * The corner radius (card pixels) the tile of [box] is drawn with: the panel's radius when the card has a panel, a photo's own rounding
     * (Rounded: the larger of the panel radius and 24; Circle: half its shorter side; Full width: 0; Background: 0, it fills the card), 0 for
     * bare text. The View page's selection box uses it so its corners follow the tile. The drawn rectangle of a picture is the box less its
     * top band ([FlexBlockBox.inset]) and bottom band ([FlexBlockBox.tail]); every other card's panel fills the box.
     */
    fun boxCorner(spec: FlexSpec, content: FlexContent, assets: FlexAssets, box: FlexBlockBox): Float {
        val b = spec.blocks.firstOrNull { it.id == box.id } ?: return 0f
        val c = Ctx(scratchCanvas(), spec.style, assets).also { it.dry = true }
        return boxCorner(c, b, box, content.forBlock(b.id))
    }

    private fun boxCorner(c: Ctx, b: FlexBlock?, box: FlexBlockBox, ct: FlexContent? = null): Float {
        if (b == null) return 0f
        val st = c.st
        val k = scaleOf(c, b)
        val panel = st.panel != FlexPanel.NONE
        val drawn = (box.height - box.inset - box.tail).coerceAtLeast(0f)
        fun panelCorner(scale: Float, w: Float, h: Float) = min(st.panelRadius * scale, min(w, h) / 2f)
        return when (b.type) {
            FlexBlockType.PHOTO -> when {
                b.isEmptyPhoto() -> if (b.variant == 1) min(box.width, drawn) / 2f else if (b.variant == 2) 0f else max(st.panelRadius.toFloat(), 24f) * k
                b.variant == FLEX_PHOTO_BACKGROUND_VARIANT && box.left <= 0.5f && box.top <= 0.5f && box.width >= st.aspect.width - 0.5f -> 0f
                b.variant == 1 -> min(box.width, drawn) / 2f
                b.variant == 2 -> 0f
                else -> max(st.panelRadius.toFloat(), 24f) * k
            }
            FlexBlockType.MODEL -> if (panel && b.variant == 1) panelCorner(k, box.width, drawn) else 0f
            FlexBlockType.CALENDAR, FlexBlockType.GRAPH -> if (panel) panelCorner(k, box.width, drawn) else 0f
            FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN, FlexBlockType.COMPARE -> if (panel) panelCorner(k * box.scale, box.width, box.height) else 0f
            FlexBlockType.DAY_NOTE -> if (panel && b.variant != 1) panelCorner(k * box.scale, box.width, box.height) else 0f
            else -> if (panel && b.type.blockClass == FlexBlockClass.STATISTIC && ct != null && statBlock(c, b, ct)?.outerPanel == true) panelCorner(k * box.scale, box.width, box.height) else 0f
        }
    }

    private fun drawRule(c: Ctx, x: Float, y: Float, length: Float, thickness: Float, color: Int, vertical: Boolean) {
        if (length <= 0f || thickness <= 0f) return
        val dash = c.dash()
        if (dash != null) {
            // A dashed line is a stroke along the middle of its band (a filled outline cannot be dashed).
            val line = c.kit.ruleStroke
            line.argb = color
            line.strokeWidth = thickness
            line.pathEffect = dash
            if (vertical) c.canvas.drawLine(x + thickness / 2f, y, x + thickness / 2f, y + length, line)
            else c.canvas.drawLine(x, y + thickness / 2f, x + length, y + thickness / 2f, line)
            line.pathEffect = null
            return
        }
        val pts = c.st.lineTaper.outline(x, y, length, thickness, vertical)
        val path = c.kit.rulePath
        path.rewind()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) {
            path.lineTo(pts[i], pts[i + 1])
            i += 2
        }
        path.close()
        val paint = c.kit.rule
        paint.argb = color
        c.canvas.drawPath(path, paint)
    }

    private const val SEPARATOR_DEFAULT = 3f

    private fun drawSeparators(c: Ctx, plan: FlexPlan) {
        val st = c.st
        if (st.panelBorderKind != BorderKind.LINE) return
        val t = if (st.panelBorderWidth > 0) st.panelBorderWidth.toFloat() else SEPARATOR_DEFAULT
        val color = st.panelBorderColor
        if (plan.mode == FlexLayoutMode.FREE) {
            val lowest = plan.boxes.maxOfOrNull { it.cellTop + it.cellHeight } ?: return
            for (b in plan.boxes) {
                val bottom = b.cellTop + b.cellHeight
                if (bottom >= lowest - 0.5f) continue
                drawRule(c, b.cellLeft, bottom + plan.gap / 2f - t / 2f, b.cellWidth, t, color, false)
            }
            return
        }
        for (d in plan.rules) {
            if (d.span <= 0f) continue
            if (d.vertical) drawRule(c, d.cx - d.span / 2f, d.cy - t / 2f, d.span, t, color, false)
            else drawRule(c, d.cx - t / 2f, d.cy - d.span / 2f, d.span, t, color, true)
        }
    }

    private fun drawBorder(c: Ctx, w: Float, h: Float, plan: FlexPlan) {
        val st = c.st
        if (st.borderWidth <= 0) return
        if (st.borderKind == BorderKind.LINE) {
            val t = st.borderWidth.toFloat()
            val padV = st.paddingV.toFloat()
            val bottom = plan.contentTop + plan.contentHeight
            drawRule(c, plan.contentLeft, insetTopOf(st) + padV / 2f - t / 2f, plan.contentWidth, t, st.borderColor, false)
            drawRule(c, plan.contentLeft, bottom + padV / 2f - t / 2f, plan.contentWidth, t, st.borderColor, false)
            return
        }
        val half = st.borderWidth / 2f
        c.stroke.argb = st.borderColor
        c.stroke.alpha255 = 255
        c.stroke.strokeWidth = st.borderWidth.toFloat()
        val r = max(0f, st.cardRadius - half)
        c.canvas.drawRoundRect(Rect(half, half, w - half, h - half), r, r, c.stroke)
    }

    private fun drawContent(c: Ctx, spec: FlexSpec, content: FlexContent, plan: FlexPlan, poses: FlexPoses?, w: Float, h: Float) {
        val st = c.st
        val byId = spec.blocks.associateBy { it.id }
        val heldId = poses?.heldId
        c.dry = false
        drawSeparators(c, plan)
        // Cards over a photo (the backdrop's, or a photo tile's) draw light text, except where their panel is opaque.
        val bgOut = IntArray(1)
        val onPhotoLook = photoLook(c.st, bgOut)
        fun placeIn(box: FlexBlockBox, b: FlexBlock) {
            // Gliding to a new place: drawn that far from it.
            val o = poses?.offsets?.get(box.id)
            val left = box.left + (o?.dx ?: 0f)
            val top = box.top + (o?.dy ?: 0f)
            if (box.id == heldId) {
                // Floats above, drawn last. Here: where it will land, faint, or only the gap it leaves.
                val landing = (poses?.landing ?: 0f).coerceIn(0f, 1f)
                if (landing > 0.01f) {
                    val layer = c.canvas.saveCount()
                    c.canvas.saveLayer(Rect(left, top, left + box.width, top + box.height), flexBarePaint().also { it.alpha255 = (landing * 255).roundToInt() })
                    drawTile(c, b, content.forBlock(b.id), box, left, top)
                    c.canvas.restoreToCount(layer)
                }
                return
            }
            drawTile(c, b, content.forBlock(b.id), box, left, top)
        }
        fun place(box: FlexBlockBox) {
            val b = byId[box.id] ?: return
            val overPhoto = box.onPhoto >= 0 || (plan.backdrop != null && b.id != plan.backdrop.id)
            if (overPhoto && onPhotoLook != null) c.lookOnPhoto(onPhotoLook, bgOut[0])
            try { placeIn(box, b) } finally { if (overPhoto && onPhotoLook != null) c.lookOnPhoto(null, 0) }
        }
        for (box in plan.boxes) {
            if (box.onPhoto >= 0) continue
            place(box)
            // The cards laid on a photo: a scrim behind them, then the cards themselves.
            val on = plan.boxes.filter { it.onPhoto == box.id }
            if (on.isNotEmpty()) {
                drawScrim(c, Rect(box.left, box.top, box.left + box.width, box.top + box.height), on, OVERLAY_INSET, OVERLAY_FADE, boxCorner(c, byId[box.id], box))
                on.forEach { place(it) }
            }
        }
        if (poses != null && heldId != null) drawHeld(c, content, plan, poses, byId[heldId])

        if (st.watermark && st.watermarkText.isNotBlank()) {
            val pad = st.padding.toFloat()
            c.tile = null
            val mark = c.text(FlexTextRole.WATERMARK, st.watermarkText)
            var p = c.ink(26f, true, st.textColor, 0.5f, 0.1f, FlexTextRole.WATERMARK)
            // A template can make the line longer than the card is wide: it is drawn smaller (never under 16 px) so it stays whole.
            val room = w - 2 * pad
            val wide = c.width(mark, p)
            if (wide > room && room > 0f) p = c.ink(max(16f, grid4(26f * room / wide)), true, st.textColor, 0.5f, 0.1f, FlexTextRole.WATERMARK)
            val baseline = h - grid4(max(st.paddingV * 0.55f, 40f)) - insetBottomOf(st)
            val align = when (st.watermarkAlign) {
                FlexAlign.START -> FlexTextAlign.LEFT
                FlexAlign.CENTER -> FlexTextAlign.CENTER
                FlexAlign.END -> FlexTextAlign.RIGHT
            }
            val x = when (st.watermarkAlign) {
                FlexAlign.START -> pad
                FlexAlign.CENTER -> w / 2f
                FlexAlign.END -> w - pad
            }
            c.textAt(mark, p, x, baseline, align)
        }
    }

    /**
     * One block in its tile, by its class. Text-like content is drawn at the tile's scale ([FlexBlockBox.scale],
     * below 1 only when it would not fit), under a title's air and the band the poster style reserves at the top of the
     * tile, placed in the tile by the block's own alignment; a drawable takes the tile between those bands. Everything is
     * cut off at the tile's edge, so nothing ever spills out of it.
     */
    private fun drawTile(c: Ctx, b: FlexBlock, ct: FlexContent, box: FlexBlockBox, left: Float, top: Float, grow: Float = 1f) {
        c.align = b.hAlign
        c.tile = b.type
        val canvas = c.canvas
        canvas.save()
        val fieldX = c.fieldX
        val fieldY = c.fieldY
        val fieldW = c.fieldW
        val fieldH = c.fieldH
        canvas.translate(left, top)
        c.enter(left, top, 1f)
        if (grow != 1f) {
            canvas.scale(grow, grow)
            c.enter(0f, 0f, grow)
        }
        canvas.clipRect(0f, 0f, box.width, box.height)
        if (b.type.blockClass == FlexBlockClass.DRAWABLE) {
            // The block's size scales what is drawn in the tile (a chart's labels), not the tile. The bands a poster style
            // reserves at the top and the bottom of the tile stay clear.
            val band = box.inset
            if (band != 0f) {
                canvas.translate(0f, band)
                c.enter(0f, band, 1f)
            }
            val k = scaleOf(c, b)
            if (k != 1f) {
                canvas.scale(k, k)
                c.enter(0f, 0f, k)
            }
            drawDrawable(c, b, ct, box.width / k, (box.height - box.inset - box.tail).coerceAtLeast(1f) / k)
        } else {
            val room = box.height - box.inset - box.tail
            val oy = box.inset + if (box.stretched) 0f else when (b.vAlign) {
                FlexVAlign.TOP -> 0f
                FlexVAlign.CENTER -> (room - box.drawn) / 2f
                FlexVAlign.BOTTOM -> room - box.drawn
            }.coerceAtLeast(0f)
            canvas.translate(0f, oy)
            canvas.scale(box.scale, box.scale)
            c.enter(0f, oy, box.scale)
            c.columns = box.columns
            // A stretched tile: its panel is drawn as tall as the tile (see FlexBlockBox.stretched).
            c.fillTo = if (box.stretched) room / box.scale else 0f
            block(c, b, ct, 0f, 0f, box.width / box.scale)
            c.fillTo = 0f
            c.target = 0f
            c.columns = 0
        }
        canvas.restore()
        c.fieldX = fieldX
        c.fieldY = fieldY
        c.fieldW = fieldW
        c.fieldH = fieldH
    }

    /** A photo is its own tile: the image fills it. */
    private fun drawPhoto(c: Ctx, b: FlexBlock, ct: FlexContent, w: Float, h: Float) {
        val radius = when (b.variant) {
            1 -> min(w, h) / 2f
            2 -> 0f
            else -> max(c.st.panelRadius.toFloat(), 24f)
        }
        if (b.isEmptyPhoto()) {
            // No picture yet: a blank, subtle panel of the picture's shape and size (the editor puts a "+" over it).
            c.blankRect(w, h, radius)
            return
        }
        val bmp = photoBitmap(c, b, ct) ?: return
        val crop = if (b.photoRatio == FLEX_PHOTO_FREE) freeCropOf(b) else null
        c.image(bmp, Rect(0f, 0f, w, h), radius, b.photoZoom, b.photoX, b.photoY, crop, turnOf(b), b.photoAdjust)
    }

    /** How a photo card's picture is turned, mirrored and tilted (null: as it is). */
    private fun turnOf(b: FlexBlock): FlexTurn? =
        FlexTurn(b.photoTurns, b.photoFlipH, b.photoStraighten).takeUnless { it.isNone }

    /** The size of [bmp] as the photo card [b] shows it: after its quarter turns. */
    private fun shownSize(b: FlexBlock, bmp: ImageBitmap): Pair<Float, Float> =
        FlexCrop.turnedSize(bmp.width.toFloat(), bmp.height.toFloat(), b.photoTurns)

    /** The 3D model's snapshot: cropped to fill its tile like a photo, or shown whole on a panel ("On a panel"). */
    private fun drawModel(c: Ctx, b: FlexBlock, ct: FlexContent, w: Float, h: Float) {
        val bmp = photoBitmap(c, b, ct) ?: return
        val radius = max(c.st.panelRadius.toFloat(), 24f)
        if (b.variant != 1) {
            c.image(bmp, Rect(0f, 0f, w, h), radius, b.photoZoom, b.photoX, b.photoY)
            return
        }
        c.panelRect(0f, 0f, w, h)
        val pad = max(c.panelPad(), 12f)
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val k = min((w - 2 * pad) / bw, (h - 2 * pad) / bh).coerceAtLeast(0.01f)
        val dw = bw * k
        val dh = bh * k
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f
        c.image(bmp, Rect(left, top, left + dw, top + dh), 0f)
    }

    // ---- Calendar ----

    /** The period a Calendar block shows (the month of the screen's day while it has none of its own). */
    private fun calendarView(ct: FlexContent, b: FlexBlock): CalendarView =
        b.cal.view(flexCalendarAnchor(ct.calendarDay, ct.calendarToday))

    /** How tall a calendar's lines above its grid are (the source's name and the period's title), in the block's own units. */
    private fun calendarHead(c: Ctx, b: FlexBlock, ct: FlexContent): Float {
        val src = ct.calendars.sourceFor(b.cal.source) ?: return 0f
        var h = 0f
        if (src.label.isNotBlank()) h += c.lineH(c.kicker(FlexTextRole.CALENDAR_LABEL)) + 12f
        h += c.lineH(c.ink(44f, true, c.st.textColor, role = FlexTextRole.CALENDAR_LABEL)) + 16f
        return h
    }

    /**
     * A period in its whole tile, [w] by [h] (block units), laid out as the menu calendar lays it out (CalendarGridPlan):
     * the source's name and the period's title above, then the month names over the weeks, which run across in columns,
     * and the weekday letters down the left. A month is one band of weeks, a quadrant two, a year three. A highlighted
     * day is filled (or ringed) in the accent colour at its own strength, today is underlined. "Numbers": every day is a
     * rounded cell with its number once the cells are big enough; "Dots": a dot per day, like a habit heatmap.
     */
    private fun calendar(c: Ctx, b: FlexBlock, ct: FlexContent, w: Float, h: Float) {
        val src = ct.calendars.sourceFor(b.cal.source) ?: return
        if (c.dry) return
        // A picture sits in the middle of its tile unless set to the right (as its tile does in its cell).
        if (c.align == FlexAlign.START) c.align = FlexAlign.CENTER
        val st = c.st
        val view = calendarView(ct, b)
        val plan = CalendarGridPlan(view, b.cal.weekStart)
        val reach = flexCalendarRange(src, flexCalendarAnchor("", ct.calendarToday))
        val pad = c.panelPad()
        c.panelRect(0f, 0f, w, h)
        val ix = pad
        val iw = w - 2 * pad
        var top = pad
        if (src.label.isNotBlank()) top += aligned(c, c.text(FlexTextRole.CALENDAR_LABEL, src.label.uppercase()), c.kicker(FlexTextRole.CALENDAR_LABEL), ix, iw, top) + 12f
        top += aligned(c, c.text(FlexTextRole.CALENDAR_LABEL, view.title()), c.ink(44f, true, st.textColor, role = FlexTextRole.CALENDAR_LABEL), ix, iw, top) + 16f

        val weekdayW = if (b.flag) FlexCalendarShape.WEEKDAY_W else 0f
        val labelH = FlexCalendarShape.LABEL_H
        val bandGap = FlexCalendarShape.BAND_GAP
        val cell = calendarCellSide(view, iw, h - pad - top, weekdayW, labelH, bandGap)
        val widest = plan.weekCounts.maxOrNull() ?: view.columns
        val gridX = c.alignBox(ix, iw, weekdayW + widest * cell)
        val daysX = gridX + weekdayW
        val gap = if (cell * 0.06f < 3f) 2f else 4f
        // The cells' corners follow the card's panels, from square to round (the menu's follow the buttons').
        val corner = (st.panelRadius / 48f).coerceIn(0f, 0.5f) * (cell - 2 * gap)
        val bandH = labelH + 7 * cell
        // A grid that is width-limited sits in the middle of the room left under the title (an equal margin above and below it).
        val bands = view.monthRanges.size
        val roomLeft = (h - pad - top) - (bands * bandH + bandGap * (bands - 1))
        if (roomLeft > 1f) top += roomLeft / 2f
        val dots = b.variant == 1
        val showNumbers = !dots && cell >= FlexCalendarShape.NUMBER_MIN
        val small = c.ink(20f, true, st.textColor, 0.6f, role = FlexTextRole.CALENDAR_LABEL)
        val numSize = (cell * 0.38f).coerceAtMost(40f)

        plan.labels.forEach { label ->
            val y = top + label.band * (bandH + bandGap)
            c.line(c.tone(FlexTextRole.CALENDAR_LABEL, MonthKey(view.year, label.month).shortName()), small, daysX + label.col * cell, y + (labelH - c.lineH(small)) / 2f, FlexTextAlign.LEFT)
        }
        if (b.flag) {
            for (band in plan.bands.indices) for (row in 0 until 7) {
                if (cell < 30f && row % 2 == 0) continue
                val y = top + band * (bandH + bandGap) + labelH + row * cell
                c.line(c.tone(FlexTextRole.CALENDAR_LABEL, plan.weekdayLetter(row)), small, gridX + weekdayW / 2f, y + (cell - c.lineH(small)) / 2f, FlexTextAlign.CENTER)
            }
        }

        for (slot in plan.slots) {
            val x = daysX + slot.col * cell
            val y = top + slot.band * (bandH + bandGap) + labelH + slot.row * cell
            val rect = Rect(x + gap, y + gap, x + cell - gap, y + cell - gap)
            val cx = rect.center.x
            val cy = rect.center.y
            val reachable = MonthKey(view.year, slot.month) in reach.first..reach.second
            val day = src.days[slot.dayKey]
            val markColor = day?.color?.takeIf { it != 0 } ?: st.accent
            val strength = day?.strength ?: 0f
            val filled = day != null && day.mark == FlexDayMark.FILL
            val ringed = day != null && day.mark == FlexDayMark.OUTLINE
            val isToday = slot.dayKey == ct.calendarToday
            if (dots) {
                val r = cell * 0.34f
                c.fill.argb = if (filled) markColor else st.textColor
                c.fill.alpha255 = if (filled) (strength * 255f).roundToInt() else if (reachable) 40 else 16
                c.canvas.drawCircle(cx, cy, r, c.fill)
                if (ringed) {
                    c.stroke.argb = markColor
                    c.stroke.alpha255 = (strength * 255f).roundToInt()
                    c.stroke.strokeWidth = 2.5f
                    c.canvas.drawCircle(cx, cy, r, c.stroke)
                }
            } else {
                c.fill.argb = st.textColor
                c.fill.alpha255 = if (reachable) 20 else 8
                c.canvas.drawRoundRect(rect, corner, corner, c.fill)
                if (filled) {
                    c.fill.argb = markColor
                    c.fill.alpha255 = (strength * 255f).roundToInt()
                    c.canvas.drawRoundRect(rect, corner, corner, c.fill)
                }
                if (ringed) {
                    c.stroke.argb = markColor
                    c.stroke.alpha255 = (strength * 255f).roundToInt()
                    c.stroke.strokeWidth = if (cell < 32f) 1.5f else 2.5f
                    c.canvas.drawRoundRect(rect, corner, corner, c.stroke)
                }
            }
            if (showNumbers) {
                val onMark = filled && strength >= 0.5f
                // Today is bold and underlined; days of months before the source began are faded.
                val p = c.ink(numSize, isToday, if (onMark) st.bgA else st.textColor, if (reachable) 1f else 0.4f, role = FlexTextRole.CALENDAR_LABEL)
                val label = slot.dayOfMonth.toString()
                c.line(label, p, cx, cy - c.lineH(p) / 2f, FlexTextAlign.CENTER)
                if (isToday) {
                    val half = p.measureText(label) / 2f
                    val under = cy + c.lineH(p) / 2f - 2f
                    c.stroke.argb = p.color
                    c.stroke.alpha255 = 230
                    c.stroke.strokeWidth = 2.5f
                    c.canvas.drawLine(cx - half, under, cx + half, under, c.stroke)
                }
            } else if (isToday) {
                c.stroke.argb = st.textColor
                c.stroke.alpha255 = 160
                c.stroke.strokeWidth = 2f
                if (dots) c.canvas.drawCircle(cx, cy, cell * 0.34f + 3f, c.stroke) else c.canvas.drawRoundRect(rect, corner, corner, c.stroke)
            }
        }
    }

    /** The block being dragged, drawn on top where the finger has it: slightly bigger, with a soft shadow. */
    private fun drawHeld(c: Ctx, content: FlexContent, plan: FlexPlan, poses: FlexPoses, b: FlexBlock?) {
        if (b == null) return
        val box = poses.heldBox ?: plan.boxes.firstOrNull { it.id == b.id } ?: return
        val lift = poses.lift.coerceIn(0f, 1f)
        val grow = 1f + 0.04f * lift
        val left = poses.heldLeft - box.width * (grow - 1f) / 2f
        val top = poses.heldTop - box.height * (grow - 1f) / 2f
        if (lift > 0.01f) {
            val radius = c.st.panelRadius.toFloat()
            for (i in 4 downTo 1) {
                val spread = i * 8f * lift
                val drop = 14f * lift
                c.fill.argb = AColor.BLACK
                c.fill.alpha255 = (16f * lift).roundToInt()
                c.canvas.drawRoundRect(
                    Rect(left - spread, top - spread + drop, left + box.width * grow + spread, top + box.height * grow + spread + drop),
                    radius + spread, radius + spread, c.fill
                )
            }
        }
        drawTile(c, b, content.forBlock(b.id), box, left, top, grow)
    }

    /** A calendar or chart drawn on a panel: its tile is the panel, so it fills its cell (see [boxFor]). */
    private fun panelledPicture(st: FlexStyle, b: FlexBlock): Boolean =
        st.panel != FlexPanel.NONE && (b.type == FlexBlockType.CALENDAR || b.type == FlexBlockType.GRAPH)

    private fun stretches(st: FlexStyle, b: FlexBlock): Boolean = !b.isHousing && b.type != FlexBlockType.COMPARE && (spreads(b) ||
        st.panel != FlexPanel.NONE && (b.type.blockClass == FlexBlockClass.STATISTIC || b.type.blockClass == FlexBlockClass.TEXT && panelled(b)))

    /** Whether [b] shares its tile's height evenly between its entries: a list or statistics card the person set to [FlexSpacing.EVEN]. Its tile then takes the whole cell, panel or not. */
    private fun spreads(b: FlexBlock): Boolean = b.spacing == FlexSpacing.EVEN && when (b.type) {
        FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN, FlexBlockType.STREAKS, FlexBlockType.WORKOUT_STATS -> true
        else -> false
    }

    /** Text blocks drawn on a panel (whose panel can stretch to its tile): the others are bare text. */
    private fun panelled(b: FlexBlock): Boolean = when (b.type) {
        FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN -> true
        FlexBlockType.DAY_NOTE -> b.variant != 1
        else -> false
    }

    /** How big a block's content is drawn before any fitting: the standard module scale at the person's Card size. */
    private fun scaleOf(c: Ctx, b: FlexBlock): Float = FLEX_MODULE_SCALE * c.st.moduleScale

    /** The design size of a paint that comes out at [px] card pixels at the standard module size (see [FlexRole]). */
    private fun roleSize(px: Float): Float = FlexRole.design(px)

    private const val NBSP = "\u00A0"
    private val NUMBER_UNIT = Regex("(?<=[0-9]) (?=[\\p{L}%°])")

    /**
     * [s] with a number kept on the same line as its unit ("100 kg × 5", "12 Nov", "3 sets" never break inside) and a
     * longer text's last two words kept together (no lone last word), by non-breaking spaces. Only spaces change.
     */
    private fun glued(s: String): String {
        var out = if (s.indexOf(' ') < 0) s else NUMBER_UNIT.replace(s, NBSP).replace(" × ", "${NBSP}×${NBSP}")
        val at = out.lastIndexOf(' ')
        if (out.length > 40 && at > 0 && out.indexOf('\n') < 0) out = out.substring(0, at) + NBSP + out.substring(at + 1)
        return out
    }

    /**
     * A block, at its own size ([scaleOf]): everything inside scales together, so the box it takes
     * grows or shrinks with it and the card lays out around it.
     */
    private fun block(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float {
        c.tile = b.type
        c.even = spreads(b)
        c.keep = c.trims[b.id] ?: Int.MAX_VALUE
        val k = scaleOf(c, b)
        c.target = if (c.fillTo > 0f) c.fillTo / k else 0f
        if (k == 1f) return blockContent(c, b, ct, x, y, w)
        if (c.dry) return blockContent(c, b, ct, 0f, 0f, w / k) * k
        c.canvas.save()
        c.canvas.translate(x, y)
        c.canvas.scale(k, k)
        val fieldX = c.fieldX
        val fieldY = c.fieldY
        val fieldW = c.fieldW
        val fieldH = c.fieldH
        c.enter(x, y, k)
        val h = blockContent(c, b, ct, 0f, 0f, w / k)
        c.fieldX = fieldX
        c.fieldY = fieldY
        c.fieldW = fieldW
        c.fieldH = fieldH
        c.canvas.restore()
        return h * k
    }

    private fun blockContent(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float = when (b.type.blockClass) {
        FlexBlockClass.STATISTIC -> statBlock(c, b, ct)?.let { statDraw(c, it, x, y, w) } ?: 0f
        FlexBlockClass.DRAWABLE -> 0f   // drawn by drawDrawable, into its tile
        FlexBlockClass.TITLE, FlexBlockClass.TEXT -> when (b.type) {
            FlexBlockType.HEADER -> header(c, b, ct, x, y, w)
            FlexBlockType.EXERCISES -> if (b.isHousing) houseText(c, b, ct, x, y, w) else exercises(c, b, ct, x, y, w)
            FlexBlockType.WORKOUT_PLAN -> workoutPlan(c, b, ct, x, y, w)
            FlexBlockType.DAY_NOTE -> dayNote(c, b, ct, x, y, w)
            FlexBlockType.TEXT -> textBlock(c, b, x, y, w)
            else -> 0f
        }
    }

    // -----------------------------------------------------------------------------------------
    // Small helpers
    // -----------------------------------------------------------------------------------------

    private fun <T> pick(all: List<T>, keys: List<String>?, limit: Int, keyOf: (T) -> String): List<T> {
        if (keys == null) return all.take(limit.coerceAtLeast(1))
        val chosen = all.filter { keyOf(it) in keys }
        return chosen.ifEmpty { all.take(limit.coerceAtLeast(1)) }
    }

    private fun fmtDate(ms: Long): String = formatDate(ms, "d MMM yyyy")
    private fun fmtDay(ms: Long): String = formatDate(ms, "d MMM")
    private fun one(v: Double): String = flexNumber(v)
    private fun setText(l: FlexLiftItem): String = "${flexWeight(l.weightKg)}${NBSP}kg${NBSP}×${NBSP}${l.reps}"
    /** What an estimated 1RM was worked out from, e.g. "Calculated from 100 kg × 5 @ RPE 9". */
    private fun calcFrom(l: FlexLiftItem): String = "Calculated from ${calcSet(l)}"
    private fun calcSet(l: FlexLiftItem): String = setText(l) + (l.rpe?.let { " @ RPE ${flexWeight(it)}" } ?: "")
    private fun liftMeta(l: FlexLiftItem): String =
        listOfNotNull(l.rpe?.let { "RPE ${flexWeight(it)}" }, fmtDate(l.dateMs)).joinToString(" · ")

    /** One line [s] in [p] at [top], placed in [x], [w] by the block's alignment; returns its height. */
    private fun aligned(c: Ctx, s: CharSequence, p: FlexTextPaint, x: Float, w: Float, top: Float): Float =
        c.line(s, p, c.alignX(x, w), top, c.paintAlign())

    /**
     * How wide a big number with a small unit after it is at least. The number gets the room of [reference] (the
     * widest value that kind of number normally takes), so every value of one kind is given the same room however
     * many digits it has; with the block scaled as one unit, they are all drawn at the same size.
     */
    private fun numberUnitWidth(c: Ctx, num: String, unit: String, size: Float, reference: String): Float {
        val numP = numberPaint(c, size)
        val unitP = unitPaint(c)
        return max(c.width(c.text(FlexTextRole.STAT_VALUE, num), numP), c.width(c.text(FlexTextRole.STAT_VALUE, reference), numP)) +
            c.width(c.text(FlexTextRole.STAT_LABEL, unit), unitP) + 12f
    }

    /** The paint of a big number (a streak's days, a 1RM): the statistic value role, so its font and template are the style's. */
    private fun numberPaint(c: Ctx, size: Float): FlexTextPaint = c.ink(size, true, c.st.accent, role = FlexTextRole.STAT_VALUE)

    /** The paint of the small unit after a big number, in the statistic label role. */
    private fun unitPaint(c: Ctx): FlexTextPaint = c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, 0.7f, role = FlexTextRole.STAT_LABEL)

    /** A big number with a small unit after it, sharing a baseline, placed per the block's alignment; returns its height. */
    private fun numberWithUnit(c: Ctx, x: Float, w: Float, y: Float, num: String, unit: String, size: Float): Float {
        val unitP = unitPaint(c)
        val numP = numberPaint(c, size)
        val numT = c.text(FlexTextRole.STAT_VALUE, num)
        val unitT = c.text(FlexTextRole.STAT_LABEL, unit)
        val numW = c.width(numT, numP)
        val unitW = c.width(unitT, unitP) + 12f
        val startX = c.alignBox(x, w, numW + unitW)
        val baseline = y - numP.ascent()
        c.textAt(numT, numP, startX, baseline, FlexTextAlign.LEFT)
        c.textAt(unitT, unitP, startX + numW + 12f, baseline, FlexTextAlign.LEFT)
        return c.lineH(numP)
    }

    // -----------------------------------------------------------------------------------------
    // Statistics: single lines in a grid that reflows, scaled as one unit
    // -----------------------------------------------------------------------------------------

    /** One cell of a statistic: single lines only, so how wide it must be and how tall it is do not depend on where it goes. */
    private class StatCell(val minW: Float, val h: Float, val draw: (x: Float, y: Float, w: Float, h: Float) -> Unit)

    /**
     * A statistic block: an optional [heading] line, then [cells] in rows of up to [designed] columns.
     * Grid: the columns share the width equally and a row is as tall as its tallest cell; each cell has its own panel
     * ([cellPanels]), or the whole block shares one ([outerPanel]) with a rule between rows ([rules]).
     * Flow ([separator] set): cells keep their own widths and the cells of a row are joined by the separator, like a
     * sentence that may break only between items.
     * Nothing in it ever wraps; fewer columns (a reflow) is how it gets narrower, then it shrinks as a whole.
     */
    private class StatBlock(
        val cells: List<StatCell>,
        val designed: Int,
        val heading: StatCell? = null,
        val headGap: Float = 16f,
        val gapX: Float = 16f,
        val gapY: Float = 16f,
        val cellPanels: Boolean = true,
        val outerPanel: Boolean = false,
        val rules: Boolean = false,
        val separator: String? = null,
        val sepPaint: FlexTextPaint? = null,
        /** The cells are rows that pair a name on the left with a value on the right: under centre alignment they are one block as wide as the widest, centred. */
        val pairs: Boolean = false,
        /** A before / after housing: two statistic blocks of the card's own kind, which take the place of the cells (see [houseStat]). */
        val house: HouseStat? = null,
        /** A Before / after container: the cards inside it, drawn for both sides (see [compareStat]). */
        val compare: CmpStat? = null
    )

    /** The column counts a statistic can take, the one it is designed with first. */
    private fun statColumns(c: Ctx, sb: StatBlock): IntArray {
        sb.house?.let { return houseColumns(c, it) }
        sb.compare?.let { return cmpColumns(c, it) }
        val most = sb.designed.coerceIn(1, max(1, sb.cells.size))
        return IntArray(most) { most - it }
    }

    /** How wide [sb] must be at least and how tall it is, with [cols] columns, at scale 1. */
    private fun statSize(c: Ctx, sb: StatBlock, cols: Int): FloatArray {
        sb.house?.let { return houseStatSize(c, it, cols) }
        sb.compare?.let { return cmpSize(c, it, cols) }
        val pad = c.panelPad()
        val cellPad = if (sb.cellPanels) pad else 0f
        val outer = if (sb.outerPanel) pad else 0f
        val rows = sb.cells.chunked(cols)
        var inner = 0f
        val sep = sb.separator
        if (sep != null) {
            val sepW = sb.sepPaint?.measureText(sep) ?: 0f
            for (row in rows) inner = max(inner, row.sumOf { it.minW.toDouble() }.toFloat() + sepW * (row.size - 1))
        } else {
            val cellW = (sb.cells.maxOfOrNull { it.minW } ?: 0f) + 2 * cellPad
            inner = cellW * cols + sb.gapX * (cols - 1)
        }
        var h = 0f
        sb.heading?.let {
            inner = max(inner, it.minW)
            h += it.h + sb.headGap
        }
        rows.forEachIndexed { r, row ->
            if (r > 0) h += sb.gapY
            h += row.maxOf { it.h } + 2 * cellPad
        }
        return floatArrayOf(inner + 2 * outer, h + 2 * outer)
    }

    /** A statistic's layouts as the fits see them (see [StatShape]), at the block's own size. Null when it has nothing to show. */
    private fun statShape(c: Ctx, b: FlexBlock, ct: FlexContent): StatShape? {
        val sb = statBlock(c, b, ct) ?: return null
        val cols = statColumns(c, sb)
        val k = scaleOf(c, b)
        val sizes = cols.map { statSize(c, sb, it) }
        // A flow has no designed column count to keep: it is a sentence that breaks where it must.
        val designed = if (sb.separator != null || sb.house != null || sb.compare != null) 1 else cols[0]
        // A grid's empty slots are room the tile does not use (see [StatShape.emptyShare]); a flow has none.
        val slots = if (sb.separator != null) 0 else sb.cells.size
        return StatShape(cols, FloatArray(cols.size) { sizes[it][0] * k }, FloatArray(cols.size) { sizes[it][1] * k }, designed, FlexTileRules.reflowKeep, slots)
    }

    /**
     * Draws [sb] [w] wide in the columns the tile took ([Ctx.columns]), or, when measuring, the most columns that fit
     * [w]; returns its height.
     */
    private fun statDraw(c: Ctx, sb: StatBlock, x: Float, y: Float, w: Float): Float {
        sb.house?.let { return houseStatDraw(c, it, x, y, w) }
        sb.compare?.let { return cmpDraw(c, it, x, y, w) }
        val options = statColumns(c, sb)
        val cols = if (c.columns > 0) c.columns.coerceIn(1, options[0])
        else options.firstOrNull { statSize(c, sb, it)[0] <= w + 0.5f } ?: 1
        val size = statSize(c, sb, cols)
        if (c.dry) return size[1]
        // A stretched tile: the outer panel is as tall as the tile, or each row of cell panels gets its share of the room.
        val tall = max(size[1], c.target)
        c.target = 0f
        val rows = (sb.cells.size + cols - 1) / cols
        // Spread: the room the tile has over the content goes into one equal gap between all rows; otherwise cell panels grow with it.
        val spread = c.even && rows >= 2 && sb.separator == null
        val gapY = if (spread) sb.gapY + (tall - size[1]) / (rows - 1) else sb.gapY
        val extraRow = if (!spread && !sb.outerPanel && sb.cellPanels && rows > 0) (tall - size[1]) / rows else 0f
        val pad = c.panelPad()
        val cellPad = if (sb.cellPanels) pad else 0f
        val outer = if (sb.outerPanel) pad else 0f
        if (sb.outerPanel) c.panelRect(x, y, w, tall)
        val ix = x + outer
        val iw = w - 2 * outer
        var cy = y + outer
        sb.heading?.let {
            it.draw(ix, cy, iw, it.h)
            cy += it.h + sb.headGap
        }
        val sep = sb.separator
        val sepP = sb.sepPaint
        val sepW = if (sep != null && sepP != null) sepP.measureText(sep) else 0f
        // Rows that pair a name with a value keep the pair under centre alignment, as one block of the widest row's width.
        val pairW = (sb.cells.maxOfOrNull { it.minW } ?: 0f) + 2 * cellPad
        val block = sb.pairs && cols == 1 && !c.even && c.center && pairW < iw
        val rowX = if (block) c.alignBox(ix, iw, pairW) else ix
        val rowW0 = if (block) pairW else iw
        sb.cells.chunked(cols).forEachIndexed { r, row ->
            if (r > 0) {
                if (sb.rules) c.rule(rowX, cy + gapY / 2f, rowW0)
                cy += gapY
            }
            val rowH = row.maxOf { it.h } + 2 * cellPad + extraRow
            if (sep != null && sepP != null) {
                val rowW = row.sumOf { it.minW.toDouble() }.toFloat() + sepW * (row.size - 1)
                var cx = c.alignBox(ix, iw, rowW)
                row.forEachIndexed { i, cell ->
                    if (i > 0) {
                        c.line(sep, sepP, cx, cy + (rowH - c.lineH(sepP)) / 2f, FlexTextAlign.LEFT)
                        cx += sepW
                    }
                    cell.draw(cx, cy + (rowH - cell.h) / 2f, cell.minW, cell.h)
                    cx += cell.minW
                }
            } else {
                val cw = (rowW0 - sb.gapX * (cols - 1)) / cols
                row.forEachIndexed { i, cell ->
                    val cx = rowX + i * (cw + sb.gapX)
                    if (sb.cellPanels) c.panelRect(cx, cy, cw, rowH)
                    cell.draw(cx + cellPad, cy + cellPad, cw - 2 * cellPad, rowH - 2 * cellPad)
                }
            }
            cy += rowH
        }
        return size[1]
    }

    /** What a statistic block shows, as cells. Null when there is nothing to show. */
    private fun statBlock(c: Ctx, b: FlexBlock, ct: FlexContent): StatBlock? = if (b.isHousing) houseStat(c, b, ct) else when (b.type.also { c.tile = it }) {
        FlexBlockType.STREAKS -> streaks(c, b, ct)
        FlexBlockType.WORKOUT_STATS -> when (b.stat) {
            FlexWorkoutStat.TOP_SET -> topSet(c, b, ct)
            FlexWorkoutStat.ONE_RM -> oneRm(c, b, ct)
            FlexWorkoutStat.SESSION, FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> sessionStats(c, b, ct)
        }
        FlexBlockType.COMPARE -> compareStat(c, b, ct)?.let { StatBlock(emptyList(), 1, compare = it) }
        else -> null
    }

    /** A kicker line above the cells, e.g. "TOP SETS". */
    private fun headingCell(c: Ctx, text: String): StatCell {
        val p = c.kicker(size = roleSize(FlexRole.BODY))
        val shown = c.text(FlexTextRole.KICKER, text)
        return StatCell(c.width(shown, p), c.lineH(p)) { x, y, w, _ -> aligned(c, shown, p, x, w, y) }
    }

    /**
     * The lines over a Workout stats card (Session stats, Period totals, Metric change): a kicker and a small line under it, each only
     * when there is something to say, in two lines so a long name never makes the card wider than it is. The kicker is the part's own
     * ([FlexContent.kicker]: "THEN" / "NOW" of a pair) else, with "Show ..." on, what the stats are about (the session, the metric); the
     * small line is the day or window. Null when there is nothing to show.
     */
    private fun statHead(c: Ctx, b: FlexBlock, ct: FlexContent): StatCell? {
        val top = ct.kicker.ifBlank { if (b.flag) ct.title else "" }
        val bottom = if (b.flag) ct.dateText else ""
        return headLines(c, top, bottom)
    }

    /** A kicker line over a small detail line (either may be blank); null when both are. */
    private fun headLines(c: Ctx, top: String, bottom: String): StatCell? {
        if (top.isBlank() && bottom.isBlank()) return null
        val kickerP = c.kicker(size = roleSize(FlexRole.BODY))
        val detailP = c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, 0.7f, role = FlexTextRole.LIST_DETAIL)
        val topT = top.takeIf { it.isNotBlank() }?.let { c.text(FlexTextRole.KICKER, it.uppercase()) }
        val bottomT = bottom.takeIf { it.isNotBlank() }?.let { c.text(FlexTextRole.LIST_DETAIL, it) }
        val minW = max(topT?.let { c.width(it, kickerP) } ?: 0f, bottomT?.let { c.width(it, detailP) } ?: 0f)
        val gap = if (topT != null && bottomT != null) 4f else 0f
        val h = (if (topT != null) c.lineH(kickerP) else 0f) + gap + (if (bottomT != null) c.lineH(detailP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            if (topT != null) cy += aligned(c, topT, kickerP, x, w, cy) + gap
            if (bottomT != null) aligned(c, bottomT, detailP, x, w, cy)
        }
    }

    /** A row of a list: a name (and a detail under it) on the left, a value on the right. */
    private fun liftRow(c: Ctx, name: String, meta: String?, right: String): StatCell {
        val st = c.st
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.LIST_TITLE)
        val metaP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val rightP = c.ink(roleSize(FlexRole.BODY), true, st.accent, role = FlexTextRole.STAT_VALUE)
        val nameT = c.text(FlexTextRole.LIST_TITLE, name)
        val metaT = meta?.let { c.text(FlexTextRole.LIST_DETAIL, it) }
        val rightT = c.text(FlexTextRole.STAT_VALUE, right)
        val textW = max(c.width(nameT, nameP), metaT?.let { c.width(it, metaP) } ?: 0f)
        val textH = c.lineH(nameP) + (if (metaT != null) c.lineH(metaP) + 4f else 0f)
        val rowH = max(textH, c.lineH(rightP))
        return StatCell(textW + 24f + c.width(rightT, rightP), rowH) { x, y, w, h ->
            val ty = y + (h - textH) / 2f
            c.line(nameT, nameP, x, ty, FlexTextAlign.LEFT)
            if (metaT != null) c.line(metaT, metaP, x, ty + c.lineH(nameP) + 4f, FlexTextAlign.LEFT)
            c.line(rightT, rightP, x + w, y + (h - c.lineH(rightP)) / 2f, FlexTextAlign.RIGHT)
        }
    }

    // ---- Streaks ----

    private fun streaks(c: Ctx, b: FlexBlock, ct: FlexContent): StatBlock? {
        val items = pick(ct.streaks, b.keys, b.limit) { FlexContent.streakKey(it) }
        if (items.isEmpty()) return null
        return when (b.variant) {
            2 -> StatBlock(listOf(streakHero(c, b, items.first())), 1)
            1 -> StatBlock(items.map { streakTile(c, b, it) }, 2)
            else -> StatBlock(items.map { streakCard(c, b, it) }, 1, pairs = true)
        }
    }

    private fun streakCard(c: Ctx, b: FlexBlock, s: FlexStreakItem): StatCell {
        val st = c.st
        val logo = s.logoUri?.let { c.assets.images[it] }
        val avatar = if (logo != null) 96f else 0f
        val gapX = if (logo != null) 24f else 0f
        val numP = numberPaint(c, roleSize(FlexRole.STAT))
        val unitP = unitPaint(c)
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.LIST_TITLE)
        val subP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val num = c.text(FlexTextRole.STAT_VALUE, s.days.toString())
        val unit = c.text(FlexTextRole.STAT_LABEL, if (s.days == 1) "day" else "days")
        val nameT = c.text(FlexTextRole.LIST_TITLE, s.name)
        val sub = if (b.flag && s.longest > 0) c.text(FlexTextRole.LIST_DETAIL, "Longest run: ${s.longest} days") else null
        val rightW = max(max(c.width(num, numP), c.width(c.text(FlexTextRole.STAT_VALUE, "000"), numP)), c.width(unit, unitP))
        val textW = max(c.width(nameT, nameP), sub?.let { c.width(it, subP) } ?: 0f)
        val textH = c.lineH(nameP) + (if (sub != null) c.lineH(subP) + 8f else 0f)
        val rightH = c.lineH(numP) + c.lineH(unitP) - 8f
        return StatCell(avatar + gapX + textW + 28f + rightW, max(max(textH, avatar), rightH)) { x, y, w, h ->
            val tx = x + avatar + gapX
            val ty = y + (h - textH) / 2f
            c.line(nameT, nameP, tx, ty, FlexTextAlign.LEFT)
            if (sub != null) c.line(sub, subP, tx, ty + c.lineH(nameP) + 8f, FlexTextAlign.LEFT)
            if (logo != null) {
                val top = y + (h - avatar) / 2f
                c.image(logo, Rect(x, top, x + avatar, top + avatar), avatar / 2f)
            }
            val rTop = y + (h - rightH) / 2f
            c.line(num, numP, x + w, rTop, FlexTextAlign.RIGHT)
            c.line(unit, unitP, x + w, rTop + c.lineH(numP) - 8f, FlexTextAlign.RIGHT)
        }
    }

    private fun streakTile(c: Ctx, b: FlexBlock, s: FlexStreakItem): StatCell {
        val st = c.st
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, 0.85f, role = FlexTextRole.LIST_TITLE)
        val numP = numberPaint(c, roleSize(FlexRole.STAT))
        val longP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val num = s.days.toString()
        val unit = if (s.days == 1) "day" else "days"
        val nameT = c.text(FlexTextRole.LIST_TITLE, s.name)
        val longest = if (b.flag && s.longest > 0) c.text(FlexTextRole.LIST_DETAIL, "Longest ${s.longest}") else null
        val minW = maxOf(c.width(nameT, nameP), numberUnitWidth(c, num, unit, roleSize(FlexRole.STAT), "000"), longest?.let { c.width(it, longP) } ?: 0f)
        val h = c.lineH(nameP) + 8f + c.lineH(numP) + (if (longest != null) 8f + c.lineH(longP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            cy += aligned(c, nameT, nameP, x, w, cy) + 8f
            cy += numberWithUnit(c, x, w, cy, num, unit, roleSize(FlexRole.STAT))
            if (longest != null) aligned(c, longest, longP, x, w, cy + 8f)
        }
    }

    private fun streakHero(c: Ctx, b: FlexBlock, s: FlexStreakItem): StatCell {
        val st = c.st
        val name = c.text(FlexTextRole.KICKER, s.name.uppercase())
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.accent, 1f, 0.08f, FlexTextRole.KICKER)
        val num = c.text(FlexTextRole.STAT_VALUE, s.days.toString())
        val numP = numberPaint(c, heroSize(c))
        val days = c.text(FlexTextRole.STAT_LABEL, if (s.days == 1) "DAY" else "DAYS")
        val daysP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, 0.8f, 0.2f, FlexTextRole.STAT_LABEL)
        val longest = if (b.flag && s.longest > 0) c.text(FlexTextRole.LIST_DETAIL, "Longest run: ${s.longest} days") else null
        val longP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val minW = maxOf(
            c.width(name, nameP), max(c.width(num, numP), c.width(c.text(FlexTextRole.STAT_VALUE, "000"), numP)),
            c.width(days, daysP), longest?.let { c.width(it, longP) } ?: 0f
        )
        val h = c.lineH(nameP) + 4f + c.lineH(numP) + c.lineH(daysP) + (if (longest != null) 12f + c.lineH(longP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            cy += aligned(c, name, nameP, x, w, cy) + 4f
            cy += aligned(c, num, numP, x, w, cy)
            cy += aligned(c, days, daysP, x, w, cy)
            if (longest != null) aligned(c, longest, longP, x, w, cy + 12f)
        }
    }

    // ---- Top set ----

    private fun topSet(c: Ctx, b: FlexBlock, ct: FlexContent): StatBlock? {
        val items = pick(ct.lifts, b.keys, b.limit) { it.name }
        if (items.isEmpty()) return null
        if (b.variant == 0) return StatBlock(listOf(topSetHero(c, b, items.first())), 1)
        return StatBlock(
            items.map { liftRow(c, it.name, if (b.flag) liftMeta(it) else null, setText(it)) }, 1,
            heading = headingCell(c, "TOP SETS"), gapY = 28f, cellPanels = false, outerPanel = true, rules = true, pairs = true
        )
    }

    private fun topSetHero(c: Ctx, b: FlexBlock, l: FlexLiftItem): StatCell {
        val st = c.st
        val kickerP = c.kicker(size = roleSize(FlexRole.BODY))
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, 0.9f, role = FlexTextRole.LIST_TITLE)
        val big = c.text(FlexTextRole.STAT_VALUE, setText(l))
        val bigP = numberPaint(c, heroSize(c))
        val kickerT = c.text(FlexTextRole.KICKER, "TOP SET")
        val nameT = c.text(FlexTextRole.LIST_TITLE, l.name)
        val meta = if (b.flag) c.text(FlexTextRole.LIST_DETAIL, liftMeta(l)) else null
        val metaP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.7f, role = FlexTextRole.LIST_DETAIL)
        val minW = maxOf(
            c.width(kickerT, kickerP), c.width(nameT, nameP),
            max(c.width(big, bigP), c.width(c.text(FlexTextRole.STAT_VALUE, "000.0 kg × 00"), bigP)), meta?.let { c.width(it, metaP) } ?: 0f
        )
        val h = c.lineH(kickerP) + 8f + c.lineH(nameP) + 8f + c.lineH(bigP) + (if (meta != null) 8f + c.lineH(metaP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            cy += aligned(c, kickerT, kickerP, x, w, cy) + 8f
            cy += aligned(c, nameT, nameP, x, w, cy) + 8f
            cy += aligned(c, big, bigP, x, w, cy)
            if (meta != null) aligned(c, meta, metaP, x, w, cy + 8f)
        }
    }

    // ---- 1 rep max ----

    private fun oneRm(c: Ctx, b: FlexBlock, ct: FlexContent): StatBlock? {
        val items = pick(ct.lifts, b.keys, b.limit) { it.name }
        if (items.isEmpty()) return null
        return when (b.variant) {
            0 -> StatBlock(listOf(oneRmHero(c, b, items.first())), 1)
            2 -> StatBlock(items.map { oneRmTile(c, b, it) }, 2)
            else -> StatBlock(
                items.map { liftRow(c, it.name, if (b.flag) calcFrom(it) else null, "${one(it.e1rm)} kg") }, 1,
                heading = headingCell(c, "ESTIMATED 1RM"), gapY = 28f, cellPanels = false, outerPanel = true, rules = true, pairs = true
            )
        }
    }

    private fun oneRmHero(c: Ctx, b: FlexBlock, l: FlexLiftItem): StatCell {
        val st = c.st
        val kickerP = c.kicker(size = roleSize(FlexRole.BODY))
        val num = one(l.e1rm)
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.LIST_TITLE)
        val kickerT = c.text(FlexTextRole.KICKER, "ESTIMATED 1RM")
        val nameT = c.text(FlexTextRole.LIST_TITLE, l.name)
        val calc = if (b.flag) c.text(FlexTextRole.LIST_DETAIL, calcFrom(l)) else null
        val calcP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val minW = maxOf(
            c.width(kickerT, kickerP), numberUnitWidth(c, num, "kg", heroSize(c), "000.0"),
            c.width(nameT, nameP), calc?.let { c.width(it, calcP) } ?: 0f
        )
        val h = c.lineH(kickerP) + 8f + c.lineH(numberPaint(c, heroSize(c))) + 8f + c.lineH(nameP) +
            (if (calc != null) 8f + c.lineH(calcP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            cy += aligned(c, kickerT, kickerP, x, w, cy) + 8f
            cy += numberWithUnit(c, x, w, cy, num, "kg", heroSize(c)) + 8f
            cy += aligned(c, nameT, nameP, x, w, cy)
            if (calc != null) aligned(c, calc, calcP, x, w, cy + 8f)
        }
    }

    private fun oneRmTile(c: Ctx, b: FlexBlock, l: FlexLiftItem): StatCell {
        val st = c.st
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, 0.85f, role = FlexTextRole.LIST_TITLE)
        val num = one(l.e1rm)
        val calcP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val nameT = c.text(FlexTextRole.LIST_TITLE, l.name)
        // "Calculated from" and the set it came from are two labels, each on its own line: neither ever wraps.
        val calc = if (b.flag) listOf(c.text(FlexTextRole.LIST_DETAIL, "Calculated from"), c.text(FlexTextRole.LIST_DETAIL, calcSet(l))) else emptyList()
        val minW = maxOf(c.width(nameT, nameP), numberUnitWidth(c, num, "kg", roleSize(FlexRole.STAT), "000.0"), calc.maxOfOrNull { c.width(it, calcP) } ?: 0f)
        val h = c.lineH(nameP) + 8f + c.lineH(numberPaint(c, roleSize(FlexRole.STAT))) + (if (calc.isNotEmpty()) 8f + calc.size * c.lineH(calcP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            cy += aligned(c, nameT, nameP, x, w, cy) + 8f
            cy += numberWithUnit(c, x, w, cy, num, "kg", roleSize(FlexRole.STAT))
            if (calc.isNotEmpty()) cy += 8f
            for (line in calc) cy += aligned(c, line, calcP, x, w, cy)
        }
    }

    // ---- Workout stats ----

    private fun sessionStats(c: Ctx, b: FlexBlock, ct: FlexContent): StatBlock? {
        val stats = ct.stats
        val head = statHead(c, b, ct)
        // Compared by Session: the exercise's sets then and now, side by side.
        ct.setsCompare?.let { return setsCompareBlock(c, b, it, head) }
        if (stats.isEmpty()) return null
        val st = c.st
        if (b.variant == 1) {
            // One line: the stats as one sentence, which breaks only between stats when it is too long.
            val p = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.STAT_VALUE)
            val cells = stats.map { s ->
                val text = c.text(FlexTextRole.STAT_VALUE, "${s.value} ${s.label.lowercase()}" + (if (s.note.isBlank()) "" else " (${s.note})"))
                StatCell(c.width(text, p), c.lineH(p)) { x, y, _, _ -> c.line(text, p, x, y, FlexTextAlign.LEFT) }
            }
            return StatBlock(cells, stats.size, heading = head, gapY = 0f, cellPanels = false, separator = "  ·  ", sepPaint = p)
        }
        if (b.variant == 2 && b.stat == FlexWorkoutStat.SESSION) {
            // Rows: one line per stat, its label on the left and its value on the right (a narrow column of a pair).
            val cells = stats.map { s -> liftRow(c, s.label, null, s.value) }
            return StatBlock(cells, 1, heading = head, gapY = 10f, cellPanels = false, outerPanel = true, pairs = true)
        }
        if (b.variant == 2) {
            // Hero: the first stat (the one that leads) big, the others as small lines under it.
            val rowP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.8f, role = FlexTextRole.STAT_LABEL)
            val rows = stats.drop(1).map { s ->
                val text = c.text(FlexTextRole.STAT_LABEL, "${s.label}  ${s.value}" + (if (s.note.isBlank()) "" else "  ·  ${s.note}"))
                StatCell(c.width(text, rowP), c.lineH(rowP)) { x, y, w, _ -> aligned(c, text, rowP, x, w, y) }
            }
            return StatBlock(listOf(statHero(c, stats.first())) + rows, 1, heading = head, gapY = 8f, cellPanels = false, outerPanel = true)
        }
        val n = stats.size
        val cols = when {
            n <= 2 -> n
            n == 4 -> 2
            else -> 3
        }
        val valueP = c.ink(roleSize(FlexRole.STAT), true, st.accent, role = FlexTextRole.STAT_VALUE)
        val labelP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, 0.08f, FlexTextRole.STAT_LABEL)
        val noteP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.8f, role = FlexTextRole.LIST_DETAIL)
        val cells = stats.map { s ->
            val label = c.text(FlexTextRole.STAT_LABEL, s.label.uppercase())
            val value = c.text(FlexTextRole.STAT_VALUE, s.value)
            // The comparison ("+3,400 vs last month") is a small line under the label; a stat without one has none.
            val note = s.note.takeIf { it.isNotBlank() }?.let { c.text(FlexTextRole.LIST_DETAIL, it) }
            val minW = maxOf(c.width(value, valueP), c.width(label, labelP), note?.let { c.width(it, noteP) } ?: 0f)
            val h = c.lineH(valueP) + 4f + c.lineH(labelP) + (if (note != null) 4f + c.lineH(noteP) else 0f)
            StatCell(minW, h) { x, y, w, _ ->
                c.line(value, valueP, x + w / 2f, y, FlexTextAlign.CENTER)
                c.line(label, labelP, x + w / 2f, y + c.lineH(valueP) + 4f, FlexTextAlign.CENTER)
                if (note != null) c.line(note, noteP, x + w / 2f, y + c.lineH(valueP) + 4f + c.lineH(labelP) + 4f, FlexTextAlign.CENTER)
            }
        }
        return StatBlock(cells, cols, heading = head)
    }

    /** The most sets a Session comparison lists on each side; the rest are counted ("+2 more"). */
    private const val SETS_SHOWN = 6

    /** A Metric change card compared by Session: Then and Now side by side (one under the other when the card is narrow), each a column of sets. */
    private fun setsCompareBlock(c: Ctx, b: FlexBlock, cmp: FlexSetsCompare, head: StatCell?): StatBlock {
        val cells = listOf(setsColumn(c, b, "THEN", cmp.then), setsColumn(c, b, "NOW", cmp.now))
        return StatBlock(cells, 2, heading = head, gapX = 40f, cellPanels = false)
    }

    /** One side of a Session comparison: its kicker ("THEN" / "NOW"), its day and the sets, one per line. */
    private fun setsColumn(c: Ctx, b: FlexBlock, label: String, side: FlexSetsSide?): StatCell {
        val st = c.st
        val kickerP = c.kicker(size = roleSize(FlexRole.BODY))
        val dateP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.7f, role = FlexTextRole.LIST_DETAIL)
        val setP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.LIST_TITLE)
        val moreP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.65f, role = FlexTextRole.LIST_DETAIL)
        val kickerT = c.text(FlexTextRole.KICKER, label)
        val dateT = c.text(FlexTextRole.LIST_DETAIL, side?.dateText ?: "No session")
        val shown = side?.sets.orEmpty().take(SETS_SHOWN).map { c.text(FlexTextRole.LIST_TITLE, it.text(b.flag)) }
        val more = (side?.sets?.size ?: 0) - shown.size
        val moreT = if (more > 0) c.text(FlexTextRole.LIST_DETAIL, "+$more more") else null
        val minW = maxOf(
            c.width(kickerT, kickerP), c.width(dateT, dateP),
            shown.maxOfOrNull { c.width(it, setP) } ?: 0f, moreT?.let { c.width(it, moreP) } ?: 0f
        )
        val lineGap = 6f
        val h = c.lineH(kickerP) + 4f + c.lineH(dateP) + 12f + shown.size * (c.lineH(setP) + lineGap) + (if (moreT != null) c.lineH(moreP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y
            cy += aligned(c, kickerT, kickerP, x, w, cy) + 4f
            cy += aligned(c, dateT, dateP, x, w, cy) + 12f
            for (line in shown) cy += aligned(c, line, setP, x, w, cy) + lineGap
            if (moreT != null) aligned(c, moreT, moreP, x, w, cy)
        }
    }

    /** The leading stat of a Period totals / Metric change card in the Hero look: its label over a big value. */
    private fun statHero(c: Ctx, s: FlexStat): StatCell {
        val kickerP = c.kicker(size = roleSize(FlexRole.BODY))
        val bigP = c.ink(heroSize(c), true, c.st.accent, role = FlexTextRole.STAT_VALUE)
        val noteP = c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, 0.8f, role = FlexTextRole.LIST_DETAIL)
        // A stat with no label (a housing side) is its value alone.
        val kickerT = s.label.takeIf { it.isNotBlank() }?.let { c.text(FlexTextRole.KICKER, it.uppercase()) }
        val bigT = c.text(FlexTextRole.STAT_VALUE, s.value)
        val noteT = s.note.takeIf { it.isNotBlank() }?.let { c.text(FlexTextRole.LIST_DETAIL, it) }
        val minW = maxOf(kickerT?.let { c.width(it, kickerP) } ?: 0f, c.width(bigT, bigP), noteT?.let { c.width(it, noteP) } ?: 0f)
        val h = (if (kickerT != null) c.lineH(kickerP) + 8f else 0f) + c.lineH(bigP) + (if (noteT != null) 8f + c.lineH(noteP) else 0f)
        return StatCell(minW, h) { x, y, w, _ ->
            var cy = y + (if (kickerT != null) aligned(c, kickerT, kickerP, x, w, y) + 8f else 0f)
            cy += aligned(c, bigT, bigP, x, w, cy)
            if (noteT != null) aligned(c, noteT, noteP, x, w, cy + 8f)
        }
    }

    // -----------------------------------------------------------------------------------------
    // Before / after housing
    // -----------------------------------------------------------------------------------------

    /** [b] as one side of its housing is drawn: the same card, no longer paired, with the windows of one side (its span, no comparison: the side's content already sits at its own date). */
    private fun sideOf(b: FlexBlock): FlexBlock = b.copy(pair = null, time = b.time.sideTime())

    /** Whether a card has something to show: its own content, or (a housing) either side's. */
    private fun shows(content: FlexContent, b: FlexBlock): Boolean =
        // A card inside a Before / after container is never a tile of its own: the container draws it (see [compareStat]).
        b.parent == 0 && (content.forBlock(b.id).has(b.type) || b.isHousing && content.beforeFor(b.id)?.has(b.type) == true)

    /** The space between the two sides, the room under a side's heading, around the change chip, and the chip's own padding (card pixels). */
    private const val HOUSE_GAP = 24f
    private const val HOUSE_HEAD_GAP = 12f
    private const val HOUSE_CHIP_GAP = 12f
    private const val HOUSE_CHIP_PAD_X = 16f
    private const val HOUSE_CHIP_PAD_Y = 8f

    /** A statistic's layout code: this and more is two sides next to each other (the rest of the code the columns each side takes), less is one under the other. */
    private const val HOUSE_SIDE = 100

    /** The colours of the change between the sides: up and down. No change takes the text colour. */
    private const val HOUSE_UP = 0xFF2FB36A.toInt()
    private const val HOUSE_DOWN = 0xFFE5534B.toInt()

    /** One side of a housing: its label, the dates it covers and the content it reads (null: nothing loaded for it). */
    private class HouseSide(val label: String, val date: String, val ct: FlexContent?)

    /** The change from the before side to the after side, as a line of text and its direction (-1, 0, 1). */
    private class HouseDelta(val text: String, val dir: Int)

    private class House(
        val block: FlexBlock, val link: FlexPairLink, val before: HouseSide, val after: HouseSide, val delta: HouseDelta?, val head: Boolean = true,
        /** Every side's heading, oldest first: the two sides of a Before / after, the points of a timeline. */
        val sides: List<HouseSide> = listOf(before, after)
    )

    /** What a before / after card shows of its group's comparison: [head] the side headings (side by side; stacked sides always have them), [chip] the change. */
    private class HouseRole(val head: Boolean, val chip: Boolean)

    /**
     * The cards of one group that are all housings read as one comparison: the headings of the two sides are drawn on the first of them (the sides
     * line up under them), and the change chip on the last card that has it, so no heading or chip repeats down the poster. Card order is list order.
     */
    private fun houseRoles(blocks: List<FlexBlock>, whole: FlexContent): Map<Int, HouseRole> {
        val out = HashMap<Int, HouseRole>()
        for (members in blocks.filter { it.enabled && it.isHousing && it.group != 0 }.groupBy { it.group }.values) {
            if (members.size < 2) continue
            val texts = members.map { flexPairDelta(it, whole)?.text }
            members.forEachIndexed { i, b ->
                out[b.id] = HouseRole(head = i == 0, chip = texts[i] != null && texts.drop(i + 1).none { it == texts[i] })
            }
        }
        return out
    }

    /** What the housing of [b] shows on each side, and the change between them. [ct] is the after side's content; the before side is the whole content's part for the card (null: nothing loaded). */
    private fun houseOf(c: Ctx, b: FlexBlock, ct: FlexContent): House {
        val link = b.pair?.link ?: FlexPairLink.AUTO
        val before = c.whole?.beforeFor(b.id)
        val role = c.housing[b.id]
        val delta = if (role?.chip == false) null else c.whole?.let { flexPairDelta(b, it) }?.let { HouseDelta(it.text.replace('-', '\u2212'), it.sign) }
        return House(
            sideOf(b), link,
            HouseSide(before?.kicker?.ifBlank { null } ?: FLEX_SIDE_BEFORE, before?.dateText.orEmpty(), before),
            HouseSide(ct.kicker.ifBlank { FLEX_SIDE_AFTER }, ct.dateText, ct),
            delta, role?.head ?: true
        )
    }

    private fun houseHeadPaint(c: Ctx): FlexTextPaint = c.kicker(size = roleSize(FlexRole.BODY))

    /** A thin line down the middle of the gap between two sides, in the style's separator colour (its outline colour when it draws lines, else the text colour faded). */
    private fun houseDivider(c: Ctx, x: Float, y: Float, length: Float) {
        if (c.dry || length <= 0f) return
        val st = c.st
        val line = st.panelBorderKind == BorderKind.LINE
        val t = if (line && st.panelBorderWidth > 0) st.panelBorderWidth.toFloat() else 2f
        drawRule(c, x - t / 2f, y, length, t, if (line) st.panelBorderColor else fadedBy(st.textColor, 0.25f), true)
    }

    private fun houseDatePaint(c: Ctx): FlexTextPaint = c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, 0.7f, role = FlexTextRole.LIST_DETAIL)

    /** How tall the heading over a side is: its label, the dates under it, and the room before the content. */
    private fun houseHeadFor(c: Ctx, h: House, stacked: Boolean): Float = if (stacked || h.head) houseHeadH(c, h) else 0f

    private fun houseHeadH(c: Ctx, h: House): Float {
        val dated = h.sides.any { it.date.isNotBlank() }
        return c.lineH(houseHeadPaint(c)) + (if (dated) 4f + c.lineH(houseDatePaint(c)) else 0f) + HOUSE_HEAD_GAP
    }

    /** How wide the heading label is: the least a side can be. The dates shrink to fit instead. */
    private fun houseHeadW(c: Ctx, h: House): Float {
        val p = houseHeadPaint(c)
        return h.sides.maxOf { c.width(c.text(FlexTextRole.KICKER, it.label), p) }
    }

    private fun houseChipH(c: Ctx): Float = c.lineH(c.ink(roleSize(FlexRole.BODY), true, c.st.textColor, role = FlexTextRole.STAT_LABEL)) + 2f * HOUSE_CHIP_PAD_Y

    /** The room the change chip takes under (or between) the sides, with its gap above. */
    private fun houseChipRow(c: Ctx, h: House): Float = if (h.delta == null) 0f else HOUSE_CHIP_GAP + houseChipH(c)

    /** The room between the two sides when one is under the other: the chip sits in it when there is one. */
    private fun houseBetween(c: Ctx, h: House): Float = if (h.delta == null) HOUSE_GAP else 2f * HOUSE_CHIP_GAP + houseChipH(c)

    /** A side's heading at ([x], [y]), [w] wide: its label over its dates; returns the heading's height. */
    private fun houseHead(c: Ctx, h: House, side: HouseSide, x: Float, y: Float, w: Float): Float {
        val total = houseHeadH(c, h)
        if (c.dry) return total
        val kp = houseHeadPaint(c)
        var top = y + c.line(c.text(FlexTextRole.KICKER, side.label), kp, x, y, FlexTextAlign.LEFT)
        if (side.date.isNotBlank()) {
            top += 4f
            val t = c.text(FlexTextRole.LIST_DETAIL, side.date)
            val dp0 = houseDatePaint(c)
            val tw = c.width(t, dp0)
            val dp = if (tw > w && w > 0f) FlexTextPaint(dp0).apply { textSize = max(textSize * 0.6f, textSize * w / tw) } else dp0
            c.line(t, dp, x, top, FlexTextAlign.LEFT)
        }
        return total
    }

    /** The muted note of a side with nothing to show. */
    private fun houseNoData(c: Ctx, x: Float, y: Float): Float {
        val p = c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, 0.55f, role = FlexTextRole.LIST_DETAIL)
        return c.line(c.text(FlexTextRole.LIST_DETAIL, "No data"), p, x, y, FlexTextAlign.LEFT)
    }

    private fun houseNoDataW(c: Ctx): Float =
        c.width(c.text(FlexTextRole.LIST_DETAIL, "No data"), c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, 0.55f, role = FlexTextRole.LIST_DETAIL))

    /** The change chip: a rounded pill in the colour of its direction with a small triangle and the change, centred in [x], [w] at [y]. */
    private fun houseChip(c: Ctx, d: HouseDelta, x: Float, y: Float, w: Float) {
        if (c.dry) return
        val color = if (d.dir > 0) HOUSE_UP else if (d.dir < 0) HOUSE_DOWN else c.st.textColor
        val p = c.ink(roleSize(FlexRole.BODY), true, color, if (d.dir == 0) 0.7f else 1f, role = FlexTextRole.STAT_LABEL)
        val t = c.tone(FlexTextRole.STAT_LABEL, d.text)
        val lineH = c.lineH(p)
        val tri = if (d.dir == 0) 0f else lineH * 0.4f
        val triGap = if (d.dir == 0) 0f else 8f
        val tw = c.width(t, p)
        val pillW = HOUSE_CHIP_PAD_X * 2f + tri + triGap + tw
        val pillH = lineH + 2f * HOUSE_CHIP_PAD_Y
        val px = x + (w - pillW) / 2f
        c.fill.argb = color
        c.fill.alpha255 = 44
        c.canvas.drawRoundRect(Rect(px, y, px + pillW, y + pillH), pillH / 2f, pillH / 2f, c.fill)
        var tx = px + HOUSE_CHIP_PAD_X
        if (d.dir != 0) {
            val mid = y + pillH / 2f
            val path = Path()
            if (d.dir > 0) { path.moveTo(tx, mid + tri / 2f); path.lineTo(tx + tri, mid + tri / 2f); path.lineTo(tx + tri / 2f, mid - tri / 2f) }
            else { path.moveTo(tx, mid - tri / 2f); path.lineTo(tx + tri, mid - tri / 2f); path.lineTo(tx + tri / 2f, mid + tri / 2f) }
            path.close()
            c.fill.argb = color
            c.fill.alpha255 = 255
            c.canvas.drawPath(path, c.fill)
            tx += tri + triGap
        }
        c.textAt(t, p, tx, y + HOUSE_CHIP_PAD_Y - p.ascent(), FlexTextAlign.LEFT)
    }

    /** A statistic housing: each side's own statistic block (null when a side has nothing), laid side by side or one under the other. */
    private class HouseStat(val house: House, val inners: List<StatBlock?>)

    /** A side's content as its card draws it inside the housing: the label and date are the heading's, so the card's own lines for them are left off, and so is a statistic's comparison note. */
    private fun houseInner(b: FlexBlock, side: FlexContent): FlexContent {
        // Metric change: a side is its value (the number and unit); its NOW label, earlier value and Change row are the heading's and the chip's.
        val metric = b.type == FlexBlockType.WORKOUT_STATS && b.stat == FlexWorkoutStat.METRIC
        if (!metric && side.kicker.isEmpty() && side.dateText.isEmpty() && side.stats.none { it.note.isNotBlank() }) return side
        val stats = if (metric) side.stats.take(1).map { it.copy(label = "", note = "") } else side.stats.map { it.copy(note = "") }
        return side.copy(kicker = "", dateText = "", stats = stats)
    }

    private fun houseStat(c: Ctx, b: FlexBlock, ct: FlexContent): StatBlock? {
        val h = houseOf(c, b, ct)
        // The change between the sides is the chip's: a statistic's own comparison note ("+3,400 vs last month") would say it twice and make one side taller.
        val inners = listOf(h.before, h.after).map { s ->
            s.ct?.let { side -> statBlock(c, h.block, houseInner(h.block, side)) }
        }
        if (inners.all { it == null }) return null
        return StatBlock(emptyList(), 1, house = HouseStat(h, inners))
    }

    private fun houseInnerCols(c: Ctx, inner: StatBlock?): Int = if (inner == null) 1 else statColumns(c, inner)[0]

    /** The layouts of a statistic housing, widest first: side by side and stacked, each with every column count the sides can take (the link fixes one of the two). */
    private fun houseColumns(c: Ctx, hs: HouseStat): IntArray {
        val most = hs.inners.maxOf { houseInnerCols(c, it) }
        val codes = ArrayList<Int>()
        for (n in most downTo 1) {
            if (hs.house.link != FlexPairLink.STACKED) codes += HOUSE_SIDE + n
            if (hs.house.link != FlexPairLink.SIDE_BY_SIDE) codes += n
        }
        // A layout that is no narrower and no shorter than another is never a better pick (side by side with one column each is as wide as, and taller than, the sides stacked with two): it goes.
        val sizes = codes.associateWith { houseStatSize(c, hs, it) }
        val kept = codes.filter { a -> codes.none { b -> b != a && sizes.getValue(b)[0] <= sizes.getValue(a)[0] && sizes.getValue(b)[1] <= sizes.getValue(a)[1] && (sizes.getValue(b)[0] < sizes.getValue(a)[0] || sizes.getValue(b)[1] < sizes.getValue(a)[1]) } }
        return kept.sortedByDescending { sizes.getValue(it)[0] }.toIntArray()
    }

    /** How wide a statistic housing must be at least in the layout [code] and how tall it is, at scale 1. */
    private fun houseStatSize(c: Ctx, hs: HouseStat, code: Int): FloatArray {
        val h = hs.house
        val stacked = code < HOUSE_SIDE
        val n = code % HOUSE_SIDE
        val sizes = hs.inners.map { inner ->
            if (inner == null) floatArrayOf(houseNoDataW(c), c.lineH(c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, role = FlexTextRole.LIST_DETAIL)))
            else statSize(c, inner, n.coerceIn(1, houseInnerCols(c, inner)))
        }
        val head = houseHeadFor(c, h, stacked)
        val sideW = max(sizes.maxOf { it[0] }, if (head > 0f) houseHeadW(c, h) else 0f)
        return if (stacked) floatArrayOf(sideW, 2f * head + sizes[0][1] + sizes[1][1] + houseBetween(c, h))
        else floatArrayOf(2f * sideW + HOUSE_GAP, head + max(sizes[0][1], sizes[1][1]) + houseChipRow(c, h))
    }

    /** A statistic housing [w] wide at ([x], [y]) in the layout the tile took (or the widest that fits when measuring); returns its height. */
    private fun houseStatDraw(c: Ctx, hs: HouseStat, x: Float, y: Float, w: Float): Float {
        val options = houseColumns(c, hs)
        val code = if (c.columns in options) c.columns else options.firstOrNull { houseStatSize(c, hs, it)[0] <= w + 0.5f } ?: options.last()
        val size = houseStatSize(c, hs, code)
        if (c.dry) return size[1]
        c.target = 0f
        val h = hs.house
        val stacked = code < HOUSE_SIDE
        val n = code % HOUSE_SIDE
        val head = houseHeadFor(c, h, stacked)
        val sides = listOf(h.before, h.after)
        val sizes = hs.inners.map { inner -> inner?.let { statSize(c, it, n.coerceIn(1, houseInnerCols(c, it))) } }
        fun inner(i: Int, sx: Float, sy: Float, sw: Float) {
            val block = hs.inners[i]
            if (block == null) { houseNoData(c, sx, sy); return }
            val columns = c.columns
            val even = c.even
            c.columns = n.coerceIn(1, houseInnerCols(c, block))
            c.even = false
            statDraw(c, block, sx, sy, sw)
            c.columns = columns
            c.even = even
        }
        if (!stacked) {
            val sw = (w - HOUSE_GAP) / 2f
            for (i in 0..1) {
                val sx = x + i * (sw + HOUSE_GAP)
                if (head > 0f) houseHead(c, h, sides[i], sx, y, sw)
                inner(i, sx, y + head, sw)
            }
            val tall = max(sizes[0]?.get(1) ?: 0f, sizes[1]?.get(1) ?: 0f)
            houseDivider(c, x + sw + HOUSE_GAP / 2f, y, head + tall)
            h.delta?.let { houseChip(c, it, x, y + head + tall + HOUSE_CHIP_GAP, w) }
        } else {
            if (head > 0f) houseHead(c, h, sides[0], x, y, w)
            inner(0, x, y + head, w)
            val h0 = sizes[0]?.get(1) ?: c.lineH(c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, role = FlexTextRole.LIST_DETAIL))
            val between = houseBetween(c, h)
            h.delta?.let { houseChip(c, it, x, y + head + h0 + HOUSE_CHIP_GAP, w) }
            val top = y + head + h0 + between
            if (head > 0f) houseHead(c, h, sides[1], x, top, w)
            inner(1, x, top + head, w)
        }
        return size[1]
    }

    /** A list housing (Exercises): two lists side by side when both fit their half without running over, else one under the other. */
    private fun houseTextStacked(c: Ctx, h: House, w: Float): Boolean {
        when (h.link) {
            FlexPairLink.SIDE_BY_SIDE -> return false
            FlexPairLink.STACKED -> return true
            FlexPairLink.AUTO -> Unit
        }
        val sw = (w - HOUSE_GAP) / 2f
        if (sw < 60f) return true
        val overflow = c.overflow
        val runt = c.runt
        c.overflow = 0f
        val heights = listOf(h.before, h.after).map { s -> s.ct?.let { c.measure { blockContent(c, h.block, it, 0f, 0f, sw) } } ?: 0f }
        val fits = c.overflow <= 0.5f
        val full = listOf(h.before, h.after).map { s -> s.ct?.let { c.measure { blockContent(c, h.block, it, 0f, 0f, w) } } ?: 0f }
        c.overflow = overflow
        c.runt = runt
        val sideBySide = houseHeadFor(c, h, false) + heights.max() + houseChipRow(c, h)
        val stacked = 2f * houseHeadH(c, h) + full.sum() + houseBetween(c, h)
        return !(fits && sideBySide <= stacked + 0.5f)
    }

    /** A list housing [w] wide at ([x], [y]); returns its height. */
    private fun houseText(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float {
        val h = houseOf(c, b, ct)
        val stacked = houseTextStacked(c, h, w)
        val head = houseHeadFor(c, h, stacked)
        val sides = listOf(h.before, h.after)
        val target = c.target
        c.target = 0f
        val even = c.even
        c.even = false
        fun inner(i: Int, sx: Float, sy: Float, sw: Float): Float {
            val content = sides[i].ct
            if (content == null || !content.has(h.block.type)) return houseNoData(c, sx, sy)
            return blockContent(c, h.block, houseInner(h.block, content), sx, sy, sw)
        }
        val out: Float
        if (!stacked) {
            val sw = (w - HOUSE_GAP) / 2f
            var tall = 0f
            for (i in 0..1) {
                val sx = x + i * (sw + HOUSE_GAP)
                if (head > 0f) houseHead(c, h, sides[i], sx, y, sw)
                tall = max(tall, inner(i, sx, y + head, sw))
            }
            houseDivider(c, x + sw + HOUSE_GAP / 2f, y, head + tall)
            h.delta?.let { houseChip(c, it, x, y + head + tall + HOUSE_CHIP_GAP, w) }
            out = head + tall + houseChipRow(c, h)
        } else {
            if (head > 0f) houseHead(c, h, sides[0], x, y, w)
            val h0 = inner(0, x, y + head, w)
            h.delta?.let { houseChip(c, it, x, y + head + h0 + HOUSE_CHIP_GAP, w) }
            val top = y + head + h0 + houseBetween(c, h)
            if (head > 0f) houseHead(c, h, sides[1], x, top, w)
            val h1 = inner(1, x, top + head, w)
            out = head + h0 + houseBetween(c, h) + head + h1
        }
        c.target = target
        c.even = even
        return out
    }

    /** The shape of one side of a graph or calendar housing (a graph reads the main window; the other side only differs in its dates). */
    private fun houseInnerShape(c: Ctx, h: House, ct: FlexContent): DrawableShape =
        drawableShape(c, h.block, ct)

    /**
     * The shape a graph or calendar housing asks for: two copies of the card's own shape plus the headings and the change chip, side by side
     * (wide) or one under the other (tall). With Auto both are possible, so the shape spans both and the cell it gets decides (see [houseDrawStacked]).
     */
    private fun houseShape(c: Ctx, b: FlexBlock, ct: FlexContent): DrawableShape {
        val h = houseOf(c, b, ct)
        val inner = houseInnerShape(c, h, ct)
        if (!inner.hasContent) return inner
        val k = scaleOf(c, b)
        val head = houseHeadH(c, h) * k
        val chip = houseChipRow(c, h) * k
        val between = houseBetween(c, h) * k
        val gap = HOUSE_GAP * k
        // A typical side width: the ratios of a housing depend on how big its sides are, so they are worked out at one that reads well.
        val w0 = max(inner.minW, 420f * k)
        val h0 = w0 / inner.ratio
        val side = (2f * w0 / (2f * w0 + gap)) * (h0 / (h0 + head + chip))
        val stack = 2f * h0 / (2f * h0 + 2f * head + between)
        val sbsRatio = 2f * inner.ratio * side
        val stkRatio = inner.ratio / 2f * stack
        val sbsMinW = 2f * inner.minW + gap
        val sbsMinH = inner.minH + head + chip
        val stkMinW = inner.minW
        val stkMinH = 2f * inner.minH + 2f * head + between
        val tallest = if (c.st.aspect.height > 0) c.st.aspect.height * 0.8f else Float.MAX_VALUE
        val most = max(min(inner.maxH * 2f + 2f * head + between, tallest), max(sbsMinH, stkMinH))
        return when (h.link) {
            FlexPairLink.SIDE_BY_SIDE -> DrawableShape(true, sbsRatio, inner.ratioMin * 2f * side, inner.ratioMax * 2f * side, sbsMinW, sbsMinH, inner.maxW, max(inner.maxH, sbsMinH), greedy = false, crops = false)
            FlexPairLink.STACKED -> DrawableShape(true, stkRatio, inner.ratioMin / 2f * stack, inner.ratioMax / 2f * stack, stkMinW, stkMinH, inner.maxW, most, greedy = false, crops = false)
            FlexPairLink.AUTO -> {
                // The least it reads at is the least of either layout along each side: the cell's width or height may be the short one, and the layout that suits it is chosen when it is drawn.
                DrawableShape(
                    true, sqrt(sbsRatio * stkRatio),
                    min(inner.ratioMin * 2f * side, inner.ratioMin / 2f * stack), max(inner.ratioMax * 2f * side, inner.ratioMax / 2f * stack),
                    min(sbsMinW, stkMinW), min(sbsMinH, stkMinH), inner.maxW, most, greedy = false, crops = false
                )
            }
        }
    }

    /**
     * Whether a graph or calendar housing [w] by [h] (the block's own units) puts its sides one under the other. A fixed link is kept; Auto takes
     * the layout whose sides can still be read (they reach the card's least size) and, of those, the one whose sides keep the card's own shape best.
     */
    private fun houseDrawStacked(c: Ctx, b: FlexBlock, h: House, inner: DrawableShape, w: Float, tall: Float): Boolean {
        when (h.link) {
            FlexPairLink.SIDE_BY_SIDE -> return false
            FlexPairLink.STACKED -> return true
            FlexPairLink.AUTO -> Unit
        }
        val k = scaleOf(c, b)
        val sbsW = (w - HOUSE_GAP) / 2f
        val sbsH = tall - houseHeadFor(c, h, false) - houseChipRow(c, h)
        val stkH = (tall - 2f * houseHeadH(c, h) - houseBetween(c, h)) / 2f
        fun reads(sw: Float, sh: Float) = sw >= inner.minW / k - 0.5f && sh >= inner.minH / k - 0.5f
        fun off(sw: Float, sh: Float) = if (sw <= 0f || sh <= 0f) Float.MAX_VALUE else abs(ln(sw / sh / inner.ratio))
        val sbsReads = reads(sbsW, sbsH)
        val stkReads = reads(w, stkH)
        if (sbsReads != stkReads) return stkReads
        return off(w, stkH) < off(sbsW, sbsH)
    }

    /** A graph or calendar housing in its tile, [w] by [tall] in the block's own units. */
    private fun drawHouseDrawable(c: Ctx, b: FlexBlock, ct: FlexContent, w: Float, tall: Float) {
        val h = houseOf(c, b, ct)
        val inner = houseInnerShape(c, h, ct)
        val stacked = houseDrawStacked(c, b, h, inner, w, tall)
        val head = houseHeadFor(c, h, stacked)
        val sides = listOf(h.before, h.after)
        val sw: Float
        val sh: Float
        val at: List<FloatArray>
        if (!stacked) {
            sw = (w - HOUSE_GAP) / 2f
            sh = (tall - head - houseChipRow(c, h)).coerceAtLeast(1f)
            at = listOf(floatArrayOf(0f, 0f), floatArrayOf(sw + HOUSE_GAP, 0f))
        } else {
            sw = w
            sh = ((tall - 2f * head - houseBetween(c, h)) / 2f).coerceAtLeast(1f)
            at = listOf(floatArrayOf(0f, 0f), floatArrayOf(0f, head + sh + houseBetween(c, h)))
        }
        for (i in 0..1) {
            val (sx, sy) = at[i]
            if (head > 0f) houseHead(c, h, sides[i], sx, sy, sw)
            val side = sides[i]
            val canvas = c.canvas
            val fieldX = c.fieldX
            val fieldY = c.fieldY
            val fieldW = c.fieldW
            val fieldH = c.fieldH
            canvas.save()
            canvas.translate(sx, sy + head)
            c.enter(sx, sy + head, 1f)
            canvas.clipRect(0f, 0f, sw, sh)
            val content = side.ct
            if (content == null) {
                c.panelRect(0f, 0f, sw, sh)
                houseNoData(c, c.panelPad(), c.panelPad())
            } else if (b.type == FlexBlockType.GRAPH) graph(c, h.block, content, sw, sh)
            else calendar(c, h.block, content, sw, sh)
            canvas.restore()
            c.fieldX = fieldX
            c.fieldY = fieldY
            c.fieldW = fieldW
            c.fieldH = fieldH
        }
        h.delta?.let { houseChip(c, it, 0f, head + sh + HOUSE_CHIP_GAP, w) }
    }

    // -----------------------------------------------------------------------------------------
    // Before / after container (FlexBlockType.COMPARE)
    //
    // A container is one statistic-class tile that draws the cards inside it (FlexBlock.parent = its id) once for each of its points in time
    // (FlexPair.points): two for Before / after (the before side and the after side), up to four for a timeline, oldest first. The cards are in
    // rows that line up across the points, under one heading row with their labels and dates. The cards inside never get a tile of
    // their own (see [shows]); each is drawn as the card it is (its own type, stat, variant, limit ...) with the container's windows.
    // Side by side the tile has a column for each point (a timeline with more points than the poster has columns for, see
    // [flexMaxPointColumns], is never side by side); stacked it is the points' blocks one under another with the change chips just above the
    // newest. A graph set to overlay draws one chart across the full width with every window on it. Which of the two layouts (and how many
    // columns the numbers take) is one of the tile's layout codes, so the layout engine picks it as it picks a statistic's columns: the one
    // that keeps the tile biggest.
    // -----------------------------------------------------------------------------------------

    /** The cards inside each Before / after container that is on: enabled cards whose container is an enabled one, in card order (a container never holds a container). */
    private fun kidsOf(blocks: List<FlexBlock>): Map<Int, List<FlexBlock>> {
        val on = blocks.filter { it.enabled && it.type == FlexBlockType.COMPARE && it.parent == 0 }.map { it.id }.toSet()
        if (on.isEmpty()) return emptyMap()
        return blocks.filter { it.enabled && it.parent in on && it.type != FlexBlockType.COMPARE }.groupBy { it.parent }
    }

    /** The space between two rows, the width a picture / chart / calendar side is designed at (side by side, stacked), and the shapes of the drawable rows (design pixels). */
    private const val CMP_ROW_GAP = 20f
    private const val CMP_SIDE_W = 480f
    private const val CMP_STACK_W = 600f
    private const val CMP_OVERLAY_RATIO = 2.4f
    private const val CMP_PHOTO_LEAST = 240f
    private const val CMP_PHOTO_MOST = 600f
    private const val CMP_DRAW_MOST = 640f
    private const val CMP_DRAWABLE_LEAST = 160f
    private const val CMP_NEED_MOST = 600f
    private const val CMP_STACK_SHARE = 0.28f

    /**
     * One card inside a container. [b] is the card as one side draws it (no pair, one window of the container's span); [both] a graph that draws
     * all the windows on one chart (the card with the comparison kept), else null. [sides] are its points' content, oldest first (null: nothing
     * loaded; two for Before / after, see [FlexPair.points]), [inner] a statistic's blocks, one per point (null when a point has nothing), [shape] a
     * drawable's shape and [delta] the change chip (oldest to newest).
     */
    private class CmpKid(
        val id: Int,
        val b: FlexBlock,
        val both: FlexBlock?,
        val sides: List<FlexContent?>,
        val inner: List<StatBlock?>,
        val shape: DrawableShape?,
        val delta: HouseDelta?
    ) {
        val cls: FlexBlockClass get() = b.type.blockClass
        val overlay: Boolean get() = both != null

        /** The point before the newest (the BEFORE side of a Before / after). */
        val before: FlexContent? get() = sides[sides.size - 2]

        /** The newest point (the AFTER side). */
        val after: FlexContent? get() = sides.last()
    }

    /** A container as it is laid out: the heading's sides ([head]) and its cards. [sizes] keeps the size of each layout code. [points] is how many points in time it shows ([FlexPair.points]). */
    private class CmpStat(val head: House, val kids: List<CmpKid>, val points: Int = FLEX_POINTS_MIN) {
        val sizes = HashMap<Int, FloatArray>()
    }

    /** [CmpPart.side] of a part that spans every side (an overlay chart); the others are the point's place, 0 the oldest. */
    private const val CMP_ACROSS = 99

    /** One place in a container's layout: a card's side ([side], 0 the oldest point, or [CMP_ACROSS]) or, with no card, a side's heading. Design pixels from the container's top left. */
    private class CmpPart(val kid: CmpKid?, val side: Int, val x: Float, val y: Float, val w: Float, val h: Float)

    private class CmpChip(val kid: CmpKid, val y: Float)

    private class CmpPlan(val parts: List<CmpPart>, val chips: List<CmpChip>, val w: Float, val height: Float)

    /** The container [b] as a statistic: null when nothing inside it has anything to show. */
    private fun compareStat(c: Ctx, b: FlexBlock, @Suppress("UNUSED_PARAMETER") ct: FlexContent): CmpStat? {
        val whole = c.whole ?: return null
        val inside = c.kids[b.id].orEmpty()
        if (inside.isEmpty()) return null
        // The labels follow the container's time while Auto is on; the change chips are the pair's switch alone (the container's own flag is not read).
        val bySession = inside.any { it.showsSession }
        val pair = (b.pair ?: FlexPair()).withAutoLabels(b.time, bySession)
        val chips = pair.showChange
        val points = pair.points.coerceIn(FLEX_POINTS_MIN, FLEX_POINTS_MAX)
        val kids = ArrayList<CmpKid>()
        for (card in inside) {
            val full = card.asInside(b)
            val one = full.copy(pair = null, time = full.time.sideTime())
            val after = whole.parts[card.id]
            val before = whole.beforeFor(card.id)
            if (after == null && before == null && !whole.has(card.type)) continue
            val shown = after ?: whole
            val cls = card.type.blockClass
            val overlay = pair.overlayGraphs && card.type == FlexBlockType.GRAPH
            val both = if (overlay) full.copy(pair = null) else null
            // The points, oldest first: the earlier points of a timeline (point 2 and more), the before side, the after side.
            val sides = (points - 1 downTo 0).map { k -> if (k == 0) shown else if (k == 1) before else whole.pointFor(card.id, k) }
            val shape = if (cls == FlexBlockClass.DRAWABLE) drawableShape(c, both ?: one, shown.takeIf { it.has(card.type) } ?: before ?: shown, points) else null
            if (shape != null && !shape.hasContent) continue
            if (cls != FlexBlockClass.DRAWABLE && sides.none { it?.has(card.type) == true }) continue
            val inner = sides.map { s -> if (cls == FlexBlockClass.STATISTIC && s != null && s.has(card.type)) statBlock(c, one, houseInner(one, s)) else null }
            if (cls == FlexBlockClass.STATISTIC && inner.all { it == null }) continue
            val delta = if (chips) flexPairDelta(full, whole, points - 1)?.let { HouseDelta(it.text.replace('-', '−'), it.sign) } else null
            kids += CmpKid(card.id, one, both, sides, inner, shape, delta)
        }
        if (kids.isEmpty()) return null
        // One chip for the same change: it stays on the last card that has it (as the grouped housings of a poster do).
        val texts = kids.map { it.delta?.text }
        val single = kids.mapIndexed { i, k -> if (k.delta != null && texts.drop(i + 1).none { it == texts[i] }) k else CmpKid(k.id, k.b, k.both, k.sides, k.inner, k.shape, null) }
        // The labels and dates of the points, oldest first (a date the container has none of is the first a card inside has).
        val labels = pair.pointLabels(b.time, bySession)
        val heads = (points - 1 downTo 0).mapIndexed { i, k ->
            val own = whole.pointFor(b.id, k)
            val date = own?.dateText?.takeIf { it.isNotBlank() } ?: kids.firstNotNullOfOrNull { it.sides[i]?.dateText?.takeIf { d -> d.isNotBlank() } }.orEmpty()
            HouseSide(labels.getOrElse(i) { "" }.ifBlank { if (k == 0) FLEX_SIDE_AFTER else FLEX_SIDE_BEFORE }.uppercase(), date, null)
        }
        val head = House(b, pair.link, heads[heads.size - 2], heads.last(), null, true, heads)
        c.tile = b.type
        return CmpStat(head, single, points)
    }

    /** Runs [body] with the settings of card [kid] (its type, its alignment, no even spreading, no trimming); the container's own are put back after. */
    private inline fun <T> cmpKid(c: Ctx, kid: CmpKid, body: () -> T): T {
        val tile = c.tile
        val align = c.align
        val even = c.even
        val keep = c.keep
        val columns = c.columns
        c.tile = kid.b.type
        c.align = kid.b.hAlign
        c.even = false
        c.keep = Int.MAX_VALUE
        try {
            return body()
        } finally {
            c.tile = tile
            c.align = align
            c.even = even
            c.keep = keep
            c.columns = columns
        }
    }

    private fun cmpNoDataH(c: Ctx): Float = c.lineH(c.ink(roleSize(FlexRole.BODY), false, c.st.textColor, role = FlexTextRole.LIST_DETAIL))

    /** How tall the list-like card [kid] is for [side] [w] wide (inside [cmpKid]). */
    private fun cmpTextH(c: Ctx, kid: CmpKid, side: FlexContent?, w: Float): Float {
        if (side == null || !side.has(kid.b.type)) return cmpNoDataH(c)
        return c.measure { blockContent(c, kid.b, houseInner(kid.b, side), 0f, 0f, w) }
    }

    /** How wide the list-like card [kid] must be at least for no word to break or run over (inside [cmpKid]). */
    private fun cmpNeedW(c: Ctx, kid: CmpKid): Float {
        val overflow = c.overflow
        val runt = c.runt
        var need = 60f
        for (side in kid.sides) {
            if (side == null || !side.has(kid.b.type)) continue
            var w = 60f
            for (i in 0 until 24) {
                c.overflow = 0f
                c.measure { blockContent(c, kid.b, houseInner(kid.b, side), 0f, 0f, w) }
                val o = c.overflow
                if (o <= 0.5f) break
                w += o + 1f
                if (w >= CMP_NEED_MOST) {
                    w = CMP_NEED_MOST
                    break
                }
            }
            need = max(need, w)
        }
        c.overflow = overflow
        c.runt = runt
        return need
    }

    /** The height of a drawable row [w] wide: its shape's, held to what reads (a picture to its own range, a chart or calendar to its least height and a tall most). */
    private fun cmpShapeH(c: Ctx, kid: CmpKid, w: Float, tight: Boolean): Float {
        val s = kid.shape ?: return 0f
        val k = scaleOf(c, kid.b).coerceAtLeast(0.01f)
        val picture = kid.b.type == FlexBlockType.PHOTO || kid.b.type == FlexBlockType.MODEL
        val ratio = if (kid.overlay) CMP_OVERLAY_RATIO else s.ratio.coerceAtLeast(0.2f)
        val raw = w / ratio
        // A side that has the whole width (stacked) would otherwise be as tall as it is wide: its height is held to a share of the card's, so two sides and the cards between still fit.
        val most = if (tight && c.st.aspect.height > 0) c.st.aspect.height * CMP_STACK_SHARE else Float.MAX_VALUE
        if (picture) return raw.coerceIn(CMP_PHOTO_LEAST, max(CMP_PHOTO_LEAST, min(CMP_PHOTO_MOST, most)))
        val least = s.minH / k
        return raw.coerceIn(least, max(least, min(min(s.maxH / k, CMP_DRAW_MOST), most)))
    }

    /**
     * How tall card [kid]'s row is when its sides are [w] wide and a statistic takes [n] columns (the taller of its two sides). A chart, calendar or
     * picture is as tall as its shape asks at [design], the width the layout was sized at (not at [w], so a tile drawn wider than its layout keeps the
     * height it was measured at), and [grow] more.
     */
    private fun cmpRowH(c: Ctx, kid: CmpKid, n: Int, w: Float, design: Float, grow: Float, tight: Boolean = false): Float = cmpKid(c, kid) {
        when (kid.cls) {
            FlexBlockClass.STATISTIC -> kid.inner.maxOf { s -> if (s == null) cmpNoDataH(c) else statSize(c, s, n.coerceIn(1, houseInnerCols(c, s)))[1] }
            FlexBlockClass.DRAWABLE -> cmpShapeH(c, kid, design, tight) + grow
            else -> kid.sides.maxOf { cmpTextH(c, kid, it, w) }
        }
    }

    /** How wide card [kid]'s side must be at least. */
    private fun cmpColW(c: Ctx, kid: CmpKid, n: Int): Float = cmpKid(c, kid) {
        when (kid.cls) {
            FlexBlockClass.STATISTIC -> kid.inner.maxOf { s -> if (s == null) houseNoDataW(c) else statSize(c, s, n.coerceIn(1, houseInnerCols(c, s)))[0] }
            FlexBlockClass.DRAWABLE -> ((kid.shape?.minW ?: 0f) / scaleOf(c, kid.b).coerceAtLeast(0.01f)).coerceAtLeast(CMP_DRAWABLE_LEAST)
            else -> cmpNeedW(c, kid)
        }
    }

    /** The least width a container is laid out in for the layout [code] (see [HOUSE_SIDE]). */
    private fun cmpMinW(c: Ctx, cs: CmpStat, code: Int): Float {
        val stacked = code < HOUSE_SIDE
        val n = code % HOUSE_SIDE
        var side = houseHeadW(c, cs.head)
        var full = 0f
        var drawn = false
        for (kid in cs.kids) {
            val w = cmpColW(c, kid, n)
            if (kid.overlay) full = max(full, w) else {
                side = max(side, w)
                if (kid.cls == FlexBlockClass.DRAWABLE) drawn = true
            }
        }
        // Charts, calendars and pictures are designed at a width that reads, so the layout is never narrower than that.
        if (drawn) side = max(side, if (stacked) CMP_STACK_W else CMP_SIDE_W)
        val pts = cs.points.toFloat()
        return if (stacked) max(side, full) else max(pts * side + (pts - 1f) * HOUSE_GAP, full)
    }

    /** How many rows of a container in layout [code] are a chart, calendar or picture: the rows that take the room a stretched tile has over its content. */
    private fun cmpGrowers(cs: CmpStat, code: Int): Int =
        cs.kids.filter { it.cls == FlexBlockClass.DRAWABLE }.sumOf { k -> (if (k.overlay || code >= HOUSE_SIDE) 1 else cs.points).toInt() }

    /**
     * Where everything of container [cs] sits in layout [code] when it is [w] wide. [design] is the width the layout was sized at ([cmpMinW]); the
     * rows of charts, calendars and pictures are [grow] taller each (a stretched tile shares its spare height between them).
     */
    private fun cmpPlan(c: Ctx, cs: CmpStat, code: Int, w: Float, design: Float = w, grow: Float = 0f): CmpPlan {
        val stacked = code < HOUSE_SIDE
        val n = code % HOUSE_SIDE
        val head = houseHeadH(c, cs.head)
        val chipH = houseChipH(c)
        val parts = ArrayList<CmpPart>()
        val chips = ArrayList<CmpChip>()
        var y: Float
        val points = cs.points
        if (!stacked) {
            val pts = points.toFloat()
            val sw = (w - (pts - 1f) * HOUSE_GAP) / pts
            for (i in 0 until points) parts += CmpPart(null, i, i * (sw + HOUSE_GAP), 0f, sw, head)
            y = head
            for (kid in cs.kids) {
                if (kid.overlay) {
                    val h = cmpRowH(c, kid, n, w, design, grow)
                    parts += CmpPart(kid, CMP_ACROSS, 0f, y, w, h)
                    y += h
                } else {
                    val h = cmpRowH(c, kid, n, sw, (design - (pts - 1f) * HOUSE_GAP) / pts, grow)
                    for (i in 0 until points) parts += CmpPart(kid, i, i * (sw + HOUSE_GAP), y, sw, h)
                    y += h
                }
                if (kid.delta != null) {
                    chips += CmpChip(kid, y + HOUSE_CHIP_GAP)
                    y += HOUSE_CHIP_GAP + chipH
                }
                y += CMP_ROW_GAP
            }
            y -= CMP_ROW_GAP
        } else {
            val flat = cs.kids.filter { !it.overlay }
            val rows = flat.map { cmpRowH(c, it, n, w, design, grow, tight = true) }
            y = 0f
            for (i in 0 until points) {
                parts += CmpPart(null, i, 0f, y, w, head)
                y += head
                flat.forEachIndexed { j, kid ->
                    parts += CmpPart(kid, i, 0f, y, w, rows[j])
                    y += rows[j] + if (j < flat.size - 1) CMP_ROW_GAP else 0f
                }
                if (i == points - 2) {
                    // The changes sit between the two last blocks (the only two of a Before / after), just above the newest.
                    val changes = flat.filter { it.delta != null }
                    if (changes.isEmpty()) y += HOUSE_GAP else {
                        y += HOUSE_CHIP_GAP
                        for (kid in changes) {
                            chips += CmpChip(kid, y)
                            y += chipH + HOUSE_CHIP_GAP
                        }
                    }
                } else if (i < points - 1) y += HOUSE_GAP     // the blocks of a timeline's earlier points
            }
            for (kid in cs.kids.filter { it.overlay }) {
                y += CMP_ROW_GAP
                val h = cmpRowH(c, kid, n, w, design, grow)
                parts += CmpPart(kid, CMP_ACROSS, 0f, y, w, h)
                y += h
                if (kid.delta != null) {
                    chips += CmpChip(kid, y + HOUSE_CHIP_GAP)
                    y += HOUSE_CHIP_GAP + chipH
                }
            }
        }
        return CmpPlan(parts, chips, w, y)
    }

    /** How wide a container must be at least in layout [code] and how tall it is there, at scale 1. */
    private fun cmpSize(c: Ctx, cs: CmpStat, code: Int): FloatArray = cs.sizes.getOrPut(code) {
        val w = cmpMinW(c, cs, code)
        floatArrayOf(w, cmpPlan(c, cs, code, w).height)
    }

    /** The spare height a stretched tile ([tall] high, in the container's units) gives each growing row in layout [code]: 0 when nothing grows or the tile is no taller than its content. */
    private fun cmpGrow(c: Ctx, cs: CmpStat, code: Int, tall: Float): Float {
        val n = cmpGrowers(cs, code)
        return if (n == 0) 0f else max(0f, tall - cmpSize(c, cs, code)[1]) / n
    }

    /** The layout codes of a container, widest first: side by side and stacked, each with every column count its numbers can take (the link fixes one of the two). */
    private fun cmpColumns(c: Ctx, cs: CmpStat): IntArray {
        val most = cs.kids.maxOf { k -> k.inner.maxOfOrNull { houseInnerCols(c, it) } ?: 1 }
        // Stacked has the cards of a side under each other; a container of nothing but overlay charts has no sides to stack.
        val stacks = cs.kids.any { !it.overlay }
        // A timeline with more points than the poster has columns for (see [flexMaxPointColumns]) is never side by side: its points sit one under another.
        val sideOk = !stacks || cs.points <= flexMaxPointColumns(c.st.aspect)
        val link = if (sideOk) cs.head.link else FlexPairLink.STACKED
        val codes = ArrayList<Int>()
        for (n in most downTo 1) {
            if (link != FlexPairLink.STACKED || !stacks) codes += HOUSE_SIDE + n
            if (link != FlexPairLink.SIDE_BY_SIDE && stacks) codes += n
        }
        // A layout that is no narrower and no shorter than another is never a better pick.
        val sizes = codes.associateWith { cmpSize(c, cs, it) }
        val kept = codes.filter { a -> codes.none { b -> b != a && sizes.getValue(b)[0] <= sizes.getValue(a)[0] && sizes.getValue(b)[1] <= sizes.getValue(a)[1] && (sizes.getValue(b)[0] < sizes.getValue(a)[0] || sizes.getValue(b)[1] < sizes.getValue(a)[1]) } }
        return kept.sortedByDescending { sizes.getValue(it)[0] }.toIntArray()
    }

    /** The layout a container takes in [w]: the code its tile took ([columns]), else the widest that fits. */
    private fun cmpCode(c: Ctx, cs: CmpStat, columns: Int, w: Float): Int {
        val options = cmpColumns(c, cs)
        return if (columns in options) columns else options.firstOrNull { cmpSize(c, cs, it)[0] <= w + 0.5f } ?: options.last()
    }

    /** A container [w] wide at ([x], [y]) in the layout its tile took (or the widest that fits when measuring); returns its height. */
    private fun cmpDraw(c: Ctx, cs: CmpStat, x: Float, y: Float, w: Float): Float {
        val code = cmpCode(c, cs, c.columns, w)
        val size = cmpSize(c, cs, code)
        if (c.dry) return size[1]
        val grow = cmpGrow(c, cs, code, c.target)
        c.target = 0f
        val n = code % HOUSE_SIDE
        val plan = cmpPlan(c, cs, code, w.coerceAtLeast(1f), size[0], grow)
        val sides = cs.head.sides
        for (p in plan.parts) {
            val kid = p.kid
            if (kid == null) houseHead(c, cs.head, sides[p.side], x + p.x, y + p.y, p.w) else cmpKidDraw(c, kid, p, n, x + p.x, y + p.y)
        }
        // Side by side, a thin line runs down the gap between neighbouring sides, over the rows they share (not the change chips, which sit across all).
        for (right in plan.parts.filter { it.kid == null && it.side >= 1 && it.x > 0f }) {
            houseDivider(c, x + right.x - HOUSE_GAP / 2f, y, plan.parts.filter { it.side != CMP_ACROSS }.maxOf { it.y + it.h })
        }
        for (chip in plan.chips) chip.kid.delta?.let { houseChip(c, it, x, y + chip.y, plan.w) }
        return size[1]
    }

    /** Card [kid]'s side [p] of a container at ([x], [y]): the card as it is, drawn as tall as its row. */
    private fun cmpKidDraw(c: Ctx, kid: CmpKid, p: CmpPart, n: Int, x: Float, y: Float) = cmpKid(c, kid) {
        // A part across every side (an overlay chart) reads the newest point's content.
        val at = if (p.side == CMP_ACROSS) kid.sides.lastIndex else p.side
        val side = kid.sides[at]
        when (kid.cls) {
            FlexBlockClass.STATISTIC -> {
                val inner = kid.inner[at]
                if (inner == null) houseNoData(c, x, y) else {
                    c.columns = n.coerceIn(1, houseInnerCols(c, inner))
                    c.target = p.h
                    statDraw(c, inner, x, y, p.w)
                    c.target = 0f
                }
            }
            FlexBlockClass.DRAWABLE -> cmpDrawable(c, kid, p, side, x, y)
            else -> if (side == null || !side.has(kid.b.type)) houseNoData(c, x, y) else {
                c.target = p.h
                blockContent(c, kid.b, houseInner(kid.b, side), x, y, p.w)
                c.target = 0f
            }
        }
    }

    /** A chart, calendar or picture of a container, its side [p] at ([x], [y]); a side with nothing loaded is a muted panel. */
    private fun cmpDrawable(c: Ctx, kid: CmpKid, p: CmpPart, side: FlexContent?, x: Float, y: Float) {
        val canvas = c.canvas
        val fieldX = c.fieldX
        val fieldY = c.fieldY
        val fieldW = c.fieldW
        val fieldH = c.fieldH
        canvas.save()
        canvas.translate(x, y)
        c.enter(x, y, 1f)
        canvas.clipRect(0f, 0f, p.w, p.h)
        val picture = kid.b.type == FlexBlockType.PHOTO || kid.b.type == FlexBlockType.MODEL
        if (side == null || picture && !kid.b.isEmptyPhoto() && photoBitmap(c, kid.b, side) == null) {
            c.panelRect(0f, 0f, p.w, p.h)
            houseNoData(c, c.panelPad(), c.panelPad())
        } else if (kid.both != null) graph(c, kid.both, side, p.w, p.h, kid.before, kid.sides.dropLast(2).reversed())
        else drawDrawable(c, kid.b, side, p.w, p.h)
        canvas.restore()
        c.fieldX = fieldX
        c.fieldY = fieldY
        c.fieldW = fieldW
        c.fieldH = fieldH
    }

    /**
     * Where each card inside container [b] sits in its tile (card pixels): the tile [tw] by [th] at ([tx], [ty]) took layout [fit]. A card side by
     * side is one rectangle across both sides, change chip included; stacked it is one for each side.
     */
    private fun cmpKidBoxes(c: Ctx, cs: CmpStat, b: FlexBlock, tx: Float, ty: Float, tw: Float, th: Float, fit: TileFit, tail: Float): List<FlexKidBox> {
        val k = scaleOf(c, b)
        val s = fit.scale
        val unit = k * s
        val code = cmpCode(c, cs, fit.columns, tw / unit)
        // A stretched tile (see [STRETCH_ROOM_CMP]) gave its spare height to the rows of charts, calendars and pictures.
        val grow = if (th > fit.h + 0.5f) cmpGrow(c, cs, code, (th - fit.inset - tail) / unit) else 0f
        val plan = cmpPlan(c, cs, code, tw / unit, cmpSize(c, cs, code)[0], grow)
        val room = th - fit.inset - tail
        val drawn = fit.h - fit.inset - tail
        val top = ty + fit.inset + when (b.vAlign) {
            FlexVAlign.TOP -> 0f
            FlexVAlign.CENTER -> (room - drawn) / 2f
            FlexVAlign.BOTTOM -> room - drawn
        }.coerceAtLeast(0f)
        val chipH = houseChipH(c)
        val stacked = code < HOUSE_SIDE
        val out = ArrayList<FlexKidBox>()
        for (kid in cs.kids) {
            val mine = plan.parts.filter { it.kid === kid }
            if (mine.isEmpty()) continue
            val chip = plan.chips.firstOrNull { it.kid === kid }
            val rects = ArrayList<Rect>()
            fun rect(l: Float, t: Float, r: Float, bt: Float) = Rect(tx + l * unit, top + t * unit, tx + r * unit, top + bt * unit)
            if (stacked && !kid.overlay) for (p in mine) rects += rect(p.x, p.y, p.x + p.w, p.y + p.h)
            else {
                val bottom = if (chip != null && !stacked) chip.y + chipH else mine.maxOf { it.y + it.h }
                rects += rect(mine.minOf { it.x }, mine.minOf { it.y }, mine.maxOf { it.x + it.w }, bottom)
            }
            out += FlexKidBox(kid.id, rects)
        }
        return out
    }

    // -----------------------------------------------------------------------------------------
    // Titles and text
    // -----------------------------------------------------------------------------------------

    /** The design size of a title card's title: Standard is the title role, Huge a quarter bigger, Compact the statistic role. */
    private fun titleSize(b: FlexBlock): Float = roleSize(titleRole(b))

    /** A title card's title in card pixels at the standard module size. */
    private fun titleRole(b: FlexBlock): Float = when (b.variant) {
        1 -> FlexRole.TITLE * 1.25f
        2 -> FlexRole.STAT
        else -> FlexRole.TITLE
    }

    /**
     * How much of its role size a header's title is drawn at in a box [w] wide: the biggest of [FlexRole.TITLE_STEPS]
     * (none that would put the title below the statistic role) at which it takes two lines at most and its longest
     * word fits, the smallest step when none does. The kicker and the subtitle do not follow it, they stay at the
     * body role.
     */
    private fun titleStep(c: Ctx, b: FlexBlock, shown: CharSequence, w: Float): Float {
        val least = max(FlexRole.STAT, c.kit.heroFloor) - 0.5f
        val all = FlexRole.TITLE_STEPS.filter { titleRole(b) * it >= least }.ifEmpty { listOf(1f) }
        val steps = all.filter { it <= c.kit.titleCap + 0.001f }.ifEmpty { listOf(all.last()) }
        val words = shown.split(' ', '\n', '\t')
        val fm = shown as? FormattedText
        // The tag lines of a corners template are not lines of the title, and small tags are no words of its size.
        val tagLines = fm?.tagLines ?: 0
        val overflow = c.overflow
        val runt = c.runt
        // Every step that keeps to two lines with its words whole is priced: what it gives up of the biggest one's size, plus
        // [RUNT_STEP] per unit of runt (a few words alone on the last line), so a slightly smaller step that avoids a runt wins.
        // A smaller step is never taller, so this cannot cost a clip. The biggest step wins ties.
        var step = steps.last()
        var cheapest = Float.MAX_VALUE
        for (candidate in steps) {
            val paint = c.ink(titleSize(b) * candidate, true, c.st.textColor, role = FlexTextRole.TITLE)
            val wordsFit = if (fm != null && fm.hasSmall) fm.widestWord(paint) <= w + 0.5f else words.none { paint.measureText(it) > w + 0.5f }
            if (!wordsFit) continue
            val laid = c.layout(shown, paint, w, false, strategy = FlexBreak.BALANCED)
            if (laid.layout.lineCount - tagLines > 2) continue
            val price = (steps.first() - candidate) + RUNT_STEP * laid.runt
            if (price < cheapest - 0.0001f) {
                cheapest = price
                step = candidate
            }
        }
        c.overflow = overflow
        c.runt = runt
        return step
    }

    private fun header(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float {
        val st = c.st
        val title = c.tokens.resolve(b.text).ifBlank { ct.title }
        var h = 0f
        if (ct.kicker.isNotBlank()) {
            h += c.para(c.text(FlexTextRole.KICKER, ct.kicker.uppercase()), c.ink(roleSize(FlexRole.BODY), true, st.accent, 1f, 0.12f, FlexTextRole.KICKER), x, y + h, w)
            h += 16f
        }
        if (title.isNotBlank()) {
            val shown = c.text(FlexTextRole.TITLE, title)
            val step = titleStep(c, b, shown, w)
            // A word too long for the box at the smallest step is broken across lines, the tile is not shrunk for it.
            val overflow = c.overflow
            h += c.para(shown, c.ink(titleSize(b) * step, true, st.textColor, role = FlexTextRole.TITLE), x, y + h, w, strategy = FlexBreak.BALANCED)
            c.overflow = overflow
        }
        // The subtitle and the date are two kinds of text, so each gets its own format before they are joined.
        val subP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.7f, role = FlexTextRole.SUBTITLE)
        // A subtitle that is too wide for one line breaks at its dots (the dot is dropped there), never with a dot at a line's end.
        val subT = ct.subtitle.takeIf { it.isNotBlank() }?.let { c.text(FlexTextRole.SUBTITLE, dotBreaks(it, subP, w)) }
        val dateT = ct.dateText.takeIf { b.flag && it.isNotBlank() }?.let { c.text(FlexTextRole.DATE, it) }
        // A date that would wrap after the subtitle goes under it instead.
        val apart = subT != null && dateT != null && c.width(subT, subP) + c.width("  ·  ", subP) + c.width(dateT, subP) > w
        if (dateT != null && subT != null && ((subT is FormattedText && subT.tagLines > 0) || apart)) {
            // A subtitle with its tags in the corners has lines of its own, so the date goes under it, not after it.
            h += 12f
            h += c.para(subT, subP, x, y + h, w)
            h += 8f
            h += c.para(dateT, c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.7f, role = FlexTextRole.DATE), x, y + h, w)
            return h
        }
        val sub = c.join("  ·  ", subT, dateT)
        if (sub.isNotBlank()) {
            h += 12f
            h += c.para(sub, subP, x, y + h, w)
        }
        return h
    }

    // ---- Exercises (a finished workout) ----

    /** The gap between the columns of a table of sets or of a row pair, and the least between spread columns. */
    private const val COLUMN_GAP = 20f

    /**
     * [n] entries one under the other, [natural] apart, the first at [top]; [entry] draws entry i with its top at the
     * given y (nothing when measuring) and returns its height. Packed (and whenever the tile has no room to spare) the
     * entries stay [natural] apart; spread ([Ctx.even]) the room [Ctx.room] leaves is shared so that the gap between
     * every two entries is the same, the first at the top and the last at the bottom. Returns the natural height.
     */
    private fun entries(c: Ctx, n: Int, top: Float, natural: Float, entry: (Int, Float) -> Float): Float {
        if (n == 0) return 0f
        if (!c.even || c.dry || c.room <= 0f || n < 2) {
            var h = 0f
            for (i in 0 until n) {
                if (i > 0) h += natural
                h += entry(i, top + h)
            }
            return h
        }
        val heights = FloatArray(n) { i -> c.measure { entry(i, 0f) } }
        val used = heights.sum() + natural * (n - 1)
        val gap = natural + max(0f, c.room - used) / (n - 1)
        var y = top
        for (i in 0 until n) {
            entry(i, y)
            y += heights[i] + gap
        }
        return used
    }

    /**
     * Where rows that pair a name on the left with a value on the right sit in [x], [w]: the whole width, except under centre
     * alignment (packed) where the rows are one block as wide as the widest of them ([natural]) and the block is centred.
     * Returns the block's left edge and width.
     */
    private fun pairBlock(c: Ctx, x: Float, w: Float, natural: Float): FloatArray =
        if (c.center && !c.even && natural < w) floatArrayOf(c.alignBox(x, w, natural), natural) else floatArrayOf(x, w)

    /** The most of a row a right-hand value may take beside a name (the name wraps before the value does). */
    private const val RIGHT_SHARE = 0.6f

    /** The width of the widest line of [s] (its own line breaks count) drawn with [p]. */
    private fun widestLine(c: Ctx, s: CharSequence, p: FlexTextPaint): Float =
        if (s.indexOf('\n') < 0) c.width(s, p) else s.toString().split('\n').maxOf { p.measureText(it) }

    /**
     * [raw] made to break only at its " · " separators when it is wider than [width] on one line: the parts are packed into lines, the
     * separator at a break is dropped (it never ends or starts a line). Text that fits, or has no separator, is returned as it is.
     */
    private fun dotBreaks(raw: String, p: FlexTextPaint, width: Float): String {
        if (!raw.contains(" · ") || p.measureText(raw) <= width) return raw
        val parts = raw.split(" · ")
        val out = StringBuilder()
        var line = parts[0]
        for (i in 1 until parts.size) {
            val next = line + " · " + parts[i]
            if (p.measureText(next) <= width) line = next else { out.append(line).append('\n'); line = parts[i] }
        }
        return out.append(line).toString()
    }

    /** One set of the detailed look as the columns of the table: its number, its load and reps, and what is extra (RPE). */
    private class SetCells(val num: CharSequence, val main: CharSequence, val extra: CharSequence?)

    private fun exercises(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float {
        val all = pick(ct.exercises, b.keys, b.limit) { it.name }
        if (all.isEmpty()) return 0f
        val items = all.take(c.keep.coerceAtLeast(1))
        val left = all.size - items.size
        val st = c.st
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.LIST_TITLE)
        // The detailed look's sets are one table across every exercise: its columns are as wide as the widest cell of any
        // exercise, so they line up under each other, and its figures all have the same width.
        val detailed = b.variant != 1 && b.variant != 2
        val setP = FlexTextPaint(c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.8f, role = FlexTextRole.LIST_DETAIL)).apply { fontFeatureSettings = "tnum" }
        val tables = if (!detailed) emptyList() else items.map { ex ->
            ex.sets.take(8).mapIndexed { n, set ->
                SetCells(
                    c.text(FlexTextRole.LIST_DETAIL, "${n + 1}."),
                    c.text(FlexTextRole.LIST_DETAIL, set.text(false)),
                    if (b.flag && set.rpe != null) c.text(FlexTextRole.LIST_DETAIL, "RPE ${flexWeight(set.rpe)}") else null
                )
            }
        }
        val numW = tables.maxOfOrNull { t -> t.maxOfOrNull { c.width(it.num, setP) } ?: 0f } ?: 0f
        val mainW = tables.maxOfOrNull { t -> t.maxOfOrNull { c.width(it.main, setP) } ?: 0f } ?: 0f
        val extraW = tables.maxOfOrNull { t -> t.maxOfOrNull { row -> row.extra?.let { c.width(it, setP) } ?: 0f } ?: 0f } ?: 0f
        val colWidths = floatArrayOf(numW, mainW, extraW).filter { it > 0f }
        val tableW = colWidths.sum() + COLUMN_GAP * (colWidths.size - 1).coerceAtLeast(0)
        val moreP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.55f, role = FlexTextRole.LIST_DETAIL)
        val rightP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.75f, role = FlexTextRole.LIST_DETAIL)
        // The compact look pairs a name with its sets; its rows keep their pair under centre alignment, as one block.
        val pairRaw = if (b.variant != 1) emptyList() else items.map { ex ->
            val best = ex.sets.getOrNull(ex.bestIndex)
            buildString {
                append(ex.sets.size).append(if (ex.sets.size == 1) " set" else " sets")
                if (best != null) append(" · ").append(best.text(false))
            }
        }
        return c.panel(x, y, w) { ix, iy, iw ->
            // The sets stay on one line while the name still has room (the right side takes up to RIGHT_SHARE of the row, the name wraps instead);
            // when they must break, they break at the dot, which is dropped, never left at the end of a line.
            val pairs = pairRaw.map { c.text(FlexTextRole.LIST_DETAIL, dotBreaks(it, rightP, iw * RIGHT_SHARE)) }
            var bx = ix
            var bw = iw
            if (b.variant == 1) {
                val rights = pairs.map { min(widestLine(c, it, rightP), iw * RIGHT_SHARE) }
                val natural = items.indices.maxOf { i ->
                    min(c.width(c.text(FlexTextRole.LIST_TITLE, items[i].name), nameP), (iw - rights[i] - COLUMN_GAP).coerceAtLeast(100f)) + COLUMN_GAP + rights[i]
                }
                pairBlock(c, ix, iw, natural).let { bx = it[0]; bw = it[1] }
            }
            if (detailed) {
                // The table is one block, as wide as its columns: placed by the alignment.
                c.needs(tableW, iw)
            }
            entries(c, items.size + (if (left > 0) 1 else 0), iy, 24f) { i, top ->
                if (i >= items.size) return@entries aligned(c, c.text(FlexTextRole.LIST_DETAIL, "+ $left more"), moreP, ix, iw, top)
                val ex = items[i]
                val best = ex.sets.getOrNull(ex.bestIndex)
                var h = 0f
                when (b.variant) {
                    1 -> {
                        val rightT = pairs[i]
                        val rightW = min(widestLine(c, rightT, rightP), iw * RIGHT_SHARE)
                        // The name keeps at least 100 px beside the sets.
                        c.needs(rightW + 20f + 100f, iw)
                        val nameL = c.layout(c.text(FlexTextRole.LIST_TITLE, ex.name), nameP, (bw - rightW - 20f).coerceAtLeast(100f), false)
                        val rightL = c.layout(rightT, rightP, rightW + 2f, false)
                        val rowH = max(nameL.height, rightL.height).toFloat()
                        c.drawLayout(nameL, bx, top + (rowH - nameL.height) / 2f)
                        c.drawLayout(rightL, bx + bw - rightW - 2f, top + (rowH - rightL.height) / 2f)
                        h += rowH
                    }
                    2 -> {
                        h += c.para(c.text(FlexTextRole.LIST_TITLE, ex.name), nameP, ix, top + h, iw)
                        if (best != null) {
                            h += 4f
                            h += c.para(c.text(FlexTextRole.LIST_DETAIL, "Best: ${best.text(b.flag)}"), c.ink(roleSize(FlexRole.BODY), true, st.accent, role = FlexTextRole.LIST_DETAIL), ix, top + h, iw)
                        }
                    }
                    else -> {
                        h += c.para(c.text(FlexTextRole.LIST_TITLE, ex.name), nameP, ix, top + h, iw)
                        h += 8f
                        val rows = tables[i]
                        // Spread entries only change the room between the entries: the table keeps its compact columns, placed by the alignment.
                        val gap = COLUMN_GAP
                        val left = c.alignBox(ix, iw, min(tableW, iw))
                        rows.forEach { row ->
                            var cx = left
                            if (numW > 0f) {
                                c.line(row.num, setP, cx + numW, top + h, FlexTextAlign.RIGHT)
                                cx += numW + gap
                            }
                            if (mainW > 0f) {
                                c.line(row.main, setP, cx, top + h, FlexTextAlign.LEFT)
                                cx += mainW + gap
                            }
                            row.extra?.let { c.line(it, setP, cx, top + h, FlexTextAlign.LEFT) }
                            h += c.lineH(setP) + 4f
                        }
                        if (ex.sets.size > rows.size) {
                            h += aligned(c, c.text(FlexTextRole.LIST_DETAIL, "+ ${ex.sets.size - rows.size} more"), moreP, ix, iw, top + h)
                        }
                    }
                }
                h
            }
        }
    }

    // ---- Workout plan (a saved workout's exercise list) ----

    private fun workoutPlan(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float {
        val all = ct.workoutPlan.take(b.limit.coerceAtLeast(1))
        if (all.isEmpty()) return 0f
        val items = all.take(c.keep.coerceAtLeast(1))
        val left = all.size - items.size
        val st = c.st
        val compact = b.variant == 1
        val nameP = c.ink(roleSize(FlexRole.BODY), true, st.textColor, role = FlexTextRole.LIST_TITLE)
        val tagP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.6f, role = FlexTextRole.LIST_DETAIL)
        val rightP = c.ink(roleSize(FlexRole.BODY), true, st.accent, role = FlexTextRole.LIST_DETAIL)
        val moreP = c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.55f, role = FlexTextRole.LIST_DETAIL)
        return c.panel(x, y, w) { ix, iy, iw ->
            val rights = items.map { r -> c.text(FlexTextRole.LIST_DETAIL, if (b.flag) (r.target ?: "${r.sets} sets") else "${r.sets} sets") }
            // The target is one line on the right, given at most 45% of the row; the name keeps at least 100 px.
            val rightWs = rights.map { min(c.width(it, rightP), iw * 0.45f) }
            // Under centre alignment the rows are one block as wide as the widest row, centred; each row's name and value keep their sides.
            val natural = items.indices.maxOf { i ->
                val r = items[i]
                val tag = if (!compact && !r.tag.isNullOrBlank()) c.width(c.text(FlexTextRole.LIST_DETAIL, r.tag), tagP) else 0f
                min(max(c.width(c.text(FlexTextRole.LIST_TITLE, r.name), nameP), tag), (iw - rightWs[i] - COLUMN_GAP).coerceAtLeast(100f)) + COLUMN_GAP + rightWs[i]
            }
            val block = pairBlock(c, ix, iw, natural)
            val bx = block[0]
            val bw = block[1]
            entries(c, items.size + (if (left > 0) 1 else 0), iy, if (compact) 12f else 20f) { i, top ->
                if (i >= items.size) return@entries aligned(c, c.text(FlexTextRole.LIST_DETAIL, "+ $left more"), moreP, ix, iw, top)
                val r = items[i]
                val rightT = rights[i]
                c.needs(c.width(rightT, rightP) / 0.45f, iw)
                val rightW = rightWs[i]
                c.needs(rightW + 20f + 100f, iw)
                val nameL = c.layout(c.text(FlexTextRole.LIST_TITLE, r.name), nameP, (bw - rightW - 20f).coerceAtLeast(100f), false)
                val tagL = if (!compact && !r.tag.isNullOrBlank()) c.layout(c.text(FlexTextRole.LIST_DETAIL, r.tag), tagP, bw, false) else null
                val textH = nameL.height + (tagL?.let { it.height + 4f } ?: 0f)
                val rowH = max(textH, c.lineH(rightP))
                val ty = top + (rowH - textH) / 2f
                c.drawLayout(nameL, bx, ty)
                if (tagL != null) c.drawLayout(tagL, bx, ty + nameL.height + 4f)
                c.line(rightT, rightP, bx + bw, top + (rowH - c.lineH(rightP)) / 2f, FlexTextAlign.RIGHT)
                rowH
            }
        }
    }

    // ---- Graph ----

    /** What a Graph card plots: the series of its lines that have points in its window (up to two), oldest point first, and the earlier window of a comparison. */
    private class GraphData(val picked: Boolean, val series: List<FlexGraphSeries>, val points: List<List<FlexChartPoint>>)

    /**
     * [before]: the content of the earlier side when the card draws both windows on one chart (a graph inside a Before / after container); else the
     * earlier window is read from [ct] too. A timeline ([pointCount] more than two) adds a window for each further point, [older] their content (point 2
     * first; a missing one is read from [ct]), each one gap further back.
     */
    private fun graphData(b: FlexBlock, ct: FlexContent, before: FlexContent? = null, older: List<FlexContent?> = emptyList(), pointCount: Int = FLEX_POINTS_MIN): GraphData {
        val anchor = ct.anchor()
        val days = b.time.main(anchor)
        val lines = b.graph.lines.take(2)
        val series = ArrayList<FlexGraphSeries>(2)
        val points = ArrayList<List<FlexChartPoint>>(2)
        for (line in lines) {
            val g = ct.seriesOf(line) ?: continue
            val inWindow = g.inDays(days)
            if (inWindow.isEmpty()) continue
            series.add(g)
            points.add(inWindow)
        }
        // A comparison: the same series in the earlier window, moved forward onto the main window's dates (a card compares one metric).
        val earlier = b.time.earlier(anchor)
        if (earlier != null && lines.size == 1 && series.size == 1) {
            val past = (before?.seriesOf(lines[0]) ?: series[0]).inDays(earlier)
            val shift = (days.end - earlier.end) * 86_400_000L
            if (past.isNotEmpty()) {
                series.add(series[0].copy(id = series[0].id + "#earlier", label = "${series[0].label} \u00b7 ${b.time.compare?.gap?.label().orEmpty()}"))
                points.add(past.map { FlexChartPoint(it.timeMs + shift, it.value) })
                // The points of a timeline further back, in the same way.
                val gap = b.time.compare?.gap
                if (gap != null) for (k in 2 until pointCount) {
                    val window = b.time.span.endingAt(b.time.pointEnd(k, anchor))
                    val further = (older.getOrNull(k - 2)?.seriesOf(lines[0]) ?: series[0]).inDays(window)
                    if (further.isEmpty()) continue
                    val moved = (days.end - window.end) * 86_400_000L
                    series.add(series[0].copy(id = series[0].id + "#earlier$k", label = "${series[0].label} \u00b7 ${gap.unit.count(k * gap.length)} earlier"))
                    points.add(further.map { FlexChartPoint(it.timeMs + moved, it.value) })
                }
            }
        }
        return GraphData(lines.isNotEmpty(), series, points)
    }

    private fun graphTitle(s: FlexGraphSeries): String = (if (s.unit.isBlank()) s.label else "${s.label} (${s.unit})").uppercase()

    /** The colour of each plotted series: the accent, and for a second one a colour that stands apart from it. */
    private fun graphColors(st: FlexStyle): List<Int> {
        val hsv = FloatArray(3)
        AColor.colorToHSV(st.accent, hsv)
        val second = if (hsv[1] < 0.25f) 0xFFFFB020.toInt() else {
            hsv[0] = (hsv[0] + 150f) % 360f
            hsv[1] = max(hsv[1], 0.55f)
            hsv[2] = max(hsv[2], 0.85f)
            AColor.HSVToColor(hsv)
        }
        return listOf(st.accent, second)
    }

    /** The colours of [n] windows of one metric: the accent at full strength for the newest (the first series), then fainter for each older one. */
    private fun graphFading(st: FlexStyle, n: Int): List<Int> = List(n) { i ->
        val keep = (1f - 0.25f * i).coerceAtLeast(0.3f)
        (st.accent and 0xFFFFFF) or (((st.accent ushr 24) * keep).roundToInt().coerceIn(0, 255) shl 24)
    }

    /** The height of the graph's heading: its one title, or a line for each of two series (a legend). 0 when nothing is plotted. */
    private fun graphHeadH(c: Ctx, n: Int): Float = when (n) {
        0 -> 0f
        1 -> c.lineH(c.kicker(FlexTextRole.CHART_LABEL)) + 16f
        else -> n * (c.lineH(c.kicker(FlexTextRole.CHART_LABEL)) + 4f) + 12f
    }

    private fun graphHeadW(c: Ctx, g: GraphData): Float {
        val p = c.kicker(FlexTextRole.CHART_LABEL)
        val widest = g.series.maxOfOrNull { c.width(c.text(FlexTextRole.CHART_LABEL, graphTitle(it)), p) } ?: 0f
        // A long label (a poster style's template can make it long) is drawn smaller to fit, so it never decides that the chart cannot be placed.
        val most = GRAPH_LABEL_SHARE * (c.st.aspect.width - 2f * c.st.padding)
        return min(if (g.series.size > 1) widest + GRAPH_SWATCH + 12f else widest, most)
    }

    /** The most of the card's content width a chart's label asks for; a longer one is drawn smaller. */
    private const val GRAPH_LABEL_SHARE = 0.6f

    /** The graph drawn into its whole tile, [w] by [h]: the plot stretches to the room left by its labels, which keep their size. */
    private fun graph(c: Ctx, b: FlexBlock, ct: FlexContent, w: Float, h: Float, before: FlexContent? = null, older: List<FlexContent?> = emptyList()) {
        if (c.dry) return
        val g = graphData(b, ct, before, older, FLEX_POINTS_MIN + older.size)
        val pad = c.panelPad()
        c.panelRect(0f, 0f, w, h)
        val ix = pad
        val iw = w - 2 * pad
        if (g.series.isEmpty()) {
            graphEmpty(c, if (g.picked) "No data in this range" else "Choose what this graph shows", ix, pad, iw, h - 2 * pad)
            return
        }
        // Three or more windows (a timeline) are all in the accent, the newest strongest and each older one fainter.
        val colors = if (g.series.size > 2) graphFading(c.st, g.series.size) else graphColors(c.st)
        var top = pad
        if (g.series.size == 1) {
            val title = c.text(FlexTextRole.CHART_LABEL, graphTitle(g.series[0]))
            var lp = c.kicker(FlexTextRole.CHART_LABEL)
            val tw = c.width(title, lp)
            if (tw > iw && iw > 0f) lp = FlexTextPaint(lp).apply { textSize = max(textSize * 0.55f, textSize * iw / tw) }
            top += aligned(c, title, lp, ix, iw, top) + 16f
        } else {
            val swatch = flexPaint()
            g.series.forEachIndexed { i, s ->
                val p = c.ink(28f, true, colors[i], 1f, 0.12f, FlexTextRole.CHART_LABEL)
                swatch.argb = colors[i]
                val mid = top + c.lineH(p) / 2f
                c.canvas.drawRoundRect(Rect(ix, mid - 4f, ix + GRAPH_SWATCH, mid + 4f), 4f, 4f, swatch)
                c.line(c.text(FlexTextRole.CHART_LABEL, graphTitle(s)), p, ix + GRAPH_SWATCH + 12f, top, FlexTextAlign.LEFT)
                top += c.lineH(p) + 4f
            }
            top += 12f
        }
        val two = g.series.size > 1
        val axisW = if (b.flag) CHART_AXIS_W else 0f
        val rightW = if (b.flag && two) CHART_AXIS_W else 0f
        val datesH = if (b.flag) CHART_DATES_H else 0f
        val plotH = (h - pad - datesH - top).coerceAtLeast(1f)
        drawGraph(c, g, colors, ix + axisW, top, (iw - axisW - rightW).coerceAtLeast(1f), plotH, b.flag)
    }

    /** The muted note of a graph with nothing to draw, in the middle of its plot room [w] by [h] at [x], [y]. */
    private fun graphEmpty(c: Ctx, text: String, x: Float, y: Float, w: Float, h: Float) {
        val st = c.st
        val grid = flexPaint().apply {
            argb = st.textColor
            alpha255 = 22
            strokeWidth = 2f
        }
        for (i in 0..3) {
            val gy = y + h * i / 3f
            c.canvas.drawLine(x, gy, x + w, gy, grid)
        }
        val p = c.ink(34f, false, st.textColor, 0.55f, role = FlexTextRole.CHART_LABEL)
        c.line(c.tone(FlexTextRole.CHART_LABEL, text), p, x + w / 2f, y + (h - c.lineH(p)) / 2f, FlexTextAlign.CENTER)
    }

    /** Date labels under a graph: day and month, or month and year when it spans most of a year. */
    private fun graphDate(ms: Long, long: Boolean): String =
        if (long) formatDate(ms, "MMM yy") else fmtDay(ms)

    /** A number on a graph's axis, short enough for its label room. */
    private fun axisNum(v: Double): String {
        val a = abs(v)
        return when {
            a >= 100_000.0 -> "${(v / 1000.0).roundToLong()}k"
            a >= 10_000.0 -> "${one(v / 1000.0)}k"
            a >= 100.0 -> flexCount(v.roundToLong())
            else -> one(v)
        }
    }

    /**
     * One or two series over a shared time axis. Series of the same unit share one value scale and one left axis; otherwise each has
     * its own (the left labels belong to the first, the right ones to the second, in its colour), so two things of different
     * units can be compared by their shape.
     */
    private fun drawGraph(c: Ctx, g: GraphData, colors: List<Int>, left: Float, top: Float, width: Float, height: Float, labels: Boolean) {
        val st = c.st
        val canvas = c.canvas
        val two = g.series.size > 1
        val t0 = g.points.minOf { it.first().timeMs }
        val t1 = g.points.maxOf { it.last().timeMs }
        val span = (t1 - t0).toDouble()

        // Bars: as wide as the closest two of their days allow, side by side when two series are bars.
        val barSeries = g.series.indices.filter { g.series[it].bars }
        var gap = Long.MAX_VALUE
        for (i in barSeries) {
            val pts = g.points[i]
            for (k in 1 until pts.size) {
                val d = pts[k].timeMs - pts[k - 1].timeMs
                if (d > 0L) gap = min(gap, d)
            }
        }
        val ip0 = 16f
        fun barTotal(inner: Float): Float =
            if (gap == Long.MAX_VALUE || span <= 0.0) 40f else (inner * gap / span.toFloat() * 0.7f).coerceIn(4f, 70f)
        val ip = ip0 + if (barSeries.isEmpty()) 0f else barTotal(width - 2 * ip0) / 2f
        val inner = (width - 2 * ip).coerceAtLeast(1f)
        val barW = barTotal(inner)
        fun xOf(t: Long): Float = if (span <= 0.0) left + width / 2f else left + ip + (inner * ((t - t0) / span)).toFloat()

        // Each series' own value scale.
        val lows = DoubleArray(g.series.size)
        val highs = DoubleArray(g.series.size)
        g.series.forEachIndexed { i, s ->
            val vals = g.points[i]
            val minV = vals.minOf { it.value }
            val maxV = vals.maxOf { it.value }
            if (s.bars || s.startAtZero) {
                lows[i] = min(0.0, minV)
                highs[i] = if (maxV > 0.0) maxV * 1.1 else 1.0
            } else {
                val sp = (maxV - minV).takeIf { it > 0.0 } ?: max(maxV * 0.1, 1.0)
                lows[i] = minV - sp * 0.15
                highs[i] = maxV + sp * 0.15
            }
        }
        // Two series of the SAME unit (two 1RMs in kg) share one value scale, so the comparison shows; different units keep their own.
        val shared = two && g.series[0].unit.isNotBlank() && g.series.all { it.unit == g.series[0].unit }
        if (shared) {
            val lo = lows.min()
            val hi = highs.max()
            lows.fill(lo)
            highs.fill(hi)
        }
        fun yOf(i: Int, v: Double): Float {
            val r = (highs[i] - lows[i]).takeIf { it > 0.0 } ?: 1.0
            return top + height - (((v - lows[i]) / r) * height).toFloat()
        }

        val grid = flexPaint().apply {
            argb = st.textColor
            alpha255 = 36
            strokeWidth = 2f
        }
        for (gl in 0..3) {
            val gy = top + height * gl / 3f
            canvas.drawLine(left, gy, left + width, gy, grid)
        }

        g.series.forEachIndexed { i, s ->
            val pts = g.points[i]
            val n = pts.size
            val paint = flexPaint().apply { argb = colors[i] }
            if (s.bars) {
                val each = barW / barSeries.size
                val slot = barSeries.indexOf(i)
                val base = yOf(i, 0.0.coerceIn(lows[i], highs[i]))
                pts.forEach { p ->
                    val cx = xOf(p.timeMs) + (slot - (barSeries.size - 1) / 2f) * each
                    val y = yOf(i, p.value)
                    val r = Rect(cx - each / 2f, min(y, base), cx + each / 2f, max(y, base))
                    canvas.drawRoundRect(r, min(6f, each / 2f), min(6f, each / 2f), paint)
                }
            } else {
                val line = Path()
                pts.forEachIndexed { k, p ->
                    val px = xOf(p.timeMs)
                    val py = yOf(i, p.value)
                    if (k == 0) line.moveTo(px, py) else line.lineTo(px, py)
                }
                if (n > 1) {
                    if (!two) {
                        val area = Path().apply {
                            pts.forEachIndexed { k, p ->
                                if (k == 0) moveTo(xOf(p.timeMs), yOf(i, p.value)) else lineTo(xOf(p.timeMs), yOf(i, p.value))
                            }
                            lineTo(xOf(pts.last().timeMs), top + height)
                            lineTo(xOf(pts.first().timeMs), top + height)
                            close()
                        }
                        val fill = flexPaint().apply {
                            argb = colors[i]
                            alpha255 = 40
                        }
                        canvas.drawPath(area, fill)
                    }
                    val stroke = flexPaint().apply {
                        argb = colors[i]
                        style = PaintingStyle.Stroke
                        strokeWidth = 7f
                        strokeCap = StrokeCap.Round
                        strokeJoin = StrokeJoin.Round
                    }
                    canvas.drawPath(line, stroke)
                }
                pts.forEach { p -> canvas.drawCircle(xOf(p.timeMs), yOf(i, p.value), if (n > 24) 5f else 9f, paint) }
            }
        }

        if (labels) {
            g.series.forEachIndexed { i, _ ->
                if (shared && i > 0) return@forEachIndexed       // one left axis, in the neutral colour
                val p = if (two && !shared) c.ink(24f, false, colors[i], 0.9f, role = FlexTextRole.CHART_LABEL) else c.ink(24f, false, st.textColor, 0.65f, role = FlexTextRole.CHART_LABEL)
                val range = highs[i] - lows[i]
                val align = if (i == 0) FlexTextAlign.RIGHT else FlexTextAlign.LEFT
                val lx = if (i == 0) left - 12f else left + width + 12f
                c.line(axisNum(highs[i]), p, lx, top - 4f, align)
                c.line(axisNum(lows[i] + range / 2.0), p, lx, top + height / 2f - c.lineH(p) / 2f, align)
                c.line(axisNum(if (g.series[i].bars || g.series[i].startAtZero) lows[i] else max(lows[i], 0.0)), p, lx, top + height - c.lineH(p) + 4f, align)
            }
            val p = c.ink(24f, false, st.textColor, 0.65f, role = FlexTextRole.CHART_LABEL)
            val long = span > 300 * 86_400_000.0
            val dateTop = top + height + 12f
            c.line(graphDate(t0, long), p, left, dateTop, FlexTextAlign.LEFT)
            if (t1 > t0) c.line(graphDate(t1, long), p, left + width, dateTop, FlexTextAlign.RIGHT)
        }
    }

    // ---- Day note, photo, free text ----

    private fun dayNote(c: Ctx, b: FlexBlock, ct: FlexContent, x: Float, y: Float, w: Float): Float {
        val st = c.st
        val note = ct.dayNote
        if (note.isBlank()) return 0f
        val date = if (b.flag) ct.dateText else ""
        if (b.variant == 1) {
            var h = c.para(c.text(FlexTextRole.BODY, note), c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.95f, role = FlexTextRole.BODY), x, y, w)
            if (date.isNotBlank()) {
                h += 12f
                h += c.para(c.text(FlexTextRole.DATE, date), c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.6f, role = FlexTextRole.DATE), x, y + h, w)
            }
            return h
        }
        return c.panel(x, y, w) { ix, iy, iw ->
            val markP = c.ink(roleSize(FlexRole.STAT), true, st.accent, role = FlexTextRole.BODY)
            var h = 0f
            val ax = c.alignX(ix, iw)
            val al = c.paintAlign()
            c.line("“", markP, ax, iy, al)
            h += c.lineH(markP) * 0.55f
            h += c.para(c.text(FlexTextRole.BODY, note), c.ink(roleSize(FlexRole.BODY), false, st.textColor, role = FlexTextRole.BODY), ix, iy + h, iw)
            if (date.isNotBlank()) {
                h += 16f
                h += c.para(c.join("", "— ", c.text(FlexTextRole.DATE, date)), c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.6f, role = FlexTextRole.DATE), ix, iy + h, iw)
            }
            h
        }
    }

    private fun textBlock(c: Ctx, b: FlexBlock, x: Float, y: Float, w: Float): Float {
        val st = c.st
        val s = c.tokens.resolve(b.text)
        if (s.isBlank()) return 0f
        return when (b.variant) {
            1 -> {
                val bar = 8f
                val gap = 24f
                val l = c.layout(c.text(FlexTextRole.BODY, s), c.ink(roleSize(FlexRole.BODY), false, st.textColor, role = FlexTextRole.BODY), w - bar - gap, false)
                if (!c.dry) {
                    c.fill.argb = st.accent
                    c.fill.alpha255 = 255
                    c.canvas.drawRoundRect(Rect(x, y, x + bar, y + l.height), 4f, 4f, c.fill)
                }
                c.drawLayout(l, x + bar + gap, y)
                l.height.toFloat()
            }
            2 -> c.para(c.text(FlexTextRole.BODY, s), c.ink(roleSize(FlexRole.STAT), true, st.textColor, role = FlexTextRole.BODY), x, y, w)
            else -> c.para(c.text(FlexTextRole.BODY, s), c.ink(roleSize(FlexRole.BODY), false, st.textColor, 0.92f, role = FlexTextRole.BODY), x, y, w)
        }
    }
}
