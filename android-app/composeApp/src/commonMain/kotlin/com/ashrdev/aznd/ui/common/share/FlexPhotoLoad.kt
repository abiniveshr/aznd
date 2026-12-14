package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap

/**
 * The picture at [uri] (a photo, or the first frame of a video) decoded to at most [maxDimension] pixels on its longer side, or
 * null when it cannot be read. Blocking: call it off the main thread.
 */
expect fun loadFlexPhoto(uri: String, maxDimension: Int): ImageBitmap?
