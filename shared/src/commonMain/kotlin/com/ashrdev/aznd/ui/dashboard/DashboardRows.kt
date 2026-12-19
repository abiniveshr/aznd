package com.ashrdev.aznd.ui.dashboard

import com.ashrdev.aznd.ui.common.tiling.StatShape
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The dashboard's row model, on numbers only.
 *
 * A page is a tree: a vertical group of rows; a row is a horizontal group of tiles, or a side stack (a picture beside a
 * vertical group of text tiles). One gutter [gap] lies between every two neighbouring tiles, horizontally and vertically,
 * and nowhere else inside the page: a horizontal group's children share its height and their widths plus the gutters
 * add up to the group's width exactly; a vertical group's children are as wide as the group and stacked with the gutter.
 *
 * Widths: text tiles take the width of their narrowest layout, pictures take what is left (up to their own cap), and room
 * past that is spread evenly over the text tiles. Heights: a text tile is as tall as its layout at the page [scale]
 * needs, a picture has a preferred height for its width that can give or take a little (its elasticity), and the tiles
 * of a row are as tall as the row; beside a side stack the picture takes the stack's height.
 *
 * With [columns] > 0 widths are whole columns of a grid (the large-device 12-column bento): a tile spans a number of
 * columns, and the spans of every group add up to the group's own.
 */
internal class DashFlow(
    private val shapes: Map<Int, DashShape>,
    val width: Float,
    val gap: Float,
    /** The text scale of the page: what the tiles' content sizes (their shapes') are multiplied by. */
    val scale: Float,
    val columns: Int = 0,
    /** Large devices: pictures may grow past their usual best height to take the room a short page leaves (see [up]). */
    val fill: Boolean = false
) {
    private val colW = if (columns > 0) (width - gap * (columns - 1)) / columns else 0f
    val rootUnits: Float = if (columns > 0) columns.toFloat() else width

    /** The pixels of [u] units (columns, or pixels when widths are free). */
    fun px(u: Float): Float = if (columns > 0) u * colW + (u - 1f) * gap else u

    private fun stat(id: Int): StatShape? = (shapes[id] as? DashShape.Stat)?.shape
    private fun pic(id: Int): DashShape.Picture? = shapes[id] as? DashShape.Picture

    /** The layout (index into the shape's) a statistic takes at [w]: the first that fits, the narrowest when none does. */
    fun layoutIndex(st: StatShape, w: Float): Int {
        for (k in st.widths.indices) if (st.widths[k] * scale <= w + 0.5f) return k
        return st.widths.lastIndex
    }

    fun hasPicture(n: TileNode): Boolean = when (n) {
        is TileLeaf -> pic(n.id) != null
        is TileGroup -> n.children.any { hasPicture(it) }
    }

    // ---- pictures -------------------------------------------------------------------------------------------------

    private fun picLo(p: DashShape.Picture, w: Float): Float = max(p.shape.minH, w / p.shape.ratioMax)
    private fun picHi(p: DashShape.Picture, w: Float): Float = max(picLo(p, w), min(p.shape.maxH, w / p.shape.ratioMin))
    private fun picPref(p: DashShape.Picture, w: Float): Float = (w / p.shape.ratio).coerceIn(picLo(p, w), picHi(p, w))

    /** The tallest a picture grows to when the page has room to fill: a little narrower in shape than it is ever drawn by choice, and not capped in height. */
    private fun picFill(p: DashShape.Picture, w: Float): Float =
        // The year of days is a band of squares: it never grows past its own shape.
        if (p.solo) picHi(p, w) else max(picHi(p, w), w / (p.shape.ratioMin * FILL_RATIO))

    private fun picTop(p: DashShape.Picture, w: Float): Float = if (fill) picFill(p, w) else picHi(p, w)

    // ---- widths ---------------------------------------------------------------------------------------------------

    private fun unitsOf(px: Float): Float = if (columns > 0) ceil((px + gap) / (colW + gap) - 1e-3f) else px

    private fun minU(n: TileNode): Float = when (n) {
        is TileLeaf -> {
            val st = stat(n.id)
            val p = pic(n.id)
            when {
                st != null -> unitsOf(st.widths[st.widths.lastIndex] * scale)
                p != null && p.solo -> rootUnits
                p != null -> max(unitsOf(p.shape.minW), if (columns > 0) p.minCols.toFloat() else 0f)
                else -> 1f
            }
        }
        is TileGroup ->
            if (n.vertical) {
                val m = n.children.maxOf { minU(it) }
                // A stack of text tiles beside a picture keeps a comfortable share of the page, not the narrowest it could squeeze into.
                if (columns > 0 && n.children.size > 1 && !hasPicture(n)) max(m, STACK_COLUMNS) else m
            }
            else n.children.sumOf { minU(it).toDouble() }.toFloat() + (if (columns > 0) 0f else gap * (n.children.size - 1))
    }

    private fun capU(n: TileNode): Float {
        val p = (n as? TileLeaf)?.let { pic(it.id) } ?: return Float.MAX_VALUE
        return if (columns > 0) p.maxCols.toFloat() else p.shape.maxW
    }

    /** The widths (in units) of the children of the horizontal group [g] when it is [u] wide. */
    fun widths(g: TileGroup, u: Float): FloatArray {
        val n = g.children.size
        val total = if (columns > 0) u else u - gap * (n - 1)
        return distribute(
            FloatArray(n) { minU(g.children[it]) },
            FloatArray(n) { capU(g.children[it]) },
            BooleanArray(n) { hasPicture(g.children[it]) },
            total,
            columns > 0
        )
    }

    // ---- heights --------------------------------------------------------------------------------------------------

    private fun beside(g: TileGroup): Boolean = g.children.any { it is TileGroup && it.vertical }

    /** The height of a horizontal group of [sizes]-wide children: the tallest of them, a picture beside a stack only as tall as it must be. */
    private fun rowHeight(g: TileGroup, sizes: FloatArray): Float {
        val stacked = beside(g)
        var h = 0f
        g.children.forEachIndexed { i, c ->
            val p = (c as? TileLeaf)?.let { pic(it.id) }
            val ch = if (p != null) (if (stacked) picLo(p, px(sizes[i])) else picPref(p, px(sizes[i]))) else natural(c, sizes[i])
            h = max(h, ch)
        }
        return h
    }

    /** The height [n] takes when it is [u] units wide and nothing is asked of it. */
    fun natural(n: TileNode, u: Float): Float = when (n) {
        is TileLeaf -> {
            val st = stat(n.id)
            val p = pic(n.id)
            when {
                st != null -> st.heights[layoutIndex(st, px(u))] * scale
                p != null -> picPref(p, px(u))
                else -> 0f
            }
        }
        is TileGroup ->
            if (n.vertical) n.children.sumOf { natural(it, u).toDouble() }.toFloat() + gap * (n.children.size - 1)
            else rowHeight(n, widths(n, u))
    }

    /** How much taller [n] can be made, by growing its pictures. */
    fun up(n: TileNode, u: Float): Float = when (n) {
        is TileLeaf -> pic(n.id)?.let { picTop(it, px(u)) - picPref(it, px(u)) } ?: 0f
        is TileGroup ->
            if (n.vertical) n.children.sumOf { up(it, u).toDouble() }.toFloat()
            else elastic(n, u, true)
    }

    /** How much shorter [n] can be made, by shrinking its pictures. */
    fun down(n: TileNode, u: Float): Float = when (n) {
        is TileLeaf -> pic(n.id)?.let { picPref(it, px(u)) - picLo(it, px(u)) } ?: 0f
        is TileGroup ->
            if (n.vertical) n.children.sumOf { down(it, u).toDouble() }.toFloat()
            else elastic(n, u, false)
    }

    private fun elastic(g: TileGroup, u: Float, growing: Boolean): Float {
        val sizes = widths(g, u)
        val h = rowHeight(g, sizes)
        var room = Float.MAX_VALUE
        var any = false
        g.children.forEachIndexed { i, c ->
            if (!hasPicture(c)) {
                // A text tile is not made taller than its row needs (no hollow text tile beside a growing picture), nor shorter than it is.
                room = if (growing) 0f else min(room, h - natural(c, sizes[i]))
                return@forEachIndexed
            }
            any = true
            val p = (c as? TileLeaf)?.let { pic(it.id) }
            // A stack of pictures beside a picture grows and shrinks as far as its own pictures can.
            val reachUp = if (p != null) picTop(p, px(sizes[i])) else natural(c, sizes[i]) + up(c, sizes[i])
            val reachDown = if (p != null) picLo(p, px(sizes[i])) else natural(c, sizes[i]) - down(c, sizes[i])
            room = min(room, if (growing) reachUp - h else h - reachDown)
        }
        return if (any) max(room, 0f) else 0f
    }

    // ---- placing --------------------------------------------------------------------------------------------------

    /** Every tile of [root] placed in the page's width and [height] tall (at least [natural] less what [down] gives), the page's top at [top]. */
    fun place(root: TileNode, height: Float, top: Float = 0f): List<DashCell> {
        val out = ArrayList<DashCell>()
        place(root, 0f, top, rootUnits, height, out)
        return out
    }

    private fun place(n: TileNode, x: Float, y: Float, u: Float, h: Float, out: MutableList<DashCell>) {
        when (n) {
            is TileLeaf -> {
                val w = px(u)
                val st = stat(n.id)
                if (st != null) {
                    val k = layoutIndex(st, w)
                    val cut = st.widths[k] * scale > w + 0.5f || st.heights[k] * scale > h + 0.5f
                    out += DashCell(n.id, x, y, w, h, scale * TEXT_SLACK, st.columns[k], cut)
                } else {
                    val p = pic(n.id)
                    out += DashCell(n.id, x, y, w, h, scale * TEXT_SLACK, 0, p != null && w < p.shape.minW - 0.5f)
                }
            }
            is TileGroup -> if (n.vertical) {
                val nats = n.children.map { natural(it, u) }
                val room = h - nats.sum() - gap * (n.children.size - 1)
                val extra = share(n, u, room)
                var cursor = y
                n.children.forEachIndexed { i, c ->
                    val ch = nats[i] + extra[i]
                    place(c, x, cursor, u, ch, out)
                    cursor += ch + gap
                }
            } else {
                val sizes = widths(n, u)
                var cursor = x
                n.children.forEachIndexed { i, c ->
                    place(c, cursor, y, sizes[i], h, out)
                    cursor += px(sizes[i]) + gap
                }
            }
        }
    }

    /** [room] (positive or negative) shared among the children of the vertical group [g]: pictures first, within what they can give; text tiles only stretch past that. */
    private fun share(g: TileGroup, u: Float, room: Float): FloatArray {
        val n = g.children.size
        val out = FloatArray(n)
        if (abs(room) < 1e-3f) return out
        val caps = FloatArray(n) { if (room > 0f) up(g.children[it], u) else down(g.children[it], u) }
        val total = caps.sum()
        val used = min(abs(room), total)
        if (total > 0f) for (i in 0 until n) out[i] = used * caps[i] / total * (if (room > 0f) 1f else -1f)
        // What the pictures can not take stretches the tiles evenly: content centred, no gap between tiles grows.
        val rest = room - out.sum()
        if (room > 0f && rest > 1e-3f) for (i in 0 until n) out[i] += rest / n
        return out
    }

    private fun abs(v: Float) = if (v < 0f) -v else v

    companion object {
        /** A tile's content is drawn this much smaller than its measured need, so a rounding in the font never cuts a word. */
        const val TEXT_SLACK = 0.97f

        /** How much narrower than its usual narrowest shape a picture may be stretched to fill a page's height. */
        const val FILL_RATIO = 0.7f

        /** The columns a stack of text tiles beside a picture has at least (of 12). */
        const val STACK_COLUMNS = 4f

        /** Splits [total] units over items: each [mins] at least; pictures take the rest up to [caps]; the text takes what is left, evenly. */
        fun distribute(mins: FloatArray, caps: FloatArray, pic: BooleanArray, total: Float, discrete: Boolean): FloatArray {
            val n = mins.size
            val w = mins.copyOf()
            var left = total - w.sum()
            if (left < -1e-3f) {
                if (discrete) {
                    var over = (-left).toInt()
                    while (over > 0) {
                        val i = w.indices.maxByOrNull { w[it] } ?: break
                        if (w[i] <= 1f) break
                        w[i] -= 1f
                        over--
                    }
                } else {
                    val s = total / w.sum()
                    for (i in 0 until n) w[i] *= s
                }
                return w
            }
            fun fill(idx: List<Int>, capped: Boolean) {
                if (discrete) {
                    var units = left.toInt()
                    while (units > 0) {
                        val i = idx.filter { !capped || w[it] < caps[it] - 1e-3f }.minByOrNull { w[it] } ?: break
                        w[i] += 1f
                        left -= 1f
                        units--
                    }
                } else {
                    var active = idx.filter { !capped || w[it] < caps[it] - 0.01f }
                    while (left > 0.01f && active.isNotEmpty()) {
                        val part = left / active.size
                        var spent = 0f
                        for (i in active) {
                            val g = if (capped) min(part, caps[i] - w[i]) else part
                            w[i] += g
                            spent += g
                        }
                        left -= spent
                        active = active.filter { !capped || w[it] < caps[it] - 0.01f }
                    }
                }
            }
            val pics = (0 until n).filter { pic[it] }
            val texts = (0 until n).filter { !pic[it] }
            fill(pics, true)
            if (texts.isNotEmpty()) fill(texts, false) else fill(pics, false)
            return w
        }
    }
}
