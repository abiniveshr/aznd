package com.ashrdev.aznd.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitCameraType
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openCameraPicker
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

// FileKit (PHPicker / UIDocumentPicker) wrappers the iOS pickers share. A picked file may live in a temporary or
// security-scoped place, so callers copy it into the app's own folder straight away.

/** Opens the system chooser for [type]; the chosen file, or null if cancelled or it could not open. */
internal suspend fun pickFile(type: FileKitType): PlatformFile? = try {
    FileKit.openFilePicker(type = type)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    println("aznd: file dialog failed: $e")
    null
}

/** Copies [source] into [dir] as `<prefix>_<now>.<ext>` and returns the new absolute path, or null when it can't be read. */
internal suspend fun copyPickedInto(source: PlatformFile, dir: String, prefix: String, ext: String): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val bytes = source.readBytes()
            Fs.mkdirs(dir)
            var target = joinPath(dir, "${prefix}_${nowMillis()}.$ext")
            var n = 1
            while (Fs.isFile(target)) target = joinPath(dir, "${prefix}_${nowMillis()}_${n++}.$ext")
            if (bytes.isEmpty() || !Fs.writeBytes(target, bytes)) null else target
        }.getOrNull()
    }

/** The file name of a picked file. */
internal fun PlatformFile.pickedName(): String = name

/** Opens the system camera for a photo; the captured file, or null if cancelled or there is no camera (the simulator). */
internal suspend fun pickCameraPhoto(): PlatformFile? = try {
    FileKit.openCameraPicker(type = FileKitCameraType.Photo)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    println("aznd: camera failed: $e")
    null
}
