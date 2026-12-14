package com.ashrdev.aznd.ui.calendar

import com.ashrdev.aznd.domain.streaks.dayKeyOfMillis
import com.ashrdev.aznd.domain.streaks.epochDayOrNull
import com.ashrdev.aznd.domain.streaks.noonMillisOfEpochDay
import com.ashrdev.aznd.domain.streaks.todayKey
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.platform.formatUs
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import com.ashrdev.aznd.platform.startOfDayMillis

// Everything in the calendar package talks in "day keys": plain "yyyy-MM-dd" strings, the same
// format the streak code already stores. They sort correctly as text, so `a < b` just works.

private const val LONG_DAY_PATTERN = "EEE d MMM yyyy"
private const val MONTH_TITLE_PATTERN = "MMMM yyyy"
private const val MONTH_SHORT_PATTERN = "MMM"
private const val MONTH_NAME_PATTERN = "MMMM"

/** A calendar month. [month] is 1..12. */
data class MonthKey(val year: Int, val month: Int) : Comparable<MonthKey> {
    override fun compareTo(other: MonthKey): Int =
        compareValuesBy(this, other, { it.year }, { it.month })

    fun next(): MonthKey = if (month == 12) MonthKey(year + 1, 1) else MonthKey(year, month + 1)
    fun previous(): MonthKey = if (month == 1) MonthKey(year - 1, 12) else MonthKey(year, month - 1)

    // Lenient like Calendar.set(year, month - 1, 1): an out-of-range month rolls into the next/previous year.
    private fun firstOfMonthDate(): LocalDate = LocalDate(year, 1, 1).plus(DatePeriod(months = month - 1))

    private fun firstOfMonthMillis(): Long = firstOfMonthDate().startOfDayMillis()

    fun title(): String = formatDate(firstOfMonthMillis(), MONTH_TITLE_PATTERN)
    fun shortName(): String = formatDate(firstOfMonthMillis(), MONTH_SHORT_PATTERN)

    /** The month's own name without the year ("March"), for pickers. */
    fun name(): String = formatDate(firstOfMonthMillis(), MONTH_NAME_PATTERN)
    fun daysInMonth(): Int {
        val first = firstOfMonthDate()
        return (first.plus(1, DateTimeUnit.MONTH).toEpochDays() - first.toEpochDays()).toInt()
    }

    /** Weekday of the 1st, as a Calendar constant (Calendar.SUNDAY..Calendar.SATURDAY). */
    fun firstWeekday(): Int = firstOfMonthDate().dayOfWeek.isoDayNumber % 7 + 1

    fun dayKey(dayOfMonth: Int): String =
        formatUs("%04d-%02d-%02d", year, month, dayOfMonth)
}

fun todayDayKey(): String = todayKey()

fun dayKeyOf(millis: Long): String = dayKeyOfMillis(millis)

fun monthKeyOf(dayKey: String): MonthKey =
    MonthKey(dayKey.substring(0, 4).toInt(), dayKey.substring(5, 7).toInt())

fun currentMonth(): MonthKey = monthKeyOf(todayDayKey())

fun dayOfMonthOf(dayKey: String): Int = dayKey.substring(8, 10).toInt()

fun formatDayLong(dayKey: String): String {
    val day = epochDayOrNull(dayKey) ?: return dayKey
    return formatDate(noonMillisOfEpochDay(day), LONG_DAY_PATTERN)
}

/** Every month from [start] to [end], inclusive. Empty if [start] is after [end]. */
fun monthRange(start: MonthKey, end: MonthKey): List<MonthKey> {
    val result = mutableListOf<MonthKey>()
    var cursor = start
    while (cursor <= end) {
        result += cursor
        cursor = cursor.next()
    }
    return result
}
