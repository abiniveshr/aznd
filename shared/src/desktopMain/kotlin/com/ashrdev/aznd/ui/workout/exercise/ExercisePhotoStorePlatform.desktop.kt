package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyIntoFolder
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.fileFromUri
import java.io.File

private const val PHOTO_DIR = "exercise_photos"

/** Copies the picked image (a `file:` uri or path) into `<dataDir>/exercise_photos/ex_<ms>.<ext>`; deletes only files in that folder. */
@Composable
actual fun rememberExercisePhotoStore(): ExercisePhotoStore {
    val dataDir = currentAppServices().files.dataDir
    return remember(dataDir) {
        val dir = File(dataDir, PHOTO_DIR)
        object : ExercisePhotoStore {
            override fun copyIn(uri: String): String? {
                val source = fileFromUri(uri)?.takeIf { it.isFile } ?: return null
                return copyIntoFolder(source, dir, "ex", cleanExtension(source.name))?.absolutePath
            }

            override fun delete(path: String) {
                val f = File(path)
                if (f.parentFile?.absolutePath == dir.absolutePath) f.delete()
            }
        }
    }
}
