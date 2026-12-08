package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.ashrdev.aznd.ui.common.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The pictures a card needs, already loaded: the (blurred) background and every other image by uri
 * (streak logos, the photo block). The painter never loads anything itself.
 */
class FlexAssets(
    val background: Bitmap? = null,
    val images: Map<String, Bitmap> = emptyMap(),
    /** False while the pictures the card's blocks need are still loading (their sizes are not known yet). */
    val ready: Boolean = true
)

object FlexBitmaps {

    fun load(context: Context, uri: String, maxDimension: Int): Bitmap? =
        runCatching { PhotoStore.loadBitmap(context, uri.toUri(), maxDimension) }.getOrNull()

    private data class TurnKey(val src: Bitmap, val turns: Int, val flipH: Boolean)

    /** The last few turned pictures, so a card drawn again (a drag, a slider) does not rebuild them. */
    private val turnedCache = object : LinkedHashMap<TurnKey, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TurnKey, Bitmap>?): Boolean = size > TURNED_KEPT
    }

    private const val TURNED_KEPT = 4

    /**
     * [src] turned [turns] quarter turns clockwise and then mirrored left to right when [flipH] (the mirror is the turned
     * picture's, so it always mirrors across the screen); [src] itself when neither applies. Cached by ([src], [turns],
     * [flipH]); the picture is never changed.
     */
    fun turned(src: Bitmap, turns: Int, flipH: Boolean): Bitmap {
        val q = Math.floorMod(turns, 4)
        if (q == 0 && !flipH) return src
        val key = TurnKey(src, q, flipH)
        synchronized(turnedCache) { turnedCache[key]?.let { return it } }
        val m = Matrix()
        if (q != 0) m.postRotate(q * 90f, src.width / 2f, src.height / 2f)
        val (w, h) = FlexCrop.turnedSize(src.width.toFloat(), src.height.toFloat(), q)
        val out = Bitmap.createBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        // Turning about the middle puts the picture half a side off when it is not square: move it to the corner.
        m.postTranslate((out.width - src.width) / 2f, (out.height - src.height) / 2f)
        if (flipH) m.postScale(-1f, 1f, out.width / 2f, out.height / 2f)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        synchronized(turnedCache) { turnedCache[key] = out }
        return out
    }

    /**
     * The matrix that draws a picture [bw] by [bh] (already turned) tilted [degrees] clockwise about its middle and zoomed by
     * [zoom] (see [FlexCrop.straightenCover]) in a frame of the same size.
     */
    internal fun tiltMatrix(bw: Float, bh: Float, degrees: Float, zoom: Float, out: Matrix = Matrix()): Matrix {
        out.reset()
        out.postTranslate(-bw / 2f, -bh / 2f)
        out.postScale(zoom, zoom)
        out.postRotate(degrees)
        out.postTranslate(bw / 2f, bh / 2f)
        return out
    }

    /**
     * Cheap, good-looking blur: shrink the picture, box-blur the small one, stretch it back. [strength]
     * is 0..1; 0 returns [src] untouched.
     */
    fun blur(src: Bitmap, strength: Float): Bitmap {
        if (strength <= 0.01f) return src
        val factor = 1f + strength * 24f
        val w = (src.width / factor).toInt().coerceAtLeast(8)
        val h = (src.height / factor).toInt().coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        boxBlur(small, radius = 2, passes = 2)
        return Bitmap.createScaledBitmap(small, src.width, src.height, true)
    }

    private fun boxBlur(bmp: Bitmap, radius: Int, passes: Int) {
        val w = bmp.width
        val h = bmp.height
        val a = IntArray(w * h)
        val b = IntArray(w * h)
        bmp.getPixels(a, 0, w, 0, 0, w, h)
        repeat(passes) {
            blurPass(a, b, w, h, radius, horizontal = true)
            blurPass(b, a, w, h, radius, horizontal = false)
        }
        bmp.setPixels(a, 0, w, 0, 0, w, h)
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
    val context = LocalContext.current
    remember(context) { FlexFonts.attach(context) }
    val style = spec?.style

    val bgUri = if (style?.bgMode == FlexBgMode.PHOTO) style.photoUri ?: content?.photoUri else null
    val raw = produceState<Bitmap?>(null, bgUri) {
        value = bgUri?.let { uri -> withContext(Dispatchers.IO) { FlexBitmaps.load(context, uri, 1400) } }
    }.value

    val blurStep = ((style?.photoBlur ?: 0f) * 20f).roundToInt()
    val background = produceState<Bitmap?>(raw, raw, blurStep) {
        val src = raw
        value = if (src == null) null else withContext(Dispatchers.Default) { FlexBitmaps.blur(src, blurStep / 20f) }
    }.value

    val needed = remember(spec?.blocks, content) { flexNeededImages(spec, content) }
    // Remembers which uris it loaded, so the assets can say when the pictures for the current blocks are in.
    val loaded = produceState<Pair<Set<String>, Map<String, Bitmap>>?>(null, needed) {
        value = needed to withContext(Dispatchers.IO) {
            needed.mapNotNull { uri -> FlexBitmaps.load(context, uri, 720)?.let { uri to it } }.toMap()
        }
    }.value
    val images = loaded?.second ?: emptyMap()
    val ready = spec != null && content != null && loaded?.first == needed

    return remember(background, images, ready) { FlexAssets(background, images, ready) }
}
