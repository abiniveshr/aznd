package com.ashrdev.aznd.domain.nutrition

import com.ashrdev.aznd.domain.workout.SessionStat
import com.ashrdev.aznd.platform.cachedStartOfDayMillis
import com.ashrdev.aznd.platform.shiftDaysMillis

/** One logged food, free of the Room entity. */
data class FoodLog(
    val eatenAt: Long,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double
)

data class MacroTotals(
    val calories: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0
) {
    operator fun plus(o: MacroTotals) =
        MacroTotals(calories + o.calories, proteinG + o.proteinG, carbsG + o.carbsG, fatG + o.fatG)
}

object MacroStats {
    private const val KCAL_PER_G_PROTEIN = 4.0
    private const val KCAL_PER_G_CARBS = 4.0
    private const val KCAL_PER_G_FAT = 9.0

    /** Calories implied by the macros, used when only macros are typed in. */
    fun kcalFromMacros(proteinG: Double, carbsG: Double, fatG: Double): Double =
        proteinG * KCAL_PER_G_PROTEIN + carbsG * KCAL_PER_G_CARBS + fatG * KCAL_PER_G_FAT

    /** Local midnight of the day containing [ms]. */
    fun dayStart(ms: Long): Long = cachedStartOfDayMillis(ms)

    /** Local midnight [delta] days after [dayStartMs] (negative = before). */
    fun shiftDays(dayStartMs: Long, delta: Int): Long = shiftDaysMillis(dayStartMs, delta)

    fun totalsByDay(entries: List<FoodLog>): Map<Long, MacroTotals> =
        entries.groupBy { dayStart(it.eatenAt) }.mapValues { (_, list) ->
            list.fold(MacroTotals()) { acc, e -> acc + MacroTotals(e.calories, e.proteinG, e.carbsG, e.fatG) }
        }

    /** Estimated kcal burnt by finished workout sessions, per local day. */
    fun burntByDay(sessions: List<SessionStat>): Map<Long, Double> =
        sessions.groupBy { dayStart(it.finishedAt) }.mapValues { (_, list) -> list.sumOf { it.kcal } }
}
