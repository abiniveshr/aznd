package com.ashrdev.aznd.ui.body

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import com.ashrdev.aznd.ui.components.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.streaks.parseKey
import com.ashrdev.aznd.ui.calendar.DayRangeDatePickerDialog
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.platform.atMillis
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.platform.localDateOf
import com.ashrdev.aznd.platform.localDateTimeOf
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.theme.Space

private fun sameDay(a: Long, b: Long): Boolean {
    return localDateOf(a) == localDateOf(b)
}

private fun dayLabel(ms: Long): String =
    if (sameDay(ms, nowMillis())) "Today"
    else formatDate(ms, "EEE d MMM yyyy")

/** Date + time of an entry in the history lists. */
fun entryLabel(ms: Long): String = formatDate(ms, "d MMM yyyy, HH:mm")

/**
 * "Value + date + Log" form shared by the bodyweight and measurement screens. Rejects text that is
 * not a number or is outside [min]..[max]; accepts a comma as the decimal separator.
 */
@Composable
fun LogEntryCard(
    label: String,
    unit: String,
    min: Double,
    max: Double,
    modifier: Modifier = Modifier,
    onLog: (value: Double, atMs: Long) -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    var dateMs by rememberSaveable { mutableStateOf(nowMillis()) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }

    if (picking) {
        DayRangeDatePickerDialog(
            title = "Entry date",
            day = dayKeyOf(dateMs),
            onDismiss = { picking = false },
            onPick = { dayKey ->
                picking = false
                val nowMs = nowMillis()
                val now = localDateTimeOf(nowMs)
                val pickedDate = parseKey(dayKey)
                var picked = pickedDate.atMillis(now.hour, now.minute)
                // a past day gets a neutral noon time, today keeps the current time
                if (!sameDay(picked, nowMs)) {
                    picked = pickedDate.atMillis(12, 0)
                }
                dateMs = picked
            }
        )
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    label = { Text("$label ($unit)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    val v = text.trim().replace(',', '.').toDoubleOrNull()
                    when {
                        v == null -> error = "Enter a number"
                        v < min || v > max -> error = "Enter a value between ${min.toInt()} and ${max.toInt()} $unit"
                        else -> {
                            onLog(v, dateMs)
                            text = ""
                            error = null
                        }
                    }
                }) { Text("Log") }
            }
            TextButton(onClick = { picking = true }) { Text("Date: ${dayLabel(dateMs)}") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** Yes/No confirmation used before deleting an entry. */
@Composable
fun ConfirmDeleteDialog(what: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete entry?") },
        text = { Text(what) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
