package com.ashrdev.aznd.ui.nutrition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphPoint
import com.ashrdev.aznd.domain.GraphSeries
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.NutrientTotals
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.common.StatsGraph
import com.ashrdev.aznd.ui.theme.Space

private const val HISTORY_DAYS = 30

/**
 * The detail sheet of one nutrient: the day's amount against its target (with the upper-limit tick),
 * the entries that supplied it, the last 30 days as a chart, then the info text (collapsible), the
 * target and limit notes and the pin switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NutrientDetailSheet(
    nutrient: Nutrient,
    day: Long,
    today: Long,
    targets: NutritionTargetsStore,
    amount: DayAmount?,
    totalsByDay: Map<Long, Map<String, DayAmount>>,
    nutrientRows: List<NutrientRow>,
    meals: List<FoodEntry>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val target = targets.effectiveTarget(nutrient.id)
    val ul = targets.effectiveUpperLimit(nutrient.id)
    val pinned = nutrient.id in targets.pinnedNutrientIds
    val unit = nutrient.unit

    // Entries of the selected day that logged this nutrient: amount, whether it was a supplement, biggest first.
    val contributions = remember(nutrientRows, meals, nutrient.id, day) {
        val byId = meals.associateBy { it.id }
        nutrientRows
            .filter { it.nutrientId == nutrient.id && MacroStats.dayStart(it.eatenAt) == day }
            .groupBy { it.entryId }
            .mapNotNull { (entryId, rows) ->
                byId[entryId]?.let { Triple(it, rows.sumOf { r -> r.amount }, rows.any { r -> r.source == NutrientSource.SUPPLEMENT }) }
            }
            .sortedByDescending { it.second }
    }
    val contributed = contributions.sumOf { it.second }
    // Last 30 days up to the selected day; unknown days have no bar.
    val history = remember(totalsByDay, nutrient.id, day, target) {
        val points = (HISTORY_DAYS - 1 downTo 0).mapNotNull { back ->
            val d = MacroStats.shiftDays(day, -back)
            val a = totalsByDay[d]?.get(nutrient.id)
            if (a == null || a.isUnknown) null
            else GraphPoint(d + HALF_DAY_MS, a.total, if (a.isPartial) "Known for ${a.knownMeals} of ${a.totalMeals} meals" else null)
        }
        if (target != null && target > 0.0) {
            GraphMode(
                id = "detail-${nutrient.id}", label = nutrient.name, unit = unit, style = GraphStyle.LAYERED,
                points = emptyList(),
                series = listOf(GraphSeries(nutrient.id, nutrient.name, null, points)),
                referenceLine = target, referenceLabel = "${formatAmount(target)} $unit"
            )
        } else {
            GraphMode("detail-${nutrient.id}", nutrient.name, unit, GraphStyle.BARS, points)
        }
    }

    val known = amount != null && !amount.isUnknown
    val total = if (known) amount?.total ?: 0.0 else 0.0
    val ulAmount = if (amount != null) NutrientTotals.amountForUl(nutrient, amount) else 0.0
    val over = (ul != null && ulAmount > ul) || (nutrient.kind == TargetKind.STAY_UNDER && target != null && known && total > target)
    val (fill, tick) = nutrientBar(total, target, ul, nutrient.ulSupplementOnly)
    val cs = MaterialTheme.colorScheme
    var aboutOpen by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = Space.lg, end = Space.lg, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(nutrient.name, style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        if (known) {
                            amountWithUnit(
                                if (target != null && target > 0.0) "${formatAmount(total)} / ${formatAmount(target)}" else formatAmount(total),
                                unit,
                                if (over) cs.error else cs.onSurface
                            )
                        } else {
                            androidx.compose.ui.text.AnnotatedString("No data")
                        },
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        modifier = Modifier.weight(1f)
                    )
                    if (known && target != null && target > 0.0) {
                        Text(
                            "${(total / target * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = if (over) cs.error else cs.onSurfaceVariant
                        )
                    }
                }
                ProgressBar(fill, if (over) cs.error else cs.primary, tick = tick)
                val notes = buildList {
                    if (ul != null && ulAmount > ul) add("Over the upper limit of ${formatAmount(ul)} $unit")
                    if (amount != null && amount.isPartial) add("Known for ${amount.knownMeals} of ${amount.totalMeals} meals")
                    if (amount != null && amount.supplement > 0.0) add("${formatAmount(amount.supplement)} $unit from supplements")
                }
                if (notes.isNotEmpty()) {
                    Text(
                        notes.joinToString("  \u2022  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (over) cs.error else cs.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(if (day == today) "Top sources today" else "Top sources this day", style = MaterialTheme.typography.titleSmall)
                if (contributions.isEmpty()) {
                    Text(
                        "No entry has a value for ${nutrient.name} on this day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                } else {
                    contributions.forEach { (entry, value, supplement) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            Text(
                                entry.name + if (supplement) " (supplement)" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${formatAmount(value)} $unit", style = MaterialTheme.typography.labelLarge.tabular(), textAlign = TextAlign.End)
                            Text(
                                if (contributed > 0.0) "${(value / contributed * 100).toInt()}%" else "",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(40.dp)
                            )
                        }
                    }
                }
            }

            StatsGraph(
                modes = listOf(history),
                title = "Last $HISTORY_DAYS days",
                nowMs = day + HALF_DAY_MS,
                bordered = false
            )

            nutrient.info?.let { info ->
                HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))
                Row(
                    Modifier.fillMaxWidth().clickable { aboutOpen = !aboutOpen },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("About ${nutrient.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(if (aboutOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (aboutOpen) "Collapse" else "Expand")
                }
                AnimatedVisibility(aboutOpen) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        InfoBlock("What it does", info.does)
                        InfoBlock("If you get too little", info.low)
                        InfoBlock("If you get too much", info.high)
                        InfoBlock("Where to find it", info.sources)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Target and limit", style = MaterialTheme.typography.titleSmall)
                val targetKind = when {
                    nutrient.kind == TargetKind.STAY_UNDER -> "limit"
                    nutrient.isAdequateIntake -> "AI, adequate intake"
                    else -> "RDA, recommended amount"
                }
                Text(
                    when {
                        target == null -> "No target set."
                        nutrient.kind == TargetKind.STAY_UNDER -> "Stay under ${formatAmount(target)} $unit a day ($targetKind)."
                        else -> "${formatAmount(target)} $unit a day ($targetKind)."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (ul != null) {
                    Text(
                        "Upper limit: ${formatAmount(ul)} $unit a day" + if (nutrient.ulSupplementOnly) ", supplements only." else ".",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    nutrient.ulNote?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    if (nutrient.ulSupplementOnly) {
                        Text(
                            "Only amounts logged as supplements count toward this limit; food is not counted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                } else {
                    Text("No upper limit set.", style = MaterialTheme.typography.bodyMedium)
                }
                nutrient.unitDetail?.let {
                    Text("Measured as $it.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Text("Pin to the Log summary and graphs", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = pinned, onCheckedChange = { targets.setPinned(nutrient.id, it) })
            }
        }
    }
}

@Composable
private fun InfoBlock(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
