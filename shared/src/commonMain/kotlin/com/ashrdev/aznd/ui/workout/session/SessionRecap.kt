package com.ashrdev.aznd.ui.workout.session

import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.formatWeight
import kotlin.math.abs

/** One exercise of the running session as the last page lists it: how many sets are logged and the best of them. */
class RecapLine(val exerciseId: Long, val name: String, val sets: Int, val best: String?)

/** A set counts once it has reps or seconds (the same rule the finished session's stats use). */
fun isLoggedRow(row: SetRow): Boolean = (row.reps ?: 0) > 0 || (row.durationSec ?: 0) > 0

/** One line per exercise in the session, in page order (a superset partner is its own line). */
fun buildRecap(cards: List<SetCard>, byId: Map<Long, Exercise>): List<RecapLine> {
    val seen = LinkedHashSet<Long>()
    val rowsBy = LinkedHashMap<Long, MutableList<SetRow>>()
    for (card in cards) for (row in card.rows) {
        val id = row.exerciseId ?: continue
        if (seen.add(id)) rowsBy[id] = mutableListOf()
        rowsBy.getValue(id) += row
    }
    return rowsBy.mapNotNull { (id, rows) ->
        val ex = byId[id] ?: return@mapNotNull null
        val logged = rows.filter(::isLoggedRow).filter { !it.isWarmup }.ifEmpty { rows.filter(::isLoggedRow) }
        RecapLine(id, ex.name, rows.count(::isLoggedRow), bestSetText(ex.type, logged))
    }
}

/** The heaviest set (most reps / longest hold for the bodyweight types): "82.5 kg x 8". */
fun bestSetText(type: ExerciseType, logged: List<SetRow>): String? {
    if (logged.isEmpty()) return null
    return when (type) {
        ExerciseType.WEIGHTED -> logged.maxWithOrNull(compareBy<SetRow>({ it.weightKg ?: 0.0 }, { it.reps ?: 0 }))?.let {
            "${formatWeight(it.weightKg ?: 0.0)} kg x ${it.reps ?: 0}"
        }
        ExerciseType.ASSISTED_BODYWEIGHT -> logged.minWithOrNull(compareBy<SetRow>({ abs(it.weightKg ?: 0.0) }, { -(it.reps ?: 0) }))?.let {
            "${formatWeight(abs(it.weightKg ?: 0.0))} kg assist x ${it.reps ?: 0}"
        }
        ExerciseType.BODYWEIGHT_REPS -> logged.maxWithOrNull(compareBy<SetRow>({ it.reps ?: 0 }, { it.weightKg ?: 0.0 }))?.let {
            val extra = it.weightKg?.takeIf { w -> w > 0.0 }?.let { w -> " +${formatWeight(w)} kg" }.orEmpty()
            "${it.reps ?: 0} reps$extra"
        }
        ExerciseType.TIME_HELD -> logged.maxByOrNull { it.durationSec ?: 0 }?.let { "${it.durationSec ?: 0} s" }
    }
}
