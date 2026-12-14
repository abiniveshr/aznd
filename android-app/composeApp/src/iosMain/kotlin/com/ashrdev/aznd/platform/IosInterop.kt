package com.ashrdev.aznd.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.posix.memcpy

// Small helpers the iOS actuals share: NSData <-> ByteArray, uri strings <-> paths.

@OptIn(ExperimentalForeignApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

/** The absolute path a uri string points at: `file:` uris (percent-decoded) and plain absolute paths. Null for anything else. */
internal fun pathFromUri(uri: String?): String? {
    val raw = uri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when {
        raw.startsWith("file:", ignoreCase = true) -> NSURL.URLWithString(raw)?.path
        raw.startsWith("/") -> raw
        else -> null
    }
}

/** `file:///absolute/path` for [path], percent-encoded (Application Support has a space in its name). */
internal fun fileUri(path: String): String = NSURL.fileURLWithPath(path).absoluteString ?: ("file://$path")

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "3gp", "mkv")

/** The lower-case extension of [name] when it is one of [allowed], else [fallback]. */
internal fun cleanExtension(name: String, allowed: Set<String> = IMAGE_EXTENSIONS, fallback: String = "jpg"): String =
    name.substringAfterLast('.', "").lowercase().takeIf { it in allowed } ?: fallback

internal fun videoExtension(name: String): String = cleanExtension(name, VIDEO_EXTENSIONS, "mp4")

/** The name part of a path. */
internal fun fileName(path: String): String = path.trimEnd('/').substringAfterLast('/')

/** The folder part of a path (no trailing slash), "" when there is none. */
internal fun parentPath(path: String): String = path.trimEnd('/').substringBeforeLast('/', "")

/**
 * Copies the file at [source] into [dir] (created when missing) as `<prefix>_<now>.<ext>`; returns the new path, or null when it
 * can't be read or is empty. Blocking: call off the main thread.
 */
internal fun copyIntoFolder(source: String, dir: String, prefix: String, ext: String): String? = runCatching {
    Fs.mkdirs(dir)
    var target = joinPath(dir, "${prefix}_${nowMillis()}.$ext")
    var n = 1
    while (Fs.exists(target)) target = joinPath(dir, "${prefix}_${nowMillis()}_${n++}.$ext")
    val bytes = Fs.readBytes(source)
    if (bytes == null || bytes.isEmpty() || !Fs.writeBytes(target, bytes)) error("empty file")
    target
}.getOrNull()
