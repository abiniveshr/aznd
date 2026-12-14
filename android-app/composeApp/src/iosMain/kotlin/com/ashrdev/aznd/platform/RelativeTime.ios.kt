package com.ashrdev.aznd.platform

/** Best effort of Android's relative time text: minutes, hours and days, then the date (same as desktop). */
actual fun relativeTimeText(time: Long, now: Long): String {
    val diff = now - time
    val abs = kotlin.math.abs(diff)
    fun unit(n: Long, name: String) = "$n $name" + (if (n == 1L) "" else "s")
    val text = when {
        abs < 60_000L -> return "0 minutes ago"
        abs < 3_600_000L -> unit(abs / 60_000L, "minute")
        abs < 86_400_000L -> unit(abs / 3_600_000L, "hour")
        abs < 7 * 86_400_000L -> unit(abs / 86_400_000L, "day")
        else -> return formatDate(time, "MMM d, yyyy")
    }
    return if (diff >= 0) "$text ago" else "in $text"
}
