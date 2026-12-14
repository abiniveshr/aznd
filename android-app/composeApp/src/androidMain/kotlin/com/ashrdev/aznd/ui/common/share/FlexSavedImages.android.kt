package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import com.ashrdev.aznd.ui.common.MediaFiles
import com.ashrdev.aznd.ui.common.PhotoStore
import java.io.File

// The Android side of FlexSavedImages: files as java.io.File, content uris through the FileProvider, thumbnails with BitmapFactory.

/** [FlexSavedImages.keep] for a caller with a context; returns the file. */
fun FlexSavedImages.keep(context: Context, bitmap: ImageBitmap): File? {
    FlexFonts.attach(context)
    return keep(bitmap)?.let(::File)
}

/** [FlexSavedImages.keepFile] for a caller with a context; returns the file. */
fun FlexSavedImages.keepFile(context: Context, source: File, from: FlexSavedSource? = null): File? {
    FlexFonts.attach(context)
    return keepFile(source.path, from)?.let(::File)
}

fun FlexSavedImages.sourceOf(file: File): FlexSavedSource? = sourceOf(file.path)

/** The kept cards, newest first. */
fun FlexSavedImages.list(context: Context): List<File> {
    FlexFonts.attach(context)
    return list().map(::File)
}

fun FlexSavedImages.delete(file: File) = delete(file.path)

/** A FileProvider uri for [file], for the share sheet or saving to the gallery. */
fun FlexSavedImages.uriOf(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, PhotoStore.authority(context), file)

/**
 * [file] decoded with its longer side at most about [maxSide] pixels (it is subsampled by powers of two, so it can
 * be up to twice that), for the grid. Null when it cannot be read. Call off the main thread.
 */
fun FlexSavedImages.thumbnail(file: File, maxSide: Int): ImageBitmap? = if (file.name.endsWith(".mp4")) {
    MediaFiles.videoFrameOfFile(file, maxSide)?.asImageBitmap()
} else runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (largest / (sample * 2) >= maxSide) sample *= 2
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()

actual fun flexSavedThumbnail(path: String, maxSide: Int): ImageBitmap? = FlexSavedImages.thumbnail(File(path), maxSide)

actual fun flexShareUri(path: String): String {
    val context = FlexFonts.appContext ?: error("Flex is not set up")
    return FlexSavedImages.uriOf(context, File(path)).toString()
}
