package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.epochDayOf
import com.ashrdev.aznd.domain.streaks.epochDayOfMillis
import com.ashrdev.aznd.domain.streaks.epochDayOrNull
import com.ashrdev.aznd.domain.streaks.keyOfEpochDay
import com.ashrdev.aznd.domain.streaks.todayEpochDay
import com.ashrdev.aznd.domain.streaks.weekdayOfEpochDay
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

// ---------------------------------------------------------------------------------------------
// What is done with a series and a window: the points in it, its one number, and the stats of the cards that read them.
// Plain Kotlin (no Android). The painter draws a graph from [FlexGraphSeries.inDays]; FlexBindings fills the stat cards
// ([periodStats], [metricStats]); the framework and its metrics are described in FlexMetrics.kt.
// ---------------------------------------------------------------------------------------------

/** The day windows end on for this content: [FlexContent.anchorDay], else today ([FlexContent.calendarToday] when it is set). */
fun FlexContent.anchor(): Int =
    epochDayOrNull(anchorDay) ?: epochDayOrNull(calendarToday) ?: todayEpochDay()

/** The points of this series inside [days], oldest first. */
fun FlexGraphSeries.inDays(days: FlexDays): List<FlexChartPoint> =
    points.filter { days.containsMs(it.timeMs) }.sortedBy { it.timeMs }

/**
 * The series a line plots: the one with its id. A line whose subject is not asked yet (a preset on sample data) plots the
 * first series of its metric.
 */
fun FlexContent.seriesOf(line: FlexGraphLine): FlexGraphSeries? {
    val id = line.seriesId()
    if (id != null) return graphs.firstOrNull { it.id == id }
    return graphs.firstOrNull { it.metric == line.metric }
}

/** The one number of this series over [days], as the metric says ([FlexMetric.total]); null when no point falls in them. */
fun FlexGraphSeries.totalIn(days: FlexDays, how: FlexTotal): Double? {
    val pts = inDays(days)
    if (pts.isEmpty()) return null
    return when (how) {
        FlexTotal.LAST -> pts.last().value
        FlexTotal.SUM -> pts.sumOf { it.value }
        FlexTotal.AVERAGE -> pts.sumOf { it.value } / pts.size
        FlexTotal.BEST -> pts.maxOf { it.value }
    }
}

/**
 * A number as a card writes it: one decimal, none when it is whole, with the thousands grouping of the phone's language
 * ("82.4", "85", "1,838,875"). Every number a Flex card shows goes through here (or [flexWeight] / [flexCount]), so they all group alike.
 */
fun flexNumber(v: Double): String = grouped(v, 1)

/** A weight in kg as a card writes it: up to two decimals (as [com.ashrdev.aznd.domain.workout.formatWeight]), grouped ("52.5", "1,200"). */
fun flexWeight(kg: Double): String = grouped(kg, 2)

/** A whole number with the thousands grouping of the phone's language ("3,166"). */
fun flexCount(n: Long): String = grouped(n.toDouble(), 0)

/** [v] with at most [decimals] decimals (none when it rounds to a whole), grouped as the default locale does. */
private fun grouped(v: Double, decimals: Int): String {
    if (v.isNaN() || v.isInfinite()) return "0"
    // A number that rounds to zero is "0", never "-0".
    val factor = Math.pow(10.0, decimals.toDouble())
    val value = if (Math.round(v * factor) == 0L) 0.0 else v
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    format.isGroupingUsed = true
    format.minimumFractionDigits = 0
    format.maximumFractionDigits = decimals
    format.roundingMode = RoundingMode.HALF_UP
    return format.format(value)
}

/** A change with its sign ("+3.1", "-3", "0", "+3,400"). */
fun flexSigned(v: Double): String {
    val text = flexNumber(abs(v))
    val zero = flexNumber(0.0)
    return when {
        text == zero -> zero
        v > 0 -> "+$text"
        else -> "-$text"
    }
}

private fun withUnit(text: String, unit: String): String = if (unit.isBlank()) text else "$text $unit"

/** A time of [minutes] as a card writes it: "45 min", "7h 0m". */
fun flexMinutes(minutes: Double): String =
    if (minutes >= 60) "${(minutes / 60).toInt()}h ${(minutes % 60).toInt()}m" else "${minutes.toInt()} min"

/** A change in minutes with its sign ("+1h 10m", "-20 min"; "0 min" when it is under half a minute). */
private fun signedMinutes(change: Double): String = when {
    change > 0.5 -> "+" + flexMinutes(change)
    change < -0.5 -> "-" + flexMinutes(-change)
    else -> "0 min"
}

/**
 * How a comparison names the earlier window of a gap: "last month", "last year", "yesterday" for one unit; otherwise the gap itself
 * ("3 months earlier"). It reads after "vs": "+3,400 vs last month".
 */
fun FlexGap.versusText(): String = when {
    length == 1 && unit == FlexTimeUnit.DAY -> "yesterday"
    length == 1 -> "last ${unit.label}"
    else -> label()
}

/** The line under a total that compares it with the earlier window: "+3,400 vs last month", "same as last month". */
private fun changeNote(change: String, same: Boolean, gap: FlexGap): String =
    if (same) "same as ${gap.versusText()}" else "$change vs ${gap.versusText()}"

/**
 * The stats of a Period totals card: sessions, volume, sets and time in the main window of [time] (from the volume, sets and
 * time series; a series that is missing leaves its stat out). With a comparison each stat carries a [FlexStat.note] under its
 * label that says the change against the earlier window ("+3,400 vs last month", "same as last month"; the words follow the gap).
 */
fun periodStats(graphs: List<FlexGraphSeries>, time: FlexTime, anchor: Int, per: FlexPer = FlexPer.SESSION): List<FlexStat> {
    val now = time.main(anchor)
    val before = time.earlier(anchor)
    val gap = time.compare?.gap
    val volume = graphs.firstOrNull { it.id == "volume" }
    val sets = graphs.firstOrNull { it.id == "sets" }
    val minutes = graphs.firstOrNull { it.id == "workout_minutes" }
    // Per week / per month the totals become averages of that unit over the window (a window shorter than one unit counts as one).
    fun units(d: FlexDays): Double {
        if (per == FlexPer.SESSION) return 1.0
        val from = d.start ?: volume?.points?.minOfOrNull { epochDayOfMillis(it.timeMs) } ?: d.end
        val days = (d.end - from + 1).coerceAtLeast(1)
        return maxOf(1.0, if (per == FlexPer.WEEK) days / 7.0 else days / 30.4)
    }
    val tail = when (per) { FlexPer.SESSION -> ""; FlexPer.WEEK -> " / week"; FlexPer.MONTH -> " / month" }
    fun stat(label: String, of: (FlexDays) -> Double?, show: (Double) -> String, change: (Double) -> String = { flexSigned(it) }): FlexStat? {
        val a = of(now)?.let { it / units(now) } ?: return null
        val b = before?.let { d -> of(d)?.let { it / units(d) } }
        val note = if (b == null || gap == null) "" else changeNote(change(a - b), abs(a - b) < 0.5, gap)
        return FlexStat(label + tail, show(a), note)
    }
    // A series that exists but has nothing in the window totals 0; one that is missing leaves its stat out.
    fun total(s: FlexGraphSeries?, how: FlexTotal): (FlexDays) -> Double? = { d -> if (s == null) null else s.totalIn(d, how) ?: 0.0 }
    return listOfNotNull(
        stat("Sessions", { d -> volume?.inDays(d)?.size?.toDouble() }, { flexNumber(it) }),
        stat("Volume", total(volume, FlexTotal.SUM), { withUnit(flexNumber(it), "kg") }),
        stat("Sets", total(sets, FlexTotal.SUM), { flexNumber(it) }),
        stat("Time", total(minutes, FlexTotal.SUM), { flexMinutes(it) }, { signedMinutes(it) })
    )
}

/**
 * The stats of a Metric change card for [series] of [metric]: the value now (the metric's total over the main window), the value
 * in the earlier window with the change between them, led by [focus]. Without a comparison: the value, and the change inside the
 * window (its first point to its last) for a metric that is a reading (LAST / BEST). Empty when the series has no point in the window.
 */
fun metricStats(series: FlexGraphSeries, metric: FlexMetric, time: FlexTime, anchor: Int, focus: FlexFocus): List<FlexStat> {
    val unit = series.unit
    val now = time.main(anchor)
    val nowValue = series.totalIn(now, metric.total) ?: return emptyList()
    val compare = time.compare
    val before = time.earlier(anchor)
    if (compare == null || before == null) {
        val pts = series.inDays(now)
        val out = arrayListOf(FlexStat("Now", withUnit(flexNumber(nowValue), unit)))
        if (metric.total == FlexTotal.LAST || metric.total == FlexTotal.BEST) {
            out += FlexStat("Change", withUnit(flexSigned(pts.last().value - pts.first().value), unit))
        }
        return if (focus == FlexFocus.CHANGE && out.size > 1) listOf(out[1], out[0]) else out
    }
    val thenValue = series.totalIn(before, metric.total)
    val nowStat = FlexStat("Now", withUnit(flexNumber(nowValue), unit))
    val thenStat = FlexStat(compare.gap.label().replaceFirstChar { it.uppercase() }, if (thenValue == null) "-" else withUnit(flexNumber(thenValue), unit))
    val changeStat = FlexStat("Change", if (thenValue == null) "-" else withUnit(flexSigned(nowValue - thenValue), unit))
    return when (focus) {
        FlexFocus.NOW -> listOf(nowStat, thenStat, changeStat)
        FlexFocus.THEN -> listOf(thenStat, nowStat, changeStat)
        FlexFocus.CHANGE -> listOf(changeStat, nowStat, thenStat)
    }
}

/**
 * This series with its points grouped by [per]: one point per week (Monday first) or month, worth the metric's total of the points in it
 * (their sum for bars, else the last), placed at the group's last point. [FlexPer.SESSION] returns the series as it is.
 */
fun FlexGraphSeries.grouped(per: FlexPer): FlexGraphSeries {
    if (per == FlexPer.SESSION || points.isEmpty()) return this
    val how = FlexMetrics.byId(metric)?.total ?: if (bars) FlexTotal.SUM else FlexTotal.LAST
    fun bucket(ms: Long): Int {
        val d = epochDayOfMillis(ms)
        return if (per == FlexPer.WEEK) d - weekdayOfEpochDay(d) else flexCivil(d).let { epochDayOf(it.year, it.month, 1) }
    }
    val grouped = points.sortedBy { it.timeMs }.groupBy { bucket(it.timeMs) }.toSortedMap().values.map { g ->
        val value = when (how) {
            FlexTotal.SUM -> g.sumOf { it.value }
            FlexTotal.AVERAGE -> g.sumOf { it.value } / g.size
            FlexTotal.BEST -> g.maxOf { it.value }
            FlexTotal.LAST -> g.last().value
        }
        FlexChartPoint(g.last().timeMs, value)
    }
    return copy(points = grouped)
}

/** The line of words under a stats card's heading: what it measures and over when ("Bodyweight · Past 3 months"). */
fun FlexTime.heading(what: String): String = "$what · ${span.label()}"

/** The day key of the date a poster's windows end on, from the dates it is about; "" = today. A streak day wins over sessions; of several sessions, the latest. */
fun flexAnchorKey(sessionStartsMs: List<Long>, dayKey: String?): String {
    if (dayKey != null && epochDayOrNull(dayKey) != null) return dayKey
    val latest = sessionStartsMs.maxOrNull() ?: return ""
    return keyOfEpochDay(epochDayOfMillis(latest))
}
