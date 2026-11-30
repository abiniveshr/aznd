package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.addDaysKey
import com.ashrdev.aznd.domain.streaks.dayKeysBetween
import com.ashrdev.aznd.ui.calendar.todayDayKey
import com.ashrdev.aznd.ui.workout.formatDuration

/**
 * Generic placeholder content for the small preset pictures (the Presets list): every block type has something to show,
 * but nothing in it is the person's own data. Words name what goes there ("Title", "Exercise", "Streak"), numbers are zero,
 * the graph is a gentle line and the calendar has a plain pattern of days. It needs no Context, so it is cheap and
 * the same on every phone; it does not change when the person's data does.
 *
 * Use [specFor] with it: it clears the choices a preset may hold that point at real things (a picked lift, a streak, a
 * photo, a graph variable), so every card falls back to this content.
 */
object FlexPlaceholderContent {
    /** The most items a list card can show (its "Max items" slider goes to 20). */
    private const val MAX_ITEMS = 20

    /** How far back the placeholder calendar days reach. */
    private const val CALENDAR_DAYS = 400

    /** The ids of the two placeholder graph lines. */
    private const val GRAPH_A = "placeholder:a"
    private const val GRAPH_B = "placeholder:b"

    /** The placeholder content; the same for every preset. */
    fun content(): FlexContent {
        val now = System.currentTimeMillis()
        val today = todayDayKey()
        val firstDay = addDaysKey(today, -(CALENDAR_DAYS - 1))
        // Every third day is highlighted: a neutral pattern, not anybody's log.
        val days = dayKeysBetween(firstDay, today).filterIndexed { i, _ -> i % 3 == 0 }
        return FlexContent(
            kicker = "",
            title = "Title",
            subtitle = "Subtitle",
            dateText = "Date",
            streaks = List(MAX_ITEMS) { FlexStreakItem(-(it + 1).toLong(), "Streak", 0, 0) },
            lifts = List(MAX_ITEMS) { FlexLiftItem("Exercise", 0.0, 0, null, 0.0, now) },
            exercises = List(MAX_ITEMS) { FlexExerciseItem("Exercise", List(3) { FlexSetLine(0.0, 0) }) },
            workoutPlan = List(MAX_ITEMS) { FlexWorkoutPlanItem("Exercise", 0, null) },
            stats = listOf(
                FlexStat("Duration", formatDuration(0)),
                FlexStat("Volume", "${"%,d".format(0L)} kg"),
                FlexStat("Sets", "0"),
                FlexStat("Exercises", "0")
            ),
            graphs = listOf(
                FlexGraphSeries(GRAPH_A, "Graph", "", false, "", graphPoints(now, 10.0, 1.0), startAtZero = false),
                FlexGraphSeries(GRAPH_B, "Graph 2", "", false, "", graphPoints(now, 14.0, 0.4), startAtZero = false)
            ),
            dayNote = "Your note",
            photoUri = null,
            calendars = listOf(FlexCalendarSource("placeholder", "Calendar", days.associateWith { FlexDay() }, firstDay)),
            calendarDay = "",
            calendarToday = today
        )
    }

    /** A gentle rising line: eight points, three days apart, [step] higher each time with a small wobble. */
    private fun graphPoints(now: Long, start: Double, step: Double): List<FlexChartPoint> {
        val day = 24L * 60 * 60 * 1000
        return (0 until 8).map { i ->
            FlexChartPoint(now - (7 - i) * 3 * day, start + i * step + (if (i % 2 == 0) 0.3 else -0.3))
        }
    }

    /**
     * [spec] with the choices that point at the person's own things cleared, so each card shows [content]: lists take the
     * first items up to their limit, photo cards become the empty photo look, graphs plot the two placeholder lines
     * (as many as the card had variables, at least one). A Text card's text and a Header card's own text stay: they are
     * part of the design.
     */
    fun specFor(spec: FlexSpec): FlexSpec = spec.copy(blocks = spec.blocks.map { b ->
        when (b.type) {
            FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.STREAKS -> b.copy(keys = null)
            FlexBlockType.PHOTO -> b.copy(keys = listOf(FLEX_NO_PHOTO))
            FlexBlockType.GRAPH -> b.copy(graph = b.graph.copy(variables = listOf(GRAPH_A, GRAPH_B).take(b.graph.variables.size.coerceIn(1, 2))))
            else -> b
        }
    })
}
