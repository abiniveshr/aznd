package com.ashrdev.aznd.ui.dashboard

import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.ui.common.tiling.DrawableShape
import com.ashrdev.aznd.ui.common.tiling.StatShape
import com.ashrdev.aznd.ui.common.tiling.TileArea
import com.ashrdev.aznd.ui.common.tiling.TileCell
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.common.tiling.TileTree
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlinx.atomicfu.locks.synchronized

/** The large-device (desktop and tablet) grid: the page is this many columns wide. */
const val BENTO_COLUMNS = 12

sealed class DashShape {
    /** A text or button tile: the layouts it can take (widest first) and what each needs. */
    class Stat(val shape: StatShape) : DashShape()

    /**
     * A picture (graph, 3D model, calorie ring, streak calendar): it takes the room that is left. On the large-device
     * 12-column grid it spans [minCols]..[maxCols] columns; [solo]: it needs a row of its own, the whole width.
     */
    class Picture(val shape: DrawableShape, val minCols: Int = 4, val maxCols: Int = 12, val solo: Boolean = false) : DashShape()
}

class DashCell(
    override val id: Int,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val scale: Float,
    val columns: Int,
    val cut: Boolean
) : TileCell {
    override val cellLeft: Float get() = x
    override val cellTop: Float get() = y
    override val cellWidth: Float get() = w
    override val cellHeight: Float get() = h
}

// A TileArea so the edit mode can aim drops with the same dropSpot as Flex.
class DashArranged(
    val width: Float,
    val height: Float,
    override val cells: List<DashCell>,
    override val tree: TileNode?,
    override val gap: Float = DashMetrics.GAP,
    /** The page's text scale (the same for every tile; a tile's own S / M / L comes on top). */
    val scale: Float = 1f,
    /** The top of the tile block: the page is centred in the viewport when it is shorter than it. */
    val top: Float = 0f
) : TileArea {
    val cuts: Int get() = cells.count { it.cut }
    fun cell(id: Int): DashCell? = cells.firstOrNull { it.id == id }
    fun hit(x: Float, y: Float): DashCell? = cells.firstOrNull { it.cellContains(x, y) }

    override val contentLeft: Float get() = 0f
    override val contentTop: Float get() = 0f
    override val contentWidth: Float get() = width
    override val contentHeight: Float get() = height
}

class DashStatBuilder(private val reflowKeep: Float) {
    private val columns = ArrayList<Int>()
    private val widths = ArrayList<Float>()
    private val heights = ArrayList<Float>()

    fun layout(cols: Int, w: Float, h: Float): DashStatBuilder {
        columns += cols
        widths += w
        heights += h
        return this
    }

    fun build(designed: Int = columns.firstOrNull() ?: 1): StatShape {
        val order = widths.indices.sortedByDescending { widths[it] }
        val keptCols = ArrayList<Int>()
        val keptW = ArrayList<Float>()
        val keptH = ArrayList<Float>()
        for (i in order) {
            if (keptW.isNotEmpty() && widths[i] >= keptW.last() - 0.5f) continue
            keptCols += columns[i]
            keptW += widths[i]
            keptH += heights[i]
        }
        return StatShape(keptCols.toIntArray(), keptW.toFloatArray(), keptH.toFloatArray(), designed, reflowKeep)
    }
}

/**
 * The automatic arrangement of a dashboard page, and the placing of a hand-made one, on the row model of [DashFlow]:
 * one gutter between every two neighbouring tiles, one outer margin (the page's own), rows as wide as the page.
 *
 * Auto: the widgets, in their order, are cut into rows by dynamic programming (see [plan]); the text scale is the
 * largest one at which the page fits the screen (at least 1 when it scrolls). Hand-made: the person's tree is kept and
 * placed by the same rules.
 */
object DashboardLayout {
    private const val CACHE = 8
    private val cache = LruMap<String, DashArranged>(CACHE)

    fun cached(key: String): DashArranged? = synchronized(cache) { cache[key] }

    /** The text scales tried, largest first: the page's scale is the first at which it fits the screen. */
    private val SCALES: List<Float> = (0..18).map { (170 - 5 * it) / 100f }
    private const val MAX_BLOCKS = 12

    /** A row cost is huge when something is cut, so no cut row is picked while another exists. */
    private const val CUT_COST = 1e4

    /** How much taller than its content a page of text tiles only may be made on a large device, as a share of its height. */
    private const val TEXT_STRETCH = 0.35f

    /** The largest text scale of a page on the large-device grid. */
    private const val LARGE_SCALE_MAX = 1.3f

    /** What a row costs more when a single text tile lies alone across the whole page (large devices): a bar with nothing beside it. */
    private const val LONE_TILE = 0.4

    /** What a page's unused height costs (large devices), as a share of the viewport: bands the pictures could not take. */
    private const val SLACK_COST = 4.0

    /** What a page costs that must scroll (large devices), as the share of the viewport it is too tall by. */
    private const val SCROLL_COST = 3.0

    /**
     * [layout]: a tiling arranged by hand in edit mode; null lets the page arrange itself. [columns] > 0 lays the page on
     * that many grid columns (the large-device bento grid). The first result stored under a key is the one every caller gets
     * while it is cached, so the edit preview and the page agree.
     */
    fun arrangeCached(
        key: String,
        tiles: List<Pair<Int, DashShape>>,
        width: Float,
        viewport: Float,
        gap: Float,
        layout: TileNode? = null,
        columns: Int = 0
    ): DashArranged {
        cached(key)?.let { return it }
        val a = if (layout != null) arrangeTree(layout, tiles, width, viewport, gap, columns) else arrange(tiles, width, viewport, gap, columns)
        synchronized(cache) {
            cache[key]?.let { return it }
            cache[key] = a
        }
        return a
    }

    fun stat(): DashStatBuilder = DashStatBuilder(DashboardTileRules.reflowKeep)

    fun picture(
        hasContent: Boolean,
        ratio: Float,
        ratioMin: Float,
        ratioMax: Float,
        minW: Float,
        minH: Float,
        maxW: Float,
        maxH: Float
    ): DrawableShape = DrawableShape(hasContent, ratio, ratioMin, ratioMax, minW, minH, maxW, maxH, greedy = false, crops = false)

    private fun empty(width: Float) = DashArranged(width, 0f, emptyList(), null)

    /** The page for [tiles] arranged automatically: rows (and side stacks) in the widgets' order. */
    fun arrange(tiles: List<Pair<Int, DashShape>>, width: Float, viewport: Float, gap: Float, columns: Int = 0): DashArranged {
        val shown = tiles.take(MAX_BLOCKS)
        if (shown.isEmpty() || width <= 0f || viewport <= 0f) return empty(width)
        val shapes = shown.toMap()
        return solve(shown, width, viewport, gap, columns) { flow ->
            if (columns == 0) return@solve plan(flow, shown, viewport, true, perRow(flow.width))?.first
            // On the grid the rows are cut in several ways (rows of up to 4, 3 or 2 tiles, with and without side stacks), each is
            // laid out as the page would really be (pictures grown to the window), and the one that looks best wins.
            val widest = perRow(flow.width)
            val rows = (widest downTo 2).toList()
            val candidates = ArrayList<Pair<TileNode, Double>>()
            for (stacks in listOf(true, false)) for (maxRow in rows) plan(flow, shown, viewport, stacks, maxRow)?.let { candidates += it }
            candidates.minByOrNull { (tree, cost) -> cost + pageCost(flow, tree, shapes, viewport) }?.first
        }
    }

    /**
     * What a whole page on the grid costs once laid out at its real height: pictures far from the shape they want, text tiles made
     * hollow, a page that has to scroll when another cutting would not, and height left unfilled.
     */
    private fun pageCost(flow: DashFlow, tree: TileNode, shapes: Map<Int, DashShape>, viewport: Float): Double {
        val u = flow.rootUnits
        val natural = flow.natural(tree, u)
        val height = pageHeight(flow, tree, viewport)
        var cost = 0.0
        for (c in flow.place(tree, height)) {
            when (val shape = shapes[c.id]) {
                is DashShape.Picture -> {
                    val p = shape.shape
                    val aspect = (c.w / c.h).toDouble()
                    val low = p.ratioMin * DashFlow.FILL_RATIO.toDouble()
                    cost += 0.25 * abs(ln(aspect / p.ratio))
                    if (aspect < low) cost += 2.0 * ln(low / aspect)
                    if (aspect > p.ratioMax) cost += 2.0 * ln(aspect / p.ratioMax)
                }
                is DashShape.Stat -> {
                    val st = shape.shape
                    val k = st.columns.indexOf(c.columns).coerceAtLeast(0)
                    cost += 1.5 * (c.h - st.heights[k] * flow.scale).coerceAtLeast(0f) / c.h
                }
                null -> Unit
            }
        }
        val scrolls = natural - flow.down(tree, u) - viewport
        if (scrolls > 0f) cost += SCROLL_COST * scrolls / viewport
        if (height < viewport - 0.5f) cost += SLACK_COST * (viewport - height) / viewport
        return cost
    }

    /** The page for [tiles] in a hand-made tiling [layout]: its tree is kept, its tiles placed on the same rules. */
    fun arrangeTree(layout: TileNode, tiles: List<Pair<Int, DashShape>>, width: Float, viewport: Float, gap: Float, columns: Int = 0): DashArranged {
        val shown = tiles.take(MAX_BLOCKS)
        if (shown.isEmpty() || width <= 0f || viewport <= 0f) return empty(width)
        val tree = TileTree.effective(layout, shown.map { it.first }, false) ?: return empty(width)
        val onGrid = if (columns > 0) solve(shown, width, viewport, gap, columns) { tree } else null
        if (onGrid != null && onGrid.cuts == 0) return onGrid
        val free = solve(shown, width, viewport, gap, 0) { tree }
        return if (onGrid != null && onGrid.cuts <= free.cuts) onGrid else free
    }

    /**
     * The page: the largest text scale at which [treeFor]'s rows fit the viewport's height and nothing is cut; when the
     * page scrolls anyway, the largest at most 1 where nothing is cut. Pictures then give or take height to reach the
     * viewport (within what they can), and what is still left over sits above and below the block, never between tiles.
     */
    private fun solve(
        shown: List<Pair<Int, DashShape>>,
        width: Float,
        viewport: Float,
        gap: Float,
        columns: Int,
        treeFor: (DashFlow) -> TileNode?
    ): DashArranged {
        val shapes = shown.toMap()
        var fallback: Pair<DashFlow, TileNode>? = null
        var last: Pair<DashFlow, TileNode>? = null
        var chosen: Pair<DashFlow, TileNode>? = null
        // On the grid the pictures take the spare room, so the text is not blown up to take it (past a point it only gets sparse).
        for (s in if (columns > 0) SCALES.filter { it <= LARGE_SCALE_MAX } else SCALES) {
            val flow = DashFlow(shapes, width, gap, s, columns, fill = columns > 0)
            val tree = treeFor(flow) ?: continue
            val h = flow.natural(tree, flow.rootUnits)
            val cut = flow.place(tree, h).any { it.cut }
            last = flow to tree
            if (cut) continue
            if (h <= viewport + 0.5f) {
                chosen = flow to tree
                break
            }
            if (s <= 1f && fallback == null) fallback = flow to tree
        }
        val (flow, tree) = chosen ?: fallback ?: last ?: return empty(width)
        val height = pageHeight(flow, tree, viewport)
        val top = if (columns == 0 && height < viewport - 0.5f) (viewport - height) / 2f else 0f
        val cells = flow.place(tree, height, top)
        return DashArranged(width, max(height + top * 2f, 0f), cells, tree, gap, flow.scale * DashFlow.TEXT_SLACK, top)
    }

    /**
     * How tall the page of [tree] is made. On a large device a short page grows to the window: pictures take the room first, and a
     * page with no picture to take it stretches its tiles a little; what is left stays below the page (never as bands above and
     * below). Elsewhere pictures grow only as far as they usually do.
     */
    private fun pageHeight(flow: DashFlow, tree: TileNode, viewport: Float): Float {
        val u = flow.rootUnits
        val natural = flow.natural(tree, u)
        return when {
            natural < viewport -> {
                val grown = natural + min(viewport - natural, flow.up(tree, u))
                if (flow.columns > 0 && !flow.hasPicture(tree)) grown + min(viewport - grown, natural * TEXT_STRETCH) else grown
            }
            // Pictures give height only when that makes the page fit; a page that scrolls anyway keeps them at their best size.
            natural - flow.down(tree, u) <= viewport -> viewport
            else -> natural
        }
    }

    // ---- automatic rows -------------------------------------------------------------------------------------------

    /** How many tiles a row of a page this wide holds. */
    private const val PHONE = 500f

    private fun perRow(width: Float): Int = when {
        width < PHONE -> 2
        width < 800f -> 3
        else -> 4
    }

    private fun rowOf(ids: List<Int>): TileNode = if (ids.size == 1) TileLeaf(ids[0]) else TileGroup(false, ids.map { TileLeaf(it) }, List(ids.size) { 0f })

    private fun columnOf(ids: List<Int>): TileNode = if (ids.size == 1) TileLeaf(ids[0]) else TileGroup(true, ids.map { TileLeaf(it) }, List(ids.size) { 0f })

    /**
     * The rows of the page: [shown] cut, in order, into rows of up to [perRow] tiles (or a picture with a stack of text
     * tiles beside it, on a wide page) by the cheapest total [rowCost]. Null when nothing can be placed.
     */
    private fun plan(flow: DashFlow, shown: List<Pair<Int, DashShape>>, viewport: Float, withStacks: Boolean, maxRow: Int): Pair<TileNode, Double>? {
        val n = shown.size
        val shapes = shown.toMap()
        val stacks = withStacks && flow.width >= 540f
        val best = DoubleArray(n + 1) { Double.POSITIVE_INFINITY }
        val from = IntArray(n + 1)
        val chosen = arrayOfNulls<TileNode>(n + 1)
        best[0] = 0.0
        for (i in 1..n) {
            for (j in max(0, i - max(maxRow, 4) - 1) until i) {
                val ids = shown.subList(j, i).map { it.first }
                val kinds = ids.map { shapes[it] }
                val candidates = ArrayList<TileNode>()
                val solo = kinds.any { (it as? DashShape.Picture)?.solo == true }
                val pictures = kinds.count { it is DashShape.Picture }
                // On a phone a picture has the whole width to itself; text tiles pair up.
                val shared = flow.width < PHONE && ids.size > 1 && pictures > 0
                if (ids.size <= maxRow && (!solo || ids.size == 1) && !shared) candidates += rowOf(ids)
                if (stacks && !solo && ids.size in 3..5 && pictures == 1) {
                    if (kinds.first() is DashShape.Picture) candidates += TileGroup(false, listOf(TileLeaf(ids[0]), columnOf(ids.drop(1))), listOf(0f, 0f))
                    else if (kinds.last() is DashShape.Picture) candidates += TileGroup(false, listOf(columnOf(ids.dropLast(1)), TileLeaf(ids.last())), listOf(0f, 0f))
                }
                // A picture beside two others stacked: the pair shares the height the one takes.
                if (stacks && !solo && flow.columns > 0 && ids.size == 3 && pictures == 3) {
                    candidates += TileGroup(false, listOf(TileLeaf(ids[0]), columnOf(ids.drop(1))), listOf(0f, 0f))
                    candidates += TileGroup(false, listOf(columnOf(ids.dropLast(1)), TileLeaf(ids.last())), listOf(0f, 0f))
                }
                for (row in candidates) {
                    val c = best[j] + rowCost(flow, row, shapes, viewport)
                    if (c < best[i] - 1e-9) {
                        best[i] = c
                        from[i] = j
                        chosen[i] = row
                    }
                }
            }
        }
        if (best[n].isInfinite()) return null
        val rows = ArrayList<TileNode>()
        var at = n
        while (at > 0) {
            rows += chosen[at]!!
            at = from[at]
        }
        rows.reverse()
        return (if (rows.size == 1) rows[0] else TileGroup(true, rows, List(rows.size) { 0f })) to best[n]
    }

    /**
     * What a row costs: its height (a shorter page is better), text tiles made taller or wider than their content
     * needs, and pictures far from the shape they want. A row with a cut tile costs [CUT_COST].
     */
    private fun rowCost(flow: DashFlow, row: TileNode, shapes: Map<Int, DashShape>, viewport: Float): Double {
        val u = flow.rootUnits
        val h = flow.natural(row, u)
        val cells = flow.place(row, h)
        if (cells.any { it.cut }) return CUT_COST
        var cost = h / viewport.toDouble() + 0.03 * cells.size
        if (flow.columns > 0 && cells.size == 1 && shapes[cells[0].id] is DashShape.Stat) cost += LONE_TILE
        for (c in cells) {
            when (val shape = shapes[c.id]) {
                is DashShape.Stat -> {
                    val st = shape.shape
                    val k = st.columns.indexOf(c.columns).coerceAtLeast(0)
                    cost += 1.5 * (c.h - st.heights[k] * flow.scale).coerceAtLeast(0f) / c.h
                    cost += 0.15 * (c.w - st.widths[k] * flow.scale).coerceAtLeast(0f) / c.w
                }
                is DashShape.Picture -> {
                    val p = shape.shape
                    val aspect = (c.w / c.h).toDouble()
                    // On the grid pictures are judged where they end up, grown to the window (see pageCost).
                    if (flow.columns > 0) {
                        // On the grid a picture wants its columns (three graphs do not fit side by side).
                        val colW = (flow.width - flow.gap * (flow.columns - 1)) / flow.columns
                        val cols = (c.w + flow.gap) / (colW + flow.gap)
                        if (cols < shape.minCols - 0.01f) cost += 1.2 * (shape.minCols - cols) / shape.minCols
                        continue
                    }
                    // A picture far wider than it is meant to be (a ring across the whole page) is a poor fit however tall it is made.
                    if (c.w > p.maxW * 1.05f) cost += 1.5 * ln((c.w / p.maxW).toDouble())
                    cost += when {
                        aspect < p.ratioMin -> 2.0 * ln(p.ratioMin / aspect)
                        aspect > p.ratioMax -> 2.0 * ln(aspect / p.ratioMax)
                        else -> 0.25 * abs(ln(aspect / p.ratio))
                    }
                }
                null -> Unit
            }
        }
        return cost
    }
}
