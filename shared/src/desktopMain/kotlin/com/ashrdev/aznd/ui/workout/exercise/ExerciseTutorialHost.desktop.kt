package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.data.workout.Exercise

// Desktop: the GIF players of the Android page are android.graphics.Movie / ImageDecoder; here it is the form and the steps.
@Composable
actual fun ExerciseTutorialHost(exercise: Exercise, bottomPadding: Dp) = ExerciseFormPage(exercise, bottomPadding)
