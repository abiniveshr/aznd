package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionStatsPrefs
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.GraphRange
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.platform.formatLocal
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.startOfDayMillis
import com.ashrdev.aznd.ui.calendar.MonthKey
import com.ashrdev.aznd.ui.calendar.currentMonth
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.calendar.dayOfMonthOf
import com.ashrdev.aznd.ui.calendar.monthKeyOf
import com.ashrdev.aznd.ui.calendar.todayDayKey
import com.ashrdev.aznd.ui.common.CustomRangeRow
import com.ashrdev.aznd.ui.common.DateRangeKind
import com.ashrdev.aznd.ui.common.DateRangeState
import com.ashrdev.aznd.ui.common.GraphRangeState
import com.ashrdev.aznd.ui.common.InfoButton
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.DialogSection
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

private const val DAY_MS = 86_400_000L

/** Height of one summary tile: the 2x2 grid is always 2 * this + one gap, whatever the view. */
private val TILE_HEIGHT = 68.dp

/**
 * Something the % of target graph can draw: a catalog nutrient or (Other view) a supplement with a daily
 * target. [section] is its heading in the picker; [target] is above zero.
 */
internal data class TrackedItem(
    val id: String,
    val name: String,
    val shortName: String,
    val unit: String,
    val target: Double,
    val stayUnder: Boolean,
    val section: String,
    val isSupplement: Boolean
)

/** A tracked item picked for the graph and the colour its series (and tile) use. */
internal data class StatPick(val item: TrackedItem, val color: Color)

private fun trackedOf(n: Nutrient, targets: NutritionTargetsStore): TrackedItem =
    TrackedItem(n.id, n.name, n.shortName, n.unit, targets.effectiveTarget(n.id) ?: 0.0, n.kind == TargetKind.STAY_UNDER, n.group.label, false)

/** Micros picker options: vitamins and minerals that have a target, the pinned ones first. */
internal fun microTracked(pinnedIds: List<String>, targets: NutritionTargetsStore): List<TrackedItem> {
    val withTarget = NutrientCatalog.all.filter { it.group != NutrientGroup.OTHER && (targets.effectiveTarget(it.id) ?: 0.0) > 0.0 }
    val first = pinnedIds.mapNotNull { id -> withTarget.firstOrNull { it.id == id } }
    return (first + withTarget.filter { n -> first.none { it.id == n.id } }).map { trackedOf(it, targets) }
}

/** Other picker options: Other nutrients that have a target, then the supplements that have a daily target. */
internal fun otherTracked(supplements: List<Supplement>, targets: NutritionTargetsStore): List<TrackedItem> =
    NutrientCatalog.group(NutrientGroup.OTHER)
        .filter { (targets.effectiveTarget(it.id) ?: 0.0) > 0.0 }
        .map { trackedOf(it, targets) } +
        supplements.mapNotNull { s ->
            val target = s.targetPerDay?.takeIf { it > 0.0 } ?: return@mapNotNull null
            TrackedItem(SupplementIds.nutrientId(s.id), s.name, s.name, s.unit, target, false, "Supplements", true)
        }

/**
 * What a tracked item had on one day, or null when unknown (no bar). A supplement with no dose on a day that
 * has other entries is 0, not unknown.
 */
internal fun amountOn(dayAmounts: Map<String, DayAmount>?, item: TrackedItem): Double? {
    val a = dayAmounts?.get(item.id)
    return when {
        item.isSupplement -> if (a != null) a.total else if (dayAmounts.isNullOrEmpty()) null else 0.0
        a == null || a.isUnknown -> null
        else -> a.total
    }
}

/** One summary tile; [valueColor] Unspecified = the default. */
internal data class StatsTileData(
    val label: String,
    val value: String,
    val supporting: String? = null,
    val valueColor: Color = Color.Unspecified,
    /** Drawn in the error colour (a ceiling nutrient above its target). */
    val isError: Boolean = false,
    /** An empty slot: everything drawn in the muted colour. */
    val muted: Boolean = false
)

/** The tiles of a view plus the sentence saying which days they cover (shown in the info bubble). */
internal data class StatsSummary(val caption: String, val tiles: List<StatsTileData>)

/** What the tiles cover and why one can show a dash; the text behind the tiles' info button. */
internal fun tilesInfoText(view: NutritionView, caption: String): String {
    val why = when (view) {
        NutritionView.CALORIES ->
            "Within ±10% of target needs a bodyweight (the target comes from it), and Avg net needs logged days, " +
                "so a tile shows a dash until that exists. Net = eaten − burnt (burnt is an estimate from finished workouts)."
        NutritionView.MACROS ->
            "Protein per kg needs a bodyweight, so it shows a dash until one is known. Averages count only days with food logged."
        NutritionView.MICROS ->
            "Each tile is one nutrient chosen in Graph settings. A dash means that nutrient is unknown on every day of the range " +
                "(days where it is unknown are skipped, not counted as zero). An empty slot says Not selected."
        NutritionView.OTHER ->
            "Each tile is one Other nutrient or supplement chosen in Graph settings. Nutrients with no target are not offered. " +
                "A dash means a nutrient is unknown on every day of the range; a supplement with no dose on a logged day counts as zero. " +
                "An empty slot says Not selected."
    }
    return "$caption\n\n$why"
}

/** Four fixed slots in a 2x2 grid: missing ones are muted "Not selected" tiles, extras are dropped. */
@Composable
internal fun StatsTileGrid(tiles: List<StatsTileData>) {
    val slots = tiles.take(4) + List((4 - tiles.size).coerceAtLeast(0)) { StatsTileData("Not selected", NONE, muted = true) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        slots.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { t -> CompactStatTile(t, Modifier.weight(1f)) }
            }
        }
    }
}

/** A small fixed-height tile: label, value and an optional one-line note. */
@Composable
private fun CompactStatTile(t: StatsTileData, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val valueColor = when {
        t.muted -> muted
        t.isError -> MaterialTheme.colorScheme.error
        else -> t.valueColor
    }
    Card(modifier = modifier.height(TILE_HEIGHT)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = Space.md, vertical = Space.xs),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                t.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (t.muted) muted else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(t.value, style = MaterialTheme.typography.titleMedium.tabular(), color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.supporting != null) {
                Text(
                    t.supporting,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---- Graph settings popup ----

/** Epoch-ms span (inclusive) of the days from [fromMs] to [toMs], in either order, whole days. */
internal fun customWindow(fromMs: Long, toMs: Long): LongRange {
    val a = MacroStats.dayStart(minOf(fromMs, toMs))
    val b = MacroStats.dayStart(maxOf(fromMs, toMs))
    return a..(b + DAY_MS - 1)
}

private fun dayKeyToMs(dayKey: String): Long {
    val m = monthKeyOf(dayKey)
    // Lenient like Calendar.set(year, month - 1, day): out-of-range fields roll over.
    return LocalDate(m.year, 1, 1).plus(DatePeriod(months = m.month - 1, days = dayOfMonthOf(dayKey) - 1)).startOfDayMillis()
}

/**
 * The popup behind the graph's settings button. "Date range": the app-wide presets as chips plus
 * Custom (From / To through the app's own calendar); a preset also writes the app-wide range, as
 * every graph's own range control does. In Micros and Other also "Nutrients": a searchable checklist of every
 * vitamin / mineral (Micros, pinned first) or Other nutrient and supplement (Other) with a target, at most [max] ticked.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GraphSettingsDialog(
    view: NutritionView,
    rangeState: GraphRangeState,
    statsPrefs: NutritionStatsPrefs,
    options: List<TrackedItem>,
    pinnedIds: Set<String>,
    picks: List<StatPick>,
    max: Int,
    onToggleNutrient: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val customOn = statsPrefs.useCustom
    val dateState = rememberSaveable(saver = DateRangeState.Saver) {
        val month = currentMonth()
        val now = nowMillis()
        DateRangeState(
            initialKind = DateRangeKind.CUSTOM,
            initialMonth = month,
            initialYear = month.year,
            initialCustomStart = dayKeyOf(if (statsPrefs.customFrom > 0L) statsPrefs.customFrom else now - 29 * DAY_MS),
            initialCustomEnd = if (statsPrefs.customTo > 0L) dayKeyOf(statsPrefs.customTo) else todayDayKey()
        )
    }
    // Every From / To change is kept while the custom range is the one in use.
    LaunchedEffect(dateState.customStart, dateState.customEnd) {
        if (statsPrefs.useCustom) {
            statsPrefs.saveCustomRange(dayKeyToMs(dateState.customStart), dayKeyToMs(dateState.customEnd), true)
        }
    }

    AppDialog(
        title = "Graph settings",
        onDismiss = onDismiss,
        actions = { Button(onClick = onDismiss) { Text("Done") } }
    ) {
        DialogSection(
            "Date range",
            info = "The days the graph and the four tiles cover. A preset is the app-wide range, shared with every graph in the app. " +
                "Custom is a range of your own for this page only; choosing a preset switches back to the app-wide range."
        ) {
            com.ashrdev.aznd.ui.common.ChoiceDropdown(
                label = "Range",
                options = GraphRange.entries.map { it.label } + "Custom",
                selected = if (customOn) "Custom" else rangeState.range.label,
                optionText = { it },
                onSelect = { picked ->
                    val r = GraphRange.entries.firstOrNull { it.label == picked }
                    if (r != null) {
                        rangeState.select(r)
                        statsPrefs.stopUsingCustom()
                    } else {
                        statsPrefs.saveCustomRange(dayKeyToMs(dateState.customStart), dayKeyToMs(dateState.customEnd), true)
                    }
                }
            )
            if (customOn) CustomRangeRow(dateState)
        }
        if (view == NutritionView.MICROS || view == NutritionView.OTHER) {
            NutrientChecklist(view.label, options, pinnedIds, picks, max, onToggleNutrient, Modifier.weight(1f, fill = false))
        }
    }
}

/** "Nutrients": the search box and "n of max" stay put; only the checklist under them scrolls. Ticks beyond [max] are disabled. */
@Composable
private fun NutrientChecklist(
    viewLabel: String,
    options: List<TrackedItem>,
    pinnedIds: Set<String>,
    picks: List<StatPick>,
    max: Int,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val atLimit = picks.size >= max
    val matches = if (q.isEmpty()) options else options.filter { it.name.contains(q, ignoreCase = true) || it.shortName.contains(q, ignoreCase = true) }
    // Pinned first, then the catalog groups; while searching one flat list.
    val sections: List<Pair<String?, List<TrackedItem>>> = if (q.isNotEmpty()) {
        listOf(null to matches)
    } else {
        val pinned = matches.filter { it.id in pinnedIds }
        val rest = matches.filter { it.id !in pinnedIds }
        listOf<Pair<String?, List<TrackedItem>>>("Pinned" to pinned) + rest.groupBy { it.section }.map { (heading, list) -> heading to list }
    }
    DialogSection(
        "Nutrients",
        modifier = modifier,
        info = "Tick the items the $viewLabel graph and tiles show, at most $max at once. Once $max are ticked the other boxes are " +
            "disabled until you untick one. " +
            (if (pinnedIds.isEmpty()) "" else "Pinned nutrients come first and are the default pick. ") +
            "Only items with a target are listed.",
        trailing = {
            Text("${picks.size} of $max", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search nutrients") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (matches.isEmpty()) Text("No nutrient matches.", style = MaterialTheme.typography.bodyMedium)
        LazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth()) {
            sections.filter { it.second.isNotEmpty() }.forEach { (heading, list) ->
                if (heading != null) {
                    item(key = "h-$heading") {
                        Text(
                            heading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = Space.sm)
                        )
                    }
                }
                items(list, key = { "n-${it.id}" }) { nutrient ->
                    val pick = picks.firstOrNull { it.item.id == nutrient.id }
                    val enabled = pick != null || !atLimit
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = enabled) { onToggle(nutrient.id) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = pick != null, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(Space.sm))
                        Text(
                            nutrient.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            modifier = Modifier.weight(1f)
                        )
                        if (pick != null) Box(Modifier.padding(end = Space.sm).size(10.dp).clip(CircleShape).background(pick.color))
                    }
                }
            }
        }
    }
}

// ---- Range summaries ----

/**
 * The days the graph shows: [window] (custom, inclusive epoch ms) when set, else [range]; cut from
 * the same x positions (day + half a day) as the graph.
 */
private fun windowDays(allDays: Collection<Long>, range: GraphRange, nowMs: Long, window: LongRange?): List<Long> =
    if (window != null) allDays.sorted().filter { (it + HALF_DAY_MS) in window }
    else GraphWindow.select(allDays.sorted(), range, nowMs) { it + HALF_DAY_MS }

/** Calendar days the window spans (up to today for a preset), or null when the range is not a time span. */
private fun spanDays(allDays: Collection<Long>, range: GraphRange, nowMs: Long, window: LongRange?): Int? {
    if (window != null) return ((MacroStats.dayStart(window.last) - MacroStats.dayStart(window.first)) / DAY_MS.toDouble()).roundToInt() + 1
    if (range.months == null) return null
    val start = GraphWindow.windowStartMs(allDays.sorted(), range, nowMs) { it + HALF_DAY_MS } ?: return null
    return ((MacroStats.dayStart(nowMs) - MacroStats.dayStart(start)) / DAY_MS.toDouble()).roundToInt() + 1
}

private fun caption(range: GraphRange, window: LongRange?, shownDays: Int, loggedDays: Int): String {
    val what = when {
        window != null -> {
            "${formatDate(window.first, "d MMM yyyy")} – ${formatDate(window.last, "d MMM yyyy")} (your custom range)"
        }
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
    targetKcal: Double?,
    customWindow: LongRange? = null
): StatsSummary {
    val window = windowDays(byDay.keys, range, nowMs, customWindow)
    // Days with only supplement doses (0 kcal) are not food days.
    val logged = window.filter { (byDay[it]?.calories ?: 0.0) > 0.0 }
    val kcal = logged.map { byDay.getValue(it).calories }
    val net = logged.map { byDay.getValue(it).calories - (burnt[it] ?: 0.0) }
    val within = targetKcal?.let { t -> kcal.count { abs(it - t) <= t * 0.10 } }
    val span = spanDays(byDay.keys, range, nowMs, customWindow)
    return StatsSummary(
        caption(range, customWindow, window.size, logged.size),
        listOf(
            StatsTileData("Avg kcal / day", kcal.takeIf { it.isNotEmpty() }?.let { "${n(it.average())} kcal" } ?: NONE, "per logged day"),
            StatsTileData("Days logged", "${logged.size}", span?.let { "of $it days" }),
            StatsTileData(
                "Within ±10% of target",
                within?.toString() ?: NONE,
                if (targetKcal == null) null else "of ${logged.size} logged · target ${n(targetKcal)} kcal"
            ),
            StatsTileData(
                "Avg net",
                net.takeIf { it.isNotEmpty() }?.average()?.let { (if (it > 0.0) "+" else "") + "${n(it)} kcal" } ?: NONE,
                "per logged day"
            )
        )
    )
}

internal fun macrosSummary(
    byDay: Map<Long, MacroTotals>,
    range: GraphRange,
    nowMs: Long,
    weightKg: Double?,
    customWindow: LongRange? = null
): StatsSummary {
    val window = windowDays(byDay.keys, range, nowMs, customWindow)
    val logged = window.filter { (byDay[it]?.calories ?: 0.0) > 0.0 }.map { byDay.getValue(it) }
    fun avg(value: (MacroTotals) -> Double): Double? = logged.takeIf { it.isNotEmpty() }?.map(value)?.average()
    fun grams(v: Double?) = v?.let { "${n(it)} g" } ?: NONE
    val protein = avg { it.proteinG }
    val perKg = if (protein != null && weightKg != null && weightKg > 0.0) protein / weightKg else null
    return StatsSummary(
        caption(range, customWindow, window.size, logged.size),
        listOf(
            StatsTileData("Avg protein", grams(protein), "per logged day"),
            StatsTileData("Avg carbs", grams(avg { it.carbsG }), "per logged day"),
            StatsTileData("Avg fat", grams(avg { it.fatG }), "per logged day"),
            StatsTileData(
                "Protein per kg",
                perKg?.let { formatLocal("%.2f g/kg", it) } ?: NONE,
                if (weightKg == null) null else "at ${n(weightKg)} kg"
            )
        )
    )
}

/** The % of target tiles of the Micros or Other view: each pick's average over the days it is known. */
internal fun percentSummary(
    totalsByDay: Map<Long, Map<String, DayAmount>>,
    picks: List<StatPick>,
    range: GraphRange,
    nowMs: Long,
    customWindow: LongRange? = null
): StatsSummary {
    val window = windowDays(totalsByDay.keys, range, nowMs, customWindow)
    val tiles = picks.map { pick ->
        val item = pick.item
        val known = window.mapNotNull { d -> amountOn(totalsByDay[d], item) }
        val avg = known.takeIf { it.isNotEmpty() }?.average()?.let { it / item.target * 100.0 }
        val over = item.stayUnder && avg != null && avg > 100.0
        StatsTileData(
            "${item.shortName}, avg % of target",
            avg?.let { "${n(it)}%" } ?: NONE,
            "known on ${known.size} of ${window.size} days",
            pick.color,
            isError = over
        )
    }
    val logged = window.count { d -> totalsByDay[d]?.values?.any { !it.isUnknown } == true }
    return StatsSummary(caption(range, customWindow, window.size, logged), tiles)
}
