package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.Color
import com.ashrdev.aznd.platform.AColor
import com.ashrdev.aznd.platform.JavaRandom
import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.platform.argbPixels
import com.ashrdev.aznd.platform.drawImageInRect
import com.ashrdev.aznd.platform.imageBitmapFromArgb
import com.ashrdev.aznd.platform.withLocalMatrix
import com.ashrdev.aznd.ui.theme.Affine
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * Draws a [FlexPhotoAdjust] on a picture, the same way for the preview, the saved image and the video (they all draw through the
 * poster painter, which calls [baked] for the pixels and [drawOver] for the vignette and the grain):
 *  - light and colour (brightness, contrast, saturation, warmth, tint, fade) are one colour matrix; highlights and shadows are a
 *    per-pixel lift by how bright each pixel is. Both are built once per picture and look and kept ([baked]), so drawing a frame costs a
 *    plain bitmap draw;
 *  - the vignette is a radial gradient over the picture's frame, the grain a small seeded noise tile repeated over it: neither changes
 *    the pixels, and neither depends on the picture's size, so a bigger saved image looks the same.
 * Highlight protection under a vignette is approximated: that share of it is drawn in the Overlay mode, which leaves white as it is.
 */
internal object FlexPhotoFx {

    private data class BakeKey(val src: ImageBitmap, val adjust: FlexPhotoAdjust)

    /** The last few adjusted pictures, so a card drawn again (a drag, another slider) does not rebuild them. */
    private val cache = LruMap<BakeKey, ImageBitmap>(BAKED_KEPT)

    private const val BAKED_KEPT = 6

    /** [src] with the light, colour, highlights and shadows of [adjust] in its pixels; [src] itself when it has none. Never changes [src]. */
    fun baked(src: ImageBitmap, adjust: FlexPhotoAdjust?): ImageBitmap {
        if (adjust == null || !(adjust.hasColour || adjust.hasTone)) return src
        val key = BakeKey(src, adjust.pixels())
        synchronized(cache) { cache[key]?.let { return it } }
        val drawn = ImageBitmap(src.width.coerceAtLeast(1), src.height.coerceAtLeast(1))
        val paint = flexFilterPaint()
        if (adjust.hasColour) paint.colorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(colourMatrix(adjust).a))
        Canvas(drawn).drawImage(src, Offset.Zero, paint)
        val out = if (adjust.hasTone) liftTones(drawn, adjust.highlights, adjust.shadows) else drawn
        synchronized(cache) { cache[key] = out }
        return out
    }

    /** The colour matrix of the colour numbers of [a]: saturation, then warmth and tint, then contrast, brightness and fade. */
    internal fun colourMatrix(a: FlexPhotoAdjust): Cm {
        val m = Cm()
        val sat = ((1f + a.saturation) * (1f - 0.25f * a.fade)).coerceAtLeast(0f)
        m.setSaturation(sat)
        // Warmth pushes red up and blue down (and the other way); tint moves green against red and blue.
        val sr = 1f + 0.18f * a.warmth + 0.05f * a.tint
        val sg = 1f - 0.10f * a.tint
        val sb = 1f - 0.18f * a.warmth + 0.05f * a.tint
        m.postConcat(scaleTranslate(sr, sg, sb, 0f))
        val c = (1f + a.contrast).coerceIn(0f, 2f)
        m.postConcat(scaleTranslate(c, c, c, 128f * (1f - c)))
        m.postConcat(scaleTranslate(1f, 1f, 1f, a.brightness * 70f))
        // Fade: the blacks rise to a soft grey and the whites come down a little.
        val f = a.fade.coerceIn(0f, 1f)
        m.postConcat(scaleTranslate(1f - 0.22f * f, 1f - 0.22f * f, 1f - 0.22f * f, 255f * 0.2f * f))
        return m
    }

    /** android.graphics.ColorMatrix: 4 by 5 numbers, with the same saturation and post-concatenation. */
    internal class Cm(val a: FloatArray = FloatArray(20).also { it[0] = 1f; it[6] = 1f; it[12] = 1f; it[18] = 1f }) {
        fun setSaturation(sat: Float) {
            a.fill(0f)
            a[18] = 1f
            val invSat = 1 - sat
            val r = 0.213f * invSat
            val g = 0.715f * invSat
            val b = 0.072f * invSat
            a[0] = r + sat; a[1] = g; a[2] = b
            a[5] = r; a[6] = g + sat; a[7] = b
            a[10] = r; a[11] = g; a[12] = b + sat
        }

        /** This, then [post] (this becomes post * this). */
        fun postConcat(post: Cm) {
            val x = post.a
            val y = a
            val tmp = FloatArray(20)
            var j = 0
            while (j < 20) {
                tmp[j + 0] = x[j + 0] * y[0] + x[j + 1] * y[5] + x[j + 2] * y[10] + x[j + 3] * y[15]
                tmp[j + 1] = x[j + 0] * y[1] + x[j + 1] * y[6] + x[j + 2] * y[11] + x[j + 3] * y[16]
                tmp[j + 2] = x[j + 0] * y[2] + x[j + 1] * y[7] + x[j + 2] * y[12] + x[j + 3] * y[17]
                tmp[j + 3] = x[j + 0] * y[3] + x[j + 1] * y[8] + x[j + 2] * y[13] + x[j + 3] * y[18]
                tmp[j + 4] = x[j + 0] * y[4] + x[j + 1] * y[9] + x[j + 2] * y[14] + x[j + 3] * y[19] + x[j + 4]
                j += 5
            }
            tmp.copyInto(a)
        }
    }

    private fun scaleTranslate(r: Float, g: Float, b: Float, t: Float): Cm = Cm(
        floatArrayOf(
            r, 0f, 0f, 0f, t,
            0f, g, 0f, 0f, t,
            0f, 0f, b, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    )

    /** Lifts the dark pixels by [shadows] and the bright ones by [highlights] (each -1..1), most where the pixel is the darkest or the brightest. */
    private fun liftTones(bmp: ImageBitmap, highlights: Float, shadows: Float): ImageBitmap {
        val w = bmp.width
        val h = bmp.height
        val px = bmp.argbPixels()
        for (i in px.indices) {
            val p = px[i]
            val r = AColor.red(p)
            val g = AColor.green(p)
            val b = AColor.blue(p)
            val l = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val dark = (1f - l) * (1f - l)
            val d = (shadows * dark + highlights * l * l) * 0.35f * 255f
            if (d == 0f) continue
            px[i] = AColor.argb(
                AColor.alpha(p), (r + d).roundToInt().coerceIn(0, 255), (g + d).roundToInt().coerceIn(0, 255), (b + d).roundToInt().coerceIn(0, 255)
            )
        }
        return imageBitmapFromArgb(px, w, h)
    }

    /** Draws the vignette and the grain of [adjust] over [dst] on [canvas] (the caller has clipped to the picture's shape). */
    fun drawOver(canvas: Canvas, dst: Rect, adjust: FlexPhotoAdjust?) {
        if (adjust == null || dst.width <= 0f || dst.height <= 0f) return
        if (adjust.hasVignette) drawVignette(canvas, dst, adjust)
        if (adjust.hasGrain) drawGrain(canvas, dst, adjust)
    }

    private fun drawVignette(canvas: Canvas, dst: Rect, a: FlexPhotoAdjust) {
        val w = dst.width
        val h = dst.height
        // The oval the vignette follows: the frame's own shape, or a circle (roundness 1), or longer than the frame (roundness -1);
        // sized so that its edge (1) is at the corners.
        val frame = w / h
        val round = a.vignetteRound.coerceIn(-1f, 1f)
        val shape = if (round >= 0f) frame + (1f - frame) * round else frame.pow(1f - 0.5f * round)
        val ry = sqrt((w / 2f / shape).pow(2) + (h / 2f).pow(2))
        val rx = shape * ry
        val start = 0.15f + 0.75f * a.vignetteSize.coerceIn(0f, 1f)
        val end = (start + (1f - start) * (0.25f + 0.75f * a.vignetteFeather.coerceIn(0f, 1f))).coerceAtMost(1f)
        val strength = abs(a.vignette).coerceAtMost(1f) * 0.9f
        val base = if (a.vignette < 0f) AColor.BLACK else AColor.WHITE
        val protect = a.vignetteProtect.coerceIn(0f, 1f)
        if (1f - protect > 0.001f) vignettePass(canvas, dst, rx, ry, start, end, strength * (1f - protect), base, null)
        if (protect > 0.001f) vignettePass(canvas, dst, rx, ry, start, end, strength * protect, base, BlendMode.Overlay)
    }

    /** One pass of the vignette: [strength] opaque at the edge, easing in between [start] and [end] (fractions of the oval's radius). */
    private fun vignettePass(canvas: Canvas, dst: Rect, rx: Float, ry: Float, start: Float, end: Float, strength: Float, base: Int, mode: BlendMode?) {
        val steps = 6
        val colors = IntArray(steps + 2)
        val stops = FloatArray(steps + 2)
        colors[0] = AColor.argb(0, AColor.red(base), AColor.green(base), AColor.blue(base))
        stops[0] = 0f
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val ease = t * t * (3f - 2f * t)
            colors[i + 1] = AColor.argb((strength * ease * 255f).roundToInt().coerceIn(0, 255), AColor.red(base), AColor.green(base), AColor.blue(base))
            stops[i + 1] = (start + (end - start) * t).coerceIn(0f, 1f)
        }
        val shader = RadialGradientShader(Offset.Zero, 1f, colors.map { Color(it) }, stops.toList(), TileMode.Clamp)
            .withLocalMatrix(Affine.scale(rx, ry).postTranslate(dst.center.x, dst.center.y).toMatrix())
        val paint = flexPaint()
        paint.shader = shader
        if (mode != null) paint.blendMode = mode
        canvas.drawRect(dst, paint)
    }

    private const val TILE = 256

    /** The grain tiles made so far, by how rough they are (in quarters). */
    private val tiles = HashMap<Int, ImageBitmap>()
    private val tilesLock = SynchronizedObject()

    /**
     * A tile of seeded noise (so it is the same on every draw and in the saved image): grey around the middle grey, which the Overlay
     * mode leaves alone. Rough 0 is soft, cloudy noise, 1 is sharp per-pixel grit.
     */
    private fun tile(rough: Float): ImageBitmap {
        val q = (rough.coerceIn(0f, 1f) * 4f).roundToInt()
        synchronized(tilesLock) { tiles[q]?.let { return it } }
        val r = q / 4f
        val rnd = JavaRandom(1234L + q)
        val fine = FloatArray(TILE * TILE) { (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat()) / 1.5f - 1f }
        // Cloudy part: 32 by 32 noise stretched across the tile (it repeats seamlessly, the lookups wrap).
        val coarseSide = 32
        val coarse = FloatArray(coarseSide * coarseSide) { (rnd.nextFloat() + rnd.nextFloat()) - 1f }
        val px = IntArray(TILE * TILE)
        val k = coarseSide / TILE.toFloat()
        for (y in 0 until TILE) {
            val fy = y * k
            val y0 = fy.toInt()
            val ty = fy - y0
            for (x in 0 until TILE) {
                val fx = x * k
                val x0 = fx.toInt()
                val tx = fx - x0
                val a = coarse[y0 % coarseSide * coarseSide + x0 % coarseSide]
                val b = coarse[y0 % coarseSide * coarseSide + (x0 + 1) % coarseSide]
                val c = coarse[(y0 + 1) % coarseSide * coarseSide + x0 % coarseSide]
                val d = coarse[(y0 + 1) % coarseSide * coarseSide + (x0 + 1) % coarseSide]
                val cloud = (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
                val v = (r * fine[y * TILE + x] + (1f - r) * cloud * 0.8f).coerceIn(-1f, 1f)
                val g = (128f + 110f * v).roundToInt().coerceIn(0, 255)
                px[y * TILE + x] = AColor.rgb(g, g, g)
            }
        }
        val out = imageBitmapFromArgb(px, TILE, TILE)
        synchronized(tilesLock) { tiles[q] = out }
        return out
    }

    private fun drawGrain(canvas: Canvas, dst: Rect, a: FlexPhotoAdjust) {
        // A speck is 1 to 4 card pixels across; the tile is laid from the picture's corner so a move of the picture does not shimmer it.
        val scale = 1f + 3f * a.grainSize.coerceIn(0f, 1f)
        val shader = ImageShader(tile(a.grainRough), TileMode.Repeated, TileMode.Repeated)
            .withLocalMatrix(Affine.scale(scale, scale).postTranslate(dst.left, dst.top).toMatrix())
        val paint = flexBarePaint()
        paint.shader = shader
        paint.filterQuality = if (scale > 1.01f) FilterQuality.Low else FilterQuality.None
        paint.blendMode = BlendMode.Overlay
        paint.alpha255 = (a.grain.coerceIn(0f, 1f) * 255f).roundToInt()
        canvas.drawRect(dst, paint)
    }

    /**
     * [src] with [adjust] drawn on it, cover-cropped to [width] by [height], as a new picture (the Filters panel's thumbnails).
     * The grain is drawn at the thumbnail's own size, so it reads as stronger than on a poster.
     */
    fun preview(src: ImageBitmap, adjust: FlexPhotoAdjust, width: Int, height: Int): ImageBitmap {
        val out = ImageBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
        val canvas = Canvas(out)
        val shown = baked(src, adjust)
        val k = maxOf(out.width / shown.width.toFloat(), out.height / shown.height.toFloat())
        val dw = shown.width * k
        val dh = shown.height * k
        val frame = Rect((out.width - dw) / 2f, (out.height - dh) / 2f, (out.width + dw) / 2f, (out.height + dh) / 2f)
        canvas.drawImageInRect(shown, frame.left, frame.top, frame.right, frame.bottom, flexFilterPaint())
        drawOver(canvas, Rect(0f, 0f, out.width.toFloat(), out.height.toFloat()), adjust)
        return out
    }
}
