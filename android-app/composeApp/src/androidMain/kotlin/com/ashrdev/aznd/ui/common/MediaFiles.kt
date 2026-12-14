package com.ashrdev.aznd.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.ashrdev.aznd.platform.nowMillis
import java.io.File

/**
 * Photos and videos the app keeps (set media, the workout's own photo or video). Everything lives
 * in filesDir/session_photos, which file_paths.xml already shares through the FileProvider, so no
 * resource change is needed. Videos are always stored as .mp4 and photos as .jpg: the extension is
 * how a stored URI tells a video from a photo ([isVideo]).
 */
object MediaFiles {
    private const val DIR = "session_photos"

    /** True for a URI this app stored as a video (by its extension). */
    fun isVideo(uri: String?): Boolean {
        val u = uri ?: return false
        val path = u.substringBefore('?').lowercase()
        return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".3gp") || path.endsWith(".mkv")
    }

    /** A new empty file and its content:// URI, e.g. for the camera to write into. */
    fun newFile(context: Context, video: Boolean, prefix: String = "media"): Pair<File, Uri> {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, "${prefix}_${nowMillis()}.${if (video) "mp4" else "jpg"}")
        return file to FileProvider.getUriForFile(context, PhotoStore.authority(context), file)
    }

    /**
     * Copies a picked photo / video (gallery or files URI, which may stop being readable later) into
     * app storage. Returns our own URI, or null if it couldn't be read. Blocking: call off the main thread.
     */
    fun copyIn(context: Context, source: Uri, video: Boolean, prefix: String = "media"): Uri? = runCatching {
        val (file, uri) = newFile(context, video, prefix)
        context.contentResolver.openInputStream(source)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: error("no input stream")
        if (file.length() == 0L) {
            file.delete()
            error("empty file")
        }
        uri
    }.getOrNull()

    /** Whether a picked URI is a video, from the resolver's MIME type. */
    fun pickedIsVideo(context: Context, uri: Uri): Boolean =
        context.contentResolver.getType(uri)?.startsWith("video/") == true

    /** [videoFrame] for a file on disk (the Flex Saved page's exported videos). */
    fun videoFrameOfFile(file: File, maxDimension: Int): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@runCatching null
            val largest = maxOf(frame.width, frame.height)
            if (largest <= maxDimension) frame
            else {
                val scale = maxDimension.toFloat() / largest
                Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
            }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    /** A frame from the start of a video, scaled so its longer side is at most [maxDimension]. Blocking. */
    fun videoFrame(context: Context, uri: Uri, maxDimension: Int): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxDimension, maxDimension)
            } else {
                retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return@runCatching null
            val largest = maxOf(frame.width, frame.height)
            if (largest <= maxDimension) {
                frame
            } else {
                val scale = maxDimension.toFloat() / largest
                Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
            }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()
}
