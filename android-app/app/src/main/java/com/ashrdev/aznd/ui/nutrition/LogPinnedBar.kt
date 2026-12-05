package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt

/** One pinned item's progress, for the Micros / Other summary: [fraction] of its target, 0 = nothing known. */
internal data class PinnedProgress(val name: String, val fraction: Float, val over: Boolean, val reached: Boolean)

/**
 * Progress of the items the Micros (pinned vitamins and minerals) or Other (Other nutrients and supplements)
 * view shows, for those that have a target. A "stay under" nutrient is on target while at or under it.
 */
internal fun pinnedProgress(
    view: NutritionView,
    today: Map<String, DayAmount>,
    supplements: List<Supplement>,
    targets: NutritionTargetsStore
): List<PinnedProgress> {
    val nutrients = if (view == NutritionView.OTHER) {
        otherEntries(supplements).mapNotNull { it.nutrient }
    } else {
        targets.pinnedNutrientIds.mapNotNull { NutrientCatalog.byId(it) }.filter { it.group != NutrientGroup.OTHER }
    }
    val fromNutrients = nutrients.mapNotNull { nut ->
        val target = targets.effectiveTarget(nut.id)?.takeIf { it > 0.0 } ?: return@mapNotNull null
        val amount = today[nut.id]
        val known = amount != null && !amount.isUnknown
        val total = if (known) amount?.total ?: 0.0 else 0.0
        val stayUnder = nut.kind == TargetKind.STAY_UNDER
        PinnedProgress(
            name = nut.shortName,
            fraction = (total / target).toFloat(),
            over = stayUnder && known && total > target,
            reached = if (stayUnder) known && total <= target else total >= target
        )
    }
    val fromSupplements = if (view != NutritionView.OTHER) emptyList() else {
        supplements.mapNotNull { s ->
            val target = s.targetPerDay?.takeIf { it > 0.0 } ?: return@mapNotNull null
            // No dose logged = nothing taken (0), not unknown.
            val total = today[SupplementIds.nutrientId(s.id)]?.total ?: 0.0
            PinnedProgress(s.name, (total / target).toFloat(), false, total >= target)
        }
    }
    return fromNutrients + fromSupplements
}

/**
 * The compact summary that slides in at the top of the Log page once the hero card has scrolled off, like
 * a scrolled top app bar (tonal surface, 3 dp elevation). Calories: "1,240 / 2,300 kcal · 1,060 left" and a thin
 * bar. Macros: three mini P / C / F bars with numbers. Micros / Other: "x of y on target" and the four
 * items furthest from theirs as tiny chips. Tapping it runs [onClick] (the page scrolls back to the top).
 */
@Composable
internal fun LogPinnedBar(
    view: NutritionView,
    totals: MacroTotals,
    burntKcal: Double,
    targetKcal: Double?,
    goals: MacroGoals,
    nutrientsToday: Map<String, DayAmount>,
    supplements: List<Supplement>,
    targets: NutritionTargetsStore,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = cs.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = Space.lg, vertical = Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            when (view) {
                NutritionView.CALORIES -> {
                    val allowance = (targetKcal ?: 0.0) + burntKcal
                    val eaten = totals.calories
                    val left = allowance - eaten
                    val over = targetKcal != null && allowance > 0.0 && eaten > allowance
                    val text = if (targetKcal == null) {
                        "${n(eaten)} kcal eaten"
                    } else {
                        "${n(eaten)} / ${n(allowance.roundToInt().toDouble())} kcal  ·  ${n(abs(left).roundToInt().toDouble())} ${if (over) "over" else "left"}"
                    }
                    Text(
                        text,
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = if (over) cs.error else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ProgressBar(
                        if (allowance > 0.0) (eaten / allowance).toFloat() else 0f,
                        if (over) cs.error else cs.primary,
                        thickness = 4.dp
                    )
                }
                NutritionView.MACROS -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    MiniMacro("P", totals.proteinG, goals.proteinG, cs.primary, Modifier.weight(1f))
                    MiniMacro("C", totals.carbsG, goals.carbsG, cs.tertiary, Modifier.weight(1f))
                    MiniMacro("F", totals.fatG, goals.fatG, cs.secondary, Modifier.weight(1f))
                }
                NutritionView.MICROS, NutritionView.OTHER -> {
                    val items = pinnedProgress(view, nutrientsToday, supplements, targets)
                    Text(
                        if (items.isEmpty()) "No targets to track" else "${items.count { it.reached }} of ${items.size} on target",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        maxLines = 1
                    )
                    val lowest = items.sortedBy { it.fraction }.take(4)
                    if (lowest.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            lowest.forEach { item ->
                                Text(
                                    "${item.name} ${(item.fraction * 100).roundToInt().coerceAtMost(999)}%",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = if (item.over) cs.onErrorContainer else cs.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(CircleShape)
                                        .background(if (item.over) cs.errorContainer else cs.secondaryContainer)
                                        .padding(horizontal = Space.sm, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "P 120 / 160 g" over a thin bar in the macro's colour. */
@Composable
private fun MiniMacro(letter: String, eaten: Double, goal: Int, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(
            if (goal > 0) "$letter ${n(eaten)} / $goal g" else "$letter ${n(eaten)} g",
            style = MaterialTheme.typography.labelMedium.tabular(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ProgressBar(if (goal > 0) (eaten / goal).toFloat() else 0f, color, thickness = 4.dp)
    }
}
