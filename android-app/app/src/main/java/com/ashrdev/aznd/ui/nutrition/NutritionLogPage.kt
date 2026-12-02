package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay

/** How long the "Logged ... Undo" bar stays up. */
private const val UNDO_MS = 4_000L

/** What the undo bar is offering: the text and the entry that Undo deletes. */
private data class UndoOffer(val text: String, val entryId: Long)

/**
 * The centre page of the Nutrition screen, the food log ("Log"), top to bottom in one list:
 *  1. a "Back to today" line when another day is shown (picked from the top bar's calendar action),
 *  2. the fixed summary header (view switch + the view's visual; never collapsible),
 *  3. the quick-add shelf (recent foods, supplement doses; one tap logs it, with Undo),
 *  4. the day's meals as a timeline (tap = details sheet, long-press = menu),
 *  5. the collapsible sections of the current view (their state is saved in [NutritionTargetsStore]).
 * A floating button logs a meal on the shown day.
 * [onLogRecent] / [onLogDose] log at once and report the new entry's id so Undo ([onUndo]) can remove it.
 */
@Composable
fun NutritionLogPage(
    day: Long,
    today: Long,
    onBackToToday: () -> Unit,
    view: NutritionView,
    onViewChange: (NutritionView) -> Unit,
    totals: MacroTotals,
    burntKcal: Double,
    targetKcal: Double?,
    goals: MacroGoals,
    meals: List<FoodEntry>,
    nutrientsToday: Map<String, DayAmount>,
    nutrientTotalsByDay: Map<Long, Map<String, DayAmount>>,
    nutrientRows: List<NutrientRow>,
    supplements: List<Supplement>,
    recents: List<FoodEntry>,
    targets: NutritionTargetsStore,
    onLogMeal: () -> Unit,
    onDeleteMeal: (FoodEntry) -> Unit,
    onLogRecent: (FoodEntry, (Long) -> Unit) -> Unit,
    onLogDose: (Supplement, (Long) -> Unit) -> Unit,
    onUndo: (Long) -> Unit,
    onEditPins: () -> Unit,
    bottomPadding: Dp
) {
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var openEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var undo by remember { mutableStateOf<UndoOffer?>(null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(UNDO_MS)
            undo = null
        }
    }

    detailId?.let { id ->
        NutrientCatalog.byId(id)?.let { nutrient ->
            NutrientDetailSheet(
                nutrient = nutrient,
                day = day,
                today = today,
                targets = targets,
                amount = nutrientsToday[id],
                totalsByDay = nutrientTotalsByDay,
                nutrientRows = nutrientRows,
                meals = meals,
                onDismiss = { detailId = null }
            )
        }
    }

    // Supplement doses among the day's entries: entry id -> "5 g".
    val doses = remember(nutrientRows, supplements, meals) {
        val ids = meals.map { it.id }.toHashSet()
        val bySupplement = supplements.associateBy { it.id }
        nutrientRows
            .filter { it.entryId in ids && SupplementIds.isSupplementId(it.nutrientId) }
            .associate { r ->
                val unit = SupplementIds.idOf(r.nutrientId)?.let { bySupplement[it]?.unit }.orEmpty()
                r.entryId to "${formatAmount(r.amount)} $unit".trim()
            }
    }
    // Supplements that have a daily target or were taken in the last 7 days.
    val shelfSupplements = remember(supplements, nutrientTotalsByDay, today) {
        supplements.filter { s ->
            (s.targetPerDay ?: 0.0) > 0.0 || (0..6).any { back ->
                nutrientTotalsByDay[MacroStats.shiftDays(today, -back)]?.containsKey(SupplementIds.nutrientId(s.id)) == true
            }
        }
    }

    fun offer(text: String, id: Long) {
        undo = UndoOffer(text, id)
    }
    fun logAgain(e: FoodEntry) = onLogRecent(e) { id -> offer("Logged ${e.name}", id) }

    val openEntry = openEntryId?.let { id -> meals.firstOrNull { it.id == id } }
    openEntry?.let { e ->
        EntrySheet(
            entry = e,
            rows = nutrientRows,
            dose = doses[e.id],
            onLogAgain = {
                openEntryId = null
                logAgain(e)
            },
            onDelete = {
                openEntryId = null
                onDeleteMeal(e)
            },
            onDismiss = { openEntryId = null }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Space.lg, end = Space.lg, top = Space.md,
                // Extra room so the last row can scroll clear of the floating button.
                bottom = bottomPadding + 80.dp
            ),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            if (day != today) {
                item(key = "past-day") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Showing ${dayLabel(day)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onBackToToday) { Text("Back to today") }
                    }
                }
            }
            item(key = "summary") {
                LogSummaryHeader(
                    view = view,
                    onViewChange = onViewChange,
                    totals = totals,
                    burntKcal = burntKcal,
                    targetKcal = targetKcal,
                    goals = goals,
                    nutrientsToday = nutrientsToday,
                    targets = targets,
                    onOpenNutrient = { detailId = it },
                    onEditPins = onEditPins
                )
            }
            if (recents.isNotEmpty() || shelfSupplements.isNotEmpty()) {
                item(key = "quick-add") {
                    QuickAddShelf(
                        recents = recents,
                        supplements = shelfSupplements,
                        takenToday = { s -> nutrientsToday[SupplementIds.nutrientId(s.id)]?.total ?: 0.0 },
                        onLogRecent = { e -> logAgain(e) },
                        onLogSupplement = { s -> onLogDose(s) { id -> offer("Logged ${s.name}", id) } }
                    )
                }
            }
            item(key = "meals") {
                MealTimeline(
                    title = if (day == today) "Today" else dayLabel(day),
                    meals = meals,
                    doses = doses,
                    onOpen = { openEntryId = it.id },
                    onLogAgain = { logAgain(it) },
                    onDelete = onDeleteMeal
                )
            }
            when (view) {
                NutritionView.CALORIES -> item(key = "sec-energy") {
                    EnergyBreakdownSection(totals, burntKcal, targetKcal, targets)
                }
                NutritionView.MACROS -> {
                    item(key = "sec-carbs") {
                        NutrientListSection(LogSectionKeys.CARBS, "Carbohydrates", catalogOf(CarbIds), nutrientsToday, targets, false, true) { detailId = it }
                    }
                    item(key = "sec-fats") {
                        NutrientListSection(LogSectionKeys.FATS, "Fats", catalogOf(FatIds), nutrientsToday, targets, false, true) { detailId = it }
                    }
                    item(key = "sec-other-macro") {
                        NutrientListSection(LogSectionKeys.OTHER_MACRO, "Other", catalogOf(OtherMacroIds), nutrientsToday, targets, false, true) { detailId = it }
                    }
                }
                NutritionView.MICROS -> {
                    // Pinned nutrients first; the groups below don't repeat them.
                    val pinned = targets.pinnedNutrientIds.mapNotNull { NutrientCatalog.byId(it) }
                    val pinnedIds = pinned.map { it.id }.toSet()
                    if (pinned.isNotEmpty()) {
                        item(key = "sec-pinned") {
                            NutrientListSection(LogSectionKeys.PINNED, "Pinned", pinned, nutrientsToday, targets, true, false) { detailId = it }
                        }
                    }
                    NutrientGroup.entries.forEach { group ->
                        val list = NutrientCatalog.group(group).filter { it.id !in pinnedIds }
                        if (list.isNotEmpty()) {
                            val key = when (group) {
                                NutrientGroup.VITAMIN -> LogSectionKeys.VITAMINS
                                NutrientGroup.MINERAL -> LogSectionKeys.MINERALS
                                NutrientGroup.OTHER -> LogSectionKeys.OTHER_MICRO
                            }
                            item(key = "sec-$key") {
                                NutrientListSection(key, group.label, list, nutrientsToday, targets, false, false) { detailId = it }
                            }
                        }
                    }
                    if (supplements.isNotEmpty()) {
                        item(key = "sec-supps") { LogSupplementsSection(supplements, nutrientsToday, targets) }
                    }
                }
            }
        }

        undo?.let { pending ->
            Surface(
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.small,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = Space.lg, end = Space.lg, bottom = bottomPadding + 72.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(start = Space.lg, end = Space.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        pending.text,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        onUndo(pending.entryId)
                        undo = null
                    }) { Text("Undo", color = MaterialTheme.colorScheme.inversePrimary) }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onLogMeal,
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Log meal") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Space.lg, bottom = bottomPadding)
        )
    }
}
