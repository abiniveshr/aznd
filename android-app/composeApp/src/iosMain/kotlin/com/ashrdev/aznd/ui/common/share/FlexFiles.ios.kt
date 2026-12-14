package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.scaledTo

/** A percent-encoded `file:///` uri, which the share sheet, clipboard and photo-library savers all read. */
actual fun flexShareUri(path: String): String = fileUri(path)

actual fun flexSavedThumbnail(path: String, maxSide: Int): ImageBitmap? {
    if (path.endsWith(".mp4")) return null
    return runCatching {
        val image = decodeImage(Fs.readBytes(path) ?: return null) ?: return null
        val longest = maxOf(image.width, image.height)
        if (longest <= maxSide) image else {
            val k = maxSide.toFloat() / longest
            image.scaledTo((image.width * k).toInt().coerceAtLeast(1), (image.height * k).toInt().coerceAtLeast(1), true)
        }
    }.getOrNull()
}
