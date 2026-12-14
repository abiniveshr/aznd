package com.ashrdev.aznd.ui.workout.exercise

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.platform.nowMillis
import java.io.File

private const val PHOTO_DIR = "exercise_photos"

@Composable
actual fun rememberExercisePhotoStore(): ExercisePhotoStore {
    val context = LocalContext.current
    return remember(context) {
        object : ExercisePhotoStore {
            override fun copyIn(uri: String): String? = copyToPrivateStorage(context, Uri.parse(uri))
            override fun delete(path: String) = deletePrivatePhoto(context, path)
        }
    }
}

/** Copies the cropped image into filesDir/exercise_photos and returns the absolute path (null on failure). */
private fun copyToPrivateStorage(context: Context, uri: Uri): String? = runCatching {
    val dir = File(context.filesDir, PHOTO_DIR).apply { mkdirs() }
    val out = File(dir, "ex_${nowMillis()}.jpg")
    context.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().use { input.copyTo(it) }
    } ?: error("openInputStream returned null")
    out.absolutePath
}.getOrNull()

/** Only deletes files this form created. */
internal fun deletePrivatePhoto(context: Context, path: String) {
    val dir = File(context.filesDir, PHOTO_DIR)
    val f = File(path)
    if (f.parentFile?.absolutePath == dir.absolutePath) f.delete()
}
