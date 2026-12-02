package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.GraphRange
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.components.StatTile
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DAY_MS = 86_400_000L

/** A nutrient picked for the Micros graph and the colour its series (and tile) use. */
internal data class MicroPick(val nutrient: Nutrient, val color: Color)

/** One summary tile; [valueColor] Unspecified = the default. */
internal data class StatsTileData(
    val label: String,
    val value: String,
    val supporting: String? = null,
    val valueColor: Color = Color.Unspecified,
    /** Drawn in the error colour (a ceiling nutrient above its target). */
    val isError: Boolean = false
)

/** The tiles of a view plus the caption saying which days they cover. */
internal data class StatsSummary(val caption: String, val tiles: List<StatsTileData>)

/** 2x2 grid of StatTiles (an odd last tile leaves the right cell empty). */
@Composable
internal fun StatsTileGrid(tiles: List<StatsTileData>) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                row.forEach { t ->
                    StatTile(t.label, t.value, Modifier.weight(1f), valueColor = if (t.isError) MaterialTheme.colorScheme.error else t.valueColor, supporting = t.supporting)
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * "Nutrients on the graph": FilterChips, at most [max] selected (the rest are disabled until one is
 * dropped). Folded it shows the pinned and picked nutrients; "All nutrients" shows every option.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MicroChipPicker(
    options: List<Nutrient>,
    pinnedIds: Set<String>,
    picks: List<MicroPick>,
    max: Int,
    onToggle: (String) -> Unit
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val pickedIds = picks.map { it.nutrient.id }
    val shown = if (showAll) options else options.filter { it.id in pinnedIds || it.id in pickedIds }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nutrients on the graph", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${picks.size} of $max", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Fewer" else "All nutrients") }
        }
        if (shown.isEmpty()) {
            Text("Pick up to $max nutrients to chart them.", style = MaterialTheme.typography.bodyMedium)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            shown.forEach { nutrient ->
                val pick = picks.firstOrNull { it.nutrient.id == nutrient.id }
                FilterChip(
                    selected = pick != null,
                    onClick = { onToggle(nutrient.id) },
                    enabled = pick != null || picks.size < max,
                    label = { Text(nutrient.shortName) },
                    leadingIcon = pick?.let { p ->
                        { Box(Modifier.size(10.dp).clip(CircleShape).background(p.color)) }
                    }
                )
            }
        }
    }
}

// ---- Range summaries ----

/** The days the graph shows for [range]: cut from the same x positions (day + half a day) as the graph. */
private fun windowDays(allDays: Collection<Long>, range: GraphRange, nowMs: Long): List<Long> =
    GraphWindow.select(allDays.sorted(), range, nowMs) { it + HALF_DAY_MS }

/** Calendar days the window spans up to today, or null when the range is not a time span. */
private fun spanDays(allDays: Collection<Long>, range: GraphRange, nowMs: Long): Int? {
    if (range.months == null) return null
    val start = GraphWindow.windowStartMs(allDays.sorted(), range, nowMs) { it + HALF_DAY_MS } ?: return null
    return ((MacroStats.dayStart(nowMs) - MacroStats.dayStart(start)) / DAY_MS.toDouble()).roundToInt() + 1
}

private fun caption(range: GraphRange, shownDays: Int, loggedDays: Int): String {
    val what = when {
        range.recent != null -> "the last $shownDays days with entries"
        range == GraphRange.MAX -> "all time"
        else -> "the last ${range.label}"
    }
    return "Over $what (the graph's range) · $loggedDays logged ${if (loggedDays == 1) "day" else "days"}"
}

private const val NONE = "—"

internal fun caloriesSummary(
    byDay: Map<Long, MacroTotals>,
    burnt: Map<Long, Double>,
    range: GraphRange,
    nowMs: Long,
    targetKcal: Double?
): StatsSummary {
    val window = windowDays(byDay.keys, range, nowMs)
    // Days with only supplement doses (0 kcal) are not food days.
    val logged = window.filter { (byDay[it]?.calories ?: 0.0) > 0.0 }
    val kcal = logged.map { byDay.getValue(it).calories }
    val net = logged.map { byDay.getValue(it).calories - (burnt[it] ?: 0.0) }
    val within = targetKcal?.let { t -> kcal.count { abs(it - t) <= t * 0.10 } }
    val span = spanDays(byDay.keys, range, nowMs)
    return StatsSummary(
        caption(range, window.size, logged.size),
        listOf(
            StatsTileData("Avg kcal / day", kcal.takeIf { it.isNotEmpty() }?.let { "${n(it.average())} kcal" } ?: NONE, "per logged day"),
            StatsTileData("Days logged", "${logged.size}", span?.let { "of $it days" }),
            StatsTileData(
                "Within ±10% of target",
                within?.toString() ?: NONE,
                if (targetKcal == null) "needs a bodyweight" else "of ${logged.size} logged · target ${n(targetKcal)} kcal"
            ),
            StatsTileData(
                "Avg net",
                net.takeIf { it.isNotEmpty() }?.average()?.let { (if (it > 0.0) "+" else "") + "${n(it)} kcal" } ?: NONE,
                "eaten − burnt, per logged day"
            )
        )
    )
}

internal fun macrosSummary(byDay: Map<Long, MacroTotals>, range: GraphRange, nowMs: Long, weightKg: Double?): StatsSummary {
    val window = windowDays(byDay.keys, range, nowMs)
    val logged = window.filter { (byDay[it]?.calories ?: 0.0) > 0.0 }.map { byDay.getValue(it) }
    fun avg(value: (MacroTotals) -> Double): Double? = logged.takeIf { it.isNotEmpty() }?.map(value)?.average()
    fun grams(v: Double?) = v?.let { "${n(it)} g" } ?: NONE
    val protein = avg { it.proteinG }
    val perKg = if (protein != null && weightKg != null && weightKg > 0.0) protein / weightKg else null
    return StatsSummary(
        caption(range, window.size, logged.size),
        listOf(
            StatsTileData("Avg protein", grams(protein), "per logged day"),
            StatsTileData("Avg carbs", grams(avg { it.carbsG }), "per logged day"),
            StatsTileData("Avg fat", grams(avg { it.fatG }), "per logged day"),
            StatsTileData(
                "Protein per kg",
                perKg?.let { String.format(java.util.Locale.getDefault(), "%.2f g/kg", it) } ?: NONE,
                if (weightKg == null) "needs a bodyweight" else "at ${n(weightKg)} kg"
            )
        )
    )
}

internal fun microsSummary(
    totalsByDay: Map<Long, Map<String, DayAmount>>,
    picks: List<MicroPick>,
    targets: NutritionTargetsStore,
    range: GraphRange,
    nowMs: Long
): StatsSummary {
    val window = windowDays(totalsByDay.keys, range, nowMs)
    val tiles = picks.mapNotNull { pick ->
        val target = targets.effectiveTarget(pick.nutrient.id)?.takeIf { it > 0.0 } ?: return@mapNotNull null
        val known = window.mapNotNull { d -> totalsByDay[d]?.get(pick.nutrient.id)?.takeIf { !it.isUnknown }?.total }
        val avg = known.takeIf { it.isNotEmpty() }?.average()?.let { it / target * 100.0 }
        val over = pick.nutrient.kind == TargetKind.STAY_UNDER && avg != null && avg > 100.0
        StatsTileData(
            "${pick.nutrient.shortName}, avg % of target",
            avg?.let { "${n(it)}%" } ?: NONE,
            "known on ${known.size} of ${window.size} days",
            pick.color,
            isError = over
        )
    }
    val logged = window.count { d -> totalsByDay[d]?.values?.any { !it.isUnknown } == true }
    return StatsSummary(caption(range, window.size, logged), tiles)
}
