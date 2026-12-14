package com.ashrdev.aznd.ui.common

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.ui.components.AlertDialog
import java.text.DateFormat
import java.text.SimpleDateFormat

/** From the JVM default locale: its short time pattern uses H (or k) for 24-hour clocks, h (or K) for am/pm. */
@Composable
actual fun is24HourClock(): Boolean = remember { systemUses24Hour() }

private fun systemUses24Hour(): Boolean {
    val pattern = (DateFormat.getTimeInstance(DateFormat.SHORT) as? SimpleDateFormat)?.toPattern() ?: return true
    return pattern.contains('H') || pattern.contains('k')
}

private class TimeRequest(val hour: Int, val minute: Int, val onPicked: (hour: Int, minute: Int) -> Unit)

/** Calling the returned function opens an AlertDialog with Material3's TimePicker; OK calls `onPicked(hour 0..23, minute)`. */
@Composable
actual fun rememberTimePickerDialog(): (hour: Int, minute: Int, onPicked: (hour: Int, minute: Int) -> Unit) -> Unit {
    var request by remember { mutableStateOf<TimeRequest?>(null) }
    val is24 = is24HourClock()
    request?.let { r ->
        TimeDialog(r, is24, onDismiss = { request = null }, onConfirm = { h, m ->
            request = null
            r.onPicked(h, m)
        })
    }
    return remember { { hour, minute, onPicked -> request = TimeRequest(hour, minute, onPicked) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(request: TimeRequest, is24: Boolean, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = request.hour.coerceIn(0, 23), initialMinute = request.minute.coerceIn(0, 59), is24Hour = is24)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select time") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
