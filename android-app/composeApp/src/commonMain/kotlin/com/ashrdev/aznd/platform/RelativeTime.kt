package com.ashrdev.aznd.platform

/** [time] relative to [now] in words, at minute resolution ("5 minutes ago", "Yesterday"; Android: DateUtils.getRelativeTimeSpanString). */
expect fun relativeTimeText(time: Long, now: Long): String
