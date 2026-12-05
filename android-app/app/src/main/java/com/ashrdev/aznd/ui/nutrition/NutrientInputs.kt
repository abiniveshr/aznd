package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.ui.common.SearchableDropdown
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation
import androidx.compose.ui.draw.rotate

/** "Vitamin A (µg)": how a nutrient is listed in the picker. */
private fun nutrientLabel(n: Nutrient) = "${n.name} (${n.unit})"

/**
 * A list of catalog nutrients with an amount each. [amounts] maps nutrient id -> typed text; the
 * picker adds a nutrient (empty text), the cross removes it. Only picked nutrients with a number
 * typed count (see [filledAmounts]). Shared by ingredients, supplements and manual meal entry.
 */
@Composable
fun NutrientAmountsEditor(
    amounts: SnapshotStateMap<String, String>,
    modifier: Modifier = Modifier,
    pickerLabel: String = "Add a nutrient"
) {
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    // Keep the picked ones in catalog order so the list does not jump around.
    val picked = NutrientCatalog.all.filter { it.id in amounts }
    val free = NutrientCatalog.all.filter { it.id !in amounts }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        picked.forEach { n ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(
                    value = amounts[n.id].orEmpty(),
                    onValueChange = { amounts[n.id] = it },
                    label = { Text(n.name, maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = decimal,
                    modifier = Modifier.weight(1f)
                )
                Text(n.unit, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(36.dp))
                IconButton(onClick = { amounts.remove(n.id) }) {
                    Icon(Icons.Default.Close, contentDescription = "Remove ${n.name}")
                }
            }
        }
        if (free.isNotEmpty()) {
            SearchableDropdown(
                options = free.map { nutrientLabel(it) },
                selected = pickerLabel,
                onSelect = { label -> free.firstOrNull { nutrientLabel(it) == label }?.let { amounts[it.id] = "" } },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** The nutrient amounts that were typed in: id -> number (blank and zero-or-less entries are dropped). */
fun filledAmounts(amounts: Map<String, String>): Map<String, Double> =
    amounts.mapNotNull { (id, text) -> parseNumber(text)?.takeIf { it > 0.0 }?.let { id to it } }.toMap()

/** True when a picked nutrient has text in it that is not a number. */
fun hasBadAmount(amounts: Map<String, String>): Boolean =
    amounts.values.any { it.isNotBlank() && parseNumber(it) == null }

/** A header row that opens and closes [content]; [summary] is shown beside the title. */
@Composable
fun CollapsibleArea(
    title: String,
    summary: String = "",
    initiallyOpen: Boolean = false,
    content: @Composable () -> Unit
) {
    var open by remember { mutableStateOf(initiallyOpen) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (summary.isNotBlank()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ExpandMore, contentDescription = if (open) "Collapse" else "Expand", modifier = Modifier.rotate(rememberChevronRotation(open)))
        }
        ExpandableContent(expanded = open) { Column(modifier = Modifier.padding(top = Space.sm)) { content() } }
    }
}
