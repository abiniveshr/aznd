package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

/** Whether the system shows times on a 24-hour clock (Android: DateFormat.is24HourFormat). */
@Composable
expect fun is24HourClock(): Boolean

/**
 * The system's time-of-day dialog (Android: TimePickerDialog). The returned function opens it on
 * [hour]:[minute] (hour 0..23) and calls `onPicked(hour, minute)` when a time is chosen.
 */
@Composable
expect fun rememberTimePickerDialog(): (hour: Int, minute: Int, onPicked: (hour: Int, minute: Int) -> Unit) -> Unit
