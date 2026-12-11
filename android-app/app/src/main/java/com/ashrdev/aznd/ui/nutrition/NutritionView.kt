package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** What the Nutrition screen is showing: one switch, shared by the Log and Stats pages. */
enum class NutritionView(val label: String) {
    CALORIES("Calories"),
    MACROS("Macros"),
    MICROS("Micros"),
    OTHER("Other");

    companion object {
        fun fromName(name: String?): NutritionView = entries.firstOrNull { it.name == name } ?: CALORIES
    }
}

/**
 * The Calories / Macros / Micros / Other switch: a full-width segmented control on a tonal track (48 dp
 * tall, so every segment is a full touch target). Four short labels in labelLarge, one line each, no
 * check icon; the selected segment is a filled pill.
 */
@Composable
fun NutritionViewSwitch(view: NutritionView, onChange: (NutritionView) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .clip(CircleShape)
            .background(cs.surfaceContainerHighest)
            .padding(4.dp)
    ) {
        NutritionView.entries.forEach { v ->
            val selected = v == view
            Box(
                modifier = Modifier
                    // Wider segments for longer labels, so four words share the track without being cut at large text.
                    .weight(v.label.length + 4f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (selected) cs.primaryContainer else cs.surfaceContainerHighest)
                    .selectable(selected = selected, onClick = { onChange(v) }, role = Role.RadioButton),
                contentAlignment = Alignment.Center
            ) {
                com.ashrdev.aznd.ui.common.CappedFont(if (com.ashrdev.aznd.ui.common.isTight()) 1.0f else 1.15f) {
                    Text(
                        v.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
