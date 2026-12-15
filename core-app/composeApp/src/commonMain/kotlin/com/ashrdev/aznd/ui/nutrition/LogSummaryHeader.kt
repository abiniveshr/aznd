package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt

/** Diameter and stroke of the Calories ring. */
private val HeroRingSize = 184.dp
private val HeroRingStroke = 14.dp

/**
 * The progress hero card at the top of the Log page (one card, it scrolls with the page): the
 * Calories / Macros / Micros / Other switch and the view's visual.
 *  - Calories: one big number ("1,060 kcal remaining", or "kcal over" in the error colour) inside a ring, and
 *    Eaten / Burned / Target as three small figures beneath.
 *  - Macros: three goal bars (label, eaten / goal g, percent) and the kcal-split bar.
 *  - Micros / Other: ring tiles, two rows of four; "Show all (N)" opens the rest inline.
 * The page shows a compact copy of this card ([LogPinnedBar]) once it has scrolled off.
 */
@Composable
internal fun LogSummaryHeader(
    view: NutritionView,
    onViewChange: (NutritionView) -> Unit,
    totals: MacroTotals,
    burntKcal: Double,
    targetKcal: Double?,
    goals: MacroGoals,
    nutrientsToday: Map<String, DayAmount>,
    supplements: List<Supplement>,
    targets: NutritionTargetsStore,
    onOpenNutrient: (String) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            NutritionViewSwitch(view, onViewChange)
            when (view) {
                NutritionView.CALORIES -> CaloriesVisual(totals, burntKcal, targetKcal)
                NutritionView.MACROS -> MacrosVisual(totals, goals)
                NutritionView.MICROS -> MicrosVisual(nutrientsToday, targets, onOpenNutrient)
                NutritionView.OTHER -> OtherVisual(nutrientsToday, supplements, targets, onOpenNutrient)
            }
        }
    }
}

/** The ring with the one hero number inside, and Eaten / Burned / Target in a row under it. */
@Composable
private fun CaloriesVisual(totals: MacroTotals, burntKcal: Double, targetKcal: Double?) {
    val allowance = (targetKcal ?: 0.0) + burntKcal
    val eaten = totals.calories
    val left = allowance - eaten
    val hasTarget = targetKcal != null
    val over = hasTarget && allowance > 0.0 && eaten > allowance
    val cs = MaterialTheme.colorScheme
    val accent = if (over) cs.error else cs.primary
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        RingGauge(
            fill = if (allowance > 0.0) (eaten / allowance).toFloat() else 0f,
            color = accent,
            modifier = Modifier.size(HeroRingSize),
            strokeWidth = HeroRingStroke
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (hasTarget) n(abs(left).roundToInt().toDouble()) else n(eaten),
                    style = MaterialTheme.typography.displaySmall.tabular(),
                    color = if (over) cs.error else cs.onSurface,
                    maxLines = 1
                )
                Text(
                    if (!hasTarget) "kcal eaten" else if (over) "kcal over" else "kcal remaining",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (over) cs.error else cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Figure("Eaten", "${n(eaten)} kcal", Modifier.weight(1f))
            Figure("Burned", "${n(burntKcal)} kcal", Modifier.weight(1f))
            Figure("Target", if (hasTarget) "${n((targetKcal ?: 0.0).roundToInt().toDouble())} kcal" else "—", Modifier.weight(1f))
        }
    }
}

/** A small labelled figure: the value over its label, centred. */
@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Protein / carbs / fat bars against their goals, and under them a bar of where the calories came from. */
@Composable
private fun MacrosVisual(totals: MacroTotals, goals: MacroGoals) {
    val cs = MaterialTheme.colorScheme
    val protein = cs.primary
    val carbs = cs.tertiary
    val fat = cs.secondary
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        MacroBarRow("Protein", totals.proteinG, goals.proteinG, protein)
        MacroBarRow("Carbs", totals.carbsG, goals.carbsG, carbs)
        MacroBarRow("Fat", totals.fatG, goals.fatG, fat)
        val kP = totals.proteinG * 4.0
        val kC = totals.carbsG * 4.0
        val kF = totals.fatG * 9.0
        val sum = kP + kC + kF
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text("Calories from", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(cs.onSurface.copy(alpha = 0.08f))) {
                if (sum > 0.0) {
                    Box(Modifier.weight(kC.toFloat().coerceAtLeast(0.0001f)).height(12.dp).background(carbs))
                    Box(Modifier.weight(kP.toFloat().coerceAtLeast(0.0001f)).height(12.dp).background(protein))
                    Box(Modifier.weight(kF.toFloat().coerceAtLeast(0.0001f)).height(12.dp).background(fat))
                }
            }
            Text(
                if (sum > 0.0) {
                    "carbs ${(kC / sum * 100).roundToInt()}%  ·  protein ${(kP / sum * 100).roundToInt()}%  ·  fat ${(kF / sum * 100).roundToInt()}%"
                } else {
                    "Shows here once you log food"
                },
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (goals.proteinG <= 0 && goals.carbsG <= 0 && goals.fatG <= 0) {
            Text(
                "Set a calorie goal under Edit to see your targets.",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )
        }
    }
}

/** Two lines: dot and name, "eaten / goal g" and the percent of the goal; then a thick rounded bar. */
@Composable
private fun MacroBarRow(label: String, eaten: Double, goal: Int, color: Color) {
    val fill = if (goal > 0) (eaten / goal).toFloat() else 0f
    val large = com.ashrdev.aznd.ui.common.isLargeText()
    val amountText: @Composable (Modifier) -> Unit = { m ->
        Text(
            amountWithUnit(if (goal > 0) "${n(eaten)} / $goal" else n(eaten), "g", MaterialTheme.colorScheme.onSurface),
            style = MaterialTheme.typography.titleMedium.tabular(),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = m
        )
    }
    val percentText: @Composable () -> Unit = {
        Text(
            if (goal > 0) "${(fill * 100).roundToInt()}%" else "",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 40.dp)
        )
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            // The name yields: the numbers keep their width, and at large text the amount drops to its own line.
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!large) amountText(Modifier)
            percentText()
        }
        if (large) amountText(Modifier.fillMaxWidth())
        ProgressBar(fill, color, thickness = 12.dp)
    }
}
