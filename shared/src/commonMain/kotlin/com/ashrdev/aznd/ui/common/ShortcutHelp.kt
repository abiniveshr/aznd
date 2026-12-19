package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.AlertDialog

/** A small dialog listing the shortcuts registered right now (key combinations grouped by what they do). */
@Composable
fun ShortcutHelpDialog(registry: ShortcutRegistry, onDismiss: () -> Unit) {
    val rows = registry.active.groupBy { it.label }.map { (label, list) -> label to list.joinToString("  /  ") { it.keyText } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keyboard shortcuts") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (rows + ("Back" to "Esc")).distinct().forEach { (label, keys) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(keys, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 120.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
