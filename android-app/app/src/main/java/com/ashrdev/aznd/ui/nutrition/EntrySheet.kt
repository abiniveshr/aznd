package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.ui.theme.Space

/**
 * A small sheet with one logged entry: when, calories and macros, every nutrient that was logged
 * with it, and Log again / Delete. [dose] is the "5 g" text of a supplement dose (null for a meal).
 * Delete only asks the caller to delete; the screen's confirmation dialog does the rest.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntrySheet(
    entry: FoodEntry,
    rows: List<NutrientRow>,
    dose: String?,
    onLogAgain: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Catalog order; the dose row itself ("supp:<id>") is shown as [dose], not as a nutrient.
    val nutrients = remember(rows, entry.id) {
        val order = NutrientCatalog.all.mapIndexed { i, nut -> nut.id to i }.toMap()
        rows.filter { it.entryId == entry.id && !SupplementIds.isSupplementId(it.nutrientId) }
            .mapNotNull { r -> NutrientCatalog.byId(r.nutrientId)?.let { Triple(it, r.amount, r.source) } }
            .sortedBy { order[it.first.id] ?: Int.MAX_VALUE }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            Column {
                Text(entry.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${dayLabel(entry.eatenAt)}  ·  ${timeLabel(entry.eatenAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            if (dose != null) {
                DetailLine("Dose", dose)
            } else {
                DetailLine("Calories", "${n(entry.calories)} kcal")
                DetailLine("Protein", "${n(entry.proteinG)} g", cs.primary)
                DetailLine("Carbs", "${n(entry.carbsG)} g", cs.tertiary)
                DetailLine("Fat", "${n(entry.fatG)} g", cs.secondary)
            }
            if (nutrients.isNotEmpty()) {
                HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))
                Text("Logged nutrients", style = MaterialTheme.typography.titleSmall)
                nutrients.forEach { (nutrient, amount, source) ->
                    DetailLine(
                        nutrient.name + if (source == NutrientSource.SUPPLEMENT) " (supplement)" else "",
                        "${formatAmount(amount)} ${nutrient.unit}"
                    )
                }
            } else if (dose == null) {
                Text(
                    "No micronutrients were logged with this entry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onLogAgain) { Text("Log again") }
                TextButton(onClick = onDelete) { Text("Delete", color = cs.error) }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, labelColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (labelColor == androidx.compose.ui.graphics.Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else labelColor,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium.tabular(), textAlign = TextAlign.End)
    }
}
