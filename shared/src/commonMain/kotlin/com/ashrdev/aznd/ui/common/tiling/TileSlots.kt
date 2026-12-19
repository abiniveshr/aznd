package com.ashrdev.aznd.ui.common.tiling

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The pure rules of cards in slots (see [TileRules.slotted]): how much room may be left over before a card fills its slot, where a card
 * sits in a slot, and how the gutters between side by side parts line up. The painter and the harness that checks the rules both call
 * these, so what is tested is what is drawn.
 */
object TileSlots {

    /**
     * The room a card may leave between itself and the edge of its slot and still reach that edge: 16 px at a short side of 1080 or 2 % of the
     * short side, whichever is more (a poster's short side is 1080 in card pixels, so this is about 22 px, and it scales with the poster).
     */
    fun slack(shortSide: Float): Float = max(16f * shortSide / 1080f, 0.02f * shortSide)

    /** A card [natural] along a slot's side [room]: the whole side when what is left is within [slack], else its natural size. */
    fun along(room: Float, natural: Float, slack: Float): Float {
        val n = min(natural, room)
        return if (room - n <= slack) room else n
    }

    /** Where a card of [size] starts inside [room]: [where] 0 at the start, 0.5 in the middle, 1 at the end of the room left. */
    fun offset(room: Float, size: Float, where: Float): Float = (room - size).coerceAtLeast(0f) * where.coerceIn(0f, 1f)

    /**
     * The cut positions of a horizontal group's [widths] as shares of their sum: where each gutter between neighbouring parts sits
     * (the middle of the gap [gap]), 0..1. Nested groups are not looked into.
     */
    fun cuts(widths: List<Float>, gap: Float): List<Float> {
        val total = widths.sum() + gap * (widths.size - 1)
        if (total <= 0f) return emptyList()
        val out = ArrayList<Float>()
        var at = 0f
        for (i in 0 until widths.size - 1) {
            at += widths[i]
            out += (at + gap / 2f) / total
            at += gap
        }
        return out
    }

    /**
     * How badly the gutters of [rows] (each row's [cuts], top to bottom) miss lining up: for every cut that has a cut in the next row (and the
     * one after) within [reach] of it but not exactly on it, the miss as a share of [reach] (0 = on the same line, 1 = as far as the
     * reach). Cuts further apart than [reach] belong to different grids and are not compared; a tiny miss is a straight line to the eye.
     */
    fun waterfall(rows: List<List<Float>>, reach: Float): Float {
        var off = 0f
        for (i in rows.indices) for (j in i + 1..min(i + 2, rows.size - 1)) {
            for (a in rows[i]) {
                var nearest = Float.MAX_VALUE
                for (b in rows[j]) nearest = min(nearest, abs(a - b))
                if (nearest <= reach && nearest > EXACT) off += nearest / reach
            }
        }
        return off
    }

    /**
     * How many more distinct gutter lines [rows] have than their widest row alone needs: cuts within [tol] of each other (a share of the
     * width) are one line. 0 when every row cuts at the places the widest row does (one grid), 1 for each extra line.
     */
    fun extraLines(rows: List<List<Float>>, tol: Float): Int {
        val all = rows.flatten().sorted()
        if (all.isEmpty()) return 0
        var lines = 1
        var last = all[0]
        for (c in all.drop(1)) if (c - last > tol) { lines++; last = c }
        return (lines - rows.maxOf { it.size }).coerceAtLeast(0)
    }

    /** Cuts closer than this (a share of the width) are on the same line: well under a pixel on any poster. */
    const val EXACT = 0.002f
}
