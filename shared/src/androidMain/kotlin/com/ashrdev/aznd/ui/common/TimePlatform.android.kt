package com.ashrdev.aznd.ui.common

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun is24HourClock(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

@Composable
actual fun rememberTimePickerDialog(): (hour: Int, minute: Int, onPicked: (hour: Int, minute: Int) -> Unit) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { hour, minute, onPicked ->
            TimePickerDialog(
                context,
                { _, h, m -> onPicked(h, m) },
                hour,
                minute,
                DateFormat.is24HourFormat(context)
            ).show()
        }
    }
}
