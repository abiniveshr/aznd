package com.ashrdev.aznd.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** The height the month grid takes at [width]. */
internal fun naturalCalendarGridHeight(width: Dp): Dp = naturalGridHeight(width)

/** The calendar grid. */
@Composable
internal fun CalendarGridHost(
    view: CalendarView,
    first: MonthKey,
    last: MonthKey,
    selectedDay: String?,
    selectable: Boolean,
    firstDayOfWeek: Int,
    decorate: (String) -> DayDecoration,
    gridHeight: Dp,
    dayTooltip: ((String) -> String)?,
    hover: DayHoverState,
    onDayTap: (String) -> Unit,
    onDayDoubleTap: ((String) -> Unit)?,
    onPinch: (zoomIn: Boolean, near: MonthKey) -> Unit,
    modifier: Modifier = Modifier,
    pickableDays: ((String) -> Boolean)? = null,
    chosenDay: String? = null,
    peekOnTap: Boolean = false,
    onDayOpen: ((String) -> Unit)? = null
) = CalendarGrid(
    view = view, first = first, last = last, selectedDay = selectedDay, selectable = selectable,
    firstDayOfWeek = firstDayOfWeek, decorate = decorate, gridHeight = gridHeight, dayTooltip = dayTooltip,
    hover = hover, onDayTap = onDayTap, onDayDoubleTap = onDayDoubleTap, onPinch = onPinch, modifier = modifier,
    pickableDays = pickableDays, chosenDay = chosenDay, peekOnTap = peekOnTap, onDayOpen = onDayOpen
)
