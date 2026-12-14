package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.runtime.Composable

/** The custom exercise form's own photo files (app-private storage). Both calls block: run them off the main thread. */
interface ExercisePhotoStore {
    /** Copies the image at the uri string into the app's exercise photo folder; returns the absolute path (null on failure). */
    fun copyIn(uri: String): String?

    /** Deletes the photo at [path]. Only deletes files this form created (inside the exercise photo folder). */
    fun delete(path: String)
}

@Composable
expect fun rememberExercisePhotoStore(): ExercisePhotoStore
