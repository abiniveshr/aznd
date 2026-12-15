package com.ashrdev.aznd.ui.workout.session

import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.SetCompletion
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.completionOf

/**
 * The sets done and the sets in all, for the "workout in progress" notification. A set counts once all its data is
 * entered (completionOf), the same rule the logger uses for its ticks. [typeOf] gives each exercise's type.
 */
fun activeSetCounts(rows: List<SetRow>, typeOf: (Long) -> ExerciseType?, rpeOn: Boolean): Pair<Int, Int> {
    val sets = rows.filter { it.exerciseId != null }
    val done = sets.count { r ->
        val type = r.exerciseId?.let(typeOf) ?: return@count false
        completionOf(r, type, rpeOn) == SetCompletion.COMPLETE
    }
    return done to sets.size
}
