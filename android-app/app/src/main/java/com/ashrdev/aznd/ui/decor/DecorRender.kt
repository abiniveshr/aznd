package com.ashrdev.aznd.ui.decor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

/** What drawing needs from the surroundings: the theme's colours per role, the theme's font, and the element's corner radius. */
class DecorEnv(
    val color: (DecorRole) -> Int,
    val typeface: Typeface? = null,
    /** Pixels per dp of the surface (text and line widths of Flex are in card pixels, so it passes 1). */
    val density: Float = 1f
) {
    fun resolve(c: ColorRef): Int = c.role?.let(color) ?: c.argb
}

/** Pictures of image decorations: "asset:name", "res:name" or a uri; decoded once, off the draw thread. */
object DecorImages {
    private var ctx: Context? = null
    private val cache = object : LruCache<String, Bitmap>(24) {}
    private val failed = HashSet<String>()
    private val loading = HashSet<String>()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun init(context: Context) { ctx = context.applicationContext }

    fun get(ref: String): Bitmap? {
        synchronized(cache) { cache.get(ref)?.let { return it } }
        val c = ctx ?: return null
        synchronized(failed) { if (ref in failed || !loading.add(ref)) return null }
        Thread({
            val bmp = runCatching { decode(c, ref) }.getOrNull()
            synchronized(cache) { if (bmp != null) cache.put(ref, bmp) }
            synchronized(failed) { loading.remove(ref); if (bmp == null) failed.add(ref) }
            _version.value++
        }, "decor-image").apply { isDaemon = true }.start()
        return null
    }

    private fun decode(c: Context, ref: String): Bitmap? {
        val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
        fun open(): java.io.InputStream? = when {
            ref.startsWith("asset:") -> c.assets.open(ref.removePrefix("asset:"))
            ref.startsWith("res:") -> {
                val id = c.resources.getIdentifier(ref.removePrefix("res:"), "drawable", c.packageName)
                if (id == 0) null else c.resources.openRawResource(id)
            }
            else -> c.contentResolver.openInputStream(Uri.parse(ref))
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        while (max(bounds.outWidth, bounds.outHeight) / opts.inSampleSize > 1024) opts.inSampleSize *= 2
        return open()?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}

/** Draws decorations on an android [Canvas]: the one routine the app's shared elements and the Flex painter both use. */
object DecorRender {
    private val kits = ThreadLocal.withInitial { DecorKit() }
    private val textRect = RectF()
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
        val k = kits.get()!!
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
        DecorKind.TEXT -> {
            val k = kits.get()!!; textPaint(k.paint, d, env, 100f)
            k.paint.measureText(d.content.ifEmpty { " " }) / 100f / 1.15f
        }
    }

    private fun textPaint(p: Paint, d: Decoration, env: DecorEnv, size: Float, color: Int = 0xFF000000.toInt()): Paint {
        p.shader = null; p.style = Paint.Style.FILL; p.color = color; p.textSize = size
        val base = env.typeface ?: Typeface.DEFAULT
        p.typeface = Typeface.create(base, if (d.bold) Typeface.BOLD else Typeface.NORMAL)
        return p
    }

    private fun drawOne(canvas: Canvas, env: DecorEnv, d: Decoration, w: Float, h: Float, corner: Float, k: DecorKit) {
        val box = boxOf(d, env, w, h)
        val l = box[0]; val t = box[1]; val bw = box[2]; val bh = box[3]
        if (bw <= 0.5f || bh <= 0.5f || d.opacity <= 0f) return
        val sv = canvas.save()
        if (d.clip) {
            k.path.rewind(); k.rect.set(0f, 0f, w, h)
            val r = min(corner, min(w, h) / 2)
            k.path.addRoundRect(k.rect, r, r, Path.Direction.CW); canvas.clipPath(k.path)
        }
        if (d.rotation != 0f) canvas.rotate(d.rotation, l + bw / 2, t + bh / 2)
        if (d.flip) canvas.scale(-1f, 1f, l + bw / 2, t + bh / 2)
        val layered = d.opacity < 0.99f
        if (layered) {
            val pad = max(bw, bh) * 0.1f
            canvas.saveLayerAlpha(l - pad, t - pad, l + bw + pad, t + bh + pad, (d.opacity * 255).toInt())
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
                textRect.set(l + (bw - dw) / 2, t + (bh - dh) / 2, l + (bw + dw) / 2, t + (bh + dh) / 2)
                k.paint.shader = null; k.paint.style = Paint.Style.FILL; k.paint.color = 0xFF000000.toInt(); k.paint.isFilterBitmap = true
                canvas.drawBitmap(bmp, null, textRect, k.paint)
            }
            DecorKind.TEXT -> {
                val col = colorsOf(d, env).first()
                val p = textPaint(k.paint, d, env, bh * 0.8f, col)
                val tw = p.measureText(d.content)
                if (tw > bw) p.textSize = p.textSize * bw / tw
                p.textAlign = Paint.Align.CENTER
                canvas.drawText(d.content, l + bw / 2, t + bh / 2 - (p.ascent() + p.descent()) / 2, p)
            }
        }
        canvas.restoreToCount(sv)
    }
}
