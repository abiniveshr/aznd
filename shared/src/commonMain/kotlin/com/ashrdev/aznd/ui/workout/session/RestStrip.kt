package com.ashrdev.aznd.ui.workout.session

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.workout.formatRest
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay

private val Tap = 48.dp

/**
 * The running rest as one slim band in the set table: timer icon, the countdown, a thin bar, and -15s / +15s / Skip.
 * It sits under the set that was just done (or at the top of the next exercise's page after a last set).
 */
@Composable
fun RunningRestBar(t: RestTimer, onAdjust: (Int) -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val left = rememberRestLeft(t)
    val progress by animateFloatAsState(
        (left.toFloat() / t.totalSec.coerceAtLeast(1)).coerceIn(0f, 1f),
        tween(1000, easing = LinearEasing),
        label = "restProgress"
    )
    Surface(
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(modifier = Modifier.padding(start = Space.md, end = Space.xs, top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.sm))
                Text(
                    "Rest  " + formatRest(left),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onAdjust(-15) }, modifier = Modifier.heightIn(min = 40.dp), contentPadding = PaddingValues(horizontal = Space.sm)) { Text("\u221215s") }
                TextButton(onClick = { onAdjust(15) }, modifier = Modifier.heightIn(min = 40.dp), contentPadding = PaddingValues(horizontal = Space.sm)) { Text("+15s") }
                TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 40.dp), contentPadding = PaddingValues(horizontal = Space.sm)) { Text("Skip") }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = Space.md, bottom = Space.sm)
                    .heightIn(min = 3.dp, max = 3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                strokeCap = StrokeCap.Round
            )
        }
    }
}

/** Seconds left on [t], ticking (rounded up, so it reads 0:01 until the very end). */
@Composable
internal fun rememberRestLeft(t: RestTimer): Int {
    val left by produceState(initialValue = restLeft(t), t) {
        while (true) {
            value = restLeft(t)
            if (value <= 0) break
            delay(200)
        }
    }
    return left
}

internal fun restLeft(t: RestTimer): Int =
    ((t.endsAt - nowMillis() + 999) / 1000).toInt().coerceAtLeast(0)

/** Change an exercise's rest: quick picks or minutes and seconds; "No rest" turns it off. */
@Composable
internal fun RestEditDialog(
    title: String,
    sec: Int,
    onSave: (Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var minutes by remember { mutableStateOf((sec / 60).toString()) }
    var seconds by remember { mutableStateOf((sec % 60).toString()) }
    val total = (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(listOf(30, 60, 90), listOf(120, 180, 300)).forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            line.forEach { s ->
                                FilterChip(
                                    selected = total == s,
                                    onClick = {
                                        minutes = (s / 60).toString()
                                        seconds = (s % 60).toString()
                                    },
                                    label = {
                                        Text(
                                            formatRest(s),
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                val fieldStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { minutes = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        singleLine = true,
                        textStyle = fieldStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        ":",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Space.sm, end = Space.sm, top = Space.xs)
                    )
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                        label = { Text("Sec") },
                        singleLine = true,
                        textStyle = fieldStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(start = 0.dp, top = Space.sm, end = Space.md, bottom = Space.sm),
                    modifier = Modifier.heightIn(min = Tap)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(Space.sm))
                    Text("Turn rest off", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (total > 0) onSave(total) else onDelete() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
