package com.ashrdev.aznd.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import kotlinx.coroutines.CancellationException
import java.io.File
import java.net.URI

// Small helpers the desktop actuals share: uri strings <-> files, copying a picked file into app storage, FileKit picking.

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "3gp", "mkv")

/** The file a uri string points at: `file:` uris and plain absolute paths. Null for anything else (content://, http://, ...). */
internal fun fileFromUri(uri: String?): File? {
    val raw = uri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching {
        when {
            raw.startsWith("file:", ignoreCase = true) -> File(URI(raw))
            raw.startsWith("/") -> File(raw)
            else -> null
        }
    }.getOrNull()
}

/** `file:///absolute/path` for [file] (the form the app stores and the photo decoder reads back). */
internal fun fileUri(file: File): String {
    val s = file.absoluteFile.toURI().toString()
    return if (s.startsWith("file:/") && !s.startsWith("file://")) "file://" + s.removePrefix("file:") else s
}

/** The lower-case extension of [name] when it is one of [allowed], else [fallback]. */
internal fun cleanExtension(name: String, allowed: Set<String> = IMAGE_EXTENSIONS, fallback: String = "jpg"): String =
    name.substringAfterLast('.', "").lowercase().takeIf { it in allowed } ?: fallback

internal fun videoExtension(name: String): String = cleanExtension(name, VIDEO_EXTENSIONS, "mp4")

/**
 * Copies [source] into [dir] (created when missing) as `<prefix>_<now>.<ext>`; returns the new file, or null when it can't
 * be read or is empty. Blocking: call off the main thread.
 */
internal fun copyIntoFolder(source: File, dir: File, prefix: String, ext: String): File? = runCatching {
    dir.mkdirs()
    var target = File(dir, "${prefix}_${nowMillis()}.$ext")
    var n = 1
    while (target.exists()) target = File(dir, "${prefix}_${nowMillis()}_${n++}.$ext")
    source.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
    if (target.length() == 0L) {
        target.delete()
        error("empty file")
    }
    target
}.getOrNull()

/** Opens FileKit's native chooser for [type]; the chosen file, or null if cancelled or the dialog could not open. */
internal suspend fun pickFile(type: FileKitType): File? = try {
    FileKit.openFilePicker(type = type)?.file
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    System.err.println("aznd: file dialog failed: $e")
    null
}
