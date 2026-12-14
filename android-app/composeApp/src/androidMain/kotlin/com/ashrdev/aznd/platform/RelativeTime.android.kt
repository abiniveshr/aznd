package com.ashrdev.aznd.platform

import android.text.format.DateUtils

actual fun relativeTimeText(time: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()
