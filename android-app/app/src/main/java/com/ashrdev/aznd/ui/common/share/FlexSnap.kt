package com.ashrdev.aznd.ui.common.share

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Snapping for the boxes the person moves by hand: a floating card (see [FlexBlock.placement]) and every card of a Free poster, while it is
 * dragged or resized and when a nudge button is tapped. The things a box snaps to, strongest first: the edges of the poster's content area
 * and of the other cards (rank [RANK_EDGE]), the lines of the poster's column grid ([RANK_GRID]), the centre lines of the poster and the
 * other cards ([RANK_CENTRE]), and the places that make the gap to a neighbour equal to a gap already on the poster ([RANK_SPACING]).
 * Each axis snaps on its own. A snap is held (the lock) until the finger is [FlexSnap.RELEASE] past it, so it does not flicker at the edge of its
 * reach. Pure: no Android here, the JVM harness compiles it.
 */

internal const val RANK_EDGE = 0
internal const val RANK_GRID = 1
internal const val RANK_CENTRE = 2
internal const val RANK_SPACING = 3

/** A line (card pixels along one axis) a box can snap to, and how strong it is (see [RANK_EDGE]). */
internal class SnapLine(val pos: Float, val rank: Int)

/** What a box is held on: its edge [offset] pixels from the box's start (0 start edge, half the size the centre, the size the end edge) sits on [line]. */
internal class SnapLock(val line: Float, val offset: Float, val rank: Int)

/** A gap marker: a short bar from [from] to [to] along an axis (across at [cross]), labelled with its length. */
internal class FlexGapMark(val horizontal: Boolean, val from: Float, val to: Float, val cross: Float)

/** A box moved or resized with snapping: its place and size, the guide lines to draw (x positions of vertical ones, y of horizontal), gap markers and the locks to hand back for the next step. */
internal class FlexSnapped(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val guidesX: List<Float> = emptyList(),
    val guidesY: List<Float> = emptyList(),
    val gaps: List<FlexGapMark> = emptyList(),
    val lockX: SnapLock? = null,
    val lockY: SnapLock? = null
) {
    /** True when this step snapped to something it had not snapped to before ([before] is the previous step's result): a buzz is due. */
    fun newSnapSince(before: FlexSnapped?): Boolean =
        (lockX != null && lockX.line != before?.lockX?.line) || (lockY != null && lockY.line != before?.lockY?.line)
}

internal object FlexSnap {
    /** Card pixels' worth of 8 dp and 16 dp are handed in by the caller (they depend on the screen): the engage and release reach. */
    const val ENGAGE = 8f
    const val RELEASE = 16f

    /** The boxes a box can snap to: the plan's tiles and floating cards, not [id] itself and not a card laid on a photo. */
    private fun others(plan: FlexPlan, id: Int): List<FlexBlockBox> = plan.boxes.filter { it.id != id && it.onPhoto < 0 }

    /** The column grid's lines along x: the content area's [columns] columns, each with its two edges (the gutter between them is the plan's gap). */
    private fun gridX(plan: FlexPlan, columns: Int): List<Float> {
        if (columns < 2) return emptyList()
        val w = (plan.contentWidth - plan.gap * (columns - 1)) / columns
        val out = ArrayList<Float>()
        for (c in 0 until columns) {
            val left = plan.contentLeft + c * (w + plan.gap)
            out += left
            out += left + w
        }
        return out
    }

    /** The lines along an axis: x lines for [vertical] false. */
    fun lines(plan: FlexPlan, id: Int, vertical: Boolean, columns: Int): List<SnapLine> {
        val out = ArrayList<SnapLine>()
        val start = if (vertical) plan.contentTop else plan.contentLeft
        val size = if (vertical) plan.contentHeight else plan.contentWidth
        out += SnapLine(start, RANK_EDGE); out += SnapLine(start + size, RANK_EDGE); out += SnapLine(start + size / 2f, RANK_CENTRE)
        if (!vertical) for (g in gridX(plan, columns)) out += SnapLine(g, RANK_GRID)
        for (b in others(plan, id)) {
            val a = if (vertical) b.cellTop else b.cellLeft
            val z = if (vertical) b.cellHeight else b.cellWidth
            out += SnapLine(a, RANK_EDGE); out += SnapLine(a + z, RANK_EDGE); out += SnapLine(a + z / 2f, RANK_CENTRE)
        }
        return out
    }

    /** The gaps already on the poster along an axis (between two cards that face each other), and the plan's own gap: what an equal spacing copies. */
    private fun gapsOf(plan: FlexPlan, id: Int, vertical: Boolean): List<Float> {
        val boxes = others(plan, id)
        val out = HashSet<Int>()
        out += plan.gap.toInt()
        for (a in boxes) for (b in boxes) {
            if (a === b) continue
            val overlap = if (vertical) min(a.cellLeft + a.cellWidth, b.cellLeft + b.cellWidth) - max(a.cellLeft, b.cellLeft)
            else min(a.cellTop + a.cellHeight, b.cellTop + b.cellHeight) - max(a.cellTop, b.cellTop)
            if (overlap <= 1f) continue
            val gap = if (vertical) b.cellTop - (a.cellTop + a.cellHeight) else b.cellLeft - (a.cellLeft + a.cellWidth)
            if (gap >= 4f && gap <= plan.width) out += gap.toInt()
        }
        return out.sorted().take(8).map { it.toFloat() }
    }

    /**
     * The places (where the box starts along an axis) that give an equal spacing: [size] along the axis, the box's extent across it from [crossStart]
     * for [crossSize]. Beside a card that overlaps it across: at each known gap from it; between two such cards: in the middle of their gap.
     */
    fun spacing(plan: FlexPlan, id: Int, vertical: Boolean, size: Float, crossStart: Float, crossSize: Float): List<Float> {
        val near = others(plan, id).filter { b ->
            val cs = if (vertical) b.cellLeft else b.cellTop
            val cz = if (vertical) b.cellWidth else b.cellHeight
            min(crossStart + crossSize, cs + cz) - max(crossStart, cs) > 1f
        }
        val out = ArrayList<Float>()
        val gaps = gapsOf(plan, id, vertical)
        for (b in near) {
            val a = if (vertical) b.cellTop else b.cellLeft
            val z = if (vertical) b.cellHeight else b.cellWidth
            for (g in gaps) { out += a + z + g; out += a - g - size }
        }
        for (a in near) for (b in near) {
            val ae = if (vertical) a.cellTop + a.cellHeight else a.cellLeft + a.cellWidth
            val bs = if (vertical) b.cellTop else b.cellLeft
            if (bs - ae >= size + 8f) out += (ae + bs - size) / 2f
        }
        return out
    }

    private class Axis(val pos: Float, val lock: SnapLock?)

    /**
     * Snaps one axis: a box starting at [start], [size] long, to [lines] (by its start, centre or end) or to one of the [spots] (starts that
     * give an equal spacing). Held by [lock] while within [release] of it; else the strongest candidate within [engage] (the nearest of the same strength).
     */
    private fun axis(start: Float, size: Float, offsets: List<Float>, lines: List<SnapLine>, spots: List<Float>, lock: SnapLock?, engage: Float, release: Float): Axis {
        if (lock != null && abs(start + lock.offset - lock.line) <= release) return Axis(lock.line - lock.offset, lock)
        var best: SnapLock? = null
        var bestRank = Int.MAX_VALUE
        var bestDist = Float.MAX_VALUE
        fun consider(line: Float, offset: Float, rank: Int) {
            val d = abs(start + offset - line)
            if (d > engage) return
            if (rank < bestRank || (rank == bestRank && d < bestDist)) { best = SnapLock(line, offset, rank); bestRank = rank; bestDist = d }
        }
        for (l in lines) for (o in offsets) consider(l.pos, o, l.rank)
        for (p in spots) consider(p, 0f, RANK_SPACING)
        val b = best ?: return Axis(start, null)
        return Axis(b.line - b.offset, b)
    }

    /** The lines the box's edges (at [offsets] from [pos]) sit on: what the guides show (the spacing places have none, they show gap markers). */
    private fun onLines(pos: Float, offsets: List<Float>, lines: List<SnapLine>): List<Float> =
        lines.filter { l -> offsets.any { abs(pos + it - l.pos) < 0.75f } }.map { it.pos }.distinct()

    private fun marks(plan: FlexPlan, id: Int, x: Float, y: Float, w: Float, h: Float, vertical: Boolean): List<FlexGapMark> {
        val out = ArrayList<FlexGapMark>()
        val known = gapsOf(plan, id, vertical)
        for (b in others(plan, id)) {
            if (vertical) {
                val across = min(x + w, b.cellLeft + b.cellWidth) - max(x, b.cellLeft)
                if (across <= 1f) continue
                val mid = max(x, b.cellLeft) + across / 2f
                val gap = if (y >= b.cellTop + b.cellHeight) y - (b.cellTop + b.cellHeight) else b.cellTop - (y + h)
                if (gap >= 4f && known.any { abs(it - gap) < 1f }) {
                    val from = if (y >= b.cellTop + b.cellHeight) b.cellTop + b.cellHeight else y + h
                    out += FlexGapMark(false, from, from + gap, mid)
                }
            } else {
                val across = min(y + h, b.cellTop + b.cellHeight) - max(y, b.cellTop)
                if (across <= 1f) continue
                val mid = max(y, b.cellTop) + across / 2f
                val gap = if (x >= b.cellLeft + b.cellWidth) x - (b.cellLeft + b.cellWidth) else b.cellLeft - (x + w)
                if (gap >= 4f && known.any { abs(it - gap) < 1f }) {
                    val from = if (x >= b.cellLeft + b.cellWidth) b.cellLeft + b.cellWidth else x + w
                    out += FlexGapMark(true, from, from + gap, mid)
                }
            }
        }
        return out
    }

    /**
     * Box [id], [w] by [h], dragged to ([x], [y]): where it snaps. [engage] and [release] (card pixels: 8 and 16 dp) set how near a line pulls it in
     * and how far past it the box has to go to come off; [before] is the previous step (its locks hold the snaps). The guides are the lines the snapped box sits
     * on; the gap markers show an equal spacing.
     */
    fun move(plan: FlexPlan, id: Int, x: Float, y: Float, w: Float, h: Float, columns: Int, engage: Float, release: Float, before: FlexSnapped?): FlexSnapped {
        val xs = lines(plan, id, false, columns)
        val ys = lines(plan, id, true, columns)
        val ox = listOf(0f, w / 2f, w)
        val oy = listOf(0f, h / 2f, h)
        val sx = axis(x, w, ox, xs, spacing(plan, id, false, w, y, h), before?.lockX, engage, release)
        val sy = axis(y, h, oy, ys, spacing(plan, id, true, h, sx.pos, w), before?.lockY, engage, release)
        val gaps = ArrayList<FlexGapMark>()
        if (sx.lock?.rank == RANK_SPACING) gaps += marks(plan, id, sx.pos, sy.pos, w, h, false)
        if (sy.lock?.rank == RANK_SPACING) gaps += marks(plan, id, sx.pos, sy.pos, w, h, true)
        return FlexSnapped(sx.pos, sy.pos, w, h, onLines(sx.pos, ox, xs), onLines(sy.pos, oy, ys), gaps, sx.lock, sy.lock)
    }

    /** Box [id] at ([x], [y]) resized from its bottom right corner to [w] by [h] (at least [least]): where its right and bottom edges snap. */
    fun resize(plan: FlexPlan, id: Int, x: Float, y: Float, w: Float, h: Float, least: Float, columns: Int, engage: Float, release: Float, before: FlexSnapped?): FlexSnapped {
        val xs = lines(plan, id, false, columns)
        val ys = lines(plan, id, true, columns)
        // Only the right and bottom edges move: the spacing places for them are where the box would end (start + size = the place's end).
        val sx = axis(x + w, 0f, listOf(0f), xs, spacing(plan, id, false, 0f, y, h), before?.lockX, engage, release)
        val sy = axis(y + h, 0f, listOf(0f), ys, spacing(plan, id, true, 0f, x, w), before?.lockY, engage, release)
        val nw = (sx.pos - x).coerceAtLeast(least)
        val nh = (sy.pos - y).coerceAtLeast(least)
        val gaps = ArrayList<FlexGapMark>()
        if (sx.lock?.rank == RANK_SPACING) gaps += marks(plan, id, x, y, nw, nh, false)
        if (sy.lock?.rank == RANK_SPACING) gaps += marks(plan, id, x, y, nw, nh, true)
        return FlexSnapped(x, y, nw, nh, onLines(x + nw, listOf(0f), xs), onLines(y + nh, listOf(0f), ys), gaps, sx.lock, sy.lock)
    }

    /**
     * Where a tap on a nudge button for [side] takes box [id] (its current place [x], [y], size [w] by [h]): the next snap place in that direction,
     * the nearest one strictly beyond where it is (its start, centre or end on a line, or an equal spacing), else the poster's edge. Null when it is
     * already at the poster's edge. The new start along the axis of [side] (x for left and right, y for up and down).
     */
    fun next(plan: FlexPlan, id: Int, side: FlexSide, x: Float, y: Float, w: Float, h: Float, columns: Int): Float? {
        val vertical = side == FlexSide.TOP || side == FlexSide.BOTTOM
        val start = if (vertical) y else x
        val size = if (vertical) h else w
        val limit = (if (vertical) plan.height else plan.width) - size
        val places = ArrayList<Float>()
        for (l in lines(plan, id, vertical, columns)) for (o in listOf(0f, size / 2f, size)) places += l.pos - o
        places += if (vertical) spacing(plan, id, true, size, x, w) else spacing(plan, id, false, size, y, h)
        places += 0f
        places += max(0f, limit)
        val back = side == FlexSide.LEFT || side == FlexSide.TOP
        val inRange = places.filter { it >= -0.5f && it <= limit + 0.5f }.map { it.coerceIn(0f, max(0f, limit)) }
        return if (back) inRange.filter { it < start - 0.5f }.maxOrNull() else inRange.filter { it > start + 0.5f }.minOrNull()
    }
}
