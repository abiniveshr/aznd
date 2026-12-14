package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.pathFromUri
import com.ashrdev.aznd.platform.scaledTo

/** Reads a photo (PNG/JPEG/WebP, and HEIC through the system decoder); a video's first frame is not read on iOS (null). */
actual fun loadFlexPhoto(uri: String, maxDimension: Int): ImageBitmap? = runCatching {
    val path = pathFromUri(uri)?.takeIf { Fs.isFile(it) } ?: return@runCatching null
    val image = decodeImage(Fs.readBytes(path) ?: return@runCatching null) ?: return@runCatching null
    val longest = maxOf(image.width, image.height)
    if (longest <= maxDimension) image
    else {
        val k = maxDimension.toFloat() / longest
        image.scaledTo((image.width * k).toInt().coerceAtLeast(1), (image.height * k).toInt().coerceAtLeast(1), true)
    }
}.getOrNull()
