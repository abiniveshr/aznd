package com.ashrdev.aznd.ui.nutrition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.ashrdev.aznd.ui.common.PageArrow
import com.ashrdev.aznd.ui.common.PagerBackStep
import com.ashrdev.aznd.ui.workout.stats.PageDots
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
import com.ashrdev.aznd.ui.common.ExpandMotion
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the "Logged ... Undo" bar stays up. */
private const val UNDO_MS = 4_000L

/** What the undo bar is offering: the text and the entry that Undo deletes. */
private data class UndoOffer(val text: String, val entryId: Long)

/**
 * The centre page of the Nutrition screen, the food log ("Log"). Page 1: the progress card fixed on top and the
 * Logged meals card filling the rest of the page (only its meal list scrolls). Top to bottom:
 *  1. "Showing <day> . Back to today" (another day only, picked from the top bar's calendar action),
 *  2. the progress hero card: the Calories / Macros / Micros / Other switch and the view's visual,
 *  3. the Logged meals card: header (day, total kcal, the "+" that splits into Meal / Supplement), the recent
 *     foods (one tap logs it again, with Undo), then one item per entry (tap = details sheet, long-press = menu),
 *  4. one page down (a VerticalPager like the workout Stats page, with captions and page dots): the current
 *     view's collapsible breakdown sections (state saved in [NutritionTargetsStore]), under the compact summary.
 * Faint chevrons ([PageArrow]) hint at the other page; the details page keeps the compact summary
 * ([LogPinnedBar]) on top. Back while another day is shown returns to today (registered by the screen).
 * "Meal" opens the Log meal popup; "Supplement" opens a popup to log a dose of one of the supplements.
 * [onLogRecent] / [onLogDose] log at once and report the new entry's id so Undo ([onUndo]) can remove it.
 * [onAddSupplement] goes to Edit > Supplements (the popup offers it when there are none).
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
    burnedSessions: List<BurnedSession>,
    bodyweightKg: Double?,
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
    onAddSupplement: () -> Unit,
    bottomPadding: Dp
) {
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var openEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var undo by remember { mutableStateOf<UndoOffer?>(null) }
    var pickingSupplement by remember { mutableStateOf(false) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(UNDO_MS)
            undo = null
        }
    }

    detailId?.let { id ->
        // "supp:<id>" is a supplement tile / row; anything else is a catalog nutrient.
        SupplementIds.idOf(id)?.let { suppId ->
            supplements.firstOrNull { it.id == suppId }?.let { supplement ->
                SupplementDetailDialog(
                    supplement = supplement,
                    day = day,
                    today = today,
                    amount = nutrientsToday[id],
                    nutrientRows = nutrientRows,
                    meals = meals,
                    onDismiss = { detailId = null }
                )
            }
        }
        NutrientCatalog.byId(id)?.let { nutrient ->
            NutrientDetailDialog(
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
    // Each of the day's entries' food nutrient amounts (entry id -> nutrient id -> amount), for the breakdown sections.
    val entryAmounts = remember(nutrientRows, meals) { foodAmountsByEntry(meals, nutrientRows) }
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

    if (pickingSupplement) {
        SupplementLogDialog(
            supplements = supplements,
            today = nutrientsToday,
            onLog = { sup ->
                pickingSupplement = false
                onLogDose(sup) { id -> offer("Logged ${sup.name}", id) }
            },
            onAddSupplement = {
                pickingSupplement = false
                onAddSupplement()
            },
            onDismiss = { pickingSupplement = false }
        )
    }

    val pager = rememberPagerState { LOG_PAGES }
    // Back on the details page goes to the meals page first (one step).
    PagerBackStep(pager, homePage = PAGE_MEALS)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    @Composable
    fun pinnedBar(modifier: Modifier = Modifier, onClick: () -> Unit) = LogPinnedBar(
        view = view,
        totals = totals,
        burntKcal = burntKcal,
        targetKcal = targetKcal,
        goals = goals,
        nutrientsToday = nutrientsToday,
        supplements = supplements,
        targets = targets,
        onClick = onClick,
        modifier = modifier
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Landscape: the progress ring beside the meals card instead of above it.
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        // Two pages, one above the other (as on the workout Stats page): progress + meals, then the details.
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            Column(Modifier.fillMaxSize()) {
                if (page == PAGE_MEALS) {
                    // Progress card on top (fixed), then the Logged meals card filling the rest of the page; only
                    // the meal list inside the card scrolls.
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottomPadding + Space.xl)
                    ) {
                        if (day != today) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Showing ${dayLabel(day)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onBackToToday, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back to today") }
                            }
                        }
                        val header: @Composable () -> Unit = {
                        LogSummaryHeader(
                            view = view,
                            onViewChange = onViewChange,
                            totals = totals,
                            burntKcal = burntKcal,
                            targetKcal = targetKcal,
                            goals = goals,
                            nutrientsToday = nutrientsToday,
                            supplements = supplements,
                            targets = targets,
                            onOpenNutrient = { detailId = it }
                        )
                        }
                        val card: @Composable (Modifier) -> Unit = { cardModifier ->
                        Surface(
                            modifier = cardModifier,
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                                mealsCardItems(
                                    title = if (day == today) "Today" else dayLabel(day),
                                    meals = meals,
                                    doses = doses,
                                    onOpen = { openEntryId = it.id },
                                    onLogAgain = { logAgain(it) },
                                    onDelete = onDeleteMeal,
                                    onAddMeal = onLogMeal,
                                    onAddSupplement = { pickingSupplement = true },
                                    // Recent foods only: supplement doses have their own popup.
                                    shelf = if (recents.isEmpty()) null else {
                                        {
                                            QuickAddShelf(
                                                recents = recents,
                                                supplements = emptyList(),
                                                takenToday = { 0.0 },
                                                onLogRecent = { e -> logAgain(e) },
                                                onLogSupplement = { }
                                            )
                                        }
                                    }
                                )
                            }
                        }
                        }
                        if (wide) {
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                                Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { header() }
                                card(Modifier.weight(1f).fillMaxHeight())
                            }
                        } else {
                            header()
                            Spacer(Modifier.height(Space.md))
                            card(Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                } else {
                    PageArrow(
                        up = true,
                        onClick = { scope.launch { pager.animateScrollToPage(PAGE_MEALS) } },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    // The indicators stay on the details page too; tapping them goes back to the meals page.
                    pinnedBar { scope.launch { pager.animateScrollToPage(PAGE_MEALS) } }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottomPadding + Space.xl)
                    ) {
                        breakdownItems(
                            view = view,
                            totals = totals,
                            burntKcal = burntKcal,
                            burnedSessions = burnedSessions,
                            targetKcal = targetKcal,
                            goals = goals,
                            bodyweightKg = bodyweightKg,
                            targets = targets,
                            nutrientsToday = nutrientsToday,
                            supplements = supplements,
                            meals = meals,
                            entryAmounts = entryAmounts,
                            onOpenEntry = { openEntryId = it.id },
                            onOpenNutrient = { detailId = it }
                        )
                    }
                }
            }
        }
        // Faint down chevron on the meals page (tap = the details page).
        if (pager.currentPage == PAGE_MEALS) {
            PageArrow(
                up = false,
                onClick = { scope.launch { pager.animateScrollToPage(PAGE_MEALS + 1) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPadding)
            )
        }
        PageDots(
            count = LOG_PAGES,
            position = { pager.currentPage + pager.currentPageOffsetFraction },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = Space.xs, bottom = bottomPadding)
        )

        undo?.let { pending ->
            Surface(
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.small,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = Space.lg, end = Space.lg, bottom = bottomPadding + Space.lg)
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
    }
}

/**
 * The current view's collapsible breakdown sections (their open state is saved in [targets]; the first section of
 * each view starts open, the others closed). [entryAmounts] is entry id -> nutrient id -> food amount for [meals];
 * [onOpenEntry] opens an entry's details sheet.
 */
private fun LazyListScope.breakdownItems(
    view: NutritionView,
    totals: MacroTotals,
    burntKcal: Double,
    burnedSessions: List<BurnedSession>,
    targetKcal: Double?,
    goals: MacroGoals,
    bodyweightKg: Double?,
    targets: NutritionTargetsStore,
    nutrientsToday: Map<String, DayAmount>,
    supplements: List<Supplement>,
    meals: List<FoodEntry>,
    entryAmounts: Map<Long, Map<String, Double>>,
    onOpenEntry: (FoodEntry) -> Unit,
    onOpenNutrient: (String) -> Unit
) {
    when (view) {
        NutritionView.CALORIES -> {
            item(key = "sec-energy") {
                val alcohol = nutrientsToday["alcohol"]?.takeIf { !it.isUnknown }?.total ?: 0.0
                EnergyBreakdownSection(totals, burntKcal, targetKcal, alcohol, targets)
            }
            item(key = "sec-time-of-day") { TimeOfDaySection(meals, targets) }
            item(key = "sec-top-foods") { TopFoodsSection(meals, targets, onOpenEntry) }
            item(key = "sec-burned") { BurnedSection(burnedSessions, targets) }
        }
        NutritionView.MACROS -> {
            item(key = "sec-macro-ratio") { MacroRatioSection(totals, goals, targets) }
            item(key = "sec-protein-spread") { ProteinSpreadSection(meals, bodyweightKg, targets, onOpenEntry) }
            item(key = "sec-fat-types") { FatTypesSection(totals, nutrientsToday, targets) }
            item(key = "sec-carb-types") { CarbTypesSection(totals, nutrientsToday, targets) }
            item(key = "sec-src-protein") {
                TopSourcesSection(LogSectionKeys.SRC_PROTEIN, "Top protein sources", meals, targets) { it.proteinG }
            }
            item(key = "sec-src-carbs") {
                TopSourcesSection(LogSectionKeys.SRC_CARBS, "Top carb sources", meals, targets) { it.carbsG }
            }
            item(key = "sec-src-fat") {
                TopSourcesSection(LogSectionKeys.SRC_FAT, "Top fat sources", meals, targets) { it.fatG }
            }
        }
        NutritionView.MICROS -> {
            item(key = "sec-micro-sources") { MicroSourcesSection(meals, entryAmounts, targets, onOpenEntry) }
            // Pinned nutrients live in the grid above; here they lead each group, with a pin marker.
            val pinnedIds = targets.pinnedNutrientIds.toSet()
            listOf(NutrientGroup.VITAMIN to LogSectionKeys.VITAMINS, NutrientGroup.MINERAL to LogSectionKeys.MINERALS).forEach { (group, key) ->
                val list = NutrientCatalog.group(group)
                if (list.isNotEmpty()) {
                    item(key = "sec-$key") {
                        NutrientListSection(key, group.label, list, nutrientsToday, targets, false, false, pinnedIds) { onOpenNutrient(it) }
                    }
                }
            }
        }
        NutritionView.OTHER -> {
            item(key = "sec-water-day") { WaterTimelineSection(meals, entryAmounts, targets, onOpenEntry) }
            item(key = "sec-carb-details") {
                NutrientListSection(LogSectionKeys.CARB_DETAILS, "Carbohydrate details", catalogOf(CarbIds), nutrientsToday, targets, false, true) { onOpenNutrient(it) }
            }
            item(key = "sec-fat-details") {
                NutrientListSection(LogSectionKeys.FAT_DETAILS, "Fat details", catalogOf(FatIds), nutrientsToday, targets, false, true) { onOpenNutrient(it) }
            }
            item(key = "sec-drinks") {
                NutrientListSection(LogSectionKeys.DRINKS, "Drinks", catalogOf(DrinkIds), nutrientsToday, targets, false, true) { onOpenNutrient(it) }
            }
            item(key = "sec-caffeine-timing") { CaffeineTimingSection(meals, entryAmounts, targets, onOpenEntry) }
            item(key = "sec-added-sugar") { AddedSugarSourcesSection(meals, entryAmounts, targets, onOpenEntry) }
            if (supplements.isNotEmpty()) {
                item(key = "sec-supps") { LogSupplementsSection(supplements, nutrientsToday, targets) { onOpenNutrient(it) } }
            }
        }
    }
}

private const val LOG_PAGES = 2
private const val PAGE_MEALS = 0
