package com.ashrdev.aznd.ui.nutrition

import com.ashrdev.aznd.ui.common.pagerInput
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.CalorieTarget
import com.ashrdev.aznd.domain.nutrition.FoodLog
import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.MacroTotals
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.domain.body.PLACEHOLDER_BODYWEIGHT_KG
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.AppDialogSize
import com.ashrdev.aznd.ui.common.BackStep
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.domain.streaks.parseKey
import com.ashrdev.aznd.ui.calendar.DayRangeDatePickerDialog
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.startOfDayMillis
import kotlinx.coroutines.launch

private const val PAGE_STATS = 0
private const val PAGE_LOG = 1
private const val PAGE_EDIT = 2

private val NutritionPages = listOf(
    BarPage("Stats", Icons.Default.BarChart),
    BarPage("Log", Icons.Default.Restaurant),
    BarPage("Edit", Icons.Default.Tune)
)

/**
 * Nutrition: three swipeable pages, opening on the middle one.
 *   Stats | Log | Edit
 *  - Log: a sticky summary header with the Calories / Macros / Micros / Other view, then the Logged meals
 *    card of one day (today; the top bar's calendar action views another day) with a "+" that logs
 *    a meal or a supplement, quick-add chips, the day's timeline and the view's collapsible sections.
 *  - Stats (swipe left): per-day history of the same Calories / Macros / Micros / Other view; the graph is
 *    drawn even with nothing logged.
 *  - Edit (swipe right): Goal, Meals, Ingredients and Picture to Calories tuning.
 */
@Composable
fun NutritionScreen(
    viewModel: NutritionViewModel,
    targets: NutritionTargetsStore,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    // Open "Log meal" at once, naming the entry after this meal ("Lunch"): a dashboard "Log food to a meal" shortcut.
    logMeal: String? = null
) {
    val entries by viewModel.entries.collectAsState()
    val burnt by viewModel.burntByDay.collectAsState()
    val burntSessions by viewModel.burntSessionsByDay.collectAsState()
    val body by viewModel.body.collectAsState()
    val ingredients by viewModel.ingredients.collectAsState()
    val nutrientTotalsByDay by viewModel.nutrientTotalsByDay.collectAsState()
    val nutrientRows by viewModel.nutrientRows.collectAsState()
    val supplements by viewModel.supplements.collectAsState()
    val ingredientNutrients by viewModel.ingredientNutrients.collectAsState()
    val supplementNutrients by viewModel.supplementNutrients.collectAsState()
    val today = MacroStats.dayStart(nowMillis())
    var day by rememberSaveable { mutableStateOf(today) }
    // One Calories / Macros / Micros / Other switch for both the Log and Stats pages.
    var viewName by rememberSaveable { mutableStateOf(NutritionView.CALORIES.name) }
    val view = NutritionView.fromName(viewName)
    var showLog by rememberSaveable { mutableStateOf(logMeal != null) }
    var pickingDay by remember { mutableStateOf(false) }
    // A section the Edit page should open next ("Add a supplement" asks for Supplements).
    var editSectionRequest by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<FoodEntry?>(null) }
    val pagerState = rememberPagerState(initialPage = PAGE_LOG) { NutritionPages.size }
    val subPages = rememberSubPageBar(pagerState, NutritionPages)
    val scope = rememberCoroutineScope()

    val all = entries.orEmpty()
    val byDay = remember(entries) {
        MacroStats.totalsByDay(all.map { FoodLog(it.eatenAt, it.calories, it.proteinG, it.carbsG, it.fatG) })
    }
    val totals = byDay[day] ?: MacroTotals()
    val dayEntries = remember(entries, day) { all.filter { MacroStats.dayStart(it.eatenAt) == day } }
    // Supplement doses are stored as 0 kcal entries; they are not meals to repeat from Log meal.
    val doseEntryIds = remember(nutrientRows) {
        nutrientRows.filter { SupplementIds.isSupplementId(it.nutrientId) }.map { it.entryId }.toHashSet()
    }
    val recents = remember(entries, doseEntryIds) {
        all.filter { it.id !in doseEntryIds }.distinctBy { it.name.trim().lowercase() }.take(8)
    }
    val weightKg = body?.weightKg ?: PLACEHOLDER_BODYWEIGHT_KG
    val targetKcal = if (body == null) null else CalorieTarget.target(weightKg, body?.bodyFatPercent, targets.goal, targets.advancedOffset)
    val goals = MacroGoals.resolve(targetKcal, targets.proteinG, targets.carbsG, targets.fatG)

    if (showLog) {
        LogMealDialog(
            recents = recents,
            ingredients = ingredients,
            ingredientNutrients = ingredientNutrients,
            dayNote = if (day == today) null else "Adding to ${formatDate(day, "EEE d MMM yyyy")}",
            initialName = logMeal.orEmpty(),
            onDismiss = { showLog = false },
            onLog = { name, kcal, p, c, f, nutrients ->
                val at = if (day == today) nowMillis() else day + HALF_DAY_MS
                viewModel.add(name, kcal, p, c, f, at, nutrients)
            }
        )
    }
    if (pickingDay) {
        DayRangeDatePickerDialog(
            title = "View another day",
            day = dayKeyOf(day),
            onDismiss = { pickingDay = false },
            onPick = {
                pickingDay = false
                day = minOf(parseKey(it).startOfDayMillis(), today)
            }
        )
    }
    toDelete?.let { e ->
        AppDialog(
            title = "Delete entry?",
            onDismiss = { toDelete = null },
            size = AppDialogSize.COMPACT,
            actions = {
                TextButton(onClick = { toDelete = null }) { Text("Cancel") }
                TextButton(onClick = {
                    viewModel.delete(e.id)
                    toDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        ) {
            Text("${e.name}: ${n(e.calories)} kcal", style = MaterialTheme.typography.bodyMedium)
        }
    }

    ScreenScaffold(
        title = "Nutrition",
        // Per-page title follows the swipe instead of snapping at the halfway point.
        pageTitle = { page ->
            when (page) {
                PAGE_STATS -> "Nutrition • Stats"
                PAGE_EDIT -> "Nutrition • Edit"
                else -> "Nutrition • Food log"
            }
        },
        // Only the Log page has an action: pick another day to view.
        pageTopBarActions = { page ->
            if (page == PAGE_LOG) {
                IconButton(onClick = { pickingDay = true }) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = "View another day")
                }
            }
        },
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        subPages = subPages
    ) { padding ->
        // Back on the Food log while another day is shown: return to today first (one step).
        BackStep(active = day != today && pagerState.currentPage == PAGE_LOG) { day = today }
        val bottom = padding.calculateBottomPadding()
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize().pagerInput(pagerState)) { page ->
            when (page) {
                PAGE_STATS -> NutritionStatsPage(
                    view = view,
                    onViewChange = { viewName = it.name },
                    byDay = byDay,
                    burnt = burnt,
                    nutrientTotalsByDay = nutrientTotalsByDay,
                    supplements = supplements,
                    targets = targets,
                    body = body,
                    bottomPadding = bottom
                )
                PAGE_EDIT -> NutritionEditPage(
                    targets = targets,
                    body = body,
                    ingredients = ingredients,
                    ingredientNutrients = ingredientNutrients,
                    supplements = supplements,
                    supplementNutrients = supplementNutrients,
                    day = day,
                    onAddIngredient = { ing, micros -> viewModel.addIngredient(ing, micros) },
                    onDeleteIngredient = { viewModel.deleteIngredient(it.id) },
                    onSaveSupplement = { sup, micros -> viewModel.saveSupplement(sup, micros) },
                    onDeleteSupplement = { viewModel.deleteSupplement(it.id) },
                    onLogSupplementDose = { sup, d -> viewModel.logSupplementDose(sup, d) },
                    onLogMeal = { showLog = true },
                    bottomPadding = bottom,
                    openSection = editSectionRequest,
                    onSectionOpened = { editSectionRequest = null }
                )
                else -> NutritionLogPage(
                    day = day,
                    today = today,
                    onBackToToday = { day = today },
                    view = view,
                    onViewChange = { viewName = it.name },
                    totals = totals,
                    burntKcal = burnt[day] ?: 0.0,
                    burnedSessions = burntSessions[day].orEmpty(),
                    bodyweightKg = body?.weightKg,
                    targetKcal = targetKcal,
                    goals = goals,
                    meals = dayEntries,
                    nutrientsToday = nutrientTotalsByDay[day].orEmpty(),
                    nutrientTotalsByDay = nutrientTotalsByDay,
                    nutrientRows = nutrientRows,
                    supplements = supplements,
                    recents = recents,
                    targets = targets,
                    onLogMeal = { showLog = true },
                    onDeleteMeal = { toDelete = it },
                    onLogRecent = { e, done ->
                        val at = if (day == today) nowMillis() else day + HALF_DAY_MS
                        viewModel.logAgain(e, at, done)
                    },
                    onLogDose = { sup, done -> viewModel.logSupplementDose(sup, day) { id -> if (id != null) done(id) } },
                    onUndo = { viewModel.delete(it) },
                    onAddSupplement = {
                        editSectionRequest = "SUPPLEMENTS"
                        scope.launch { pagerState.animateScrollToPage(PAGE_EDIT) }
                    },
                    bottomPadding = bottom
                )
            }
        }
    }
}
