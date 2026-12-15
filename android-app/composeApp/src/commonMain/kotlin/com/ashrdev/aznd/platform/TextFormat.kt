package com.ashrdev.aznd.platform

import kotlinx.datetime.DayOfWeek

// Locale-aware text formatting. On Android and desktop these call the same JVM formatters the app has
// always used (SimpleDateFormat, String.format), so output is unchanged in every locale. iOS uses
// NSDateFormatter / NSNumberFormatter with the same patterns.

/**
 * Formats epoch [ms] with a SimpleDateFormat / Unicode (UTS #35) [pattern], e.g. "EEE d MMM yyyy",
 * in the device's current locale and time zone.
 */
expect fun formatDate(ms: Long, pattern: String): String

/** printf-style formatting in the device's current locale, like String.format(format, args). */
expect fun formatLocal(format: String, vararg args: Any?): String

/** printf-style formatting with fixed US rules (ASCII digits, '.' decimal), like String.format(Locale.US, ...). */
expect fun formatUs(format: String, vararg args: Any?): String

/** The first day of the week in the device's current locale (Calendar.getInstance().firstDayOfWeek). */
expect fun firstDayOfWeek(): DayOfWeek

/**
 * [value] with at most [maxDecimals] decimals (none when it rounds to a whole), rounded half up and grouped
 * ("12,345.6") as the device's current locale does (java.text.NumberFormat on Android and desktop).
 */
expect fun formatGrouped(value: Double, maxDecimals: Int): String
