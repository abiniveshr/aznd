package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.ashrdev.aznd.platform.fileFromUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedOrigin
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File

private val PhotoLoading = PhotoLoad(null, true)
private val PhotoFailed = PhotoLoad(null, false)

/**
 * One cache for every photo shown in the UI, bounded by bytes (least recently used goes first). Photo files are never
 * rewritten (each pick gets a new timestamped name), so an entry never goes stale. Failed decodes are not kept.
 */
private object PhotoBitmaps {
    private const val MAX_BYTES = 96L * 1024 * 1024

    private val map = LinkedHashMap<String, ImageBitmap>(32, 0.75f, true)
    private var bytes = 0L

    private fun sizeOf(b: ImageBitmap) = b.width.toLong() * b.height * 4

    @Synchronized
    fun peek(key: String): ImageBitmap? = map[key]

    @Synchronized
    fun put(key: String, bitmap: ImageBitmap) {
        map.put(key, bitmap)?.let { bytes -= sizeOf(it) }
        bytes += sizeOf(bitmap)
        val it = map.entries.iterator()
        while (bytes > MAX_BYTES && map.size > 1 && it.hasNext()) {
            val e = it.next()
            if (e.key == key) continue
            bytes -= sizeOf(e.value)
            it.remove()
        }
    }

    fun decodeAndKeep(key: String, decode: () -> ImageBitmap?): ImageBitmap? {
        peek(key)?.let { return it }
        val bitmap = decode() ?: return null
        put(key, bitmap)
        return bitmap
    }
}

/**
 * Decodes [file] with Skia. [scaleFor] gets the upright size and returns the scale (<= 1) to draw at, so a big photo is
 * shrunk once, here, and the full-size pixels are dropped. The EXIF orientation is applied. Blocking.
 */
private fun decode(file: File, scaleFor: (width: Int, height: Int) -> Float): ImageBitmap? = runCatching {
    if (!file.isFile) return@runCatching null
    val bytes = file.readBytes()
    val image = Image.makeFromEncoded(bytes)
    val origin = runCatching {
        val codec = Codec.makeFromData(Data.makeFromBytes(bytes))
        try { codec.encodedOrigin } finally { codec.close() }
    }.getOrDefault(EncodedOrigin.TOP_LEFT)
    val upright = origin != EncodedOrigin.TOP_LEFT && origin != EncodedOrigin.UNUSED
    val swap = upright && origin.swapsWidthHeight()
    val uw = if (swap) image.height else image.width
    val uh = if (swap) image.width else image.height
    val scale = scaleFor(uw, uh).coerceIn(0.001f, 1f)
    if (scale >= 1f && !upright) return@runCatching image.toComposeImageBitmap()
    val tw = (uw * scale).toInt().coerceAtLeast(1)
    val th = (uh * scale).toInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(tw, th)
    try {
        val canvas = surface.canvas
        canvas.scale(scale, scale)
        if (upright) canvas.concat(origin.toMatrix(image.width, image.height))
        val src = Rect.makeWH(image.width.toFloat(), image.height.toFloat())
        canvas.drawImageRect(image, src, src, FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
        surface.makeImageSnapshot().toComposeImageBitmap()
    } finally {
        surface.close()
        image.close()
    }
}.getOrNull()

/** The photo at [uri] decoded to at most [maxDimension] px, or null while it loads or if it can't be read. */
@Composable
actual fun rememberPhotoBitmap(uri: String?, maxDimension: Int): ImageBitmap? =
    rememberPhotoLoad(uri, maxDimension).bitmap

/** Like [rememberPhotoBitmap], but tells a photo that is still loading from one that failed. Reads `file:` uris and absolute paths. */
@Composable
actual fun rememberPhotoLoad(uri: String?, maxDimension: Int): PhotoLoad {
    val key = uri?.let { "u:$maxDimension:$it" }
    return rememberCachedLoad(key) {
        val file = fileFromUri(uri) ?: return@rememberCachedLoad null
        decode(file) { w, h -> maxDimension.toFloat() / maxOf(w, h).coerceAtLeast(1) }
    }
}

/** A thumbnail of the file at [path] whose shorter side is [targetPx] (never enlarged). */
@Composable
actual fun rememberFileThumb(path: String?, targetPx: Int): ImageBitmap? {
    val key = path?.let { "f:$targetPx:$it" }
    return rememberCachedLoad(key) {
        decode(File(path!!)) { w, h -> targetPx.toFloat() / minOf(w, h).coerceAtLeast(1) }
    }.bitmap
}

@Composable
private fun rememberCachedLoad(key: String?, decodeIt: () -> ImageBitmap?): PhotoLoad {
    // A cache hit is ready in the first composition, so a photo that comes back into view never flashes empty.
    var load by remember(key) {
        mutableStateOf(
            when {
                key == null -> PhotoFailed
                else -> PhotoBitmaps.peek(key)?.let { PhotoLoad(it, false) } ?: PhotoLoading
            }
        )
    }
    LaunchedEffect(key) {
        if (key == null || !load.loading) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) { PhotoBitmaps.decodeAndKeep(key, decodeIt) }
        load = if (bitmap != null) PhotoLoad(bitmap, false) else PhotoFailed
    }
    return load
}
