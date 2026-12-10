package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.NutrientTotals
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/** The Micros and Other grids: this many tiles per row; the first [GRID_ROWS] rows are always shown. */
internal const val GRID_COLUMNS = 4
internal const val GRID_ROWS = 2

private val TileGap = 4.dp
private val TileHeight = 92.dp

/**
 * One row of up to [GRID_COLUMNS] tiles; a short last row is padded with empty space so the tiles keep
 * the same width as the full rows above.
 */
@Composable
private fun <T> TileRow(row: List<T>, tile: @Composable (T, Modifier, Dp) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        for (c in 0 until GRID_COLUMNS) {
            val item = row.getOrNull(c)
            if (item != null) tile(item, Modifier.weight(1f), TileHeight) else Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * The card body shared by the Micros and Other views: a label row ([label], plus [action] such as Edit),
 * then the [items] as a grid of exactly [GRID_ROWS] rows of [GRID_COLUMNS] tiles. With more, a "Show all (N)"
 * button opens the remaining rows inline (and "Show less" folds them again); there is no inner pager or
 * scroll, the page itself scrolls. [stateKey] keeps the open / closed state per view.
 */
@Composable
internal fun <T> TileGridCard(
    label: String,
    items: List<T>,
    emptyText: String,
    stateKey: String,
    action: (@Composable () -> Unit)? = null,
    tile: @Composable (T, Modifier, Dp) -> Unit
) {
    var showAll by rememberSaveable(key = "tiles-$stateKey") { mutableStateOf(false) }
    val rows = items.chunked(GRID_COLUMNS)
    val shown = rows.take(GRID_ROWS)
    val rest = rows.drop(GRID_ROWS)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (action != null) action()
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(TileHeight), contentAlignment = Alignment.Center) {
                Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            shown.forEach { row -> TileRow(row, tile) }
            if (rest.isNotEmpty()) {
                ExpandableContent(expanded = showAll) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TileGap)) {
                        rest.forEach { row -> TileRow(row, tile) }
                    }
                }
                TextButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
                ) { Text(if (showAll) "Show less" else "Show all (${items.size})") }
            }
        }
    }
}

/**
 * The Micros view's visual: the pinned vitamins and minerals as ring tiles in a two-row grid (expandable to all rows);
 * "Edit" opens the checklist of vitamins and minerals to show.
 */
@Composable
internal fun MicrosVisual(
    today: Map<String, DayAmount>,
    targets: NutritionTargetsStore,
    onOpen: (String) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    if (editing) PinnedNutrientsDialog(targets = targets, onDismiss = { editing = false })
    val pinned = targets.pinnedNutrientIds.mapNotNull { NutrientCatalog.byId(it) }.filter { it.group != NutrientGroup.OTHER }
    val anyData = pinned.any { today[it.id]?.isUnknown == false }
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
    if (!anyData && pinned.isNotEmpty()) {
        // Empty rings and dashes mean "nothing logged yet", not zero: say so.
        Text(
            "No vitamin or mineral data yet. Log a meal or supplement and the rings fill; a dash means nothing is known for that nutrient today.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    TileGridCard(
        label = "${pinned.size} nutrients shown",
        items = pinned,
        emptyText = "Nothing shown. Tap Edit to choose nutrients.",
        stateKey = "micros",
        action = { TextButton(onClick = { editing = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") } }
    ) { nut, mod, tileHeight ->
        NutrientTile(nut, today[nut.id], targets, tileHeight, mod) { onOpen(nut.id) }
    }
    }
}

/** A catalog nutrient as a tile: ring = share of the target (none without one), error colour over a limit. */
@Composable
internal fun NutrientTile(
    nutrient: Nutrient,
    amount: DayAmount?,
    targets: NutritionTargetsStore,
    tileHeight: Dp,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val known = amount != null && !amount.isUnknown
    val total = if (known) amount?.total ?: 0.0 else 0.0
    val rawTarget = targets.effectiveTarget(nutrient.id)
    val target = rawTarget?.takeIf { it > 0.0 }
    val ul = targets.effectiveUpperLimit(nutrient.id)
    val overUl = amount != null && ul != null && NutrientTotals.amountForUl(nutrient, amount) > ul
    val over = overUl || (nutrient.kind == TargetKind.STAY_UNDER && rawTarget != null && known && total > rawTarget)
    OverviewTile(nutrient.shortName, nutrient.unit, if (known) total else null, target, over, tileHeight, modifier, onClick)
}

/**
 * Ring = share of [target] (no ring progress and no percent without one), short name and amount underneath;
 * [total] null = unknown (a dash). [over] draws it in the error colour.
 */
@Composable
internal fun OverviewTile(
    name: String,
    unit: String,
    total: Double?,
    target: Double?,
    over: Boolean,
    tileHeight: Dp,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val fraction = if (target != null && total != null) (total / target).toFloat() else 0f
    // The ring gives way when a small screen shrinks the tile.
    val ring = (tileHeight - 42.dp).coerceIn(40.dp, 54.dp)
    Column(
        modifier = modifier.height(tileHeight).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RingGauge(fill = fraction, color = if (over) cs.error else cs.primary, modifier = Modifier.size(ring), strokeWidth = 5.dp) {
            if (target != null && total != null) {
                Text(
                    "${(fraction * 100).roundToInt().coerceAtMost(999)}",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = if (over) cs.error else cs.onSurface,
                    maxLines = 1
                )
            }
        }
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (total != null) "${formatAmount(total)} $unit" else "—",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = if (over) cs.error else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
