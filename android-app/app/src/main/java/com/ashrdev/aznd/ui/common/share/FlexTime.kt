package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.epochDayOf
import com.ashrdev.aznd.domain.streaks.epochDayOfMillis
import com.ashrdev.aznd.domain.streaks.keyOfEpochDay
import com.ashrdev.aznd.domain.streaks.weekdayOfEpochDay

// ---------------------------------------------------------------------------------------------
// Time for Flex cards: windows, comparisons and the maths behind them.
// Plain Kotlin (no Android), so the JVM harness tests it. Days are "epoch days" (whole days since 1970-01-01, as in
// domain/streaks/StreakDates.kt), so a window never depends on the time zone or on daylight saving.
//
//  - [FlexSpan]     how long a window is: "3 months", "this month", "all time".
//  - [FlexTime]     where a card's windows sit: the main window, moved back [FlexTime.back] units from the anchor,
//                   and optionally a second one, the same window [FlexGap] earlier ([FlexCompare]).
//  - the anchor     the date windows end on: the shared item's date (a session, a streak day), else today (see [FlexContent.anchor]).
// ---------------------------------------------------------------------------------------------

enum class FlexTimeUnit(val label: String) {
    DAY("day"), WEEK("week"), MONTH("month"), YEAR("year");

    /** "3 months", "1 year". */
    fun count(n: Int): String = "$n $label" + if (n == 1) "" else "s"
}

/** Month and year of an epoch day, and its day of the month. */
internal class FlexCivil(val year: Int, val month: Int, val day: Int)

internal fun flexCivil(epochDay: Int): FlexCivil {
    val key = keyOfEpochDay(epochDay)     // "yyyy-MM-dd"
    return FlexCivil(key.substring(0, 4).toInt(), key.substring(5, 7).toInt(), key.substring(8, 10).toInt())
}

/**
 * [day] moved [n] units earlier (a negative [n] moves later). Months and years keep the day of the month, and stop at the
 * end of a shorter month: 31 Mar minus a month is 28 Feb (29 in a leap year), 29 Feb minus a year is 28 Feb.
 */
fun flexShift(day: Int, n: Int, unit: FlexTimeUnit): Int = when (unit) {
    FlexTimeUnit.DAY -> day - n
    FlexTimeUnit.WEEK -> day - 7 * n
    FlexTimeUnit.MONTH -> shiftMonths(day, n)
    FlexTimeUnit.YEAR -> shiftMonths(day, 12 * n)
}

private fun shiftMonths(day: Int, n: Int): Int {
    val c = flexCivil(day)
    val total = c.year * 12 + (c.month - 1) - n
    val year = Math.floorDiv(total, 12)
    val month = Math.floorMod(total, 12) + 1
    val daysInMonth = epochDayOf(year, month + 1, 1) - epochDayOf(year, month, 1)
    return epochDayOf(year, month, minOf(c.day, daysInMonth))
}

/** The days a window covers, both ends included. [start] null = from the beginning of time. */
data class FlexDays(val start: Int?, val end: Int) {
    operator fun contains(day: Int): Boolean = (start == null || day >= start) && day <= end

    /** Whether the moment [ms] falls on one of these days (in the phone's time zone). */
    fun containsMs(ms: Long): Boolean = epochDayOfMillis(ms) in this
}

/**
 * How long a window is: [length] [unit]s ending at the anchor ("Past 3 months"). A [length] of 0 or less is all time (no start).
 * With [calendar] the window starts on the first day of the calendar period instead ("This month": 1st of the month up to the
 * anchor; length 2 months is last month and this one; weeks start on Monday).
 */
data class FlexSpan(val length: Int = 3, val unit: FlexTimeUnit = FlexTimeUnit.MONTH, val calendar: Boolean = false) {
    val isAll: Boolean get() = length <= 0

    /** The first day of the window that ends on [end]; null for all time. A rolling 1 month ending 31 Mar starts 1 Mar. */
    fun startFor(end: Int): Int? {
        if (isAll) return null
        if (!calendar) return flexShift(end, length, unit) + 1
        val inFirstPeriod = flexShift(end, length - 1, unit)
        return when (unit) {
            FlexTimeUnit.DAY -> inFirstPeriod
            FlexTimeUnit.WEEK -> inFirstPeriod - weekdayOfEpochDay(inFirstPeriod)
            FlexTimeUnit.MONTH -> flexCivil(inFirstPeriod).let { epochDayOf(it.year, it.month, 1) }
            FlexTimeUnit.YEAR -> epochDayOf(flexCivil(inFirstPeriod).year, 1, 1)
        }
    }

    fun endingAt(end: Int): FlexDays = FlexDays(startFor(end), end)

    /** "Past 3 months", "This month", "All time". */
    fun label(): String = when {
        isAll -> "All time"
        calendar && length == 1 -> if (unit == FlexTimeUnit.DAY) "Today" else "This ${unit.label}"
        calendar -> "This ${unit.label} and ${length - 1} before"
        length == 1 -> "Past ${unit.label}"
        else -> "Past ${unit.count(length)}"
    }

    companion object {
        val ALL = FlexSpan(0, FlexTimeUnit.DAY)
    }
}

/** How far back the second window sits: "1 year earlier". */
data class FlexGap(val length: Int = 1, val unit: FlexTimeUnit = FlexTimeUnit.YEAR) {
    fun label(): String = "${unit.count(length)} earlier"

    /** [day] moved back by this gap. */
    fun from(day: Int): Int = flexShift(day, length, unit)
}

/**
 * The second window of a card: the main window one [gap] earlier. While [linked], moving one window moves the other by the
 * same amount (so the gap stays); unlinked, each moves alone. [back] is how far this window has been moved back on top of
 * the gap, in the units of the card's span (for the Then session of a card pair: whole gaps).
 */
data class FlexCompare(val gap: FlexGap = FlexGap(), val linked: Boolean = true, val back: Int = 0)

/** Which window of a card is moved. */
enum class FlexWindow { MAIN, EARLIER }

/**
 * Where a card's windows sit. The main window is [span] ending [back] units (of the span's unit) before the anchor;
 * [compare] adds the earlier window. Stepping moves a window by one span length.
 */
data class FlexTime(val span: FlexSpan = FlexSpan(), val back: Int = 0, val compare: FlexCompare? = null) {
    /** The main window for this [anchor] (an epoch day). */
    fun main(anchor: Int): FlexDays {
        val end = if (span.isAll) anchor else flexShift(anchor, back, span.unit)
        return span.endingAt(end)
    }

    /** The earlier window, null when there is no comparison (or the span is all time, which has no earlier window). */
    fun earlier(anchor: Int): FlexDays? {
        val c = compare ?: return null
        if (span.isAll) return null
        return span.endingAt(flexShift(c.gap.from(anchor), c.back, span.unit))
    }

    /** True when [side] can be moved one step later (the main window stops at the anchor). */
    fun canForward(side: FlexWindow, anchor: Int): Boolean = moved(side, -1, anchor) !== this

    /**
     * This time with [side] moved [steps] span lengths back (negative: later). Linked comparisons move both windows.
     * A move that would put the main window past the anchor, or the earlier window past the main one, changes nothing
     * (the same object comes back).
     */
    fun moved(side: FlexWindow, steps: Int, anchor: Int): FlexTime {
        if (span.isAll || steps == 0) return this
        val by = steps * span.length
        val c = compare
        val next = when {
            c != null && c.linked -> copy(back = back + by, compare = c.copy(back = c.back + by))
            side == FlexWindow.MAIN || c == null -> copy(back = back + by)
            else -> copy(compare = c.copy(back = c.back + by))
        }
        if (next.back < 0) return this
        val earlier = next.earlier(anchor)
        if (earlier != null && earlier.end >= next.main(anchor).end) return this
        return next
    }

    /** This time with the comparison linked or not; linking again puts the earlier window back one gap before the main one. */
    fun withLinked(linked: Boolean): FlexTime {
        val c = compare ?: return this
        return copy(compare = c.copy(linked = linked, back = if (linked) back else c.back))
    }
}

// ---------------------------------------------------------------------------------------------
// The windows the pickers offer (any length can be stored; these are what the controls list)
// ---------------------------------------------------------------------------------------------

val FLEX_SPANS: List<FlexSpan> = listOf(
    FlexSpan(4, FlexTimeUnit.WEEK), FlexSpan(3, FlexTimeUnit.MONTH), FlexSpan(6, FlexTimeUnit.MONTH), FlexSpan(1, FlexTimeUnit.YEAR),
    FlexSpan(1, FlexTimeUnit.MONTH, calendar = true), FlexSpan(1, FlexTimeUnit.YEAR, calendar = true), FlexSpan.ALL
)

val FLEX_GAPS: List<FlexGap> = listOf(
    FlexGap(1, FlexTimeUnit.WEEK), FlexGap(1, FlexTimeUnit.MONTH), FlexGap(3, FlexTimeUnit.MONTH),
    FlexGap(6, FlexTimeUnit.MONTH), FlexGap(1, FlexTimeUnit.YEAR)
)

/** The old fixed ranges of a Graph card, still read from cards saved with them ([span] is what they became). */
enum class FlexGraphRange(val label: String, val days: Int?, val span: FlexSpan) {
    WEEKS_4("4 weeks", 28, FlexSpan(4, FlexTimeUnit.WEEK)),
    MONTHS_3("3 months", 91, FlexSpan(3, FlexTimeUnit.MONTH)),
    MONTHS_6("6 months", 182, FlexSpan(6, FlexTimeUnit.MONTH)),
    YEAR("1 year", 365, FlexSpan(1, FlexTimeUnit.YEAR)),
    ALL("All time", null, FlexSpan.ALL)
}

// ---------------------------------------------------------------------------------------------
// Words
// ---------------------------------------------------------------------------------------------

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "12 Nov", or "12 Nov 2025" when the year is not [yearOf]'s. */
fun flexDayText(day: Int, yearOf: Int): String {
    val c = flexCivil(day)
    val text = "${c.day} ${MONTH_NAMES[c.month - 1]}"
    return if (c.year == flexCivil(yearOf).year) text else "$text ${c.year}"
}

/** The main window in words for the control: "Past 3 months · ending 12 Nov"; all time has no end to say. */
fun FlexTime.mainText(anchor: Int): String {
    if (span.isAll) return span.label()
    return "${span.label()} · ending ${flexDayText(main(anchor).end, anchor)}"
}

/** The earlier window in words: "1 year earlier · ending 12 Nov 2025"; empty without a comparison. */
fun FlexTime.earlierText(anchor: Int): String {
    val c = compare ?: return ""
    val days = earlier(anchor) ?: return ""
    return "${c.gap.label()} · ending ${flexDayText(days.end, anchor)}"
}
