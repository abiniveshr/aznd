package com.ashrdev.aznd.ui.decor

import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.platform.drawImageInRect
import com.ashrdev.aznd.platform.plainPaint
import kotlin.concurrent.Volatile
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * What drawing needs from the surroundings: the theme's colours per role, the theme's font, and the element's corner radius.
 * [typeface] is the platform's own typeface object (android.graphics.Typeface on Android, a Skia Typeface on desktop), or null.
 */
class DecorEnv(
    val color: (DecorRole) -> Int,
    val typeface: Any? = null,
    /** Pixels per dp of the surface (text and line widths of Flex are in card pixels, so it passes 1). */
    val density: Float = 1f
) {
    fun resolve(c: ColorRef): Int = c.role?.let(color) ?: c.argb
}

/** Pictures of image decorations: "asset:name", "res:name" or a uri; decoded once, off the draw thread. */
object DecorImages {
    /** Decodes a picture ref (blocking; called off the draw thread), or null. Set by the platform at start-up; until then nothing loads. */
    @Volatile
    var loader: ((String) -> ImageBitmap?)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = LruMap<String, ImageBitmap>(MAX_PICTURES)
    private val failed = HashSet<String>()
    private val failedLock = SynchronizedObject()
    private val loading = HashSet<String>()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()
    private const val MAX_PICTURES = 24

    fun get(ref: String): ImageBitmap? {
        synchronized(cache) { cache[ref]?.let { return it } }
        val load = loader ?: return null
        synchronized(failedLock) { if (ref in failed || !loading.add(ref)) return null }
        scope.launch {
            val bmp = runCatching { load(ref) }.getOrNull()
            synchronized(cache) { if (bmp != null) cache[ref] = bmp }
            synchronized(failedLock) { loading.remove(ref); if (bmp == null) failed.add(ref) }
            _version.value++
        }
        return null
    }
}

/** Draws decorations on a [Canvas]: the one routine the app's shared elements and the Flex painter both use. */
object DecorRender {
    private const val SIZE_CAP_DP = 420f

    /** The number the decorations of an element depend on besides their own fields (the image set). */
    fun colorsOf(d: Decoration, env: DecorEnv): IntArray {
        val shape = if (d.kind == DecorKind.SHAPE) DecorShapes.byId(d.content) else null
        val slots = shape?.slots?.size ?: 1
        return IntArray(slots) { i ->
            val ref = d.colors.getOrNull(i)?.takeUnless { it.role == null && it.argb == 0 } ?: shape?.defaults?.getOrNull(i) ?: ColorRef.of(if (d.kind == DecorKind.TEXT) DecorRole.TEXT else DecorRole.PRIMARY)
            env.resolve(ref)
        }
    }

    /** Draws [list] over an element of [w] x [h] pixels whose corners have radius [corner] (for clipping); the canvas origin is the element's top left. */
    fun draw(canvas: Canvas, env: DecorEnv, list: List<Decoration>, w: Float, h: Float, corner: Float) {
        if (w <= 0f || h <= 0f) return
        val k = DecorKit()
        for (d in list) drawOne(canvas, env, d, w, h, corner, k)
    }

    /** The box of [d] on an element of [w] x [h]: left, top, width, height. */
    fun boxOf(d: Decoration, env: DecorEnv, w: Float, h: Float): FloatArray {
        val aspect = aspectOf(d, env)
        // Art with a shape of its own is sized from the element's width, and a stretching strip (lights, snow) is d.h of it
        // tall; both stop growing past a tablet-wide element (SIZE_CAP_DP), so ornaments stay ornaments on a wide card.
        val basis = min(w, SIZE_CAP_DP * env.density)
        val shaped = d.kind == DecorKind.SHAPE && aspect > 0f
        // A pixel axis (a Flex style's old elements) takes its numbers as they are.
        val bw = if (d.pxX) d.w else d.w * if (shaped) basis else w
        val bh = if (d.pxY) d.h else if (d.keepRatio) (if (aspect > 0f) bw / aspect else d.h * basis) else d.h * h
        val l = w * d.anchor.fx - bw * d.anchor.fx + if (d.pxX) d.ox else d.ox * w
        val t = h * d.anchor.fy - bh * d.anchor.fy + if (d.pxY) d.oy else d.oy * h
        return floatArrayOf(l, t, bw, bh)
    }

    private fun aspectOf(d: Decoration, env: DecorEnv): Float = when (d.kind) {
        DecorKind.SHAPE -> DecorShapes.byId(d.content)?.aspect ?: 1f
        DecorKind.IMAGE -> DecorImages.get(d.content)?.let { it.width.toFloat() / it.height } ?: 1f
        DecorKind.TEXT -> decorTextWidth(d.content.ifEmpty { " " }, d.bold, env.typeface, 100f) / 100f / 1.15f
    }

    private fun drawOne(canvas: Canvas, env: DecorEnv, d: Decoration, w: Float, h: Float, corner: Float, k: DecorKit) {
        val box = boxOf(d, env, w, h)
        val l = box[0]; val t = box[1]; val bw = box[2]; val bh = box[3]
        if (bw <= 0.5f || bh <= 0.5f || d.opacity <= 0f) return
        canvas.save()
        if (d.clip) {
            k.path.rewind()
            val r = min(corner, min(w, h) / 2)
            k.path.addRoundRect(RoundRect(0f, 0f, w, h, r, r)); canvas.clipPath(k.path)
        }
        if (d.rotation != 0f) canvas.rotateAbout(d.rotation, l + bw / 2, t + bh / 2)
        if (d.flip) canvas.scaleAbout(-1f, 1f, l + bw / 2, t + bh / 2)
        val layered = d.opacity < 0.99f
        if (layered) {
            val pad = max(bw, bh) * 0.1f
            val layer = plainPaint()
            layer.color = Color(((d.opacity * 255).toInt() shl 24) or 0xFFFFFF)
            canvas.saveLayer(Rect(l - pad, t - pad, l + bw + pad, t + bh + pad), layer)
        }
        when (d.kind) {
            DecorKind.SHAPE -> DecorShapes.byId(d.content)?.let { s ->
                val cols = colorsOf(d, env)
                // A shape with a fixed aspect sits centred in its box, a stretching one fills it.
                var sl = l; var st = t; var sr = l + bw; var sb = t + bh
                if (s.aspect > 0f) {
                    val bwA = min(bw, bh * s.aspect); val bhA = bwA / s.aspect
                    sl = l + (bw - bwA) / 2; sr = sl + bwA; st = t + (bh - bhA) / 2; sb = st + bhA
                }
                s.draw(k, canvas, sl, st, sr, sb, cols)
            }
            DecorKind.IMAGE -> DecorImages.get(d.content)?.let { bmp ->
                val sc = min(bw / bmp.width, bh / bmp.height); val dw = bmp.width * sc; val dh = bmp.height * sc
                k.paint.shader = null; k.paint.style = PaintingStyle.Fill; k.paint.color = Color.Black; k.paint.filterQuality = FilterQuality.Low
                canvas.drawImageInRect(bmp, l + (bw - dw) / 2, t + (bh - dh) / 2, l + (bw + dw) / 2, t + (bh + dh) / 2, k.paint)
            }
            DecorKind.TEXT -> decorDrawText(canvas, d.content, d.bold, env.typeface, colorsOf(d, env).first(), bh * 0.8f, bw, l + bw / 2, t + bh / 2)
        }
        if (layered) canvas.restore()
        canvas.restore()
    }
}

/** Turns the canvas by [degrees] about ([px], [py]) (android Canvas.rotate(degrees, px, py)). */
internal fun Canvas.rotateAbout(degrees: Float, px: Float, py: Float) {
    translate(px, py)
    rotate(degrees)
    translate(-px, -py)
}

/** Scales the canvas about ([px], [py]) (android Canvas.scale(sx, sy, px, py)). */
internal fun Canvas.scaleAbout(sx: Float, sy: Float, px: Float, py: Float) {
    translate(px, py)
    scale(sx, sy)
    translate(-px, -py)
}
