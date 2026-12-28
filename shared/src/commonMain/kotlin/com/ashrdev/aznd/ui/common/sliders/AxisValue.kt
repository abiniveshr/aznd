package com.ashrdev.aznd.ui.common.sliders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay

/** The name and value of one axis with fine steps to both sides; [lead] is one more button in front and [note] a hint instead of the words for less and more. A tap on the value asks for a number. */
@Composable
fun AxisValueRow(axis: SliderAxis, note: String? = null, lead: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var typing by remember { mutableStateOf(false) }
    if (typing) AxisNumberDialog(axis) { typing = false }
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            lead()
            StepButton(Icons.Default.Remove, "Less ${axis.label}") { axis.onNudge(-1) }
            Column(
                Modifier.weight(1f).clickable(onClickLabel = "Type a value") { typing = true }.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(axis.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(axis.text, style = MaterialTheme.typography.titleMedium, color = if (axis.beyond) scheme.tertiary else scheme.onSurface, maxLines = 1)
            }
            StepButton(Icons.Default.Add, "More ${axis.label}") { axis.onNudge(1) }
            IconButton(onClick = axis.onReset, enabled = axis.changed) { Icon(Icons.Default.Refresh, contentDescription = "Reset ${axis.label}") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            val small = MaterialTheme.typography.labelSmall
            if (note == null && axis.beyond) {
                BeyondNote(axis, Modifier.weight(1f))
            } else if (note != null) {
                Text(note, style = small, color = scheme.primary, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            } else {
                Text(if (axis.less.isEmpty()) "" else "← ${axis.less}", style = small, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (axis.less.isEmpty()) Text(axis.detail, style = small, color = scheme.onSurfaceVariant, maxLines = 1)
                Text(if (axis.more.isEmpty()) "" else "${axis.more} →", style = small, color = scheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Said while a drag is held up at the edge of the usual span. */
internal const val EDGE_NOTE = "Let go and pull again to go further"

/** Tells that the value lies past the slider; a tap brings it back to the end of it. */
@Composable
internal fun BeyondNote(axis: SliderAxis, modifier: Modifier = Modifier) {
    Text(
        "Beyond natural · Bring back", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center, maxLines = 1,
        modifier = modifier.clickable(onClickLabel = "Bring ${axis.label} back to a natural size", onClick = axis.onNatural).padding(vertical = 6.dp)
    )
}

/** What less and more of the value look like. */
@Composable
internal fun AxisEnds(axis: SliderAxis, modifier: Modifier = Modifier) {
    if (axis.less.isEmpty() && axis.more.isEmpty()) return
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth()) {
        Text("← ${axis.less}", style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.weight(1f))
        Text("${axis.more} →", style = MaterialTheme.typography.labelSmall, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** A step for a tap, and one after the other while it is held. */
@Composable
private fun StepButton(icon: ImageVector, description: String, onStep: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    // letting go of a held button is no further step
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        held = false
        delay(400)
        held = true
        while (true) {
            step()
            delay(70)
        }
    }
    IconButton(onClick = { if (held) held = false else onStep() }, interactionSource = source) { Icon(icon, contentDescription = description) }
}

/** Asks for the value as a number. */
@Composable
fun AxisNumberDialog(axis: SliderAxis, onClose: () -> Unit) {
    var text by remember { mutableStateOf(axis.typed) }
    val number = text.trim().replace(',', '.').replace('−', '-').toFloatOrNull()
    fun done() {
        if (number != null) {
            axis.onType(number)
            onClose()
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(axis.label) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, singleLine = true,
                label = if (axis.unit.isEmpty()) null else { { Text(axis.unit) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = ::done, enabled = number != null) { Text("Set") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}
