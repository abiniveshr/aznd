package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.DialogSection
import com.ashrdev.aznd.ui.theme.Space

/** One tile of the Other view: a catalog nutrient of the Other group, or a supplement with a daily target. */
internal data class OtherEntry(val id: String, val nutrient: Nutrient?, val supplement: Supplement?)

/** Every Other nutrient (those without a target show just their amount), then the supplements that have a daily target. */
internal fun otherEntries(supplements: List<Supplement>): List<OtherEntry> =
    NutrientCatalog.group(NutrientGroup.OTHER).map { OtherEntry(it.id, it, null) } +
        supplements.filter { (it.targetPerDay ?: 0.0) > 0.0 }.map { OtherEntry(SupplementIds.nutrientId(it.id), null, it) }

/** The Other view's visual: the same two-row ring-tile grid (expandable to all rows) as Micros, without an Edit button. */
@Composable
internal fun OtherVisual(
    today: Map<String, DayAmount>,
    supplements: List<Supplement>,
    targets: NutritionTargetsStore,
    onOpen: (String) -> Unit
) {
    val entries = otherEntries(supplements)
    TileGridCard(
        label = "${entries.size} items shown",
        items = entries,
        emptyText = "Nothing to show yet.",
        stateKey = "other"
    ) { entry, mod, tileHeight ->
        val nutrient = entry.nutrient
        val supplement = entry.supplement
        if (nutrient != null) {
            NutrientTile(nutrient, today[nutrient.id], targets, tileHeight, mod) { onOpen(nutrient.id) }
        } else if (supplement != null) {
            // No dose logged = nothing taken (0), not unknown.
            val taken = today[entry.id]?.total ?: 0.0
            OverviewTile(supplement.name, supplement.unit, taken, supplement.targetPerDay?.takeIf { it > 0.0 }, false, tileHeight, mod) {
                onOpen(entry.id)
            }
        }
    }
}

/**
 * The detail popup of a supplement (tap on its tile or row): the day's dose total against its daily target
 * and the doses that made it up. No About text and no chart; supplements are not catalog nutrients.
 */
@Composable
internal fun SupplementDetailDialog(
    supplement: Supplement,
    day: Long,
    today: Long,
    amount: DayAmount?,
    nutrientRows: List<NutrientRow>,
    meals: List<FoodEntry>,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val unit = supplement.unit
    val target = supplement.targetPerDay?.takeIf { it > 0.0 }
    val total = amount?.total ?: 0.0
    val id = SupplementIds.nutrientId(supplement.id)
    val doses = remember(nutrientRows, meals, id, day) {
        val byId = meals.associateBy { it.id }
        nutrientRows
            .filter { it.nutrientId == id && MacroStats.dayStart(it.eatenAt) == day }
            .groupBy { it.entryId }
            .mapNotNull { (entryId, rows) -> byId[entryId]?.let { it to rows.sumOf { r -> r.amount } } }
            .sortedByDescending { it.second }
    }
    val (fill, _) = nutrientBar(total, target, null, false)
    AppDialog(
        title = supplement.name,
        onDismiss = onDismiss,
        actions = { TextButton(onClick = onDismiss) { Text("Close") } }
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            DialogSection(null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        amountWithUnit(
                            if (target != null) "${formatAmount(total)} / ${formatAmount(target)}" else formatAmount(total),
                            unit,
                            cs.onSurface
                        ),
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        modifier = Modifier.weight(1f)
                    )
                    if (target != null) {
                        Text(
                            "${(total / target * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                ProgressBar(fill, cs.primary)
            }
            DialogSection(if (day == today) "Doses today" else "Doses this day") {
                if (doses.isEmpty()) {
                    Text("No dose of ${supplement.name} on this day.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                } else {
                    doses.forEach { (entry, value) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            Text(
                                entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${formatAmount(value)} $unit", style = MaterialTheme.typography.labelLarge.tabular(), textAlign = TextAlign.End)
                        }
                    }
                }
            }
            DialogSection("Target") {
                Text(
                    if (target == null) "None set" else "${formatAmount(target)} $unit a day",
                    style = MaterialTheme.typography.titleSmall.tabular()
                )
            }
        }
    }
}
