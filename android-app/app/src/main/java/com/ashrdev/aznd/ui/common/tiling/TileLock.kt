package com.ashrdev.aznd.ui.common.tiling

/**
 * Tiles locked together: the tiles of a locked group are always neighbours in one row, or in one column. Which of
 * the two is not fixed here: whoever lays the tiles out picks it ([TileAligner] when it searches, see
 * [AlignItem.lock]; for a tiling that already exists, the caller picks among the [repairs]).
 *
 * A group is a list of tile ids, in the order they should read. Tiles of it that are not in a tiling are ignored.
 */
object TileLock {

    /** Past this many broken groups at once, only one orientation per group is offered (each doubles the choices). */
    private const val MAX_CHOICES = 8

    /** Whether the tiles of [group] that are in [tree] are neighbouring tiles of one row or one column. */
    fun holds(tree: TileNode?, group: Collection<Int>): Boolean {
        val present = TileTree.leaves(tree).filterTo(HashSet()) { it in group }
        return present.size < 2 || inLine(tree, present)
    }

    /** Whether every group of [groups] holds in [tree]. */
    fun holdsAll(tree: TileNode?, groups: List<List<Int>>): Boolean = groups.all { holds(tree, it) }

    private fun inLine(node: TileNode?, ids: Set<Int>): Boolean {
        if (node !is TileGroup) return false
        val at = node.children.indices.filter { i -> node.children[i].let { it is TileLeaf && it.id in ids } }
        if (at.size == ids.size) return at.last() - at.first() == at.size - 1
        return node.children.any { inLine(it, ids) }
    }

    /**
     * [tree] with every broken group brought together again, once per way of doing it: each broken group as a row and
     * as a column. A group gathers where one of its tiles is: at [lead] when that tile is in it (a tile the person
     * just dragged takes its group along), else at its first tile. Just [tree] when nothing is broken.
     */
    fun repairs(tree: TileNode?, groups: List<List<Int>>, lead: Int? = null): List<TileNode> {
        if (tree == null) return emptyList()
        var out = listOf<TileNode>(tree)
        // The dragged tile's group goes first, so it stays where it was dropped.
        for (group in groups.sortedBy { if (lead != null && lead in it) 0 else 1 }) {
            val next = ArrayList<TileNode>()
            for (t in out) {
                if (holds(t, group)) {
                    next += t
                    continue
                }
                val present = group.filter { it in TileTree.leaves(t) }
                val anchor = if (lead != null && lead in present) lead else TileTree.leaves(t).first { it in present }
                val column = gathered(t, present, anchor, vertical = true)
                next += column
                if (out.size * 2 <= MAX_CHOICES) next += gathered(t, present, anchor, vertical = false)
            }
            out = next.distinct()
        }
        return out
    }

    /**
     * [tree] with the tile [id] moved one place towards [side], where [over] is the tile next to it on that side (null:
     * there is none, so it goes to that side of the whole area). Two tiles of one group, or two of none, change places.
     * Otherwise the tile goes past [over], or past all of [over]'s group, and its own group is left broken for
     * [repairs] to bring after it. Null when nothing can be done.
     */
    fun stepped(tree: TileNode, groups: List<List<Int>>, id: Int, over: Int?, side: DropZone): TileNode? {
        val all = TileTree.leaves(tree).toSet()
        if (over == null) return TileTree.moveBeside(tree, id, all, side)
        val own = groups.firstOrNull { id in it }
        val theirs = groups.firstOrNull { over in it }
        if (own == theirs) return TileTree.moveTo(tree, id, over, DropZone.SWAP)
        val past = theirs?.filterTo(HashSet()) { it in all } ?: setOf(over)
        return TileTree.moveBeside(tree, id, past, side)
    }

    /** [tree] with the tiles [ids] taken out and put back as one row or column where the tile [anchor] is. */
    private fun gathered(tree: TileNode, ids: List<Int>, anchor: Int, vertical: Boolean): TileNode {
        val all = TileTree.leaves(tree).toSet()
        val without = TileTree.prune(tree, all - (ids.toSet() - anchor)) ?: return tree
        val line = TileGroup(vertical, ids.map { TileLeaf(it) }, List(ids.size) { 0f })
        fun place(n: TileNode): TileNode = when (n) {
            is TileLeaf -> if (n.id == anchor) line else n
            is TileGroup -> TileGroup(n.vertical, n.children.map { place(it) }, n.weights)
        }
        // Pruning to every tile changes nothing but tidies: a column inside a column becomes one column.
        return TileTree.prune(place(without), all) ?: tree
    }
}
