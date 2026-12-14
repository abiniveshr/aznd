package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Where a photo is: [loading] until the decode finishes, then either a [bitmap] or (loading false,
 * bitmap null) a failed decode.
 */
@Immutable
class PhotoLoad internal constructor(val bitmap: ImageBitmap?, val loading: Boolean)

/** The photo at [uri] decoded to at most [maxDimension] px, or null while it loads or if it can't be read. */
@Composable
expect fun rememberPhotoBitmap(uri: String?, maxDimension: Int): ImageBitmap?

/** Like [rememberPhotoBitmap], but tells a photo that is still loading from one that failed. */
@Composable
expect fun rememberPhotoLoad(uri: String?, maxDimension: Int): PhotoLoad

/**
 * A square-ish thumbnail of the file at [path], down-sampled so neither side drops below [targetPx].
 * Null while it loads or if the file can't be read.
 */
@Composable
expect fun rememberFileThumb(path: String?, targetPx: Int): ImageBitmap?
