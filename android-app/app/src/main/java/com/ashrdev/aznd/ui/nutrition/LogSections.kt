package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/** Keys under which each collapsible section's open / closed state is saved. */
internal object LogSectionKeys {
    const val ENERGY = "cal_energy"
    const val CAL_TIME = "cal_time_of_day"
    const val CAL_TOP = "cal_top_foods"
    const val CAL_BURNED = "cal_burned"
    const val MACRO_RATIO = "macro_ratio"
    const val MACRO_PROTEIN_SPREAD = "macro_protein_spread"
    const val MACRO_FAT_TYPES = "macro_fat_types"
    const val MACRO_CARB_TYPES = "macro_carb_types"
    const val MICRO_SOURCES = "micro_top_sources"
    const val OTHER_WATER = "other_water_day"
    const val OTHER_CAFFEINE = "other_caffeine_timing"
    const val OTHER_ADDED_SUGAR = "other_added_sugar_sources"
    const val SRC_PROTEIN = "macro_src_protein"
    const val SRC_CARBS = "macro_src_carbs"
    const val SRC_FAT = "macro_src_fat"
    const val VITAMINS = "micro_vitamin"
    const val MINERALS = "micro_mineral"
    // The Other view's sections (the first three keep the keys their nutrients had under Macros).
    const val CARB_DETAILS = "macro_carbs"
    const val FAT_DETAILS = "macro_fats"
    const val DRINKS = "macro_other"
    const val SUPPLEMENTS = "micro_supps"
}

/** The nutrients of the Other view's three nutrient sections, in order. */
internal val CarbIds = listOf("fiber", "sugar", "sugar_added")
internal val FatIds = listOf("sat_fat", "mono_fat", "poly_fat", "trans_fat", "cholesterol", "omega3")
internal val DrinkIds = listOf("water", "caffeine", "alcohol")

/** "Energy breakdown" (Calories view): the allowance and where the eaten calories came from. */
@Composable
internal fun EnergyBreakdownSection(
    totals: MacroTotals,
    burntKcal: Double,
    targetKcal: Double?,
    alcoholG: Double,
    targets: NutritionTargetsStore
) {
    val key = LogSectionKeys.ENERGY
    val allowance = (targetKcal ?: 0.0) + burntKcal
    val kC = totals.carbsG * 4.0
    val kP = totals.proteinG * 4.0
    val kF = totals.fatG * 9.0
    // Alcohol is 7 kcal per gram (from the alcohol nutrient's total); it is its own line, not part of Other.
    val kAlcohol = alcoholG * 7.0
    // Logged calories neither the macros nor the alcohol explain (never negative).
    val kOther = (totals.calories - kC - kP - kF - kAlcohol).coerceAtLeast(0.0)
    val eaten = totals.calories
    fun pct(k: Double) = if (eaten > 0.0) "${(k / eaten * 100).roundToInt()}%" else ""
    CollapsibleSection(
        title = "Energy breakdown",
        summary = if (targetKcal != null) "Allowance ${n(allowance.roundToInt().toDouble())} kcal" else "No calorie target",
        expanded = targets.isSectionExpanded(key, true),
        onToggle = { targets.setSectionExpanded(key, !targets.isSectionExpanded(key, true)) }
    ) {
        BreakdownRow("Target", if (targetKcal != null) "${n(targetKcal.roundToInt().toDouble())} kcal" else "—")
        BreakdownRow("Burned in workouts", "${n(burntKcal)} kcal")
        BreakdownRow("Total allowance", if (targetKcal != null) "${n(allowance.roundToInt().toDouble())} kcal" else "—")
        BreakdownRow("From carbs", "${n(kC)} kcal", pct(kC), MaterialTheme.colorScheme.tertiary)
        BreakdownRow("From protein", "${n(kP)} kcal", pct(kP), MaterialTheme.colorScheme.primary)
        BreakdownRow("From fat", "${n(kF)} kcal", pct(kF), MaterialTheme.colorScheme.secondary)
        BreakdownRow("From alcohol", "${n(kAlcohol)} kcal", pct(kAlcohol))
        BreakdownRow("Other", "${n(kOther)} kcal", pct(kOther))
    }
}

/** A key / value row (48 dp; 56 dp and tappable when [onClick] is given). */
@Composable
internal fun BreakdownRow(
    label: String,
    value: String,
    percent: String = "",
    labelColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = if (onClick != null) 56.dp else 48.dp)
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (labelColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else labelColor,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.labelLarge.tabular(), textAlign = TextAlign.End)
        Text(
            percent,
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp)
        )
    }
}

/**
 * "Top sources" (Macros view), one per macro: the day's entries that have [gramsOf] > 0, biggest first, with
 * each one's share of the day's total for that macro. Entries with none of it (supplement doses...) are left out.
 */
@Composable
internal fun TopSourcesSection(
    sectionKey: String,
    title: String,
    meals: List<FoodEntry>,
    targets: NutritionTargetsStore,
    defaultExpanded: Boolean = false,
    gramsOf: (FoodEntry) -> Double
) {
    val ranked = meals.map { it to gramsOf(it) }.filter { it.second > 0.0 }.sortedByDescending { it.second }
    val total = ranked.sumOf { it.second }
    CollapsibleSection(
        title = title,
        summary = if (ranked.isEmpty()) "Nothing logged" else "${n(total)} g logged",
        expanded = targets.isSectionExpanded(sectionKey, defaultExpanded),
        onToggle = { targets.setSectionExpanded(sectionKey, !targets.isSectionExpanded(sectionKey, defaultExpanded)) }
    ) {
        if (ranked.isEmpty()) {
            Text(
                "No entry has any of this yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = Space.xs)
            )
        }
        ranked.forEach { (entry, grams) ->
            BreakdownRow(entry.name, "${n(grams)} g", "${(grams / total * 100).roundToInt()}%")
        }
    }
}

/**
 * A collapsible list of catalog nutrients for one day. [macroSummary] true = the header shows the
 * logged amounts ("Fiber 22 g  ·  Sugar 40 g"); false = "x of y reached" against the targets.
 * Nutrients in [pinnedIds] come first (in the groups' own order) and carry a small pin marker.
 */
@Composable
internal fun NutrientListSection(
    sectionKey: String,
    title: String,
    nutrients: List<Nutrient>,
    today: Map<String, DayAmount>,
    targets: NutritionTargetsStore,
    defaultExpanded: Boolean,
    macroSummary: Boolean,
    pinnedIds: Set<String> = emptySet(),
    onOpen: (String) -> Unit
) {
    val ordered = if (pinnedIds.isEmpty()) nutrients else nutrients.filter { it.id in pinnedIds } + nutrients.filter { it.id !in pinnedIds }
    CollapsibleSection(
        title = title,
        summary = if (macroSummary) loggedSummary(nutrients, today) else reachedSummary(nutrients, today, targets),
        expanded = targets.isSectionExpanded(sectionKey, defaultExpanded),
        onToggle = { targets.setSectionExpanded(sectionKey, !targets.isSectionExpanded(sectionKey, defaultExpanded)) }
    ) {
        ordered.forEach { nut ->
            NutrientRowFor(nut, today[nut.id], targets, missingText = "—", onClick = { onOpen(nut.id) }, pinned = nut.id in pinnedIds)
        }
    }
}

/** "Supplements" (Other view): today's doses against each product's daily target. */
@Composable
internal fun LogSupplementsSection(
    supplements: List<Supplement>,
    today: Map<String, DayAmount>,
    targets: NutritionTargetsStore,
    onOpen: (String) -> Unit
) {
    val key = LogSectionKeys.SUPPLEMENTS
    // No dose logged = nothing taken (0), not unknown.
    fun taken(s: Supplement) = today[SupplementIds.nutrientId(s.id)]?.total ?: 0.0
    val withTarget = supplements.filter { (it.targetPerDay ?: 0.0) > 0.0 }
    val reached = withTarget.count { taken(it) >= (it.targetPerDay ?: Double.MAX_VALUE) }
    CollapsibleSection(
        title = "Supplements",
        summary = if (withTarget.isEmpty()) "${supplements.size} products" else "$reached of ${withTarget.size} reached",
        expanded = targets.isSectionExpanded(key, false),
        onToggle = { targets.setSectionExpanded(key, !targets.isSectionExpanded(key, false)) }
    ) {
        supplements.forEach { s ->
            NutrientProgressRow(
                name = s.name,
                unit = s.unit,
                total = taken(s),
                target = s.targetPerDay,
                ul = null,
                ulAmount = 0.0,
                stayUnder = false,
                knownMeals = 0,
                totalMeals = 0,
                missingText = "—",
                onClick = { onOpen(SupplementIds.nutrientId(s.id)) }
            )
        }
    }
}

/** "x of y reached" over the nutrients that have something to reach (a REACH kind with a target). */
internal fun reachedSummary(nutrients: List<Nutrient>, today: Map<String, DayAmount>, targets: NutritionTargetsStore): String {
    val tracked = nutrients.filter { it.kind == TargetKind.REACH && (targets.effectiveTarget(it.id) ?: 0.0) > 0.0 }
    if (tracked.isEmpty()) return "${nutrients.size} nutrients"
    val met = tracked.count { nut ->
        val a = today[nut.id]
        a != null && !a.isUnknown && a.total >= (targets.effectiveTarget(nut.id) ?: Double.MAX_VALUE)
    }
    return "$met of ${tracked.size} reached"
}

/** The logged amounts of [nutrients] with a value today, by short name; "Nothing logged" if none. */
private fun loggedSummary(nutrients: List<Nutrient>, today: Map<String, DayAmount>): String {
    val parts = nutrients.mapNotNull { nut ->
        val a = today[nut.id]
        if (a == null || a.isUnknown) null else "${nut.shortName} ${formatAmount(a.total)} ${nut.unit}"
    }
    return if (parts.isEmpty()) "Nothing logged" else parts.joinToString("  ·  ")
}

/** Catalog nutrients for [ids], skipping unknown ids. */
internal fun catalogOf(ids: List<String>): List<Nutrient> = ids.mapNotNull { NutrientCatalog.byId(it) }
