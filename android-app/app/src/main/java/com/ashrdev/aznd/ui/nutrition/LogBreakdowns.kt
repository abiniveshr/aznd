package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.domain.workout.LoggedSetData
import com.ashrdev.aznd.domain.workout.SessionStat
import com.ashrdev.aznd.domain.workout.StatsExercise
import com.ashrdev.aznd.ui.theme.Space
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The extra collapsible sections of the Log page's details page: time of day, top foods and workouts (Calories),
 * fat / carb types, protein spread and the macro ratio (Macros), micronutrient sources (Micros), and the water,
 * caffeine and added-sugar sections (Other). Each is one CollapsibleSection with a one-line header summary; their
 * open state is saved in the targets store under the keys in [LogSectionKeys].
 */

/** One finished workout session of a day, as listed under "Burned" (its kcal is the same estimate the day's total uses). */
data class BurnedSession(
    val sessionId: Long,
    /** The session's main exercises ("Bench press, Row +1"); sessions are not stored with a routine name here. */
    val name: String,
    val startedAt: Long,
    val finishedAt: Long,
    val kcal: Double
)

/**
 * The per-session breakdown behind [MacroStats.burntByDay]: [stats] grouped by the local day each session finished
 * (so a day's sessions add up to that day's burnt total), oldest first, each named after the exercises with the
 * most logged sets in [sets].
 */
internal fun burnedSessionsByDay(
    stats: List<SessionStat>,
    sets: List<LoggedSetData>,
    exercises: Map<Long, StatsExercise>
): Map<Long, List<BurnedSession>> {
    val setsBySession = sets.filter { it.isLogged }.groupBy { it.sessionId }
    return stats.groupBy { MacroStats.dayStart(it.finishedAt) }.mapValues { (_, list) ->
        list.sortedBy { it.finishedAt }.map { s ->
            val names = setsBySession[s.sessionId].orEmpty()
                .groupingBy { it.exerciseId }.eachCount().entries
                .sortedByDescending { it.value }
                .mapNotNull { exercises[it.key]?.name }
            val label = when {
                names.isEmpty() -> "Workout"
                names.size <= 2 -> names.joinToString(", ")
                else -> "${names[0]}, ${names[1]} +${names.size - 2}"
            }
            BurnedSession(s.sessionId, label, s.startedAt, s.finishedAt, s.kcal)
        }
    }
}

/**
 * Entry id -> nutrient id -> amount, FOOD rows only (supplement doses are not foods), for the entries in [meals].
 * An entry without a row for a nutrient simply has no key: unknown, not zero.
 */
internal fun foodAmountsByEntry(meals: List<FoodEntry>, rows: List<NutrientRow>): Map<Long, Map<String, Double>> {
    val ids = meals.map { it.id }.toHashSet()
    val out = HashMap<Long, HashMap<String, Double>>()
    for (r in rows) {
        if (r.entryId !in ids || r.source != NutrientSource.FOOD || SupplementIds.isSupplementId(r.nutrientId)) continue
        val m = out.getOrPut(r.entryId) { HashMap() }
        m[r.nutrientId] = (m[r.nutrientId] ?: 0.0) + r.amount
    }
    return out
}

// ---- shared pieces ----

/** A [CollapsibleSection] whose open state lives in [targets] under [key] ([defaultExpanded] until the user toggles it). */
@Composable
private fun LogSection(
    key: String,
    title: String,
    summary: String,
    targets: NutritionTargetsStore,
    defaultExpanded: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val expanded = targets.isSectionExpanded(key, defaultExpanded)
    CollapsibleSection(
        title = title,
        summary = summary,
        expanded = expanded,
        onToggle = { targets.setSectionExpanded(key, !expanded) },
        content = content
    )
}

/** A muted one-line note (empty states, hints). */
@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Space.xs)
    )
}

/**
 * A row with a bar under it: name, value and an optional percent on the first line, an optional small caption under
 * the bar. Tappable rows are 56 dp tall (like the nutrient rows), the others 48 dp.
 */
@Composable
private fun BarRow(
    name: String,
    value: String,
    percent: String?,
    fill: Float,
    color: Color,
    caption: String = "",
    valueColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = if (onClick != null) 56.dp else 48.dp)
            .padding(vertical = Space.sm),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(value, style = MaterialTheme.typography.labelLarge.tabular(), color = valueColor, maxLines = 1, textAlign = TextAlign.End)
            if (percent != null) {
                Text(
                    percent,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(40.dp)
                )
            }
        }
        ProgressBar(fill, color)
        if (caption.isNotEmpty()) {
            Text(caption, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A rounded bar split into coloured parts by their weights (the same look as the hero's calories-split bar). */
@Composable
private fun SplitBar(parts: List<Pair<Double, Color>>, modifier: Modifier = Modifier, thickness: Dp = 12.dp) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val sum = parts.sumOf { it.first }
    Row(modifier.fillMaxWidth().height(thickness).clip(RoundedCornerShape(thickness / 2)).background(track)) {
        if (sum > 0.0) {
            parts.forEach { (w, c) ->
                if (w > 0.0) Box(Modifier.weight(w.toFloat().coerceAtLeast(0.0001f)).height(thickness).background(c))
            }
        }
    }
}

/** Small dots with their names, in a row. */
@Composable
private fun Legend(items: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

private fun share(v: Double, total: Double): Float = if (total > 0.0) (v / total).toFloat().coerceIn(0f, 1f) else 0f

private fun pctText(v: Double, total: Double): String = if (total > 0.0) "${(v / total * 100).roundToInt()}%" else ""

private fun oneDecimal(v: Double): String = String.format(Locale.getDefault(), "%.1f", v)

private fun minuteOfDay(ms: Long): Int {
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

/** "07:30  Oats" : a row label that leads with the time. */
private fun timed(e: FoodEntry): String = "${timeLabel(e.eatenAt)}  ${e.name}"

/** A day's amount of a nutrient, null when no meal knew it. */
private fun known(today: Map<String, DayAmount>, id: String): Double? = today[id]?.takeIf { !it.isUnknown }?.total

private fun plural(count: Int, one: String, many: String): String = if (count == 1) "$count $one" else "$count $many"

// ---- Calories ----

private class DayPart(val name: String, val hours: String)

/** Morning 05-11, Afternoon 11-17, Evening 17-22, Night 22-05 (the same order as [timeOfDayIndex]). */
private val DayParts = listOf(
    DayPart("Morning", "05:00–11:00"),
    DayPart("Afternoon", "11:00–17:00"),
    DayPart("Evening", "17:00–22:00"),
    DayPart("Night", "22:00–05:00")
)

private fun timeOfDayIndex(ms: Long): Int {
    val m = minuteOfDay(ms)
    return when {
        m in 300 until 660 -> 0
        m in 660 until 1020 -> 1
        m in 1020 until 1320 -> 2
        else -> 3
    }
}

/** "By time of day" (Calories view): the day's kcal in four parts of the day, each with its share. */
@Composable
internal fun TimeOfDaySection(meals: List<FoodEntry>, targets: NutritionTargetsStore) {
    val kcal = DoubleArray(DayParts.size)
    meals.forEach { if (it.calories > 0.0) kcal[timeOfDayIndex(it.eatenAt)] += it.calories }
    val total = kcal.sum()
    val top = kcal.indices.maxByOrNull { kcal[it] }?.takeIf { kcal[it] > 0.0 }
    LogSection(
        key = LogSectionKeys.CAL_TIME,
        title = "By time of day",
        summary = if (top == null) "Nothing logged" else "${DayParts[top].name} ${pctText(kcal[top], total)}",
        targets = targets,
        defaultExpanded = false
    ) {
        val primary = MaterialTheme.colorScheme.primary
        DayParts.forEachIndexed { i, part ->
            BarRow(part.name, "${n(kcal[i])} kcal", pctText(kcal[i], total), share(kcal[i], total), primary, caption = part.hours)
        }
    }
}

/** "Top foods" (Calories view): the day's entries by kcal, biggest first, with their share of the day. */
@Composable
internal fun TopFoodsSection(meals: List<FoodEntry>, targets: NutritionTargetsStore, onOpen: (FoodEntry) -> Unit) {
    val ranked = meals.filter { it.calories > 0.0 }.sortedByDescending { it.calories }
    val total = ranked.sumOf { it.calories }
    LogSection(
        key = LogSectionKeys.CAL_TOP,
        title = "Top foods",
        summary = ranked.firstOrNull()?.let { "${it.name} · ${n(it.calories)} kcal" } ?: "Nothing logged",
        targets = targets,
        defaultExpanded = false
    ) {
        if (ranked.isEmpty()) Note("No food with calories logged yet.")
        val primary = MaterialTheme.colorScheme.primary
        ranked.forEach { e ->
            BarRow(
                e.name, "${n(e.calories)} kcal", pctText(e.calories, total), share(e.calories, total), primary,
                caption = timeLabel(e.eatenAt), onClick = { onOpen(e) }
            )
        }
    }
}

/** "Burned" (Calories view): each workout session finished that day with its estimated kcal; the header is the total. */
@Composable
internal fun BurnedSection(sessions: List<BurnedSession>, targets: NutritionTargetsStore) {
    val total = sessions.sumOf { it.kcal }
    LogSection(
        key = LogSectionKeys.CAL_BURNED,
        title = "Burned",
        summary = if (sessions.isEmpty()) "None" else "${n(total)} kcal",
        targets = targets,
        defaultExpanded = false
    ) {
        if (sessions.isEmpty()) Note("No workouts logged this day")
        val primary = MaterialTheme.colorScheme.primary
        sessions.forEach { s ->
            BarRow(
                s.name, "${n(s.kcal)} kcal", pctText(s.kcal, total), share(s.kcal, total), primary,
                caption = "${timeLabel(s.startedAt)}–${timeLabel(s.finishedAt)}"
            )
        }
    }
}

// ---- Macros ----

/** One part of a fat / carb split: [grams] null = not logged (shown as a dash, never guessed). */
private class TypePart(val label: String, val grams: Double?, val color: Color)

/**
 * A split of a macro's total into its known parts plus the rest ([otherLabel], total minus the known parts, never
 * negative). Nothing known beyond the total = the text "Only total <name> logged" instead of the bar.
 */
@Composable
private fun TypesSection(
    key: String,
    title: String,
    targets: NutritionTargetsStore,
    totalName: String,
    totalG: Double,
    parts: List<TypePart>,
    otherLabel: String,
    otherColor: Color
) {
    val anyKnown = parts.any { it.grams != null }
    val knownSum = parts.sumOf { it.grams ?: 0.0 }
    val other = (totalG - knownSum).coerceAtLeast(0.0)
    val segments = parts.mapNotNull { p -> p.grams?.let { Triple(p.label, it, p.color) } } + Triple(otherLabel, other, otherColor)
    val segSum = segments.sumOf { it.second }
    val top = segments.maxByOrNull { it.second }?.takeIf { it.second > 0.0 }
    val summary = when {
        totalG <= 0.0 && !anyKnown -> "Nothing logged"
        !anyKnown -> "Only total $totalName logged"
        else -> "${n(totalG)} g" + (top?.let { " · ${it.first} ${pctText(it.second, segSum)}" } ?: "")
    }
    LogSection(key = key, title = title, summary = summary, targets = targets, defaultExpanded = false) {
        when {
            totalG <= 0.0 && !anyKnown -> Note("Nothing logged yet.")
            !anyKnown -> Note("Only total $totalName logged")
            else -> {
                SplitBar(segments.map { it.second to it.third }, modifier = Modifier.padding(top = Space.sm))
                parts.forEach { p ->
                    val g = p.grams
                    BarRow(
                        p.label,
                        if (g == null) "—" else "${formatAmount(g)} g",
                        if (g == null) "" else pctText(g, segSum),
                        if (g == null) 0f else share(g, segSum),
                        p.color,
                        valueColor = if (g == null) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
                    )
                }
                BarRow(otherLabel, "${formatAmount(other)} g", pctText(other, segSum), share(other, segSum), otherColor)
            }
        }
    }
}

/** "Fat types" (Macros view): saturated / mono / poly / trans and the rest of the total fat. */
@Composable
internal fun FatTypesSection(totals: MacroTotals, today: Map<String, DayAmount>, targets: NutritionTargetsStore) {
    val fat = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    TypesSection(
        key = LogSectionKeys.MACRO_FAT_TYPES,
        title = "Fat types",
        targets = targets,
        totalName = "fat",
        totalG = totals.fatG,
        parts = listOf(
            TypePart("Saturated", known(today, "sat_fat"), fat),
            TypePart("Monounsaturated", known(today, "mono_fat"), fat.copy(alpha = 0.7f)),
            TypePart("Polyunsaturated", known(today, "poly_fat"), fat.copy(alpha = 0.45f)),
            TypePart("Trans", known(today, "trans_fat"), fat.copy(alpha = 0.25f))
        ),
        otherLabel = "Other fat",
        otherColor = muted
    )
}

/** "Carb types" (Macros view): fiber / sugar (without the added part) / added sugar and the rest of the total carbs. */
@Composable
internal fun CarbTypesSection(totals: MacroTotals, today: Map<String, DayAmount>, targets: NutritionTargetsStore) {
    val carbs = MaterialTheme.colorScheme.tertiary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val sugar = known(today, "sugar")
    val added = known(today, "sugar_added")
    // Total sugar includes the added part; without a total sugar figure the plain part is unknown.
    val sugarPlain = when {
        sugar == null -> null
        added == null -> sugar
        else -> (sugar - added).coerceAtLeast(0.0)
    }
    TypesSection(
        key = LogSectionKeys.MACRO_CARB_TYPES,
        title = "Carb types",
        targets = targets,
        totalName = "carbs",
        totalG = totals.carbsG,
        parts = listOf(
            TypePart("Fiber", known(today, "fiber"), carbs),
            TypePart("Sugar (not added)", sugarPlain, carbs.copy(alpha = 0.7f)),
            TypePart("Added sugar", added, carbs.copy(alpha = 0.45f))
        ),
        otherLabel = "Other carbs",
        otherColor = muted
    )
}

/** "Protein spread" (Macros view): protein per meal in time order, and g per kg of bodyweight when it is known. */
@Composable
internal fun ProteinSpreadSection(
    meals: List<FoodEntry>,
    bodyweightKg: Double?,
    targets: NutritionTargetsStore,
    onOpen: (FoodEntry) -> Unit
) {
    val withProtein = meals.filter { it.proteinG > 0.0 }.sortedBy { it.eatenAt }
    val total = withProtein.sumOf { it.proteinG }
    val biggest = withProtein.maxOfOrNull { it.proteinG } ?: 0.0
    val perKg = if (bodyweightKg != null && bodyweightKg > 0.0 && total > 0.0) total / bodyweightKg else null
    val count = plural(withProtein.size, "meal", "meals")
    LogSection(
        key = LogSectionKeys.MACRO_PROTEIN_SPREAD,
        title = "Protein spread",
        summary = when {
            withProtein.isEmpty() -> "Nothing logged"
            perKg != null -> "${oneDecimal(perKg)} g/kg · $count"
            else -> "${n(total)} g · $count"
        },
        targets = targets,
        defaultExpanded = false
    ) {
        if (withProtein.isEmpty()) Note("No entry has protein yet.")
        if (perKg != null) BreakdownRow("Per kg bodyweight", "${oneDecimal(perKg)} g/kg")
        else if (withProtein.isNotEmpty()) Note("Log a bodyweight to see grams per kg.")
        val protein = MaterialTheme.colorScheme.primary
        withProtein.forEach { e ->
            BarRow(timed(e), "${n(e.proteinG)} g", null, share(e.proteinG, biggest), protein, onClick = { onOpen(e) })
        }
    }
}

/** One macro of the ratio section: dot, name, "today% . goal%" and the difference in points. */
@Composable
private fun RatioRow(label: String, color: Color, today: Int?, goal: Int?) {
    val cs = MaterialTheme.colorScheme
    val value = listOfNotNull(today?.let { "$it%" }, goal?.let { "goal $it%" }).joinToString(" · ").ifEmpty { "—" }
    val diff = if (today != null && goal != null) today - goal else null
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.labelLarge.tabular(), maxLines = 1, textAlign = TextAlign.End)
        Text(
            if (diff == null) "" else (if (diff > 0) "+" else if (diff < 0) "−" else "") + "${abs(diff)} pts",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = cs.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(56.dp)
        )
    }
}

/** "Macro ratio" (Macros view): the share of today's calories from carbs / protein / fat against the goal's ratio. */
@Composable
internal fun MacroRatioSection(totals: MacroTotals, goals: MacroGoals, targets: NutritionTargetsStore) {
    val cs = MaterialTheme.colorScheme
    val carbs = cs.tertiary
    val protein = cs.primary
    val fat = cs.secondary
    val kC = totals.carbsG * 4.0
    val kP = totals.proteinG * 4.0
    val kF = totals.fatG * 9.0
    val sum = kC + kP + kF
    val gC = goals.carbsG * 4.0
    val gP = goals.proteinG * 4.0
    val gF = goals.fatG * 9.0
    val gSum = gC + gP + gF
    fun pct(v: Double, total: Double): Int? = if (total > 0.0) (v / total * 100).roundToInt() else null
    LogSection(
        key = LogSectionKeys.MACRO_RATIO,
        title = "Macro ratio",
        summary = if (sum > 0.0) "C ${pct(kC, sum)} · P ${pct(kP, sum)} · F ${pct(kF, sum)}" else "Nothing logged",
        targets = targets,
        defaultExpanded = true
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            listOf("Today" to listOf(kC to carbs, kP to protein, kF to fat), "Goal" to listOf(gC to carbs, gP to protein, gF to fat)).forEach { (name, parts) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(name, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(44.dp))
                    SplitBar(parts, modifier = Modifier.weight(1f), thickness = 8.dp)
                }
            }
            Legend(listOf("Carbs" to carbs, "Protein" to protein, "Fat" to fat))
        }
        RatioRow("Carbs", carbs, pct(kC, sum), pct(gC, gSum))
        RatioRow("Protein", protein, pct(kP, sum), pct(gP, gSum))
        RatioRow("Fat", fat, pct(kF, sum), pct(gF, gSum))
        if (gSum <= 0.0) Note("Set a calorie goal under Edit to see the goal's ratio.")
    }
}

// ---- Micros ----

/**
 * "Top sources" (Micros view): each food's score is, over the vitamins and minerals that have a target, the sum of
 * min(amount / target, 1); foods are listed by it, each with the three nutrients it helped most. Header = top food.
 */
@Composable
internal fun MicroSourcesSection(
    meals: List<FoodEntry>,
    amounts: Map<Long, Map<String, Double>>,
    targets: NutritionTargetsStore,
    onOpen: (FoodEntry) -> Unit
) {
    val tracked = (NutrientCatalog.group(NutrientGroup.VITAMIN) + NutrientCatalog.group(NutrientGroup.MINERAL)).mapNotNull { nut ->
        val t = targets.effectiveTarget(nut.id)
        if (nut.kind == TargetKind.STAY_UNDER || t == null || t <= 0.0) null else nut to t
    }
    val scored = meals.mapNotNull { e ->
        val own = amounts[e.id] ?: return@mapNotNull null
        val parts = tracked.mapNotNull { (nut, t) ->
            val v = own[nut.id] ?: return@mapNotNull null
            val c = minOf(v / t, 1.0)
            if (c > 0.0) nut.shortName to c else null
        }
        if (parts.isEmpty()) null
        else Triple(e, parts.sumOf { it.second }, parts.sortedByDescending { it.second }.take(3).joinToString(", ") { it.first })
    }.sortedByDescending { it.second }
    val best = scored.firstOrNull()?.second ?: 0.0
    LogSection(
        key = LogSectionKeys.MICRO_SOURCES,
        title = "Top sources",
        summary = scored.firstOrNull()?.first?.name ?: "Nothing logged",
        targets = targets,
        defaultExpanded = true
    ) {
        if (scored.isEmpty()) Note("No entry has vitamin or mineral amounts yet.")
        else Note("Each nutrient counts up to its daily target; the score adds them up.")
        val primary = MaterialTheme.colorScheme.primary
        scored.forEach { (e, score, names) ->
            BarRow(e.name, oneDecimal(score), null, share(score, best), primary, caption = names, onClick = { onOpen(e) })
        }
    }
}

// ---- Other ----

private const val TIMELINE_START = 5 * 60
private const val TIMELINE_END = 24 * 60

/** A thin 05:00 to 24:00 line with a dot at each of [minutes] (minutes since midnight). */
@Composable
private fun DayTimeline(minutes: List<Int>) {
    val cs = MaterialTheme.colorScheme
    val dot = 10.dp
    Column(Modifier.fillMaxWidth().padding(vertical = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
            Box(
                Modifier.align(Alignment.Center).fillMaxWidth().height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(cs.onSurface.copy(alpha = 0.08f))
            )
            minutes.forEach { m ->
                val f = ((m - TIMELINE_START) / (TIMELINE_END - TIMELINE_START).toFloat()).coerceIn(0f, 1f)
                Box(
                    Modifier.align(Alignment.CenterStart).offset(x = (maxWidth - dot) * f).size(dot)
                        .clip(CircleShape).background(cs.primary.copy(alpha = 0.85f))
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("05:00", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text("12:00", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text("24:00", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

/** The day's entries that have [nutrientId] > 0, in time order, with the amount. */
private fun entriesWith(meals: List<FoodEntry>, amounts: Map<Long, Map<String, Double>>, nutrientId: String): List<Pair<FoodEntry, Double>> =
    meals.mapNotNull { e -> amounts[e.id]?.get(nutrientId)?.takeIf { it > 0.0 }?.let { e to it } }.sortedBy { it.first.eatenAt }

/** "Water through the day" (Other view): a timeline of the drinks, the running total against the target and a row per drink. */
@Composable
internal fun WaterTimelineSection(meals: List<FoodEntry>, amounts: Map<Long, Map<String, Double>>, targets: NutritionTargetsStore, onOpen: (FoodEntry) -> Unit) {
    val drinks = entriesWith(meals, amounts, "water")
    val total = drinks.sumOf { it.second }
    val target = targets.effectiveTarget("water")?.takeIf { it > 0.0 }
    LogSection(
        key = LogSectionKeys.OTHER_WATER,
        title = "Water through the day",
        summary = when {
            drinks.isEmpty() -> "Nothing logged"
            target != null -> "${n(total)} / ${n(target)} ml"
            else -> "${n(total)} ml"
        },
        targets = targets,
        defaultExpanded = true
    ) {
        if (drinks.isEmpty()) {
            Note("No water logged yet.")
        } else {
            if (target != null) {
                BarRow("Total", "${n(total)} / ${n(target)} ml", pctText(total, target), share(total, target), MaterialTheme.colorScheme.primary)
            } else {
                BreakdownRow("Total", "${n(total)} ml")
            }
            DayTimeline(drinks.map { minuteOfDay(it.first.eatenAt) })
            drinks.forEach { (e, ml) ->
                BreakdownRow(timed(e), "${n(ml)} ml", onClick = { onOpen(e) })
            }
        }
    }
}

/** "Caffeine timing" (Other view): each entry with caffeine, and when the last one was. Header = the day's total. */
@Composable
internal fun CaffeineTimingSection(meals: List<FoodEntry>, amounts: Map<Long, Map<String, Double>>, targets: NutritionTargetsStore, onOpen: (FoodEntry) -> Unit) {
    val list = entriesWith(meals, amounts, "caffeine")
    val total = list.sumOf { it.second }
    LogSection(
        key = LogSectionKeys.OTHER_CAFFEINE,
        title = "Caffeine timing",
        summary = if (list.isEmpty()) "None" else "${n(total)} mg",
        targets = targets,
        defaultExpanded = false
    ) {
        if (list.isEmpty()) {
            Note("No caffeine logged.")
        } else {
            list.lastOrNull()?.let { (e, _) ->
                Text(
                    "Last caffeine at ${timeLabel(e.eatenAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Space.xs)
                )
            }
            list.forEach { (e, mg) ->
                BreakdownRow(timed(e), "${n(mg)} mg", onClick = { onOpen(e) })
            }
        }
    }
}

/** "Added sugar sources" (Other view): entries by added sugar, biggest first, with their share. Header = top source. */
@Composable
internal fun AddedSugarSourcesSection(meals: List<FoodEntry>, amounts: Map<Long, Map<String, Double>>, targets: NutritionTargetsStore, onOpen: (FoodEntry) -> Unit) {
    val ranked = entriesWith(meals, amounts, "sugar_added").sortedByDescending { it.second }
    val total = ranked.sumOf { it.second }
    LogSection(
        key = LogSectionKeys.OTHER_ADDED_SUGAR,
        title = "Added sugar sources",
        summary = ranked.firstOrNull()?.first?.name ?: "Nothing logged",
        targets = targets,
        defaultExpanded = false
    ) {
        if (ranked.isEmpty()) Note("No entry has added sugar yet.")
        val primary = MaterialTheme.colorScheme.primary
        ranked.forEach { (e, g) ->
            BarRow(e.name, "${formatAmount(g)} g", pctText(g, total), share(g, total), primary, caption = timeLabel(e.eatenAt), onClick = { onOpen(e) })
        }
    }
}
