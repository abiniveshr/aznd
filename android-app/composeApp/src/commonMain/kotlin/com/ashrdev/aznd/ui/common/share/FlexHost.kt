package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel

// The shared navigation shell reaches the Flex screens through these hosts. [onEditPreset] gets the preset's id.

@Composable
fun FlexScreenHost(
    preset: FlexPreset,
    a: Long,
    b: Long,
    s: String,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditPresets: () -> Unit,
    onEditPreset: (Long) -> Unit,
    aspect: FlexAspect?,
    card: String,
    then: Long
) {
    FlexScreen(
        preset = preset,
        a = a,
        b = b,
        s = s,
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        onEditPresets = onEditPresets,
        onEditPreset = { onEditPreset(it.id) },
        aspect = aspect,
        card = card,
        then = then
    )
}

@Composable
fun FlexSettingsHost(
    openPresetId: Long,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    FlexSettingsScreen(
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        openPresetId = openPresetId
    )
}
