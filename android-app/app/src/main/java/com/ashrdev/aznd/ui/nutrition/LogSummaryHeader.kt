package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientTotals
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt

/** Width of the Calories gauge on the Log page. */
private val HeaderGaugeWidth = 150.dp

/** Most pinned nutrients shown as tiles (2 rows of 4). */
private const val MAX_TILES = 8
private const val TILES_PER_ROW = 4

/**
 * The fixed summary at the top of the Log page: the Calories / Macros / Micros switch and the
 * view's visual. It is never collapsible. Calories = a compact gauge with Eaten / Burned / Remaining;
 * Macros = three goal bars and a thin kcal-split bar; Micros = tiles for up to 8 pinned nutrients.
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
    targets: NutritionTargetsStore,
    onOpenNutrient: (String) -> Unit,
    onEditPins: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            NutritionViewSwitch(view, onViewChange)
            when (view) {
                NutritionView.CALORIES -> CaloriesVisual(totals, burntKcal, targetKcal)
                NutritionView.MACROS -> MacrosVisual(totals, goals)
                NutritionView.MICROS -> MicrosVisual(nutrientsToday, targets, onOpenNutrient, onEditPins)
            }
        }
    }
}

/** Gauge on the left (eaten, with the allowance as its caption); Eaten / Burned / Remaining on the right. */
@Composable
private fun CaloriesVisual(totals: MacroTotals, burntKcal: Double, targetKcal: Double?) {
    val allowance = (targetKcal ?: 0.0) + burntKcal
    val eaten = totals.calories
    val left = allowance - eaten
    val over = targetKcal != null && allowance > 0.0 && eaten > allowance
    val cs = MaterialTheme.colorScheme
    val ring = if (over) cs.error else cs.primary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        GaugeArc(
            segments = listOf(GaugeSegment(1f, if (allowance > 0.0) (eaten / allowance).toFloat() else 0f, ring)),
            modifier = Modifier.width(HeaderGaugeWidth)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(n(eaten), style = MaterialTheme.typography.titleLarge.tabular())
                Text(
                    if (targetKcal != null) "of ${n(allowance.roundToInt().toDouble())} kcal" else "kcal eaten",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FigureRow("Eaten", "${n(eaten)} kcal")
            FigureRow("Burned", "${n(burntKcal)} kcal")
            FigureRow(
                if (left >= 0) "Remaining" else "Over",
                if (targetKcal != null) "${n(abs(left).roundToInt().toDouble())} kcal" else "—",
                if (over) cs.error else Color.Unspecified
            )
        }
    }
}

@Composable
private fun FigureRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall.tabular(), color = valueColor, maxLines = 1)
    }
}

/** Protein / carbs / fat bars against their goals, and under them a thin bar of where the calories came from. */
@Composable
private fun MacrosVisual(totals: MacroTotals, goals: MacroGoals) {
    val cs = MaterialTheme.colorScheme
    val protein = cs.primary
    val carbs = cs.tertiary
    val fat = cs.secondary
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        MacroBarRow("Protein", totals.proteinG, goals.proteinG, protein)
        MacroBarRow("Carbs", totals.carbsG, goals.carbsG, carbs)
        MacroBarRow("Fat", totals.fatG, goals.fatG, fat)
        val kP = totals.proteinG * 4.0
        val kC = totals.carbsG * 4.0
        val kF = totals.fatG * 9.0
        val sum = kP + kC + kF
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(cs.onSurface.copy(alpha = 0.08f))) {
                if (sum > 0.0) {
                    Box(Modifier.weight(kC.toFloat().coerceAtLeast(0.0001f)).height(6.dp).background(carbs))
                    Box(Modifier.weight(kP.toFloat().coerceAtLeast(0.0001f)).height(6.dp).background(protein))
                    Box(Modifier.weight(kF.toFloat().coerceAtLeast(0.0001f)).height(6.dp).background(fat))
                }
            }
            Text(
                if (sum > 0.0) {
                    "Calories from  carbs ${(kC / sum * 100).roundToInt()}%  ·  protein ${(kP / sum * 100).roundToInt()}%  ·  fat ${(kF / sum * 100).roundToInt()}%"
                } else {
                    "Calories from carbs, protein and fat show here once you log food"
                },
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (goals.proteinG <= 0 && goals.carbsG <= 0 && goals.fatG <= 0) {
            Text(
                "Set a calorie goal under Edit to see your targets.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

/** One line: coloured dot and name, the bar, "eaten / goal g", and the percent of the goal. */
@Composable
private fun MacroBarRow(label: String, eaten: Double, goal: Int, color: Color) {
    val fill = if (goal > 0) (eaten / goal).toFloat() else 0f
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(48.dp), maxLines = 1)
        ProgressBar(fill, color, modifier = Modifier.weight(1f))
        Text(
            amountWithUnit(if (goal > 0) "${n(eaten)} / $goal" else n(eaten), "g", MaterialTheme.colorScheme.onSurface),
            style = MaterialTheme.typography.labelMedium.tabular(),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(84.dp)
        )
        Text(
            if (goal > 0) "${(fill * 100).roundToInt()}%" else "",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(36.dp)
        )
    }
}

/** Up to 8 pinned nutrients as ring tiles, 4 to a row. */
@Composable
private fun MicrosVisual(
    today: Map<String, DayAmount>,
    targets: NutritionTargetsStore,
    onOpen: (String) -> Unit,
    onEditPins: () -> Unit
) {
    val pinned = targets.pinnedNutrientIds.mapNotNull { NutrientCatalog.byId(it) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (pinned.size > MAX_TILES) "Pinned · first $MAX_TILES of ${pinned.size}" else "Pinned nutrients",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Edit pins",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onEditPins).padding(horizontal = Space.sm, vertical = Space.xs)
            )
        }
        if (pinned.isEmpty()) {
            Text(
                "Nothing pinned. Pin nutrients to keep them here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            pinned.take(MAX_TILES).chunked(TILES_PER_ROW).forEach { rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    rowItems.forEach { nut -> NutrientTile(nut, today[nut.id], targets, Modifier.weight(1f)) { onOpen(nut.id) } }
                    repeat(TILES_PER_ROW - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Ring = share of the target (error colour when over a limit), short name and amount underneath. */
@Composable
private fun NutrientTile(nutrient: Nutrient, amount: DayAmount?, targets: NutritionTargetsStore, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val known = amount != null && !amount.isUnknown
    val total = if (known) amount?.total ?: 0.0 else 0.0
    val target = targets.effectiveTarget(nutrient.id)?.takeIf { it > 0.0 }
    val ul = targets.effectiveUpperLimit(nutrient.id)
    val overUl = amount != null && ul != null && NutrientTotals.amountForUl(nutrient, amount) > ul
    val over = overUl || (nutrient.kind == TargetKind.STAY_UNDER && target != null && total > target)
    val fraction = if (target != null && known) (total / target).toFloat() else 0f
    Column(
        modifier = modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RingGauge(fill = fraction, color = if (over) cs.error else cs.primary, modifier = Modifier.size(40.dp)) {
            if (target != null && known) {
                Text(
                    "${(fraction * 100).roundToInt().coerceAtMost(999)}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = if (over) cs.error else cs.onSurface,
                    maxLines = 1
                )
            }
        }
        Text(nutrient.shortName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (known) "${formatAmount(total)} ${nutrient.unit}" else "—",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = if (over) cs.error else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
