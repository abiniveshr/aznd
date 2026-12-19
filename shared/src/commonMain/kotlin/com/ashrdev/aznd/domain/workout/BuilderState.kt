package com.ashrdev.aznd.domain.workout

/**
 * Pure, immutable state of the workout builder: the flat set list plus a counter for temporary
 * ids. Every action returns a NEW state, so it is trivially testable and fits a StateFlow.
 *
 * Temporary ids are NEGATIVE (Room's real ids are positive); Room assigns real ids on
 * TrainingRepository.saveTemplate. Rows with no exercise are dropped by [rowsForSave].
 * Template rows never hold logged values, so changing an exercise never needs to clear them.
 */
data class BuilderState(
    val rows: List<SetRow> = emptyList(),
    val nextTempId: Long = -1L
) {
    // Computed once per state instance; not part of equals/hashCode/copy.
    val cards: List<SetCard> by lazy { SetTree.cards(rows) }
    val depthById: Map<Long, Int> by lazy { SetTree.depthById(rows) }

    /** Rows to hand to TrainingRepository.saveTemplate. */
    fun rowsForSave(): List<SetRow> = SetTree.dropUnsetRows(rows)

    /** True if at least one row would survive a save. */
    val hasContent: Boolean get() = rows.any { it.exerciseId != null }

    fun addCard(): BuilderState = mutate { SetTree.addEmptyCard(rows, it) }

    /** Card header dropdown. */
    fun pickCardExercise(anyRowIdInCard: Long, exerciseId: Long, clearValues: Boolean = false): BuilderState =
        mutate { SetTree.setCardExercise(rows, anyRowIdInCard, exerciseId, clearValues, it) }

    /** A superset row's own dropdown. */
    fun pickRowExercise(rowId: Long, exerciseId: Long, clearValues: Boolean = false): BuilderState =
        mutate { SetTree.setRowExercise(rows, rowId, exerciseId, clearValues) }

    fun addDrop(rowId: Long): BuilderState = mutate { SetTree.addDrop(rows, rowId, it) }
    fun addSuperset(rowId: Long): BuilderState = mutate { SetTree.addSuperset(rows, rowId, it) }
    fun duplicate(rowId: Long): BuilderState = mutate { SetTree.duplicate(rows, rowId, it) }

    /** A SUPERSET partner with [exerciseId] under each of [rowIds] (the sets of one exercise: they then alternate). */
    fun addSupersetWith(rowIds: List<Long>, exerciseId: Long): BuilderState {
        var st = this
        for (id in rowIds) {
            val before = st.rows.mapTo(HashSet()) { it.id }
            st = st.addSuperset(id)
            val added = st.rows.firstOrNull { it.id !in before }?.id ?: continue
            st = st.pickRowExercise(added, exerciseId)
        }
        return st
    }
    fun delete(rowId: Long): BuilderState = mutate { SetTree.delete(rows, rowId) }

    /** Drag-to-reorder: the card at [from] moves to [to] (indexes into [cards]). */
    fun moveCard(from: Int, to: Int): BuilderState = copy(rows = SetTree.moveCard(rows, from, to))

    /** New empty set at the bottom of the card that contains [anyRowIdInCard]. */
    fun addSet(anyRowIdInCard: Long, copyWeight: Boolean = false): BuilderState =
        mutate { SetTree.addSetToCard(rows, anyRowIdInCard, it, copyWeight) }

    /**
     * Undo of [delete]: [before] is the row list from before the delete. Removed rows come back with
     * fresh temporary ids and their values, at their old place; rows that moved up to the deleted
     * row's parent go back under it. Rows edited since stay as they are.
     */
    fun restoreDeleted(before: List<SetRow>, deletedId: Long): BuilderState {
        val deleted = before.firstOrNull { it.id == deletedId } ?: return this
        val old = before.associateBy { it.id }
        val present = rows.mapTo(HashSet()) { it.id }
        val ids = DescendingIds(nextTempId)
        val newId = HashMap<Long, Long>()
        before.forEach { if (it.id !in present) newId[it.id] = ids.next() }
        fun fix(id: Long?): Long? = id?.let { newId[it] ?: it }
        val kept = rows.map { r ->
            val o = old[r.id]
            if (o != null && (o.parentId != r.parentId || o.kind != r.kind)) {
                r.copy(parentId = fix(o.parentId), kind = o.kind, position = o.position)
            } else {
                r
            }
        }
        val back = before.filter { it.id !in present }.map { r ->
            r.copy(id = newId.getValue(r.id), parentId = fix(r.parentId))
        }
        val parent = fix(deleted.parentId)
        val all = kept + back
        val restoredId = newId.getValue(deletedId)
        val siblings = all.filter { it.parentId == parent && it.id != restoredId }
            .sortedWith(compareBy<SetRow>({ it.position }, { it.id }))
        val order = siblings.toMutableList()
        order.add(deleted.position.coerceIn(0, order.size), all.first { it.id == restoredId })
        val position = order.withIndex().associate { (i, r) -> r.id to i }
        val fixed = all.map { r -> position[r.id]?.let { r.copy(position = it) } ?: r }
        return BuilderState(SetTree.ordered(fixed), ids.peek())
    }

    /** Removes a whole card: every one of its rows (drops and supersets included). */
    fun deleteRows(rowIds: List<Long>): BuilderState = rowIds.fold(this) { state, id -> state.delete(id) }

    /** Store a parsed target. DROP rows never get targets. */
    fun setTarget(rowId: Long, min: Int?, max: Int?): BuilderState {
        val row = rows.firstOrNull { it.id == rowId } ?: return this
        if (row.kind == SetKind.DROP) return this
        return copy(rows = rows.map { if (it.id == rowId) it.copy(targetMin = min, targetMax = max) else it })
    }

    /**
     * Put the warm-up / top-set flag on a row, or clear it with null. DROP rows never get one.
     * Works the same in the builder (configuration) and the logger.
     */
    fun setTag(rowId: Long, tag: SetTag?): BuilderState = updateRow(rowId) { r ->
        if (r.kind == SetKind.DROP || r.tag == tag) null else r.copy(tag = tag)
    }

    /** Parse [text] and store it; Incomplete/Invalid text keeps the stored target. */
    fun setTargetText(rowId: Long, text: String): BuilderState = when (val p = parseTarget(text)) {
        is TargetParse.Valid -> setTarget(rowId, p.min, p.max)
        else -> this
    }

    // ---- logger (Phase 4): the same state also drives the active session ----

    /** Type [text] into a logger field; invalid text keeps the old value, blank clears it. */
    fun setField(rowId: Long, field: LogField, text: String): BuilderState =
        updateRow(rowId) { applyFieldText(it, field, text) }

    /** Logger: the rest after a set (seconds; null = default, 0 = deleted). */
    fun setRest(rowId: Long, sec: Int?): BuilderState = updateRow(rowId) { r ->
        if (r.restSec == sec) null else r.copy(restSec = sec)
    }

    /** Tapping the "Previous:" line: fills the row's EMPTY weight / reps / seconds from [prev] (never RPE). */
    fun fillFromPrevious(rowId: Long, prev: SetRow): BuilderState = updateRow(rowId) { r ->
        val weight = prev.weightKg?.takeIf { it != 0.0 }
        val reps = prev.reps?.takeIf { it > 0 }
        val seconds = prev.durationSec?.takeIf { it > 0 }
        val filled = r.copy(
            weightKg = r.weightKg ?: weight,
            reps = r.reps ?: reps,
            durationSec = r.durationSec ?: seconds
        )
        if (filled == r) null else filled
    }

    /** Tapping a "Suggest ..." hint. */
    fun applySuggestion(rowId: Long, type: ExerciseType, fieldKg: Double): BuilderState =
        updateRow(rowId) { applySuggestionTo(it, type, fieldKg) }

    /** After syncSessionRows: swap temporary ids for the real ones (ids not in [idMap] stay). */
    fun remapIds(idMap: Map<Long, Long>): BuilderState = copy(
        rows = rows.map { it.copy(id = idMap[it.id] ?: it.id, parentId = it.parentId?.let { p -> idMap[p] ?: p }) }
    )

    private inline fun updateRow(rowId: Long, op: (SetRow) -> SetRow?): BuilderState {
        val row = rows.firstOrNull { it.id == rowId } ?: return this
        val updated = op(row) ?: return this
        return copy(rows = rows.map { if (it.id == rowId) updated else it })
    }

    private inline fun mutate(op: (IdSource) -> List<SetRow>): BuilderState {
        val ids = DescendingIds(nextTempId)
        val out = op(ids)
        return BuilderState(out, ids.peek())
    }

    private class DescendingIds(private var n: Long) : IdSource {
        override fun next(): Long = n--
        fun peek(): Long = n
    }

    companion object {
        /** Loaded template; a brand-new (empty) workout starts with one empty card. */
        fun from(saved: List<SetRow>): BuilderState {
            val base = BuilderState(SetTree.ordered(saved))
            return if (saved.isEmpty()) base.addCard() else base
        }
    }
}

/**
 * Row captions inside one card. Working NORMAL rows count "Set 1", "Set 2"...; warm-ups are not
 * counted and read "Warm-up" ("Warm-up 1", "Warm-up 2"... when the card has more than one);
 * DROP = "Drop"; SUPERSET = "Superset" ("Warm-up superset" when flagged as a warm-up).
 * The top-set flag does not change the caption: it is shown as a separate subtext ([topSetSubtext]).
 */
fun setLabels(card: SetCard): Map<Long, String> {
    var n = 0
    var w = 0
    val warmups = card.rows.count { it.kind == SetKind.NORMAL && it.isWarmup }
    return card.rows.associate { r ->
        r.id to when (r.kind) {
            SetKind.NORMAL -> if (r.isWarmup) {
                if (warmups > 1) "Warm-up ${++w}" else "Warm-up"
            } else {
                "Set ${++n}"
            }
            SetKind.DROP -> "Drop"
            SetKind.SUPERSET -> if (r.isWarmup) "Warm-up superset" else "Superset"
        }
    }
}

/**
 * "Top set" for a row the user explicitly flagged TOP, else null. A top set the engine only
 * inferred (E1rmCalculator.topSet) is never shown.
 */
fun topSetSubtext(row: SetRow): String? = if (row.tag == SetTag.TOP) SetTag.TOP.label else null
