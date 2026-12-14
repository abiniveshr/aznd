package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.fileFromUri
import com.ashrdev.aznd.platform.scaledTo

actual fun loadFlexPhoto(uri: String, maxDimension: Int): ImageBitmap? = runCatching {
    val file = fileFromUri(uri)?.takeIf { it.isFile } ?: return@runCatching null
    val image = decodeImage(file.readBytes()) ?: return@runCatching null
    val longest = maxOf(image.width, image.height)
    if (longest <= maxDimension) image
    else {
        val k = maxDimension.toFloat() / longest
        image.scaledTo((image.width * k).toInt().coerceAtLeast(1), (image.height * k).toInt().coerceAtLeast(1), true)
    }
}.getOrNull()
