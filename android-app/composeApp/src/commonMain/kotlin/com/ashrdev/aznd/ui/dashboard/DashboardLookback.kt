package com.ashrdev.aznd.ui.dashboard

import com.ashrdev.aznd.data.streaks.parseMilestones
import com.ashrdev.aznd.data.workout.ExerciseSetPoint
import com.ashrdev.aznd.data.workout.SetMode
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.domain.streaks.StreakTracking
import com.ashrdev.aznd.domain.streaks.addDaysKey
import com.ashrdev.aznd.domain.streaks.computeStreakStats
import com.ashrdev.aznd.domain.streaks.dateKey
import com.ashrdev.aznd.domain.streaks.parseKey
import com.ashrdev.aznd.domain.streaks.shortDate
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.calendar.monthKeyOf
import com.ashrdev.aznd.ui.workout.stats.buildSessionE1rmPoints
import com.ashrdev.aznd.ui.workout.stats.formatE1rm
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.minus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** A personal record: [exercise] reached a new best estimated 1RM of [e1rm] kg in the session at [at]. */
class PrEvent(val exercise: String, val e1rm: Double, val at: Long)

/** The streak milestone Lookback's records show: the latest one reached, else the next one ahead. */
class MilestoneFact(val streak: String, val days: Int, val reached: Boolean, val dateKey: String?, val daysLeft: Int?)

/**
 * What Lookback's "Records & milestones" works from, found once per [DashboardData]: PRs from the same
 * estimated-1RM sessions points the top lifts use, milestones from the streaks' own stats, and the best week by volume.
 */
class LookbackFacts(
    val prs: List<PrEvent>,
    val milestone: MilestoneFact?,
    val bestWeekStart: String?,
    val bestWeekVolume: Double
) {
    companion object {
        fun of(data: DashboardData): LookbackFacts {
            // PRs: per exercise, every session whose best e1RM beat all the sessions before it (the first session is the baseline, not a PR).
            val raw = HashMap<String, MutableList<ExerciseSetPoint>>()
            for (s in data.done.asReversed()) {
                for (set in s.sets) {
                    if (set.mode != SetMode.REPS) continue
                    raw.getOrPut(set.exerciseName) { ArrayList() }.add(ExerciseSetPoint(s.session.id, s.session.startedAt, set.value, set.weight, set.rpe))
                }
            }
            val prs = ArrayList<PrEvent>()
            for ((name, list) in raw) {
                var best = 0.0
                var first = true
                for (p in buildSessionE1rmPoints(list).sortedBy { it.startedAt }) {
                    if (!first && p.e1rm > best + 1e-9) prs += PrEvent(name, p.e1rm, p.startedAt)
                    best = max(best, p.e1rm)
                    first = false
                }
            }
            prs.sortByDescending { it.at }

            // Best week by volume (weeks start on Monday, as the streak screens' do).
            val weeks = HashMap<String, Double>()
            for (s in data.done) {
                val week = StreakTracking.weekStart(dayKeyOf(s.session.startedAt))
                weeks[week] = (weeks[week] ?: 0.0) + DashboardSeries.volumeOf(s)
            }
            val best = weeks.maxByOrNull { it.value }?.takeIf { it.value > 0.0 }

            return LookbackFacts(prs, milestoneOf(data), best?.key, best?.value ?: 0.0)
        }

        private fun milestoneOf(data: DashboardData): MilestoneFact? {
            val top = data.ranked.firstOrNull { it.currentStreak > 0 } ?: return null
            val track = data.tracks[top.streak.id] ?: return null
            val stats = computeStreakStats(top.streak.startDate, track.tracked.breaks, parseMilestones(top.streak.milestones), track.tracked.asOf)
            val reached = stats.reachedMilestones.maxByOrNull { it.key }
            if (reached != null) return MilestoneFact(top.streak.name, reached.value, true, reached.key, null)
            val next = stats.nextMilestone ?: return null
            return MilestoneFact(top.streak.name, next, false, stats.nextMilestoneDate, stats.daysLeft)
        }
    }
}

/** The words and numbers of every Lookback mode, from [DashboardData] alone (no new queries). */
object DashboardLookback {
    private const val MAX_ROWS = 3

    fun content(w: DashWidget, data: DashboardData): LookbackContent = when (w.lookback) {
        DashLookbackMode.RECENT -> recent(w.span, data)
        DashLookbackMode.ON_THIS_DAY -> onThisDay(data)
        DashLookbackMode.RECORDS -> records(data)
        DashLookbackMode.MONTH_VS_MONTH -> monthVsMonth(data)
    }

    fun signature(c: LookbackContent): String = buildString {
        append(c.heading).append(c.note)
        c.figures.forEach { append(it.label).append(it.value).append(it.delta) }
        c.strip?.forEach { append(if (it) '1' else '0') }
        c.rows.forEach { append(it.label).append(it.value) }
        append(c.empty)
    }

    private fun kg(v: Double) = "${GraphWindow.formatValue(v)} kg"

    /** Sessions, volume and the days trained over the span, as a strip of days, with the last few sessions. */
    private fun recent(span: DashLookbackSpan, data: DashboardData): LookbackContent {
        val n = span.days
        val today = dayKeyOf(data.nowMs)
        val days = (0 until n).map { addDaysKey(today, -(n - 1 - it)) }
        val inSpan = data.done.filter { dayKeyOf(it.session.startedAt) in days.toSet() }
        val trained = inSpan.map { dayKeyOf(it.session.startedAt) }.toSet()
        return LookbackContent(
            heading = "${span.label} recap",
            figures = listOf(
                LookFigure("Sessions", inSpan.size.toString()),
                LookFigure("Volume", kg(inSpan.sumOf { DashboardSeries.volumeOf(it) })),
                LookFigure("Days trained", "${trained.size}/$n")
            ),
            strip = days.map { it in trained },
            stripColumns = 7,
            rows = inSpan.take(MAX_ROWS).map { LookRow(it.session.workoutName.ifBlank { "Workout" }, formatDate(it.session.startedAt, "EEE d MMM")) },
            empty = if (inSpan.isEmpty()) "No workouts in the ${span.label.lowercase()}" else null
        )
    }

    /** What was logged a week, a month and a year ago: sessions and bodyweight; only the days that have something. */
    private fun onThisDay(data: DashboardData): LookbackContent {
        val today = parseKey(dayKeyOf(data.nowMs))
        fun key(d: kotlinx.datetime.LocalDate) = dateKey(d.year, d.monthNumber - 1, d.dayOfMonth)
        val back = listOf(
            "A week ago" to key(today.minus(DatePeriod(days = 7))),
            "A month ago" to key(today.minus(DatePeriod(months = 1))),
            "A year ago" to key(today.minus(DatePeriod(years = 1)))
        )
        val rows = back.mapNotNull { (label, day) ->
            val names = data.done.filter { dayKeyOf(it.session.startedAt) == day }.map { it.session.workoutName.ifBlank { "Workout" } }.distinct()
            val weight = data.weights.filter { dayKeyOf(it.measuredAt) == day }.maxByOrNull { it.measuredAt }
            val parts = listOfNotNull(names.takeIf { it.isNotEmpty() }?.joinToString(", "), weight?.let { kg(it.weightKg) })
            if (parts.isEmpty()) null else LookRow(label, parts.joinToString(" \u00b7 "))
        }
        return LookbackContent("On this day", rows = rows, empty = if (rows.isEmpty()) "Nothing logged" else null)
    }

    /** The latest PRs, the latest streak milestone (or the next), and the best week by volume. */
    private fun records(data: DashboardData): LookbackContent {
        val f = data.lookbackFacts
        val rows = ArrayList<LookRow>()
        f.prs.take(2).forEach { rows += LookRow("PR \u00b7 ${it.exercise}", "${formatE1rm(it.e1rm)} \u00b7 ${formatDate(it.at, "d MMM")}") }
        f.milestone?.let { m ->
            rows += if (m.reached) LookRow("Milestone \u00b7 ${m.streak}", "${m.days} days" + (m.dateKey?.let { " \u00b7 ${shortDate(it)}" } ?: ""))
            else LookRow("Next \u00b7 ${m.streak}", "${m.days} days" + (m.daysLeft?.let { " \u00b7 in $it d" } ?: ""))
        }
        f.bestWeekStart?.let { rows += LookRow("Best week", "${kg(f.bestWeekVolume)} \u00b7 ${shortDate(it)}") }
        return LookbackContent("Records & milestones", rows = rows, empty = if (rows.isEmpty()) "No records yet" else null)
    }

    /** This month so far against the same days of last month: sessions, volume and (when food is logged) calories a day. */
    private fun monthVsMonth(data: DashboardData): LookbackContent {
        val today = dayKeyOf(data.nowMs)
        val month = monthKeyOf(today)
        val last = month.previous()
        val dayOfMonth = today.substring(8, 10).toInt()
        val thisFrom = month.dayKey(1)
        val lastFrom = last.dayKey(1)
        val lastTo = last.dayKey(minOf(dayOfMonth, last.daysInMonth()))
        fun inRange(day: String, from: String, to: String) = day >= from && day <= to
        val now = data.done.filter { inRange(dayKeyOf(it.session.startedAt), thisFrom, today) }
        val before = data.done.filter { inRange(dayKeyOf(it.session.startedAt), lastFrom, lastTo) }
        val volNow = now.sumOf { DashboardSeries.volumeOf(it) }
        val volBefore = before.sumOf { DashboardSeries.volumeOf(it) }
        fun avg(from: String, to: String): Double? =
            data.kcalByDay.filterKeys { inRange(it, from, to) }.values.takeIf { it.isNotEmpty() }?.average()
        val kcalNow = avg(thisFrom, today)
        val kcalBefore = avg(lastFrom, lastTo)

        val figures = ArrayList<LookFigure>()
        figures += figure("Sessions", now.size.toString(), (now.size - before.size).toDouble()) { it.roundToInt().toString() }
        figures += if (volBefore > 0.0) figure("Volume", kg(volNow), volNow - volBefore) { "${(abs(it) / volBefore * 100).roundToInt()}%" }
        else figure("Volume", kg(volNow), volNow - volBefore) { kg(it) }
        if (kcalNow != null) {
            figures += figure("kcal a day", GraphWindow.formatValue(kcalNow.roundToInt().toDouble()), kcalNow - (kcalBefore ?: kcalNow)) { it.roundToInt().toString() }
        }
        val title = "${month.name()} vs ${last.name()}"
        return LookbackContent(title, note = "Days 1\u2013$dayOfMonth of each", figures = figures)
    }

    // A figure with its change from last month: up, down, or the same ([magnitude] words the size of the change).
    private fun figure(label: String, value: String, diff: Double, magnitude: (Double) -> String): LookFigure =
        LookFigure(label, value, trendText(diff, magnitude(abs(diff))), trendOf(diff))

    private fun trendOf(diff: Double): Int = if (abs(diff) < 1e-9) 0 else if (diff > 0) 1 else -1

    private fun trendText(diff: Double, magnitude: String): String = when (trendOf(diff)) {
        1 -> "\u25b2 $magnitude"
        -1 -> "\u25bc $magnitude"
        else -> "same"
    }
}
