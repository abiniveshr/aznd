package com.ashrdev.aznd.ui.common.share

// ---------------------------------------------------------------------------------------------
// Metrics: what a Graph card (and the stat cards that read a metric) can show.
// Plain Kotlin (no Android), so the JVM harness tests it.
//
// THE DESIGN
//
//  A metric is a KIND of measurement ("1RM of an exercise", "Bodyweight", "Streak progress of a streak"). A preset fixes the
//  kind and the window ([FlexTime]); the SUBJECT (which exercise, which streak) is filled when the poster is made:
//    - by the screen the share started on, when it supplies that kind of subject ([FlexPreset.suppliesSubjects]):
//      Exercise supplies its exercise, Streak day its streak, Workout and Workout session their workout;
//    - else by the card's + slot (FlexFillDialog, whose Graph picker asks for the subject).
//  A metric without a subject (bodyweight, volume ...) needs nothing when the poster is made.
//
//  The pieces:
//    [FlexMetric]       one entry of the registry [FlexMetrics.all]: id, label, unit, group, [FlexSubjectKind], how a window
//                       becomes one number ([FlexTotal]), where its series come from ([FlexMetricSource]) and the series id.
//    [FlexGraphLine]    a metric and its subject (null = still to be asked). A [FlexGraphConfig] holds one or two lines.
//    [FlexGraphSeries]  the points of one metric for one subject, made by FlexGraphLoader (Android side); its id is the
//                       metric's series id, so series and lines always find each other.
//    FlexSeriesMath.kt  everything done with a series and a window: the points in it, its total, the stats of a card.
//    FlexTime.kt        the windows themselves.
//
//  ADDING A METRIC
//    1. One entry in [FlexMetrics.all]. The pickers, the editor, the screens' supply rules and the card slots follow from it;
//       no UI code changes.
//    2. Its series. If its [FlexMetricSource] already exists (DASHBOARD, EXERCISE_HISTORY, STREAKS) and the loader already
//       makes series with that id, that is all. A metric that needs new data adds a [FlexMetricSource] entry; the loader's
//       `when` over the sources then fails to compile until the new loader is written (FlexGraphLoader.load).
//    3. A new kind of subject (a muscle, say) adds a [FlexSubjectKind] and says in [FlexPreset.suppliesSubjects] which screens
//       supply it; the Graph picker lists the subjects found in the loaded series (FlexGraphSeries.subject / subjectName).
//    FlexMetricsTest-style checks (see the JVM tests): ids are unique, every subject metric's series key has "{subject}",
//    and a series id parses back to the line it was made from.
// ---------------------------------------------------------------------------------------------

/** What a metric is "of": nothing, an exercise (by name), a streak (by id) or a workout (by id). The subject is kept as text. */
enum class FlexSubjectKind(val label: String) { NONE("Nothing"), EXERCISE("Exercise"), STREAK("Streak"), WORKOUT("Workout") }

/** How the points of a window become one number. */
enum class FlexTotal { LAST, SUM, AVERAGE, BEST }

/** Which part of the loader makes a metric's series (see FlexGraphLoader.load). */
enum class FlexMetricSource { DASHBOARD, EXERCISE_HISTORY, STREAKS }

/**
 * One kind of measurement. [seriesKey] is the id of its series: plain for a metric without a subject, else it holds
 * "{subject}" ("e1rm:{subject}"). Series ids of metrics that were already stored keep their old form, so old cards still find them.
 */
class FlexMetric(
    val id: String,
    val label: String,
    val group: String,
    val unit: String,
    val subject: FlexSubjectKind,
    val total: FlexTotal,
    val source: FlexMetricSource,
    val seriesKey: String
) {
    val asksSubject: Boolean get() = subject != FlexSubjectKind.NONE

    /** The id of the series of [subjectValue] (ignored without a subject); null when the subject is needed and missing. */
    fun seriesId(subjectValue: String?): String? = when {
        !asksSubject -> seriesKey
        subjectValue.isNullOrEmpty() -> null
        else -> seriesKey.replace(SUBJECT, subjectValue)
    }

    /** The subject a series id of this metric holds: "" for a metric without one, null when [seriesId] is not this metric's. */
    fun subjectOf(seriesId: String): String? {
        if (!asksSubject) return if (seriesId == seriesKey) "" else null
        val at = seriesKey.indexOf(SUBJECT)
        val head = seriesKey.substring(0, at)
        val tail = seriesKey.substring(at + SUBJECT.length)
        if (seriesId.length <= head.length + tail.length || !seriesId.startsWith(head) || !seriesId.endsWith(tail)) return null
        return seriesId.substring(head.length, seriesId.length - tail.length)
    }

    /** The screens that fill this metric's subject by themselves (empty without a subject). */
    val suppliedBy: List<FlexPreset>
        get() = if (asksSubject) FLEX_MENU_SCREENS.filter { subject in it.suppliesSubjects() } else emptyList()

    /** The line under a metric in the preset editor: its subject is asked when the poster is made, and by which screens it is filled in. */
    fun subjectNote(): String {
        if (!asksSubject) return ""
        val screens = suppliedBy.joinToString(" and ") { it.label }
        return "The ${subject.label.lowercase()} is asked when the poster is made" + if (screens.isEmpty()) "." else " (a share from $screens fills it in)."
    }

    private companion object {
        const val SUBJECT = "{subject}"
    }
}

/** How a metric is listed in a picker: its name and unit ("Bodyweight (kg)"). */
val FlexMetric.listName: String get() = if (unit.isBlank()) label else "$label ($unit)"

/** The metric of a line and the subject it is about; [subject] null = not asked yet. */
data class FlexGraphLine(val metric: String, val subject: String? = null) {
    val kind: FlexMetric? get() = FlexMetrics.byId(metric)

    /** The id of this line's series; null while the metric is unknown or its subject is not set. */
    fun seriesId(): String? = kind?.seriesId(subject)

    /** Whether this line is complete: a known metric, and its subject when it needs one. */
    val isFilled: Boolean get() = seriesId() != null
}

/**
 * GRAPH (and the stat cards that read a metric): one or two [lines] (first = main, second = "compare with"); empty = not set up
 * yet. The window is the card's own ([FlexBlock.time]).
 */
data class FlexGraphConfig(val lines: List<FlexGraphLine> = emptyList()) {
    /** Every line names a metric the registry knows (the subjects may still be asked): what a card in a preset must have. */
    val isChosen: Boolean get() = lines.isNotEmpty() && lines.all { it.kind != null }

    /** Every line is complete: the card can be drawn. */
    val isFilled: Boolean get() = lines.isNotEmpty() && lines.all { it.isFilled }

    /** This config with each line's subject set from [values] when its metric asks for that kind of subject (a screen's own item wins over what was there). */
    fun withSubjects(values: Map<FlexSubjectKind, String>): FlexGraphConfig = copy(lines = lines.map { line ->
        val value = line.kind?.let { values[it.subject] }
        if (value == null) line else line.copy(subject = value)
    })

    /** The kinds of subject the lines still need. */
    fun missingSubjects(): List<FlexSubjectKind> = lines.filter { it.kind != null && !it.isFilled }.mapNotNull { it.kind?.subject }
}

object FlexMetrics {
    const val GROUP_NUTRITION = "Nutrition"
    const val GROUP_BODY = "Body"
    const val GROUP_WORKOUT = "Workout"
    const val GROUP_EXERCISE = "Exercise"
    const val GROUP_STREAKS = "Streaks"

    private fun plain(id: String, label: String, group: String, unit: String, total: FlexTotal) =
        FlexMetric(id, label, group, unit, FlexSubjectKind.NONE, total, FlexMetricSource.DASHBOARD, id)

    /** Every metric, in picker order. The ids of the plain ones are the dashboard's series ids. */
    val all: List<FlexMetric> = listOf(
        plain("calories", "Calories eaten", GROUP_NUTRITION, "kcal", FlexTotal.AVERAGE),
        plain("protein", "Protein", GROUP_NUTRITION, "g", FlexTotal.AVERAGE),
        plain("carbs", "Carbs", GROUP_NUTRITION, "g", FlexTotal.AVERAGE),
        plain("fat", "Fat", GROUP_NUTRITION, "g", FlexTotal.AVERAGE),
        plain("burned", "Calories burned", GROUP_NUTRITION, "kcal", FlexTotal.AVERAGE),
        plain("bodyweight", "Bodyweight", GROUP_BODY, "kg", FlexTotal.LAST),
        plain("body_fat", "Body fat", GROUP_BODY, "%", FlexTotal.LAST),
        plain("volume", "Workout volume", GROUP_WORKOUT, "kg", FlexTotal.SUM),
        plain("workout_minutes", "Workout time", GROUP_WORKOUT, "min", FlexTotal.SUM),
        plain("sets", "Sets", GROUP_WORKOUT, "sets", FlexTotal.SUM),
        FlexMetric("e1rm", "1RM of an exercise", GROUP_EXERCISE, "kg", FlexSubjectKind.EXERCISE, FlexTotal.BEST, FlexMetricSource.EXERCISE_HISTORY, "e1rm:{subject}"),
        FlexMetric("top_set", "Best set of an exercise", GROUP_EXERCISE, "kg", FlexSubjectKind.EXERCISE, FlexTotal.BEST, FlexMetricSource.EXERCISE_HISTORY, "topset:{subject}"),
        FlexMetric("streak_progress", "Streak progress of a streak", GROUP_STREAKS, "days", FlexSubjectKind.STREAK, FlexTotal.LAST, FlexMetricSource.STREAKS, "streak:{subject}:progress"),
        FlexMetric("streak_runs", "Streak runs of a streak", GROUP_STREAKS, "days", FlexSubjectKind.STREAK, FlexTotal.BEST, FlexMetricSource.STREAKS, "streak:{subject}:runs")
    )

    private val byId: Map<String, FlexMetric> = all.associateBy { it.id }

    fun byId(id: String): FlexMetric? = byId[id]

    /** The group headings, in picker order. */
    val groups: List<String> = all.map { it.group }.distinct()

    /** The line a series id stands for (the metric and its subject), or null for an id no metric makes. */
    fun parse(seriesId: String): FlexGraphLine? {
        for (m in all) {
            val subject = m.subjectOf(seriesId) ?: continue
            return FlexGraphLine(m.id, subject.takeIf { m.asksSubject })
        }
        return null
    }

    /**
     * The graph config an old card stored: [variables] are series ids ("volume", "e1rm:Squat", "streak:3:progress",
     * "e1rm:@screen" for the old placeholder of this screen's exercise). Ids no metric makes are dropped. With [keepSubjects]
     * (a person's own data choice) the subject stays; without it (a card in a preset) the kind stays and the subject is
     * left to be asked.
     */
    fun fromLegacy(variables: List<String>, keepSubjects: Boolean): FlexGraphConfig {
        val lines = variables.take(2).mapNotNull { v ->
            if (v == LEGACY_SCREEN_EXERCISE) return@mapNotNull FlexGraphLine("e1rm")
            val line = parse(v) ?: return@mapNotNull null
            if (keepSubjects) line else line.copy(subject = null)
        }
        return FlexGraphConfig(if (keepSubjects) lines.distinct() else lines)
    }

    /** The placeholder the old Exercise blueprint used for "this screen's exercise 1RM". */
    const val LEGACY_SCREEN_EXERCISE = "e1rm:@screen"
}

/** This series with its metric, subject and group set from its id ([FlexMetrics.parse]); a series no metric makes is left as it is. */
fun FlexGraphSeries.tagged(): FlexGraphSeries {
    val line = FlexMetrics.parse(id) ?: return this
    val kind = FlexMetrics.byId(line.metric) ?: return this
    return copy(metric = kind.id, subject = line.subject, group = kind.group, subjectName = subjectName.ifEmpty { line.subject.orEmpty() })
}

/** The cards of this poster that have no usable graph (a Graph card, or a stat that reads a metric, with no metric chosen): the preset cannot be saved until fixed. */
fun FlexSpec.invalidGraphCards(): List<Int> = blocks.filter { it.readsMetric && !it.graph.isChosen }.map { it.id }

/** Whether this card shows a metric: a Graph card, or a Workout stats card that reads one ([FlexWorkoutStat.METRIC]). */
val FlexBlock.readsMetric: Boolean
    get() = type == FlexBlockType.GRAPH || (type == FlexBlockType.WORKOUT_STATS && stat == FlexWorkoutStat.METRIC)
