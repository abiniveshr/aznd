package com.ashrdev.aznd.ui.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ashrdev.aznd.data.body.BodyDao
import com.ashrdev.aznd.data.nutrition.FoodDao
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.Ingredient
import com.ashrdev.aznd.data.nutrition.FoodEntryNutrient
import com.ashrdev.aznd.data.nutrition.IngredientDao
import com.ashrdev.aznd.data.nutrition.IngredientNutrient
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.data.nutrition.SupplementDao
import com.ashrdev.aznd.data.nutrition.SupplementNutrient
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.domain.nutrition.BodyInputs
import com.ashrdev.aznd.domain.workout.E1rmCalculator
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.MealRef
import com.ashrdev.aznd.domain.nutrition.NutrientAmount
import com.ashrdev.aznd.domain.nutrition.NutrientRow
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.NutrientTotals
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.workout.SessionStatsCalculator
import com.ashrdev.aznd.platform.nowMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Food log + the calories your finished workouts burnt (estimated from the workout module), so the
 * nutrition screen can show net calories. The burnt numbers are read when the screen opens and again whenever
 * a workout session starts, finishes or is discarded.
 */
class NutritionViewModel(
    private val dao: FoodDao,
    private val ingredientDao: IngredientDao,
    private val supplementDao: SupplementDao,
    bodyDao: BodyDao,
    repository: TrainingRepository,
    trackRpe: Boolean
) : ViewModel() {

    /** Newest first; null until first read. */
    val entries: StateFlow<List<FoodEntry>?> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Custom ingredients, A to Z. */
    val ingredients: StateFlow<List<Ingredient>> =
        ingredientDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Every logged nutrient amount, oldest first. */
    val nutrientRows: StateFlow<List<NutrientRow>> =
        dao.observeNutrientRows()
            .map { list -> list.map { NutrientRow(it.entryId, it.eatenAt, it.nutrientId, it.amount, NutrientSource.fromName(it.source)) } }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Local-midnight day start -> nutrient id (or "supp:<id>") -> amounts split by food / supplement
     * and how many of the day's meals knew the nutrient. Absent = unknown, not zero.
     */
    val nutrientTotalsByDay: StateFlow<Map<Long, Map<String, DayAmount>>> =
        combine(entries, nutrientRows) { list, rows ->
            NutrientTotals.byDay(list.orEmpty().map { MealRef(it.id, it.eatenAt) }, rows)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Local-midnight day start -> number of meals (supplement doses are not meals). */
    val mealCountByDay: StateFlow<Map<Long, Int>> =
        combine(entries, nutrientRows) { list, rows ->
            NutrientTotals.mealsByDay(list.orEmpty().map { MealRef(it.id, it.eatenAt) }, rows)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Per-100 g nutrients of each custom ingredient, by ingredient id. */
    val ingredientNutrients: StateFlow<Map<Long, List<IngredientNutrient>>> =
        ingredientDao.observeAllNutrients().map { list -> list.groupBy { it.ingredientId } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Supplements: built-ins first, then A to Z. */
    val supplements: StateFlow<List<Supplement>> =
        supplementDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Nutrients in one dose of each supplement, by supplement id. */
    val supplementNutrients: StateFlow<Map<Long, List<SupplementNutrient>>> =
        supplementDao.observeAllNutrients().map { list -> list.groupBy { it.supplementId } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Latest bodyweight and body fat % from the Body screen's Composition page. */
    val body: StateFlow<BodyInputs?> =
        combine(bodyDao.observeWeights(), bodyDao.observeMeasurements()) { weights, measurements ->
            BodyInputs(
                weights.firstOrNull()?.weightKg,
                measurements.firstOrNull { it.site == MeasurementSite.BODY_FAT.name }?.valueCm
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _burnt = MutableStateFlow<Map<Long, Double>>(emptyMap())
    /** Local-midnight day start -> kcal burnt in finished workouts that day. */
    val burntByDay: StateFlow<Map<Long, Double>> = _burnt.asStateFlow()

    private val _burntSessions = MutableStateFlow<Map<Long, List<BurnedSession>>>(emptyMap())
    /** The same sessions [burntByDay] adds up, listed per local-midnight day (oldest first), for the Burned section. */
    val burntSessionsByDay: StateFlow<Map<Long, List<BurnedSession>>> = _burntSessions.asStateFlow()

    init {
        viewModelScope.launch {
            // The unfinished session changes when one starts, finishes or is discarded.
            repository.observeActiveSession().map { it?.id }.distinctUntilChanged().collectLatest {
                val sets = repository.loggedSetData()
                val exercises = repository.statsExercises()
                withContext(Dispatchers.Default) {
                    val stats = SessionStatsCalculator.all(sets, exercises, E1rmCalculator(rpeTracking = trackRpe))
                    _burnt.value = MacroStats.burntByDay(stats)
                    _burntSessions.value = burnedSessionsByDay(stats, sets, exercises)
                }
            }
        }
    }

    /**
     * Logs a meal. [nutrients] are the micro amounts that are known for it; anything left out stays unknown.
     * [onAdded] gets the new entry's id (on the main thread) so the caller can offer Undo.
     */
    fun add(
        name: String,
        kcal: Double,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        atMs: Long,
        nutrients: List<NutrientAmount> = emptyList(),
        onAdded: ((Long) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val entry = FoodEntry(eatenAt = atMs, name = name, calories = kcal, proteinG = proteinG, carbsG = carbsG, fatG = fatG)
            // One row per nutrient and source, so repeated ids (e.g. two ingredients) are summed.
            val rows = nutrients.filter { it.amount.isFinite() && it.amount >= 0.0 }
                .groupBy { it.nutrientId to it.source }
                .map { (key, list) -> FoodEntryNutrient(0, key.first, list.sumOf { it.amount }, key.second.name) }
            val id = dao.insertWithNutrients(entry, rows)
            onAdded?.invoke(id)
        }
    }

    /**
     * Logs [source] again at [atMs]: the same name and macros, and every nutrient row it has (food
     * amounts stay food, supplement amounts stay supplement). [onAdded] gets the new entry's id.
     */
    fun logAgain(source: FoodEntry, atMs: Long, onAdded: ((Long) -> Unit)? = null) {
        val nutrients = nutrientRows.value.filter { it.entryId == source.id }
            .map { NutrientAmount(it.nutrientId, it.amount, it.source) }
        add(source.name, source.calories, source.proteinG, source.carbsG, source.fatG, atMs, nutrients, onAdded)
    }

    /**
     * Logs [servings] doses of [supplement] on [day] (a local-midnight start): at the current time for
     * today, otherwise at noon. Its per-dose nutrients are stored as supplement amounts.
     * [onLogged] gets the new entry's id (null when the supplement no longer exists).
     */
    fun logSupplementDose(supplement: Supplement, day: Long, servings: Double = 1.0, onLogged: ((Long?) -> Unit)? = null) {
        val now = nowMillis()
        val at = if (MacroStats.dayStart(now) == day) now else day + 12 * 3_600_000L
        viewModelScope.launch {
            val id = supplementDao.logDose(supplement.id, at, servings)
            onLogged?.invoke(id)
        }
    }

    /** Adds (id 0) or updates a supplement; [nutrients] is nutrient id -> amount per dose. */
    fun saveSupplement(supplement: Supplement, nutrients: Map<String, Double>) {
        viewModelScope.launch { supplementDao.save(supplement, nutrients) }
    }

    fun deleteSupplement(id: Long) {
        viewModelScope.launch { supplementDao.delete(id) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { dao.delete(id) }
    }

    /** Adds an ingredient; [nutrients] is nutrient id -> amount per 100 g (only filled-in ones). */
    fun addIngredient(ingredient: Ingredient, nutrients: Map<String, Double> = emptyMap()) {
        viewModelScope.launch {
            ingredientDao.insertWithNutrients(ingredient, nutrients.map { IngredientNutrient(0, it.key, it.value) })
        }
    }

    /** Saves changes to an ingredient and replaces its per-100 g nutrients. */
    fun updateIngredient(ingredient: Ingredient, nutrients: Map<String, Double>) {
        viewModelScope.launch {
            ingredientDao.update(ingredient)
            ingredientDao.replaceNutrients(ingredient.id, nutrients.map { IngredientNutrient(ingredient.id, it.key, it.value) })
        }
    }

    fun deleteIngredient(id: Long) {
        viewModelScope.launch { ingredientDao.delete(id) }
    }

    companion object {
        fun factory(
            dao: FoodDao,
            ingredientDao: IngredientDao,
            supplementDao: SupplementDao,
            bodyDao: BodyDao,
            repository: TrainingRepository,
            trackRpe: Boolean
        ): ViewModelProvider.Factory =
            viewModelFactory { initializer { NutritionViewModel(dao, ingredientDao, supplementDao, bodyDao, repository, trackRpe) } }
    }
}
