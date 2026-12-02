package com.ashrdev.aznd.domain.nutrition

/** Where a logged nutrient amount came from. Upper limits of some nutrients count only SUPPLEMENT. */
enum class NutrientSource {
    FOOD,
    SUPPLEMENT;

    companion object {
        fun fromName(name: String?): NutrientSource = entries.firstOrNull { it.name == name } ?: FOOD
    }
}

/**
 * A supplement dose is stored as an ordinary food entry. Its dose itself is a nutrient row whose
 * nutrientId is "supp:<supplementId>" (amount = the dose in the supplement's own unit).
 */
object SupplementIds {
    const val PREFIX = "supp:"

    fun nutrientId(supplementId: Long): String = PREFIX + supplementId

    fun isSupplementId(nutrientId: String): Boolean = nutrientId.startsWith(PREFIX)

    fun idOf(nutrientId: String): Long? =
        if (isSupplementId(nutrientId)) nutrientId.removePrefix(PREFIX).toLongOrNull() else null
}

/** An amount of one nutrient to store with a new entry. */
data class NutrientAmount(
    val nutrientId: String,
    val amount: Double,
    val source: NutrientSource = NutrientSource.FOOD
)

/** One logged nutrient amount, free of the Room entity. */
data class NutrientRow(
    val entryId: Long,
    val eatenAt: Long,
    val nutrientId: String,
    val amount: Double,
    val source: NutrientSource
)

/** An entry that exists, whether or not it has nutrient rows (needed to count meals). */
data class MealRef(val entryId: Long, val eatenAt: Long)

/**
 * One nutrient on one day, split by source. [knownMeals] of [totalMeals] meals had a value for it
 * (missing is not zero); supplement doses are not meals and are not counted in either number.
 */
data class DayAmount(
    val food: Double = 0.0,
    val supplement: Double = 0.0,
    val knownMeals: Int = 0,
    val totalMeals: Int = 0
) {
    val total: Double get() = food + supplement

    /** True when some meals have a value and some don't, so the total may be too low. */
    val isPartial: Boolean get() = knownMeals in 1 until totalMeals

    /** True when no meal has a value (and there was at least one meal). */
    val isUnknown: Boolean get() = knownMeals == 0 && totalMeals > 0 && supplement == 0.0
}

object NutrientTotals {

    /**
     * Per local day (midnight millis, as [MacroStats.dayStart]) and nutrient id, the amounts split into
     * food and supplement. Supplement dose rows ("supp:<id>") are included under their own ids.
     * A nutrient with no rows on a day is simply absent: read it as "unknown", not zero.
     */
    fun byDay(meals: List<MealRef>, rows: List<NutrientRow>): Map<Long, Map<String, DayAmount>> {
        val supplementEntries = rows.filter { SupplementIds.isSupplementId(it.nutrientId) }.map { it.entryId }.toHashSet()
        val mealsPerDay = mealsByDay(meals, supplementEntries)
        val result = HashMap<Long, Map<String, DayAmount>>()
        for ((day, dayRows) in rows.groupBy { MacroStats.dayStart(it.eatenAt) }) {
            val amounts = HashMap<String, DayAmount>()
            val total = mealsPerDay[day] ?: 0
            for ((nutrientId, list) in dayRows.groupBy { it.nutrientId }) {
                val food = list.filter { it.source == NutrientSource.FOOD }
                val knownMeals = food.filter { it.entryId !in supplementEntries }.map { it.entryId }.toHashSet().size
                amounts[nutrientId] = DayAmount(
                    food = food.sumOf { it.amount },
                    supplement = list.filter { it.source == NutrientSource.SUPPLEMENT }.sumOf { it.amount },
                    knownMeals = knownMeals,
                    totalMeals = total
                )
            }
            result[day] = amounts
        }
        return result
    }

    /** Meals per local day; supplement-dose entries are not meals. */
    fun mealsByDay(meals: List<MealRef>, rows: List<NutrientRow>): Map<Long, Int> =
        mealsByDay(meals, rows.filter { SupplementIds.isSupplementId(it.nutrientId) }.map { it.entryId }.toHashSet())

    private fun mealsByDay(meals: List<MealRef>, supplementEntries: Set<Long>): Map<Long, Int> =
        meals.filter { it.entryId !in supplementEntries }.groupingBy { MacroStats.dayStart(it.eatenAt) }.eachCount()

    /** The amount that counts toward [n]'s upper limit: supplements only when its UL is supplement-only. */
    fun amountForUl(n: Nutrient, amount: DayAmount): Double =
        if (n.ulScope == UlScope.SUPPLEMENT_ONLY) amount.supplement else amount.total
}
