package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.epochDayOfMillis
import kotlin.math.abs

// ---------------------------------------------------------------------------------------------
// "Same exercise, then and now": what a Metric change card of an exercise can compare, and how.
// Plain Kotlin (no Android), so the JVM harness tests it. The pieces:
//   [FlexMeasure]          the three ways to compare: the 1RM, the best set, or the whole session (the exercise's sets).
//   [FlexBlock.measure]    the card's own choice; [FlexBinding.measure] is the person's change of it when the poster is made.
//   [metricLine]           the line (metric + subject) the card reads once the measure is applied: 1RM and best set are two
//                          metrics of the registry (FlexMetrics.kt), so they use the series and stats code that already exist.
//   [exerciseSessions]     for the Session measure: the sessions with the exercise nearest to the anchor and nearest to the
//                          anchor moved back by the gap. FlexBindings.kt loads their sets and puts them in [FlexSetsCompare].
//   [followingMeasure]     a Graph card that plots the same exercise as a Metric change card follows its measure.
// ---------------------------------------------------------------------------------------------

/** How an exercise is compared between two times. [metricId] is the metric whose series the stats (and a graph beside them) read. */
enum class FlexMeasure(val label: String, val metricId: String) {
    ONE_RM("1RM", "e1rm"),
    BEST_SET("Best set", "top_set"),
    /** The exercise's sets in the session nearest to each date (no series: [exerciseSessions]); a graph beside it plots the 1RM. */
    SESSION("Session", "e1rm")
}

/** Whether this metric is one an exercise can be compared by (its 1RM or its best set). */
val FlexMetric.isMeasure: Boolean get() = id == FlexMeasure.ONE_RM.metricId || id == FlexMeasure.BEST_SET.metricId

/** The measure this metric stands for (1RM or best set); null for any other metric. */
fun FlexMetric.measureOf(): FlexMeasure? = when (id) {
    FlexMeasure.ONE_RM.metricId -> FlexMeasure.ONE_RM
    FlexMeasure.BEST_SET.metricId -> FlexMeasure.BEST_SET
    else -> null
}

/** Whether this card is a Metric change card of an exercise's 1RM or best set: the card whose measure can be chosen. */
val FlexBlock.hasMeasure: Boolean
    get() = type == FlexBlockType.WORKOUT_STATS && stat == FlexWorkoutStat.METRIC && graph.lines.firstOrNull()?.kind?.isMeasure == true

/** The measure this card compares by for these choices: the person's, else the card's own. */
fun FlexBlock.measureFor(binding: FlexBinding?): FlexMeasure = binding?.measure ?: measure

/** [line] reading [measure]'s metric, its subject kept; a line of any other metric is left alone. */
private fun lineWith(line: FlexGraphLine, measure: FlexMeasure): FlexGraphLine =
    if (line.kind?.isMeasure == true) line.copy(metric = measure.metricId) else line

/** This card set to compare by [measure]: the measure, and its metric on the first line (the subject stays). */
fun FlexBlock.withMeasure(measure: FlexMeasure): FlexBlock =
    copy(measure = measure, graph = graph.copy(lines = graph.lines.mapIndexed { i, l -> if (i == 0) lineWith(l, measure) else l }))

/** The line a Metric change card reads for [binding]: the first line of its chosen graph, with the measure's metric. Null without a line. */
internal fun FlexBlock.metricLine(binding: FlexBinding?): FlexGraphLine? {
    val line = chosenGraph(binding).lines.firstOrNull() ?: return null
    return if (hasMeasure) lineWith(line, measureFor(binding)) else line
}

/**
 * This poster with each Graph card that plots an exercise's 1RM or best set following the Metric change card it sits with (the first
 * with the same window): when the person compares by best set, the graph beside it plots the best set too. A graph with no such card,
 * or of any other metric, is untouched.
 */
fun FlexSpec.followingMeasure(): FlexSpec {
    val leads = blocks.filter { it.enabled && it.hasMeasure }
    if (leads.isEmpty()) return this
    return copy(blocks = blocks.map { b ->
        val first = b.graph.lines.firstOrNull()
        if (b.type != FlexBlockType.GRAPH || first?.kind?.isMeasure != true) return@map b
        val lead = leads.firstOrNull { it.time == b.time } ?: return@map b
        b.copy(graph = b.graph.copy(lines = listOf(lineWith(first, lead.measure)) + b.graph.lines.drop(1)))
    })
}

// ---------------------------------------------------------------------------------------------
// The Session measure: the exercise's sets then and now
// ---------------------------------------------------------------------------------------------

/** The two sessions a Session comparison shows; either is null when there is none. */
class FlexSessionPair(val now: FlexSessionInfo?, val then: FlexSessionInfo?)

private fun FlexSessionInfo.hasExercise(name: String): Boolean = exerciseNames.any { it.equals(name, ignoreCase = true) }

/**
 * The sessions of [exercise] to compare: Now is the session with the exercise whose day is nearest to [anchor] (two equally near:
 * the later one); Then is the session with it, other than Now and before it, whose day is nearest to [thenDay] (two equally near: the
 * older one). A null [thenDay] (the card has no comparison) has no Then.
 */
fun exerciseSessions(sessions: List<FlexSessionInfo>, exercise: String, anchor: Int, thenDay: Int?): FlexSessionPair {
    val own = sessions.filter { it.hasExercise(exercise) }
    val now = own.minWithOrNull(compareBy<FlexSessionInfo> { abs(epochDayOfMillis(it.startedAt) - anchor) }.thenByDescending { it.startedAt })
    if (thenDay == null || now == null) return FlexSessionPair(now, null)
    val then = own
        .filter { it.id != now.id && it.startedAt < now.startedAt }
        .minWithOrNull(compareBy<FlexSessionInfo> { abs(epochDayOfMillis(it.startedAt) - thenDay) }.thenBy { it.startedAt })
    return FlexSessionPair(now, then)
}

/** One side of a Session comparison: the day of the session and the exercise's sets in it. */
data class FlexSetsSide(val dateText: String, val sets: List<FlexSetLine>)

/**
 * What a Metric change card in the Session measure shows ([FlexContent.setsCompare]): the [exercise], and its sets Then and Now side by side.
 * A side is null when there is no such session.
 */
data class FlexSetsCompare(val exercise: String, val then: FlexSetsSide?, val now: FlexSetsSide?)
