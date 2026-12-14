package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.JavaRandom
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode

/**
 * The tilings Best fit starts from on a column grid: the cards, in order, are cut into bands (one under the other), and a band is either one
 * card across the whole width or a row of up to a poster's column count of columns, each column one card or a stack of cards. Putting a
 * card in any column of a band is what makes a tall list a column of its own beside a stack of smaller cards (a masonry), while every
 * band shares the grid's cut positions. The search scores them with the same rules as any other tiling, so a band that leaves room empty
 * loses to one that fills it. A title that runs across the top ([lead]) stays above all of them.
 */
object FlexGrid {

    /** The tilings of [ids] on a grid of [columns] columns, fewest bands first, at most [limit] of them. */
    fun candidates(ids: List<Int>, lead: Boolean, columns: Int, limit: Int = 400): List<TileNode> {
        val all = every(ids, lead, columns, MOST)
        if (all.size <= limit) return all
        // Too many to try: an even pick of them all, the first (fewest bands) always among them.
        return List(limit) { all[(it.toLong() * all.size / limit).toInt()] }
    }

    private const val MOST = 3000

    private fun every(ids: List<Int>, lead: Boolean, columns: Int, limit: Int): List<TileNode> {
        val head = if (lead) ids.take(1) else emptyList()
        val cards = ids.drop(head.size)
        val n = cards.size
        if (n == 0) return emptyList()
        val out = ArrayList<TileNode>()
        // Compositions of the cards into runs, fewest runs first.
        val cuts = (0 until (1 shl (n - 1))).sortedBy { it.countOneBits() }
        for (mask in cuts) {
            val runs = ArrayList<List<Int>>()
            var start = 0
            for (i in 0 until n - 1) if (mask and (1 shl i) != 0) { runs += cards.subList(start, i + 1); start = i + 1 }
            runs += cards.subList(start, n)
            val options = runs.map { bands(it, columns) }
            if (options.any { it.isEmpty() }) continue
            var combos: List<List<TileNode>> = listOf(emptyList())
            for (o in options) {
                combos = combos.flatMap { c -> o.map { c + it } }
                if (combos.size > limit) combos = combos.take(limit)
            }
            for (c in combos) {
                val parts = head.map { TileLeaf(it) as TileNode } + c
                out += if (parts.size == 1) parts[0] else TileGroup(true, parts, List(parts.size) { 0f })
                if (out.size >= limit) return out
            }
        }
        return out
    }

    /**
     * [tree] with its rows (side by side groups) cut at other places of the grid: every row takes one of the column weightings of its column
     * count ([wide] adds the quarters), at most [limit] trees, the tree itself not among them. The cuts are the grid's: halves, thirds and 2:1.
     */
    fun variants(tree: TileNode, wide: Boolean, limit: Int = 60): List<TileNode> {
        val rows = ArrayList<List<TileGroup>>()
        fun find(n: TileNode) { if (n is TileGroup) { if (!n.vertical) rows += listOf(n) else n.children.forEach { find(it) } } }
        find(tree)
        if (rows.isEmpty()) return emptyList()
        fun options(k: Int): List<List<Float>> = when (k) {
            2 -> listOf(listOf(1f, 1f), listOf(2f, 1f), listOf(1f, 2f)) + (if (wide) listOf(listOf(3f, 1f), listOf(1f, 3f)) else emptyList())
            3 -> listOf(listOf(1f, 1f, 1f), listOf(2f, 1f, 1f), listOf(1f, 1f, 2f), listOf(1f, 2f, 1f))
            else -> listOf(List(k) { 1f })
        }
        var combos: List<Map<TileGroup, List<Float>>> = listOf(emptyMap())
        for (r in rows) {
            val g = r[0]
            combos = combos.flatMap { c -> options(g.children.size).map { w -> c + (g to w) } }
            if (combos.size > limit * 4) combos = combos.shuffled(JavaRandom(7)).take(limit * 4)
        }
        fun rebuild(n: TileNode, pick: Map<TileGroup, List<Float>>): TileNode =
            if (n is TileGroup) TileGroup(n.vertical, n.children.map { rebuild(it, pick) }, if (!n.vertical && n in pick) pick.getValue(n) else n.weights) else n
        return combos.take(limit).map { rebuild(tree, it) }.filter { it != tree }
    }

    /** The ways to lay [run] as one band: a card alone is across the width, several cards are a row of 2..[columns] columns. */
    private fun bands(run: List<Int>, columns: Int): List<TileNode> {
        if (run.size == 1) return listOf(TileLeaf(run[0]))
        val out = ArrayList<TileNode>()
        for (k in 2..minOf(columns, run.size)) {
            // Restricted growth strings: column of each card, a new column only after all the earlier ones, so no row is listed twice.
            val at = IntArray(run.size)
            fun rec(i: Int, used: Int) {
                if (i == run.size) {
                    if (used == k) {
                        val cols = (0 until k).map { c ->
                            val members = run.indices.filter { at[it] == c }.map { TileLeaf(run[it]) as TileNode }
                            if (members.size == 1) members[0] else TileGroup(true, members, List(members.size) { 0f })
                        }
                        out += TileGroup(false, cols, List(k) { 1f })
                    }
                    return
                }
                if (used + (run.size - i) < k) return
                for (c in 0..minOf(used, k - 1)) { at[i] = c; rec(i + 1, maxOf(used, c + 1)) }
            }
            rec(0, 0)
        }
        return out
    }
}
