package com.ashrdev.aznd.platform

import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

// Local time helpers shared by every platform. "Local" always means the device's *current* time zone,
// re-read on each call (like java.util.TimeZone.getDefault()), so a zone change takes effect immediately.
// Rules that match the old java.util.Calendar code:
//  - a wall-clock time inside a DST gap moves forward by the gap; inside an overlap the earlier offset wins;
//  - "add N days" keeps the wall-clock time and changes the date (Calendar.add(DAY_OF_YEAR, n)).

/** Wall-clock now, epoch milliseconds (replaces System.currentTimeMillis()). */
fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** The device's current time zone. */
fun localZone(): TimeZone = TimeZone.currentSystemDefault()

/** Local date and time of epoch [ms]. */
fun localDateTimeOf(ms: Long): LocalDateTime = Instant.fromEpochMilliseconds(ms).toLocalDateTime(localZone())

/** Local date of epoch [ms]. */
fun localDateOf(ms: Long): LocalDate = localDateTimeOf(ms).date

/** Today's local date. */
fun today(): LocalDate = localDateOf(nowMillis())

/** Epoch millis of this local date and time. */
fun LocalDateTime.toEpochMillis(): Long = toInstant(localZone()).toEpochMilliseconds()

/** Epoch millis of local midnight at the start of this date (first valid instant if midnight is in a DST gap). */
fun LocalDate.startOfDayMillis(): Long = atStartOfDayIn(localZone()).toEpochMilliseconds()

/** Epoch millis of this date at [hour]:[minute]:[second] local time. */
fun LocalDate.atMillis(hour: Int, minute: Int = 0, second: Int = 0): Long =
    atTime(hour, minute, second).toEpochMillis()

/** Local midnight of the day containing [ms]. */
fun startOfDayMillis(ms: Long): Long = localDateOf(ms).startOfDayMillis()

/** [ms] moved by [days] calendar days, keeping the local wall-clock time (Calendar.add(DAY_OF_YEAR, days)). */
fun shiftDaysMillis(ms: Long, days: Int): Long {
    if (days == 0) return ms
    val t = localDateTimeOf(ms)
    return LocalDateTime(t.date.plus(days, DateTimeUnit.DAY), t.time).toEpochMillis()
}

/** [ms] moved by [months] calendar months, keeping the wall-clock time; the day clamps to the month's last day. */
fun shiftMonthsMillis(ms: Long, months: Int): Long {
    if (months == 0) return ms
    val t = localDateTimeOf(ms)
    return LocalDateTime(t.date.plus(DatePeriod(months = months)), t.time).toEpochMillis()
}

/** A day's local [start] and the next day's [end] in the zone [zoneId]; used to cache day lookups. */
private class DaySpan(val zoneId: String, val start: Long, val end: Long)

@Volatile private var lastDay: DaySpan? = null

/**
 * Local midnight of the day containing [ms]; the last day looked up is cached, so repeated calls for
 * timestamps on the same day (grouping logs by day) are cheap. Thread-safe: the cache is one immutable snapshot.
 */
fun cachedStartOfDayMillis(ms: Long): Long {
    val zone = localZone()
    val c = lastDay
    if (c != null && ms >= c.start && ms < c.end && c.zoneId == zone.id) return c.start
    val date = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date
    val start = date.atStartOfDayIn(zone).toEpochMilliseconds()
    val end = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()
    lastDay = DaySpan(zone.id, start, end)
    return start
}
