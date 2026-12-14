package com.ashrdev.aznd.ui.settings

import com.ashrdev.aznd.platform.SettingsFactory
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
    val bodyModel: BodyModelMode = BodyModelMode.THREE_D
)

object PerformanceStore : SynchronizedObject() {
    private const val PREFS = "aznd_performance"
    private const val KEY_PATTERNS = "patterns"
    private const val KEY_BODY_MODEL = "body_model"

    private var prefs: Settings? = null
    private val state = MutableStateFlow(PerformanceSettings())
    private var patternState by mutableStateOf(PatternMode.BAKED)
    private var bodyModelState by mutableStateOf(BodyModelMode.THREE_D)

    val settings: StateFlow<PerformanceSettings> = state.asStateFlow()

    val patternMode: PatternMode get() = patternState

    val bodyModel: BodyModelMode get() = bodyModelState

    fun init(settings: SettingsFactory) {
        synchronized(this) {
            if (prefs != null) return
            val p = settings.open(PREFS)
            prefs = p
            val patterns = PatternMode.entries.firstOrNull { it.name == p.getStringOrNull(KEY_PATTERNS) } ?: PatternMode.BAKED
            val body = BodyModelMode.entries.firstOrNull { it.name == p.getStringOrNull(KEY_BODY_MODEL) } ?: BodyModelMode.THREE_D
            patternState = patterns
            bodyModelState = body
            state.value = PerformanceSettings(patterns, body)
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
}
