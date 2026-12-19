package com.ashrdev.aznd.ui.workout.history

import com.ashrdev.aznd.data.workout.SessionWithSets
import com.ashrdev.aznd.domain.GraphRange
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.shiftDaysMillis
import com.ashrdev.aznd.platform.startOfDayMillis
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.calendar.todayDayKey
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

// Numbers behind the center page of Workout History. Pure functions over the history sessions,
// no UI, so they're easy to reason about (and to test).

internal data class NamedCount(val name: String, val count: Int)

internal data class HistoryStats(
    val totalSessions: Int,
    /** Sessions per week since the first session (never divided by less than one week). */
    val sessionsPerWeek: Double,
    /** Workout (preset) with the most sessions. Ties go to the one done most recently. */
    val topWorkout: NamedCount?,
    /** Exercise that appears in the most sessions (not sets). Ties go to the most recent. */
    val topExercise: NamedCount?
)

/** [sessions] are expected newest first, which is what decides the ties. */
internal fun computeHistoryStats(
    sessions: List<SessionWithSets>,
    nowMillis: Long = nowMillis()
): HistoryStats {
    if (sessions.isEmpty()) return HistoryStats(0, 0.0, null, null)

    // The shared graph module's window maths: lifetime = from the first session until now, never
    // less than one week, so a brand-new log doesn't read as a huge per-week figure.
    val weeks = GraphWindow.windowWeeks(sessions, GraphRange.MAX, nowMillis) { it.session.startedAt }

    val topWorkout = sessions
        .groupBy { it.session.workoutId }
        .map { (_, group) ->
            val name = group.maxByOrNull { it.session.startedAt }?.session?.workoutName ?: ""
            NamedCount(name, group.size)
        }
        .maxByOrNull { it.count }

    val exerciseCounts = linkedMapOf<String, Int>()
    for (item in sessions) {
        for (name in item.sets.map { it.exerciseName }.toSet()) {
            exerciseCounts[name] = (exerciseCounts[name] ?: 0) + 1
        }
    }
    val topExercise = exerciseCounts.maxByOrNull { it.value }?.let { NamedCount(it.key, it.value) }

    return HistoryStats(
        totalSessions = sessions.size,
        sessionsPerWeek = sessions.size / weeks,
        topWorkout = topWorkout,
        topExercise = topExercise
    )
}

internal data class FrequencyPoint(val dayKey: String, val count: Int)

/**
 * For every day from the first session to today, how many sessions fall in the 7 days ending that
 * day (that day included). Plotted over time it shows whether you're training more or less often.
 * The graph's own time-range setting then decides how much of it is shown. Several sessions in one
 * day each count.
 */
internal fun rollingWeeklyCounts(sessions: List<SessionWithSets>): List<FrequencyPoint> {
    if (sessions.isEmpty()) return emptyList()
    val perDay = sessions.groupingBy { dayKeyOf(it.session.startedAt) }.eachCount()
    val today = todayDayKey()
    val start = perDay.keys.minOrNull() ?: return emptyList()

    val window = 7
    // Start the walk a window early, so the first plotted day already has its full 7 days behind it.
    val walkStart = shiftDay(start, -(window - 1))
    val keys = ArrayList<String>()
    var dayMs = parseDay(walkStart)
    var key = walkStart
    while (key <= today) {
        keys += key
        dayMs = shiftDaysMillis(dayMs, 1)
        key = dayKeyOf(dayMs)
    }

    val counts = IntArray(keys.size) { perDay[keys[it]] ?: 0 }
    val points = ArrayList<FrequencyPoint>()
    var sum = 0
    for (i in keys.indices) {
        sum += counts[i]
        if (i >= window) sum -= counts[i - window]
        if (i >= window - 1) points += FrequencyPoint(keys[i], sum)
    }
    return points
}

private fun parseDay(dayKey: String): Long =
    LocalDate(dayKey.substring(0, 4).toInt(), 1, 1)
        .plus(DatePeriod(months = dayKey.substring(5, 7).toInt() - 1, days = dayKey.substring(8, 10).toInt() - 1))
        .startOfDayMillis()

private fun shiftDay(dayKey: String, days: Int): String {
    return dayKeyOf(shiftDaysMillis(parseDay(dayKey), days))
}

/** Start of the given day (local time), as epoch millis: the timestamp a graph point needs. */
internal fun dayKeyMillis(dayKey: String): Long = parseDay(dayKey)
