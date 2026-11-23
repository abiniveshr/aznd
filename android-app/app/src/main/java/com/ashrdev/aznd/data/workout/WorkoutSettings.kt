package com.ashrdev.aznd.data.workout

import android.content.Context
import com.ashrdev.aznd.domain.workout.EmptyFieldDisplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Settings -> Workout. All switches default ON. Switching OFF only HIDES things (RPE field and
 * RPE maths / target fields and suggestions); stored RPE and targets are never deleted.
 */
data class WorkoutSettings(
    val trackRpe: Boolean = true,
    val targetReps: Boolean = true,
    /** The "workout in progress" notification; see ActiveWorkoutNotification. */
    val activeNotification: Boolean = true,
    /**
     * What an empty input box of the running workout shows. Not stored or shown in Settings yet:
     * the logger already reads it, so a future setting only has to persist it.
     */
    val emptyFieldDisplay: EmptyFieldDisplay = EmptyFieldDisplay.PROJECTED,
    /** Rest after a set unless that set has its own. Not in Settings yet. */
    val defaultRestSec: Int = 90
)

/**
 * ASSUMPTION: the spec asks for Preferences DataStore only "if the app has no settings store".
 * The app already has one (SharedPreferences, same as ThemeStore), so this uses it and adds no
 * dependency. Create ONE instance (next to ThemeStore) and share it between screens/ViewModels.
 */
class WorkoutSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        WorkoutSettings(
            trackRpe = prefs.getBoolean(KEY_RPE, true),
            targetReps = prefs.getBoolean(KEY_TARGETS, true),
            activeNotification = prefs.getBoolean(KEY_ACTIVE_NOTIFICATION, true)
        )
    )
    val settings: StateFlow<WorkoutSettings> = state.asStateFlow()

    fun setTrackRpe(on: Boolean) {
        prefs.edit().putBoolean(KEY_RPE, on).apply()
        state.value = state.value.copy(trackRpe = on)
    }

    fun setTargetReps(on: Boolean) {
        prefs.edit().putBoolean(KEY_TARGETS, on).apply()
        state.value = state.value.copy(targetReps = on)
    }

    fun setActiveNotification(on: Boolean) {
        prefs.edit().putBoolean(KEY_ACTIVE_NOTIFICATION, on).apply()
        state.value = state.value.copy(activeNotification = on)
    }

    companion object {
        private const val FILE = "workout_settings"
        private const val KEY_RPE = "track_rpe"
        private const val KEY_TARGETS = "target_reps"
        private const val KEY_ACTIVE_NOTIFICATION = "active_notification"

        /** The notification code runs outside any screen, so it reads the switch without a store instance. */
        /** The "Track RPE" switch, read without a store (the notification counts finished sets with it). */
        fun trackRpeOn(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_RPE, true)

        fun activeNotificationOn(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ACTIVE_NOTIFICATION, true)
    }
}
