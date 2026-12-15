package com.ashrdev.aznd.platform

import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.datetime.DayOfWeek

// JVM implementation (identical copies in androidMain and desktopMain).

/** One SimpleDateFormat per thread and pattern, rebuilt when the default locale changes. */
private class FormatCache(val locale: Locale) {
    val formats = HashMap<String, SimpleDateFormat>()
}

private val formatCache = ThreadLocal<FormatCache>()

actual fun formatDate(ms: Long, pattern: String): String {
    val locale = Locale.getDefault()
    var cache = formatCache.get()
    if (cache == null || cache.locale != locale) {
        cache = FormatCache(locale)
        formatCache.set(cache)
    }
    val format = cache.formats.getOrPut(pattern) { SimpleDateFormat(pattern, locale) }
    format.timeZone = TimeZone.getDefault()
    return format.format(Date(ms))
}

actual fun formatLocal(format: String, vararg args: Any?): String = String.format(format, *args)

actual fun formatUs(format: String, vararg args: Any?): String = String.format(Locale.US, format, *args)

actual fun firstDayOfWeek(): DayOfWeek = when (Calendar.getInstance().firstDayOfWeek) {
    Calendar.MONDAY -> DayOfWeek.MONDAY
    Calendar.TUESDAY -> DayOfWeek.TUESDAY
    Calendar.WEDNESDAY -> DayOfWeek.WEDNESDAY
    Calendar.THURSDAY -> DayOfWeek.THURSDAY
    Calendar.FRIDAY -> DayOfWeek.FRIDAY
    Calendar.SATURDAY -> DayOfWeek.SATURDAY
    else -> DayOfWeek.SUNDAY
}

actual fun formatGrouped(value: Double, maxDecimals: Int): String {
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    format.isGroupingUsed = true
    format.minimumFractionDigits = 0
    format.maximumFractionDigits = maxDecimals
    format.roundingMode = RoundingMode.HALF_UP
    return format.format(value)
}
