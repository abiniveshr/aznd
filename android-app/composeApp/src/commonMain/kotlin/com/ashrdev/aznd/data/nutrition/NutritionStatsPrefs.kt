package com.ashrdev.aznd.data.nutrition

import com.ashrdev.aznd.platform.SettingsFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Settings of the Nutrition Stats page: which nutrients it graphs in its Micros and Other views and its own
 * custom date range. Lives in the same preferences file as the targets ("macro_targets"), under its
 * own keys.
 */
class NutritionStatsPrefs(settings: SettingsFactory) {
    private val prefs = settings.open("macro_targets")

    /** The chosen nutrient ids in the order picked; null = never chosen (the page falls back to the pins). */
    var microIds: List<String>? by mutableStateOf(
        if (prefs.hasKey(KEY)) prefs.getString(KEY, "").split(',').filter { it.isNotBlank() } else null
    )
        private set

    /** Same for the Other view (nutrient ids and "supp:<id>" supplement ids); null = never chosen. */
    var otherIds: List<String>? by mutableStateOf(
        if (prefs.hasKey(KEY_OTHER)) prefs.getString(KEY_OTHER, "").split(',').filter { it.isNotBlank() } else null
    )
        private set

    /** First day of the custom range (epoch ms, any time of that day); 0 = never set. */
    var customFrom: Long by mutableStateOf(prefs.getLong(KEY_FROM, 0L))
        private set

    /** Last day of the custom range (epoch ms, any time of that day); 0 = never set. */
    var customTo: Long by mutableStateOf(prefs.getLong(KEY_TO, 0L))
        private set

    /** True when the page uses the custom range instead of the app-wide preset range. */
    var useCustom: Boolean by mutableStateOf(prefs.getBoolean(KEY_USE, false))
        private set

    fun saveMicroIds(ids: List<String>) {
        microIds = ids.distinct()
        prefs.putString(KEY, microIds.orEmpty().joinToString(","))
    }

    fun saveOtherIds(ids: List<String>) {
        otherIds = ids.distinct()
        prefs.putString(KEY_OTHER, otherIds.orEmpty().joinToString(","))
    }

    /** Remembers the custom range and whether it is the one in use. */
    fun saveCustomRange(fromMs: Long, toMs: Long, use: Boolean) {
        customFrom = fromMs
        customTo = toMs
        useCustom = use
        prefs.putLong(KEY_FROM, fromMs); prefs.putLong(KEY_TO, toMs); prefs.putBoolean(KEY_USE, use)
    }

    /** Switches back to the app-wide preset range (the custom days stay remembered). */
    fun stopUsingCustom() {
        useCustom = false
        prefs.putBoolean(KEY_USE, false)
    }

    private companion object {
        const val KEY = "stats_micro_ids"
        const val KEY_OTHER = "stats_other_ids"
        const val KEY_FROM = "stats_custom_from"
        const val KEY_TO = "stats_custom_to"
        const val KEY_USE = "stats_use_custom"
    }
}
