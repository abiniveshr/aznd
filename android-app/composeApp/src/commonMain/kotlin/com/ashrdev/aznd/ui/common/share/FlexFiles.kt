package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap

// What Flex needs to hand a file it made to the rest of the system, and to show it small.

/** The uri that the share sheet, the gallery saver and the clipboard take for the file at [path] (Android: a FileProvider content uri; desktop: a file uri). */
expect fun flexShareUri(path: String): String

/**
 * The kept picture at [path] (PNG, JPG, or the first frame of an MP4) decoded with its longer side at most about [maxSide] pixels
 * (on Android subsampled by powers of two, so it can be up to twice that), for the grid. Null when it cannot be read. Call off the main thread.
 */
expect fun flexSavedThumbnail(path: String, maxSide: Int): ImageBitmap?
