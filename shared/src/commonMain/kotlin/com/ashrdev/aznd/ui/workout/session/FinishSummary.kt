package com.ashrdev.aznd.ui.workout.session

import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.domain.workout.LoggedSetData
import com.ashrdev.aznd.domain.workout.SessionStatsCalculator
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.StatsExercise

/** The numbers of the running session: the stats strip and the end page. */
class FinishSummary(
    val durationSeconds: Int,
    val exercises: Int,
    val sets: Int,
    val volumeKg: Double,
    val kcal: Double
)

/**
 * Volume, set count and kcal come from the same calculator the history stats use, so the summary
 * matches what the finished session will show. A set counts once it has reps or seconds.
 */
fun buildFinishSummary(session: LoggerSession, rows: List<SetRow>, exercises: List<Exercise>, now: Long): FinishSummary {
    val known = exercises.associate {
        it.id to StatsExercise(it.id, it.name, it.type, it.bodyweightShare, it.primaryMuscle, it.secondaryMuscles)
    }
    val data = rows.mapNotNull { r ->
        r.exerciseId?.let { ex ->
            LoggedSetData(
                exerciseId = ex,
                sessionId = session.id,
                workoutId = session.workoutId,
                startedAt = session.startedAt,
                finishedAt = now,
                bodyweightKg = session.bodyweightKg,
                kind = r.kind,
                weightKg = r.weightKg,
                reps = r.reps,
                durationSec = r.durationSec,
                rpe = r.rpe
            )
        }
    }
    val stat = SessionStatsCalculator.all(data, known).firstOrNull()
    val logged = data.filter { it.isLogged && known.containsKey(it.exerciseId) }
    return FinishSummary(
        durationSeconds = ((now - session.startedAt) / 1000L).toInt().coerceAtLeast(0),
        exercises = logged.map { it.exerciseId }.distinct().size,
        sets = stat?.sets ?: 0,
        volumeKg = stat?.volumeKg ?: 0.0,
        kcal = stat?.kcal ?: 0.0
    )
}
