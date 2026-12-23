package com.ashrdev.aznd.ui.common.sliders

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space

/** The plain view of a [SliderAxis]: name and value, the slider, and under it the usual span with a mark at the middle. */
@Composable
fun AxisSlider(axis: SliderAxis, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
            Text(axis.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(axis.text, style = MaterialTheme.typography.labelLarge, color = if (axis.changed) scheme.primary else scheme.onSurfaceVariant)
            if (axis.changed) {
                IconButton(onClick = axis.onReset, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset ${axis.label}", modifier = Modifier.size(18.dp))
                }
            }
        }
        Slider(
            value = axis.position,
            onValueChange = axis.onChange,
            onValueChangeFinished = axis.onDone,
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
        }
        if (axis.less.isNotEmpty() || axis.more.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(axis.less, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(axis.more, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}
