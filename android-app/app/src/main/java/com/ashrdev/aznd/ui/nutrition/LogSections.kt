package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
    const val CARBS = "macro_carbs"
    const val FATS = "macro_fats"
    const val OTHER_MACRO = "macro_other"
    const val PINNED = "micro_pinned"
    const val VITAMINS = "micro_vitamin"
    const val MINERALS = "micro_mineral"
    const val OTHER_MICRO = "micro_other"
    const val SUPPLEMENTS = "micro_supps"
}

/** The nutrients of the three Macros sections, in order. */
internal val CarbIds = listOf("fiber", "sugar", "sugar_added")
internal val FatIds = listOf("sat_fat", "trans_fat", "cholesterol", "omega3")
internal val OtherMacroIds = listOf("water", "caffeine", "alcohol")

/** "Energy breakdown" (Calories view): the allowance and where the eaten calories came from. */
@Composable
internal fun EnergyBreakdownSection(
    totals: MacroTotals,
    burntKcal: Double,
    targetKcal: Double?,
    targets: NutritionTargetsStore
) {
    val key = LogSectionKeys.ENERGY
    val allowance = (targetKcal ?: 0.0) + burntKcal
    val kC = totals.carbsG * 4.0
    val kP = totals.proteinG * 4.0
    val kF = totals.fatG * 9.0
    // Logged calories the macros don't explain (never negative).
    val kOther = (totals.calories - kC - kP - kF).coerceAtLeast(0.0)
    val eaten = totals.calories
    fun pct(k: Double) = if (eaten > 0.0) "${(k / eaten * 100).roundToInt()}%" else ""
    CollapsibleSection(
        title = "Energy breakdown",
        summary = if (targetKcal != null) "Allowance ${n(allowance.roundToInt().toDouble())} kcal" else "No calorie target",
        expanded = targets.isSectionExpanded(key, false),
        onToggle = { targets.setSectionExpanded(key, !targets.isSectionExpanded(key, false)) }
    ) {
        BreakdownRow("Target", if (targetKcal != null) "${n(targetKcal.roundToInt().toDouble())} kcal" else "—")
        BreakdownRow("Burned in workouts", "${n(burntKcal)} kcal")
        BreakdownRow("Total allowance", if (targetKcal != null) "${n(allowance.roundToInt().toDouble())} kcal" else "—")
        BreakdownRow("From carbs", "${n(kC)} kcal", pct(kC), MaterialTheme.colorScheme.tertiary)
        BreakdownRow("From protein", "${n(kP)} kcal", pct(kP), MaterialTheme.colorScheme.primary)
        BreakdownRow("From fat", "${n(kF)} kcal", pct(kF), MaterialTheme.colorScheme.secondary)
        BreakdownRow("Other", "${n(kOther)} kcal", pct(kOther))
    }
}

@Composable
private fun BreakdownRow(label: String, value: String, percent: String = "", labelColor: Color = Color.Unspecified) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.xs),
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
 * A collapsible list of catalog nutrients for one day. [macroSummary] true = the header shows the
 * logged amounts ("Fiber 22 g  ·  Sugar 40 g"); false = "x of y reached" against the targets.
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
    onOpen: (String) -> Unit
) {
    CollapsibleSection(
        title = title,
        summary = if (macroSummary) loggedSummary(nutrients, today) else reachedSummary(nutrients, today, targets),
        expanded = targets.isSectionExpanded(sectionKey, defaultExpanded),
        onToggle = { targets.setSectionExpanded(sectionKey, !targets.isSectionExpanded(sectionKey, defaultExpanded)) }
    ) {
        nutrients.forEach { nut ->
            NutrientRowFor(nut, today[nut.id], targets, missingText = "—", onClick = { onOpen(nut.id) })
        }
    }
}

/** "Supplements" (Micros view): today's doses against each product's daily target. */
@Composable
internal fun LogSupplementsSection(
    supplements: List<Supplement>,
    today: Map<String, DayAmount>,
    targets: NutritionTargetsStore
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
                onClick = null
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
