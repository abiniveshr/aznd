package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.data.nutrition.NutritionStatsPrefs
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphPoint
import com.ashrdev.aznd.domain.GraphSeries
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.body.PLACEHOLDER_BODYWEIGHT_KG
import com.ashrdev.aznd.domain.nutrition.BodyInputs
import com.ashrdev.aznd.domain.nutrition.CalorieTarget
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.ui.common.StatsGraph
import com.ashrdev.aznd.ui.common.rememberGraphRangeState
import com.ashrdev.aznd.ui.theme.Space

/** Most Micros series drawn at once (the chip row stops offering more). */
internal const val MAX_MICRO_SERIES = 4

/**
 * The Stats page (left of the pager): the shared Calories / Macros / Micros switch, the graph of
 * that view and, under it, 2x2 summary tiles over the graph's selected range (the shared
 * GraphRange, read through rememberGraphRangeState). In Micros a chip row picks the graphed
 * nutrients (max [MAX_MICRO_SERIES], pinned first, remembered in [NutritionStatsPrefs]). The graph is
 * always drawn; with nothing logged it is the empty chart ("No data yet").
 */
@Composable
fun NutritionStatsPage(
    view: NutritionView,
    onViewChange: (NutritionView) -> Unit,
    byDay: Map<Long, MacroTotals>,
    burnt: Map<Long, Double>,
    nutrientTotalsByDay: Map<Long, Map<String, DayAmount>>,
    targets: NutritionTargetsStore,
    body: BodyInputs?,
    bottomPadding: Dp
) {
    // Same colours as the Log page gauge: carbs = tertiary, protein = primary, fat = secondary.
    val cs = MaterialTheme.colorScheme
    val carbsColor = cs.tertiary
    val proteinColor = cs.primary
    val fatColor = cs.secondary
    val otherColor = cs.outline
    // Micronutrient series get their own colours, never the macro colours (protein/carbs/fat mean those everywhere).
    val palette = remember { listOf(Color(0xFFE5A23C), Color(0xFF26A69A), Color(0xFF9575CD), Color(0xFFF06292)) }
    val pinned = targets.pinnedNutrientIds
    val overrides = targets.targetOverrides
    val profile = targets.profile
    val context = LocalContext.current
    val statsPrefs = remember(context) { NutritionStatsPrefs(context) }
    val chosen = statsPrefs.microIds
    val range = rememberGraphRangeState().range

    // Chip options: every nutrient that has a target, pinned ones first.
    val options = remember(pinned, overrides, profile) {
        val withTarget = NutrientCatalog.all.filter { (targets.effectiveTarget(it.id) ?: 0.0) > 0.0 }
        val first = pinned.mapNotNull { id -> withTarget.firstOrNull { it.id == id } }
        first + withTarget.filter { n -> first.none { it.id == n.id } }
    }
    val selectedIds = remember(chosen, pinned, options) {
        val optionIds = options.map { it.id }.toSet()
        (chosen ?: pinned).filter { it in optionIds }.distinct().take(MAX_MICRO_SERIES)
    }
    // Series colour = position in the selection, so the four on screen never share one.
    val picks = remember(selectedIds, options, palette) {
        selectedIds.mapIndexedNotNull { i, id ->
            options.firstOrNull { it.id == id }?.let { MicroPick(it, palette[i % palette.size]) }
        }
    }

    val modes = remember(view, byDay, burnt, nutrientTotalsByDay, picks, overrides, profile, carbsColor, proteinColor, fatColor, otherColor) {
        when (view) {
            NutritionView.MACROS -> macrosModes(byDay, carbsColor, proteinColor, fatColor)
            NutritionView.CALORIES -> caloriesModes(byDay, burnt, carbsColor, proteinColor, fatColor, otherColor)
            NutritionView.MICROS -> microsModes(nutrientTotalsByDay, picks, targets)
        }
    }

    // Same body-based target the Log page uses (none until a bodyweight is known).
    val targetKcal = if (body == null) null else {
        CalorieTarget.target(body.weightKg ?: PLACEHOLDER_BODYWEIGHT_KG, body.bodyFatPercent, targets.goal, targets.advancedOffset)
    }
    val summary = remember(view, range, byDay, burnt, nutrientTotalsByDay, picks, overrides, profile, targetKcal, body) {
        val now = System.currentTimeMillis()
        when (view) {
            NutritionView.CALORIES -> caloriesSummary(byDay, burnt, range, now, targetKcal)
            NutritionView.MACROS -> macrosSummary(byDay, range, now, body?.weightKg)
            NutritionView.MICROS -> microsSummary(nutrientTotalsByDay, picks, targets, range, now)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding)),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        NutritionViewSwitch(view, onViewChange)
        if (view == NutritionView.MICROS) {
            MicroChipPicker(
                options = options,
                pinnedIds = pinned.toSet(),
                picks = picks,
                max = MAX_MICRO_SERIES,
                onToggle = { id ->
                    statsPrefs.saveMicroIds(if (id in selectedIds) selectedIds - id else selectedIds + id)
                }
            )
        }
        // Keyed on the view so StatsGraph's remembered mode / legend state starts fresh per view.
        key(view) {
            StatsGraph(
                modes = modes,
                title = when (view) {
                    NutritionView.CALORIES -> "Calories per day"
                    NutritionView.MACROS -> "Macros per day"
                    NutritionView.MICROS -> "Micros, % of daily target"
                },
                footnote = when (view) {
                    NutritionView.CALORIES -> "Stacked: kcal from carbs, protein and fat (4 / 4 / 9 per gram); Other is logged kcal the macros do not explain. Net = eaten − burnt (estimates from finished workouts)."
                    NutritionView.MACROS -> "Grams per day; the biggest macro of each day is drawn behind. Tap a chip to hide a macro."
                    NutritionView.MICROS -> "Days where a nutrient is unknown have no point. Pick the nutrients with the chips above."
                }
            )
        }
        if (summary.tiles.isNotEmpty()) {
            Text(summary.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StatsTileGrid(summary.tiles)
        }
    }
}

private fun macrosModes(byDay: Map<Long, MacroTotals>, carbs: Color, protein: Color, fat: Color): List<GraphMode> {
    val days = byDay.keys.sorted()
    fun series(id: String, label: String, color: Color, value: (MacroTotals) -> Double) =
        GraphSeries(id, label, color, days.map { d -> GraphPoint(d + HALF_DAY_MS, value(byDay.getValue(d))) })
    return listOf(
        GraphMode(
            "macros", "Macros", "g", GraphStyle.LAYERED,
            days.map { d -> byDay.getValue(d).let { GraphPoint(d + HALF_DAY_MS, it.proteinG + it.carbsG + it.fatG, "${n(it.calories)} kcal") } },
            series = listOf(
                series("carbs", "Carbs", carbs) { it.carbsG },
                series("protein", "Protein", protein) { it.proteinG },
                series("fat", "Fat", fat) { it.fatG }
            )
        )
    )
}

private fun caloriesModes(
    byDay: Map<Long, MacroTotals>,
    burnt: Map<Long, Double>,
    carbs: Color,
    protein: Color,
    fat: Color,
    other: Color
): List<GraphMode> {
    val days = byDay.keys.sorted()
    fun series(id: String, label: String, color: Color, value: (MacroTotals) -> Double) =
        GraphSeries(id, label, color, days.map { d -> GraphPoint(d + HALF_DAY_MS, value(byDay.getValue(d))) })
    val stacked = GraphMode(
        "stacked", "Calories", "kcal", GraphStyle.STACKED,
        days.map { d ->
            val t = byDay.getValue(d)
            GraphPoint(d + HALF_DAY_MS, t.calories, "P ${n(t.proteinG)}  C ${n(t.carbsG)}  F ${n(t.fatG)} g")
        },
        series = listOf(
            series("carbs", "Carbs", carbs) { it.carbsG * 4.0 },
            series("protein", "Protein", protein) { it.proteinG * 4.0 },
            series("fat", "Fat", fat) { it.fatG * 9.0 },
            series("other", "Other", other) { maxOf(0.0, it.calories - (it.carbsG * 4.0 + it.proteinG * 4.0 + it.fatG * 9.0)) }
        )
    )
    val net = GraphMode(
        "net", "Net calories", "kcal", GraphStyle.BARS,
        days.map { d ->
            val t = byDay.getValue(d)
            val b = burnt[d] ?: 0.0
            GraphPoint(d + HALF_DAY_MS, t.calories - b, "${n(t.calories)} eaten − ${n(b)} burnt")
        },
        startAtZero = false
    )
    return listOf(stacked, net)
}

/** One LAYERED mode, % of each picked nutrient's target per day; unknown days have no point. */
private fun microsModes(
    totalsByDay: Map<Long, Map<String, DayAmount>>,
    picks: List<MicroPick>,
    targets: NutritionTargetsStore
): List<GraphMode> {
    val days = totalsByDay.keys.sorted()
    val series = picks.mapNotNull { pick ->
        val nutrient = pick.nutrient
        val target = targets.effectiveTarget(nutrient.id)?.takeIf { it > 0.0 } ?: return@mapNotNull null
        val points = days.mapNotNull { d ->
            val a = totalsByDay.getValue(d)[nutrient.id]
            if (a == null || a.isUnknown) null
            else GraphPoint(
                d + HALF_DAY_MS, a.total / target * 100.0,
                valueText = "${n(a.total / target * 100.0)}%  (${formatAmount(a.total)} / ${formatAmount(target)} ${nutrient.unit})"
            )
        }
        GraphSeries(nutrient.id, nutrient.shortName, pick.color, points)
    }
    if (series.isEmpty()) return emptyList()
    return listOf(
        GraphMode("micros", "Micros", "%", GraphStyle.LAYERED, emptyList(), series = series, referenceLine = 100.0, referenceLabel = "100%")
    )
}
