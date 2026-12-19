package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.data.workout.Exercise

/** The exercise's tutorial page (Android: [ExerciseTutorialPage]). */
@Composable
expect fun ExerciseTutorialHost(exercise: Exercise, bottomPadding: Dp)
