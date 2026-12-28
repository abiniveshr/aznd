package com.ashrdev.aznd.ui.settings

import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.ui.body3d.BodyAntiAlias
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.russhwolf.settings.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PatternMode { BAKED, LIVE, OFF }

enum class BodyModelMode { THREE_D, TWO_D }

data class PerformanceSettings(
    val patterns: PatternMode = PatternMode.BAKED,
    val bodyModel: BodyModelMode = BodyModelMode.THREE_D,
    val bodyQuality: BodyQuality = BodyQuality.MEDIUM,
    val bodyNormalMaps: Boolean = true,
    val bodyDrawType: BodyRenderMode = BodyRenderMode.TEXTURED,
    val matchMeasurements: Boolean = true,
    val bodyAntiAlias: BodyAntiAlias = BodyAntiAlias.FULL,
    val bodyShadows: Boolean = true
)

object PerformanceStore : SynchronizedObject() {
    private const val PREFS = "aznd_performance"
    private const val KEY_PATTERNS = "patterns"
    private const val KEY_BODY_MODEL = "body_model"
    private const val KEY_BODY_QUALITY = "body_quality"
    private const val KEY_BODY_QUALITY_VERSION = "body_quality_version"
    private const val QUALITY_VERSION = 2
    private const val KEY_BODY_NORMAL_MAPS = "body_normal_maps"
    private const val KEY_BODY_DRAW_TYPE = "body_look"

    /** Where the draw type was stored while the textured one was called Solid. */
    private const val KEY_OLD_DRAW_TYPE = "body_draw_type"
    private const val KEY_BODY_AA = "body_anti_alias"
    private const val KEY_BODY_SHADOWS = "body_shadows"
    private const val KEY_MATCH_MEASUREMENTS = "body_match_measurements"

    private var prefs: Settings? = null
    private val state = MutableStateFlow(PerformanceSettings())
    private var patternState by mutableStateOf(PatternMode.BAKED)
    private var bodyModelState by mutableStateOf(BodyModelMode.THREE_D)
    private var bodyQualityState by mutableStateOf(BodyQuality.MEDIUM)
    private var bodyNormalMapsState by mutableStateOf(true)
    private var bodyDrawTypeState by mutableStateOf(BodyRenderMode.TEXTURED)
    private var matchMeasurementsState by mutableStateOf(true)
    private var bodyAntiAliasState by mutableStateOf(BodyAntiAlias.FULL)
    private var bodyShadowsState by mutableStateOf(true)

    val settings: StateFlow<PerformanceSettings> = state.asStateFlow()

    val patternMode: PatternMode get() = patternState

    val bodyModel: BodyModelMode get() = bodyModelState

    val bodyQuality: BodyQuality get() = bodyQualityState

    val bodyNormalMaps: Boolean get() = bodyNormalMapsState

    val bodyDrawType: BodyRenderMode get() = bodyDrawTypeState

    val matchMeasurements: Boolean get() = matchMeasurementsState

    val bodyAntiAlias: BodyAntiAlias get() = bodyAntiAliasState

    /** Shadows and reflections on the skin of the 3D body. */
    val bodyShadows: Boolean get() = bodyShadowsState

    fun init(settings: SettingsFactory) {
        synchronized(this) {
            if (prefs != null) return
            val p = settings.open(PREFS)
            prefs = p
            val patterns = PatternMode.entries.firstOrNull { it.name == p.getStringOrNull(KEY_PATTERNS) } ?: PatternMode.BAKED
            val body = BodyModelMode.entries.firstOrNull { it.name == p.getStringOrNull(KEY_BODY_MODEL) } ?: BodyModelMode.THREE_D
            val storedQuality = BodyQuality.entries.firstOrNull { it.name == p.getStringOrNull(KEY_BODY_QUALITY) }
            val quality = when {
                storedQuality == null -> BodyQuality.MEDIUM
                p.getInt(KEY_BODY_QUALITY_VERSION, 1) < QUALITY_VERSION -> BodyQuality.fromLegacy(storedQuality).also {
                    p.putString(KEY_BODY_QUALITY, it.name)
                    p.putInt(KEY_BODY_QUALITY_VERSION, QUALITY_VERSION)
                }
                else -> storedQuality
            }
            if (storedQuality == null) p.putInt(KEY_BODY_QUALITY_VERSION, QUALITY_VERSION)
            val normalMaps = p.getBoolean(KEY_BODY_NORMAL_MAPS, true)
            val drawType = BodyRenderMode.entries.firstOrNull { it.name == p.getStringOrNull(KEY_BODY_DRAW_TYPE) } 
                ?: BodyRenderMode.entries.firstOrNull { it.name == p.getStringOrNull(KEY_OLD_DRAW_TYPE) }?.takeIf { it != BodyRenderMode.SOLID } ?: BodyRenderMode.TEXTURED
            val match = p.getBoolean(KEY_MATCH_MEASUREMENTS, true)
            val aa = BodyAntiAlias.entries.firstOrNull { it.name == p.getStringOrNull(KEY_BODY_AA) } ?: BodyAntiAlias.FULL
            val shadows = p.getBoolean(KEY_BODY_SHADOWS, true)
            bodyShadowsState = shadows
            bodyAntiAliasState = aa
            bodyDrawTypeState = drawType
            matchMeasurementsState = match
            patternState = patterns
            bodyModelState = body
            bodyQualityState = quality
            bodyNormalMapsState = normalMaps
            state.value = PerformanceSettings(patterns, body, quality, normalMaps, drawType, match, aa, shadows)
        }
    }

    fun setPatterns(mode: PatternMode) {
        synchronized(this) {
            patternState = mode
            state.value = state.value.copy(patterns = mode)
            prefs?.putString(KEY_PATTERNS, mode.name)
        }
    }

    fun setBodyModel(mode: BodyModelMode) {
        synchronized(this) {
            bodyModelState = mode
            state.value = state.value.copy(bodyModel = mode)
            prefs?.putString(KEY_BODY_MODEL, mode.name)
        }
    }

    fun setBodyQuality(quality: BodyQuality) {
        synchronized(this) {
            bodyQualityState = quality
            state.value = state.value.copy(bodyQuality = quality)
            prefs?.putString(KEY_BODY_QUALITY, quality.name)
            prefs?.putInt(KEY_BODY_QUALITY_VERSION, QUALITY_VERSION)
        }
    }

    fun setBodyNormalMaps(enabled: Boolean) {
        synchronized(this) {
            bodyNormalMapsState = enabled
            state.value = state.value.copy(bodyNormalMaps = enabled)
            prefs?.putBoolean(KEY_BODY_NORMAL_MAPS, enabled)
        }
    }

    fun setBodyDrawType(mode: BodyRenderMode) {
        synchronized(this) {
            bodyDrawTypeState = mode
            state.value = state.value.copy(bodyDrawType = mode)
            prefs?.putString(KEY_BODY_DRAW_TYPE, mode.name)
        }
    }

    fun setBodyAntiAlias(mode: BodyAntiAlias) {
        synchronized(this) {
            bodyAntiAliasState = mode
            state.value = state.value.copy(bodyAntiAlias = mode)
            prefs?.putString(KEY_BODY_AA, mode.name)
        }
    }

    fun setBodyShadows(enabled: Boolean) {
        synchronized(this) {
            bodyShadowsState = enabled
            state.value = state.value.copy(bodyShadows = enabled)
            prefs?.putBoolean(KEY_BODY_SHADOWS, enabled)
        }
    }

    fun setMatchMeasurements(enabled: Boolean) {
        synchronized(this) {
            matchMeasurementsState = enabled
            state.value = state.value.copy(matchMeasurements = enabled)
            prefs?.putBoolean(KEY_MATCH_MEASUREMENTS, enabled)
        }
    }
}
