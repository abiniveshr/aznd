package com.ashrdev.aznd.ui.nutrition

import com.ashrdev.aznd.platform.currentAppServices
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionStatsPrefs
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.Supplement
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
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.common.InfoButton
import com.ashrdev.aznd.ui.common.StatsGraph
import com.ashrdev.aznd.ui.common.rememberGraphRangeState
import com.ashrdev.aznd.ui.theme.Space

/** Most Micros (or Other) series drawn at once (the settings popup stops offering more). */
internal const val MAX_MICRO_SERIES = 4

/**
 * The Stats page (left of the pager). It never scrolls; top to bottom, the same in every view: the
 * Calories / Macros / Micros / Other switch, the graph (its title row ends with an info and a "Graph
 * settings" button) filling all remaining height, and a fixed 2x2 grid of four small tiles over the
 * graph's days. The settings popup holds the date range (the shared GraphRange presets, or this
 * page's own custom range from [NutritionStatsPrefs]) and, in Micros and Other, a nutrient checklist (max
 * [MAX_MICRO_SERIES]; Micros = vitamins and minerals, pinned first; Other = Other nutrients and supplements
 * with a target, saved under its own key). All explanations live in info bubbles. The graph is always
 * drawn; with nothing logged it is the empty chart ("No data yet").
 */
@Composable
fun NutritionStatsPage(
    view: NutritionView,
    onViewChange: (NutritionView) -> Unit,
    byDay: Map<Long, MacroTotals>,
    burnt: Map<Long, Double>,
    nutrientTotalsByDay: Map<Long, Map<String, DayAmount>>,
    supplements: List<Supplement>,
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
    val services = currentAppServices()
    val statsPrefs = remember(services) { NutritionStatsPrefs(services.settings) }
    val chosen = if (view == NutritionView.OTHER) statsPrefs.otherIds else statsPrefs.microIds
    val rangeState = rememberGraphRangeState()
    val range = rangeState.range
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // This page's own custom days (null = the shared preset range); graph and tiles use the same window.
    val customDays: LongRange? =
        if (statsPrefs.useCustom && statsPrefs.customFrom > 0L && statsPrefs.customTo > 0L) customWindow(statsPrefs.customFrom, statsPrefs.customTo) else null

    // Picker options: Micros = vitamins and minerals with a target, pinned first; Other = Other nutrients
    // and supplements with a target.

    val options = remember(view, pinned, overrides, profile, supplements) {
        if (view == NutritionView.OTHER) otherTracked(supplements, targets) else microTracked(pinned, targets)
    }
    val selectedIds = remember(view, chosen, pinned, options) {
        val optionIds = options.map { it.id }.toSet()
        // Never chosen: Micros starts from the pins, Other from the first options.
        (chosen ?: if (view == NutritionView.OTHER) options.map { it.id } else pinned)
            .filter { it in optionIds }.distinct().take(MAX_MICRO_SERIES)
    }
    // Series colour = position in the selection, so the four on screen never share one.
    val picks = remember(selectedIds, options, palette) {
        selectedIds.mapIndexedNotNull { i, id ->
            options.firstOrNull { it.id == id }?.let { StatPick(it, palette[i % palette.size]) }
        }
    }

    val modes = remember(view, byDay, burnt, nutrientTotalsByDay, picks, overrides, profile, carbsColor, proteinColor, fatColor, otherColor) {
        when (view) {
            NutritionView.MACROS -> macrosModes(byDay, carbsColor, proteinColor, fatColor)
            NutritionView.CALORIES -> caloriesModes(byDay, burnt, carbsColor, proteinColor, fatColor, otherColor)
            NutritionView.MICROS -> percentModes(nutrientTotalsByDay, picks, "micros", "Micros")
            NutritionView.OTHER -> percentModes(nutrientTotalsByDay, picks, "other", "Other")
        }
    }

    // Same body-based target the Log page uses (none until a bodyweight is known).
    val targetKcal = if (body == null) null else {
        CalorieTarget.target(body.weightKg ?: PLACEHOLDER_BODYWEIGHT_KG, body.bodyFatPercent, targets.goal, targets.advancedOffset)
    }
    val summary = remember(view, range, customDays, byDay, burnt, nutrientTotalsByDay, picks, overrides, profile, targetKcal, body) {
        val now = nowMillis()
        when (view) {
            NutritionView.CALORIES -> caloriesSummary(byDay, burnt, range, now, targetKcal, customDays)
            NutritionView.MACROS -> macrosSummary(byDay, range, now, body?.weightKg, customDays)
            NutritionView.MICROS, NutritionView.OTHER -> percentSummary(nutrientTotalsByDay, picks, range, now, customDays)
        }
    }

    val graphInfo = when (view) {
        NutritionView.CALORIES -> "Stacked: kcal from carbs, protein and fat (4 / 4 / 9 per gram); Other is logged kcal the macros do not explain. " +
            "Net = eaten − burnt (estimates from finished workouts)."
        NutritionView.MACROS -> "Grams per day; the biggest macro of each day is drawn behind. Tap a chip to hide a macro."
        NutritionView.MICROS -> "Each bar is a nutrient's % of its daily target; days where a nutrient is unknown have no bar. " +
            "Tap a chip to hide a nutrient; choose which nutrients are graphed in Graph settings."
        NutritionView.OTHER -> "Each bar is an Other nutrient's or supplement's % of its daily target; days where a nutrient is unknown have no bar " +
            "(a supplement with no dose that day is 0). Tap a chip to hide an item; choose which are graphed in Graph settings."
    } + "\n\nTap or drag on the graph to read a day. The date range is set in Graph settings."

    // No scrolling: the graph takes whatever height the switch and the fixed-height tiles leave.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding)),
        verticalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        NutritionViewSwitch(view, onViewChange)
        // Keyed on the view so StatsGraph's remembered mode / legend state starts fresh per view.
        key(view) {
            StatsGraph(
                modes = modes,
                modifier = Modifier.weight(1f),
                title = when (view) {
                    NutritionView.CALORIES -> "Calories per day"
                    NutritionView.MACROS -> "Macros per day"
                    NutritionView.MICROS -> "Micros, % of daily target"
                    NutritionView.OTHER -> "Other, % of daily target"
                },
                fillHeight = true,
                windowOverride = customDays,
                showRangeControl = false,
                headerAction = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoButton(graphInfo, title = "About this graph")
                        IconButton(onClick = { settingsOpen = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "Graph settings")
                        }
                    }
                }
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Summary", style = MaterialTheme.typography.titleMedium)
            InfoButton(tilesInfoText(view, summary.caption), modifier = Modifier.size(32.dp), title = "About these tiles")
        }
        StatsTileGrid(summary.tiles)
    }

    if (settingsOpen) {
        GraphSettingsDialog(
            view = view,
            rangeState = rangeState,
            statsPrefs = statsPrefs,
            options = options,
            pinnedIds = if (view == NutritionView.OTHER) emptySet() else pinned.toSet(),
            picks = picks,
            max = MAX_MICRO_SERIES,
            onToggleNutrient = { id ->
                val next = if (id in selectedIds) selectedIds - id else selectedIds + id
                if (view == NutritionView.OTHER) statsPrefs.saveOtherIds(next) else statsPrefs.saveMicroIds(next)
            },
            onDismiss = { settingsOpen = false }
        )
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

/** One LAYERED mode, % of each picked item's target per day; unknown days have no point. */
private fun percentModes(
    totalsByDay: Map<Long, Map<String, DayAmount>>,
    picks: List<StatPick>,
    id: String,
    label: String
): List<GraphMode> {
    val days = totalsByDay.keys.sorted()
    val series = picks.map { pick ->
        val item = pick.item
        val points = days.mapNotNull { d ->
            val total = amountOn(totalsByDay[d], item) ?: return@mapNotNull null
            GraphPoint(
                d + HALF_DAY_MS, total / item.target * 100.0,
                valueText = "${n(total / item.target * 100.0)}%  (${formatAmount(total)} / ${formatAmount(item.target)} ${item.unit})"
            )
        }
        GraphSeries(item.id, item.shortName, pick.color, points)
    }
    if (series.isEmpty()) return emptyList()
    return listOf(
        GraphMode(id, label, "%", GraphStyle.LAYERED, emptyList(), series = series, referenceLine = 100.0, referenceLabel = "100%")
    )
}
