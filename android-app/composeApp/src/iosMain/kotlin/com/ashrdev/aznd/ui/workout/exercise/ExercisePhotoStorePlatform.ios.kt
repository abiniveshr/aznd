package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyIntoFolder
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.fileName
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.parentPath
import com.ashrdev.aznd.platform.pathFromUri

private const val PHOTO_DIR = "exercise_photos"

/** Copies the picked image (a `file:` uri or path) into `<dataDir>/exercise_photos/ex_<ms>.<ext>`; deletes only files in that folder. */
@Composable
actual fun rememberExercisePhotoStore(): ExercisePhotoStore {
    val dataDir = currentAppServices().files.dataDir
    return remember(dataDir) {
        val dir = joinPath(dataDir, PHOTO_DIR)
        object : ExercisePhotoStore {
            override fun copyIn(uri: String): String? {
                val source = pathFromUri(uri)?.takeIf { Fs.isFile(it) } ?: return null
                return copyIntoFolder(source, dir, "ex", cleanExtension(fileName(source)))
            }

            override fun delete(path: String) {
                if (parentPath(path) == dir.trimEnd('/')) Fs.delete(path)
            }
        }
    }
}
