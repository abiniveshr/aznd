package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import com.ashrdev.aznd.ui.common.PhotoStore

actual fun loadFlexPhoto(uri: String, maxDimension: Int): ImageBitmap? {
    val context = FlexFonts.appContext ?: return null
    return runCatching { PhotoStore.loadBitmap(context, uri.toUri(), maxDimension)?.asImageBitmap() }.getOrNull()
}
