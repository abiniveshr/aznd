package com.ashrdev.aznd.data.workout

import android.content.Context

/** [TutorialStore.forExercise] for a caller that has a context (the tutorials are bundled, so it is not needed). */
@Suppress("UNUSED_PARAMETER")
fun TutorialStore.forExercise(context: Context, seedKey: String?): ExerciseTutorial? = forExercise(seedKey)
