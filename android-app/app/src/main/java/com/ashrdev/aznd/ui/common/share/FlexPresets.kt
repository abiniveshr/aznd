package com.ashrdev.aznd.ui.common.share

import android.net.Uri
import com.ashrdev.aznd.data.workout.SessionWithSets
import com.ashrdev.aznd.data.workout.SetMode
import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.SetKind
import com.ashrdev.aznd.domain.workout.targetLabel
import com.ashrdev.aznd.ui.navigation.Destination
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.domain.streaks.dayKeysBetween
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.workout.TopExerciseStat
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import com.ashrdev.aznd.ui.workout.stats.estimatedOneRepMax
import com.ashrdev.aznd.ui.workout.formatDuration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

/** The navigation route that opens Flex on this preset. */
fun FlexPreset.route(
    a: Long = -1L,
    b: Long = -1L,
    s: String = "",
    aspect: FlexAspect? = null,
    card: String = "",
    then: Long = -1L
): String =
    Destination.Flex.createRoute(id, a, b, Uri.encode(s), aspect?.name.orEmpty(), Uri.encode(card), then)

/** Marks a photo block that shows one of the screen's own pictures ([FlexContent.photos]) in [FlexBlock.text]. */
const val FLEX_SCREEN_PHOTO = "screen"

/**
 * Brings a saved card up to date with the data it is about to show: nothing to do for most cards, but a
 * saved card can name a block type this version no longer has (dropped on load) and stored ids stay unique.
 */
fun FlexSpec.reconciled(): FlexSpec {
    if (blocks.isEmpty()) return this
    val seen = HashSet<Int>()
    var next = (blocks.maxOf { it.id }) + 1
    val fixed = blocks.map { b -> if (seen.add(b.id)) b else b.copy(id = next++).also { seen.add(it.id) } }
    return copy(blocks = fixed)
}

/** The parts of a [FlexContent] that are read from the app's data. */
object FlexContentLoader {

    internal fun date(ms: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))

    internal fun liftsFrom(top: List<TopExerciseStat>): List<FlexLiftItem> =
        top.groupBy { it.exerciseName }.values
            .mapNotNull { list -> list.maxByOrNull { it.bestPoint.e1rm } }
            .sortedByDescending { it.bestPoint.e1rm }
            .map {
                val p = it.bestPoint
                FlexLiftItem(it.exerciseName, p.topSetWeight, p.topSetReps, p.topSetRpe, p.e1rm, p.startedAt)
            }

    /** How long to wait for the workout history to arrive (it is a hot flow that starts empty). */
    private const val SESSIONS_WAIT_MS = 600L

    internal suspend fun allSessions(workout: WorkoutViewModel): List<SessionWithSets> =
        withTimeoutOrNull(SESSIONS_WAIT_MS) { workout.allSessions.first { it.isNotEmpty() } } ?: workout.allSessions.value

    /**
     * A streak's kept days as a Calendar source: every day from its start to today except its slips, as the card has
     * always marked them.
     */
    internal suspend fun streakSource(streaks: StreakViewModel, streakId: Long, name: String, startDate: String, today: String): FlexCalendarSource {
        val breaks = streaks.breaksForStreak(streakId).first().toSet()
        val kept = dayKeysBetween(startDate, today).filter { it !in breaks }
        return FlexCalendarSource("streak:$streakId", name, kept.associateWith { FlexDay() }, startDate)
    }

    /** The days a workout was done, as a Calendar source; null when none was. */
    internal fun workoutDays(sessions: List<SessionWithSets>): FlexCalendarSource? {
        val days = sessions.map { dayKeyOf(it.session.startedAt) }.toSortedSet()
        if (days.isEmpty()) return null
        return FlexCalendarSource("workouts", "Workout days", days.associateWith { FlexDay() }, days.first())
    }

    /** One finished session as content: its exercises with their sets, its best set per exercise, its totals and its photo. */
    internal fun sessionContent(data: SessionWithSets): FlexContent {
        val session = data.session
        val grouped = data.sets.sortedBy { it.orderIndex }.groupBy { it.exerciseName }

        val exercises = grouped.map { (name, sets) ->
            val lines = sets.map { st ->
                if (st.mode == SetMode.TIME) FlexSetLine(weightKg = st.weight, seconds = st.value, rpe = st.rpe)
                else FlexSetLine(weightKg = st.weight, reps = st.value, rpe = st.rpe)
            }
            val scores = sets.map { st ->
                if (st.mode == SetMode.REPS) estimatedOneRepMax(st.weight, st.value, st.rpe) ?: (st.value / 1000.0)
                else st.value / 1000.0
            }
            FlexExerciseItem(name, lines, scores.indices.maxByOrNull { scores[it] } ?: 0)
        }

        val lifts = grouped.mapNotNull { (name, sets) ->
            sets.filter { it.mode == SetMode.REPS }
                .mapNotNull { st -> estimatedOneRepMax(st.weight, st.value, st.rpe)?.let { st to it } }
                .maxByOrNull { it.second }
                ?.let { (st, e1rm) -> FlexLiftItem(name, st.weight, st.value, st.rpe, e1rm, session.startedAt) }
        }.sortedByDescending { it.e1rm }

        val elapsed = ((session.finishedAt - session.startedAt) / 1000L).toInt()
        val volume = data.sets.filter { it.mode == SetMode.REPS }.sumOf { it.weight * it.value }
        val stats = buildList {
            add(FlexStat("Duration", formatDuration(elapsed)))
            if (volume > 0.0) add(FlexStat("Volume", "${flexCount(volume.roundToLong())} kg"))
            add(FlexStat("Sets", flexCount(data.sets.size.toLong())))
            add(FlexStat("Exercises", grouped.size.toString()))
        }

        return FlexContent(
            kicker = "Session",
            title = session.workoutName,
            dateText = date(session.startedAt),
            exercises = exercises,
            lifts = lifts,
            stats = stats,
            photoUri = session.photoUri
        )
    }

    internal suspend fun workoutPlan(workout: WorkoutViewModel, workoutId: Long): FlexContent {
        val w = workout.getWorkout(workoutId) ?: return FlexContent(kicker = "Workout", title = "Workout")
        val view = workout.templateView(workoutId)
        val items = view.cards.map { card ->
            val ex = card.exerciseId?.let { view.exercises[it] }
            val type = ex?.type ?: ExerciseType.WEIGHTED
            val normal = card.rows.filter { it.kind == SetKind.NORMAL }
            val setCount = normal.size.coerceAtLeast(1)
            val partners = card.rows.filter { it.kind == SetKind.SUPERSET }
                .mapNotNull { r -> r.exerciseId?.let { view.exercises[it]?.name } }
                .distinct()
            val name = (listOf(ex?.name ?: "Exercise") + partners).joinToString(" + ")
            val labels = normal.mapNotNull { targetLabel(it, type, true) }.distinct()
            val target = if (labels.size == 1) "$setCount × ${labels[0].replace('-', '–')}" else null
            val tag = listOfNotNull(
                if (card.rows.any { it.kind == SetKind.SUPERSET }) "Superset" else null,
                if (card.rows.any { it.kind == SetKind.DROP }) "Drop set" else null
            ).joinToString(" · ").ifBlank { null }
            FlexWorkoutPlanItem(name, setCount, target, tag)
        }
        val totalSets = items.sumOf { it.sets }
        return FlexContent(
            kicker = "Workout",
            title = w.workout.name,
            subtitle = "${items.size} exercise${if (items.size == 1) "" else "s"} · $totalSets sets",
            workoutPlan = items
        )
    }
}
