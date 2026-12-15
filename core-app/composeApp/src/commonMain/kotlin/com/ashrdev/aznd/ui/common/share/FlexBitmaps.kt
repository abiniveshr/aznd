package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.platform.argbPixels
import com.ashrdev.aznd.platform.drawImageWithMatrix
import com.ashrdev.aznd.platform.imageBitmapFromArgb
import com.ashrdev.aznd.platform.scaledTo
import com.ashrdev.aznd.ui.theme.Affine
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The pictures a card needs, already loaded: the (blurred) background and every other image by uri
 * (streak logos, the photo block). The painter never loads anything itself.
 */
class FlexAssets(
    val background: ImageBitmap? = null,
    val images: Map<String, ImageBitmap> = emptyMap(),
    /** False while the pictures the card's blocks need are still loading (their sizes are not known yet). */
    val ready: Boolean = true
)

object FlexBitmaps {

    fun load(uri: String, maxDimension: Int): ImageBitmap? =
        runCatching { loadFlexPhoto(uri, maxDimension) }.getOrNull()

    private data class TurnKey(val src: ImageBitmap, val turns: Int, val flipH: Boolean)

    /** The last few turned pictures, so a card drawn again (a drag, a slider) does not rebuild them. */
    private val turnedCache = LruMap<TurnKey, ImageBitmap>(TURNED_KEPT)

    private const val TURNED_KEPT = 4

    /**
     * [src] turned [turns] quarter turns clockwise and then mirrored left to right when [flipH] (the mirror is the turned
     * picture's, so it always mirrors across the screen); [src] itself when neither applies. Cached by ([src], [turns],
     * [flipH]); the picture is never changed.
     */
    fun turned(src: ImageBitmap, turns: Int, flipH: Boolean): ImageBitmap {
        val q = turns.mod(4)
        if (q == 0 && !flipH) return src
        val key = TurnKey(src, q, flipH)
        synchronized(turnedCache) { turnedCache[key]?.let { return it } }
        var m = Affine.Identity
        if (q != 0) m = m.postRotate(q * 90f, src.width / 2f, src.height / 2f)
        val (w, h) = FlexCrop.turnedSize(src.width.toFloat(), src.height.toFloat(), q)
        val out = ImageBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        // Turning about the middle puts the picture half a side off when it is not square: move it to the corner.
        m = m.postTranslate((out.width - src.width) / 2f, (out.height - src.height) / 2f)
        if (flipH) m = m.postScale(-1f, 1f, out.width / 2f, out.height / 2f)
        Canvas(out).drawImageWithMatrix(src, m.toMatrix(), flexFilterPaint())
        synchronized(turnedCache) { turnedCache[key] = out }
        return out
    }

    /**
     * The matrix that draws a picture [bw] by [bh] (already turned) tilted [degrees] clockwise about its middle and zoomed by
     * [zoom] (see [FlexCrop.straightenCover]) in a frame of the same size.
     */
    internal fun tiltMatrix(bw: Float, bh: Float, degrees: Float, zoom: Float): Affine =
        Affine.Identity
            .postTranslate(-bw / 2f, -bh / 2f)
            .postScale(zoom, zoom)
            .postRotate(degrees)
            .postTranslate(bw / 2f, bh / 2f)

    /**
     * Cheap, good-looking blur: shrink the picture, box-blur the small one, stretch it back. [strength]
     * is 0..1; 0 returns [src] untouched.
     */
    fun blur(src: ImageBitmap, strength: Float): ImageBitmap {
        if (strength <= 0.01f) return src
        val factor = 1f + strength * 24f
        val w = (src.width / factor).toInt().coerceAtLeast(8)
        val h = (src.height / factor).toInt().coerceAtLeast(8)
        val small = boxBlur(src.scaledTo(w, h, true), radius = 2, passes = 2)
        return small.scaledTo(src.width, src.height, true)
    }

    private fun boxBlur(bmp: ImageBitmap, radius: Int, passes: Int): ImageBitmap {
        val w = bmp.width
        val h = bmp.height
        val a = bmp.argbPixels()
        val b = IntArray(w * h)
        repeat(passes) {
            blurPass(a, b, w, h, radius, horizontal = true)
            blurPass(b, a, w, h, radius, horizontal = false)
        }
        return imageBitmapFromArgb(a, w, h)
    }

    /** One sliding-window pass along every row (horizontal) or column, clamping at the edges. */
    private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val stride = if (horizontal) 1 else w
        val count = 2 * r + 1
        for (l in 0 until lines) {
            val base = if (horizontal) l * w else l
            var sa = 0
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -r..r) {
                val p = src[base + k.coerceIn(0, len - 1) * stride]
                sa += p ushr 24
                sr += (p shr 16) and 0xFF
                sg += (p shr 8) and 0xFF
                sb += p and 0xFF
            }
            for (i in 0 until len) {
                dst[base + i * stride] = ((sa / count) shl 24) or ((sr / count) shl 16) or ((sg / count) shl 8) or (sb / count)
                val add = src[base + (i + r + 1).coerceIn(0, len - 1) * stride]
                val sub = src[base + (i - r).coerceIn(0, len - 1) * stride]
                sa += (add ushr 24) - (sub ushr 24)
                sr += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                sg += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                sb += (add and 0xFF) - (sub and 0xFF)
            }
        }
    }
}

/** Every image uri the card currently needs besides its background. */
// Each card reads its own part of the content (FlexContent.forBlock).
internal fun flexNeededImages(spec: FlexSpec?, content: FlexContent?): Set<String> {
    if (spec == null || content == null) return emptySet()
    val out = LinkedHashSet<String>()
    for (b in spec.blocks) {
        if (!b.enabled) continue
        val own = content.forBlock(b.id)
        when (b.type) {
            FlexBlockType.STREAKS -> own.streaks.forEach { s -> s.logoUri?.let { out += it } }
            FlexBlockType.PHOTO -> {
                if (!b.isEmptyPhoto()) (b.keys?.firstOrNull() ?: own.photoUri)?.let { out += it }
                // A photo inside a Before / after card also shows its before side's picture.
                if (b.parent != 0) {
                    content.beforeFor(b.id)?.photoUri?.let { out += it }
                    // and the pictures of the earlier points of a timeline
                    for (k in 2 until FLEX_POINTS_MAX) content.pointFor(b.id, k)?.photoUri?.let { out += it }
                }
            }
            FlexBlockType.MODEL -> own.modelUri?.let { out += it }
            else -> {}
        }
    }
    return out
}

/** Loads (off the main thread) and caches what [spec] needs; updates as the spec changes. */
@Composable
fun rememberFlexAssets(spec: FlexSpec?, content: FlexContent?): FlexAssets {
    rememberFlexEnv()
    val style = spec?.style

    val bgUri = if (style?.bgMode == FlexBgMode.PHOTO) style.photoUri ?: content?.photoUri else null
    val raw = produceState<ImageBitmap?>(null, bgUri) {
        value = bgUri?.let { uri -> withContext(Dispatchers.IO) { FlexBitmaps.load(uri, 1400) } }
    }.value

    val blurStep = ((style?.photoBlur ?: 0f) * 20f).roundToInt()
    val background = produceState<ImageBitmap?>(raw, raw, blurStep) {
        val src = raw
        value = if (src == null) null else withContext(Dispatchers.Default) { FlexBitmaps.blur(src, blurStep / 20f) }
    }.value

    val needed = remember(spec?.blocks, content) { flexNeededImages(spec, content) }
    // Remembers which uris it loaded, so the assets can say when the pictures for the current blocks are in.
    val loaded = produceState<Pair<Set<String>, Map<String, ImageBitmap>>?>(null, needed) {
        value = needed to withContext(Dispatchers.IO) {
            needed.mapNotNull { uri -> FlexBitmaps.load(uri, 720)?.let { uri to it } }.toMap()
        }
    }.value
    val images = loaded?.second ?: emptyMap()
    val ready = spec != null && content != null && loaded?.first == needed

    return remember(background, images, ready) { FlexAssets(background, images, ready) }
}

/**
 * [rememberFlexAssets] without composition: loads (blocking, call it off the main thread) the background and
 * the pictures [spec] needs, the way rememberFlexAssets does, so a card can be rendered from a coroutine.
 */
internal fun loadFlexAssets(
    spec: FlexSpec,
    content: FlexContent,
    backgroundMax: Int = 1400,
    imageMax: Int = 720
): FlexAssets {
    val style = spec.style
    val bgUri = if (style.bgMode == FlexBgMode.PHOTO) style.photoUri ?: content.photoUri else null
    val raw = bgUri?.let { FlexBitmaps.load(it, backgroundMax) }
    val background = raw?.let { FlexBitmaps.blur(it, (style.photoBlur * 20f).toInt() / 20f) }

    val needed = flexNeededImages(spec, content)
    val images = needed.mapNotNull { uri -> FlexBitmaps.load(uri, imageMax)?.let { uri to it } }.toMap()
    return FlexAssets(background, images, ready = true)
}
