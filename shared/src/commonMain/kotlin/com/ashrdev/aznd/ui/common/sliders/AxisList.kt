package com.ashrdev.aznd.ui.common.sliders

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** The plain view of a [SliderAxis]: name and value, the slider, and under it the usual span with a mark at the middle. */
@Composable
fun AxisSlider(axis: SliderAxis, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var typing by remember { mutableStateOf(false) }
    /** Where the drag that goes on now began. */
    var start by remember { mutableStateOf<Float?>(null) }
    var pushed by remember { mutableStateOf<Float?>(null) }
    var stopped by remember { mutableStateOf(false) }
    if (typing) AxisNumberDialog(axis) { typing = false }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 32.dp)) {
            Column(Modifier.weight(1f)) {
                Text(axis.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (axis.detail.isNotEmpty()) Text(axis.detail, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            Text(
                axis.text, style = MaterialTheme.typography.labelLarge, color = if (axis.beyond) scheme.tertiary else if (axis.changed) scheme.onSurface else scheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClickLabel = "Type a value") { typing = true }.padding(horizontal = 4.dp, vertical = 8.dp)
            )
            if (axis.changed) {
                IconButton(onClick = axis.onReset, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset ${axis.label}", modifier = Modifier.size(18.dp))
                }
            }
        }
        Slider(
            value = axis.position,
            onValueChange = { to ->
                val from = start ?: axis.position.also { start = it }
                pushed = if (axis.blocks(to)) to else null
                stopped = axis.stops(from, to)
                axis.onChange(axis.held(from, to))
            },
            onValueChangeFinished = {
                start = null
                stopped = false
                axis.onDone()
                pushed?.let(axis.onBlocked)
                pushed = null
            },
            modifier = Modifier.semantics { contentDescription = axis.label; stateDescription = axis.text }
        )
        Canvas(Modifier.fillMaxWidth().height(6.dp).padding(horizontal = 8.dp)) {
            val y = size.height / 2f
            val t = 3.dp.toPx()
            drawLine(scheme.onSurface.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), t, StrokeCap.Round)
            axis.usual?.let {
                drawLine(scheme.primary.copy(alpha = 0.45f), Offset(size.width * it.start, y), Offset(size.width * it.endInclusive, y), t, StrokeCap.Round)
            }
            drawLine(scheme.onSurface.copy(alpha = 0.7f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 2.dp.toPx())
            for ((at, end) in listOf(axis.floor to 0f, axis.ceiling to 1f)) if (abs(at - end) >= 0.01f) {
                drawLine(scheme.error.copy(alpha = 0.35f), Offset(size.width * end, y), Offset(size.width * at, y), t, StrokeCap.Round)
                drawLine(scheme.error, Offset(size.width * at, 0f), Offset(size.width * at, size.height), 2.5.dp.toPx())
            }
        }
        if (pushed != null || stopped) Text(if (pushed != null) HELD_NOTE else EDGE_NOTE, style = MaterialTheme.typography.labelSmall, color = scheme.primary, modifier = Modifier.padding(top = 2.dp))
        else if (axis.beyond) BeyondNote(axis)
        else AxisEnds(axis, Modifier.padding(top = 2.dp))
    }
}
