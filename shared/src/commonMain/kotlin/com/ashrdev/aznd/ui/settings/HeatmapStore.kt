package com.ashrdev.aznd.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.platform.SettingsFactory
import com.russhwolf.settings.Settings

/** The colours of the muscle heatmap, from little to a lot. */
enum class HeatColors(val label: String) { THEME("Theme colour"), HEAT("Yellow to red"), SPECTRUM("Blue to red") }

/** What makes a muscle hot. */
enum class HeatMeasure(val label: String) { SETS("Sets"), VOLUME("Volume") }

/** What counts as the hottest. */
enum class HeatScale(val label: String) { HARDEST("Hardest muscle of the workout"), FIXED("10 sets") }

/** How the heatmap of the muscles a workout trained looks: Appearance, Global settings. */
object HeatmapStore {
    private const val PREFS = "aznd_heatmap"
    private const val KEY_SHOWN = "in_summaries"
    private const val KEY_COLORS = "colors"
    private const val KEY_MEASURE = "measure"
    private const val KEY_SCALE = "scale"

    private var prefs: Settings? = null

    var shown by mutableStateOf(true)
        private set
    var colors by mutableStateOf(HeatColors.HEAT)
        private set
    var measure by mutableStateOf(HeatMeasure.SETS)
        private set
    var scale by mutableStateOf(HeatScale.HARDEST)
        private set

    fun init(settings: SettingsFactory) {
        if (prefs != null) return
        val p = settings.open(PREFS)
        prefs = p
        shown = p.getBoolean(KEY_SHOWN, true)
        colors = HeatColors.entries.firstOrNull { it.name == p.getStringOrNull(KEY_COLORS) } ?: HeatColors.HEAT
        measure = HeatMeasure.entries.firstOrNull { it.name == p.getStringOrNull(KEY_MEASURE) } ?: HeatMeasure.SETS
        scale = HeatScale.entries.firstOrNull { it.name == p.getStringOrNull(KEY_SCALE) } ?: HeatScale.HARDEST
    }

    fun chooseShown(on: Boolean) {
        shown = on
        prefs?.putBoolean(KEY_SHOWN, on)
    }

    fun chooseColors(to: HeatColors) {
        colors = to
        prefs?.putString(KEY_COLORS, to.name)
    }

    fun chooseMeasure(to: HeatMeasure) {
        measure = to
        prefs?.putString(KEY_MEASURE, to.name)
    }

    fun chooseScale(to: HeatScale) {
        scale = to
        prefs?.putString(KEY_SCALE, to.name)
    }
}
