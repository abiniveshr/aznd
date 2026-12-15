package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.data.workout.Exercise

@Composable
actual fun ExerciseTutorialHost(exercise: Exercise, bottomPadding: Dp) =
    ExerciseTutorialPage(exercise = exercise, bottomPadding = bottomPadding)
