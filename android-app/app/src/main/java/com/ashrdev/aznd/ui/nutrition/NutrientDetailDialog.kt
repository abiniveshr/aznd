package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphPoint
import com.ashrdev.aznd.domain.GraphSeries
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientInfo
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.NutrientTotals
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.DialogSection
import com.ashrdev.aznd.ui.common.StatsGraph
import com.ashrdev.aznd.ui.theme.Space

private const val HISTORY_DAYS = 30

/** The ⓘ text: what the nutrient does, what too little / too much does, and where to find it. */
private fun aboutText(info: NutrientInfo): String =
    "What it does\n${info.does}\n\n" +
        "If you get too little\n${info.low}\n\n" +
        "If you get too much\n${info.high}\n\n" +
        "Where to find it\n${info.sources}"

/**
 * The detail popup of one nutrient (sizes to its content, the body scrolls when it is long): the
 * day's amount against its target (with the upper-limit tick), the Sources that supplied it with
 * their share, the last 30 days as a chart, then Target and limit. The "About" text lives behind
 * the header's ⓘ (none when the nutrient has no info text).
 */
@Composable
internal fun NutrientDetailDialog(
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
    val target = targets.effectiveTarget(nutrient.id)
    val ul = targets.effectiveUpperLimit(nutrient.id)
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

    AppDialog(
        title = nutrient.name,
        onDismiss = onDismiss,
        info = nutrient.info?.let { aboutText(it) },
        actions = { TextButton(onClick = onDismiss) { Text("Close") } }
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            DialogSection(null) {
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

            DialogSection(if (day == today) "Sources today" else "Sources this day") {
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

            DialogSection(null) {
                StatsGraph(
                    modes = listOf(history),
                    title = "Last $HISTORY_DAYS days",
                    nowMs = day + HALF_DAY_MS,
                    bordered = false
                )
            }

            DialogSection("Target and limit") {
                val targetKind = when {
                    nutrient.kind == TargetKind.STAY_UNDER -> "limit"
                    nutrient.isAdequateIntake -> "AI, adequate intake"
                    else -> "RDA, recommended amount"
                }
                // Target and upper limit side by side.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (nutrient.kind == TargetKind.STAY_UNDER) "Stay under" else "Target",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            if (target == null) "None set" else "${formatAmount(target)} $unit a day",
                            style = MaterialTheme.typography.titleSmall.tabular()
                        )
                        if (target != null) Text(targetKind, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Upper limit", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Text(
                            if (ul == null) "None set" else "${formatAmount(ul)} $unit a day",
                            style = MaterialTheme.typography.titleSmall.tabular()
                        )
                        if (ul != null && nutrient.ulSupplementOnly) {
                            Text("supplements only", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
                if (ul != null) {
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
                }
                nutrient.unitDetail?.let {
                    Text("Measured as $it.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}
