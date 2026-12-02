package com.ashrdev.aznd.data.nutrition

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Which nutrients the Nutrition Stats page graphs in its Micros view. Lives in the same
 * preferences file as the targets ("macro_targets"), under its own key.
 */
class NutritionStatsPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("macro_targets", Context.MODE_PRIVATE)

    /** The chosen nutrient ids in the order picked; null = never chosen (the page falls back to the pins). */
    var microIds: List<String>? by mutableStateOf(
        if (prefs.contains(KEY)) prefs.getString(KEY, "").orEmpty().split(',').filter { it.isNotBlank() } else null
    )
        private set

    fun saveMicroIds(ids: List<String>) {
        microIds = ids.distinct()
        prefs.edit().putString(KEY, microIds.orEmpty().joinToString(",")).apply()
    }

    private companion object {
        const val KEY = "stats_micro_ids"
    }
}
