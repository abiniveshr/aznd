package com.ashrdev.aznd.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.domain.streaks.dayKeysBetween
import com.ashrdev.aznd.domain.streaks.epochDayOfKey
import com.ashrdev.aznd.domain.streaks.keyOfEpochDay

private const val EARLIEST_DAY = "1970-01-01"
private const val FUTURE_YEARS = 10

/** The last day to offer where future days are allowed: 31 December, ten years from now. */
fun latestFutureDay(): String = MonthKey(currentMonth().year + FUTURE_YEARS, 12).dayKey(31)

/**
 * [CalendarDatePickerDialog] for a plain "choose a date": every day up to [latestDay] (today unless
 * given) can be picked. Opens on [day]'s month with that day marked.
 */
@Composable
fun DayRangeDatePickerDialog(
    title: String,
    day: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    latestDay: String = todayDayKey()
) {
    val current = keyOfEpochDay(epochDayOfKey(day))
    val earliest = minOf(EARLIEST_DAY, current)
    val days = remember(earliest, latestDay) { dayKeysBetween(earliest, latestDay).toHashSet() }

    CalendarDatePickerDialog(
        title = title,
        pickableDays = days,
        onDismiss = onDismiss,
        onPick = onPick,
        chosenDay = current.takeIf { it in days },
        initialMonth = monthKeyOf(minOf(current, latestDay)),
        notPickableMessage = "Outside the dates you can pick"
    )
}
