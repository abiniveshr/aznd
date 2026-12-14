package com.ashrdev.aznd.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.SweepGradientShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.platform.MainThread
import com.ashrdev.aznd.platform.WorkerPool
import com.ashrdev.aznd.platform.imageBitmapFromArgb
import com.ashrdev.aznd.platform.plainPaint
import com.ashrdev.aznd.platform.withLocalMatrix
import com.ashrdev.aznd.ui.settings.PatternMode
import com.ashrdev.aznd.ui.settings.PerformanceStore
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * Turns a [FillStyle] into things that can be drawn: gradient and pattern shaders (common Compose graphics, so
 * the app's surfaces, the bakes and the Flex card painter share one implementation), a Compose modifier, and a helper
 * that fills a rounded rect on any Canvas.
 *
 * A pattern is one field laid over the whole screen (or the whole Flex card), and each element is a window onto it:
 * the tiles start at the screen's corner, not at each element's own. Two cards with the same pattern therefore show
 * different pieces of it and the pattern runs on from one to the next. (Starting every element's pattern at its own
 * corner made every card show the same piece of the tile.) That is the default ([FillAnchor.SCREEN]); with
 * [FillAnchor.ELEMENT] a pattern starts at its element's corner. Gradients default to the opposite: each one spans its own
 * element, and can span the screen instead.
 */
object FillRender {

    /** A gradient shader laid over [rect] (absolute coordinates in the canvas the paint is used on). */
    fun gradientShader(g: GradientSpec, rect: Rect): Shader {
        val raw = rawGradientShader(g, rect)
        if (g.kind != GradientKind.SWEEP) return raw
        val cx = rect.left + max(rect.width, 1f) * g.centerX
        val cy = rect.top + max(rect.height, 1f) * g.centerY
        return raw.withLocalMatrix(Affine.Identity.postRotate(g.angle.toFloat(), cx, cy).toMatrix())
    }

    /** [gradientShader] but a sweep is not turned yet (the caller sets the matrix). */
    internal fun rawGradientShader(g: GradientSpec, rect: Rect): Shader {
        val stops = g.cleanStops()
        val colors = List(stops.size) { Color(stops[it].color) }
        val positions = List(stops.size) { stops[it].position }
        val w = max(rect.width, 1f)
        val h = max(rect.height, 1f)
        val cx = rect.left + w * g.centerX
        val cy = rect.top + h * g.centerY
        return when (g.kind) {
            GradientKind.LINEAR -> if (g.hasPoints) {
                val e = g.linearEnds(w, h)
                LinearGradientShader(
                    Offset(rect.left + w * e[0], rect.top + h * e[1]), Offset(rect.left + w * e[2], rect.top + h * e[3]),
                    colors, positions, TileMode.Clamp
                )
            } else {
                val rad = g.angle.toDouble() * 0.017453292519943295
                val dx = cos(rad).toFloat()
                val dy = sin(rad).toFloat()
                val half = (abs(w * dx) + abs(h * dy)) / 2f
                val mx = rect.left + w / 2f
                val my = rect.top + h / 2f
                LinearGradientShader(Offset(mx - dx * half, my - dy * half), Offset(mx + dx * half, my + dy * half), colors, positions, TileMode.Clamp)
            }

            GradientKind.RADIAL -> {
                val r = max(1f, g.radius * hypot(w, h) / 2f)
                RadialGradientShader(Offset(cx, cy), r, colors, positions, TileMode.Clamp)
            }

            GradientKind.SWEEP -> SweepGradientShader(Offset(cx, cy), colors, positions)
        }
    }

    /**
     * The shaders a pattern is drawn with, each with how strongly (a share of the pattern's intensity): one for the regular
     * patterns, several for the organic ones (see [PatternMath.placed]: the copies are turned and scaled by unrelated
     * amounts, so the tile is never seen to repeat). [density] is pixels per dp of the canvas (the pattern keeps the
     * same physical size on every screen). [anchorX], [anchorY] is the origin of the pattern field in the canvas the
     * shaders are used on: the tiles start there, so a shader meant for an element that is not at the canvas's corner
     * takes the field's origin, not the element's, to show its own piece of the field.
     */
    fun patternLayers(p: PatternSpec, density: Float, anchorX: Float = 0f, anchorY: Float = 0f): List<Pair<Shader, Float>> =
        movablePatternLayers(p, density).map { layer ->
            layer.anchorAt(anchorX, anchorY)
            layer.shader to layer.share
        }

    /**
     * The same layers as [patternLayers], but each can be moved: [MovablePattern.anchorAt] puts the pattern field's
     * origin somewhere else without making the shader again. For an element that moves or scrolls while its pattern
     * stays fixed to the screen.
     */
    fun movablePatternLayers(p: PatternSpec, density: Float): List<MovablePattern> {
        if (p.kind == PatternKind.NONE) return emptyList()
        // A layer whose tile is not ready yet (it is being made in the background) is left out for now.
        return PatternMath.placed(p.kind, p.scale, density).mapNotNull { layer ->
            val tile = PatternTiles.tile(p.kind, p.tint, p.seed + layer.seedShift) ?: return@mapNotNull null
            val shader = ImageShader(tile, TileMode.Repeated, TileMode.Repeated)
            var m = Affine.scale(layer.scaleX, layer.scaleY)
            if (layer.rotate != 0f) m = m.postRotate(layer.rotate)
            MovablePattern(shader, m, layer.alpha)
        }
    }

    /** The first of [patternLayers]: one shader for the pattern, or null for none. */
    fun patternShader(p: PatternSpec, density: Float, anchorX: Float = 0f, anchorY: Float = 0f): Shader? =
        patternLayers(p, density, anchorX, anchorY).firstOrNull()?.first

    /**
     * Fills a rounded rect on [canvas]: base colour or gradient, then the pattern. [alpha] (0..1) fades
     * the whole fill, like the opacity of a Flex panel. The gradient spans [rect]; the pattern is a window onto a
     * field that starts at ([fieldX], [fieldY]) in the canvas's coordinates (the card's corner, for Flex), so panels
     * on one card continue the same pattern instead of each starting it again at its own corner. With
     * [FillAnchor.ELEMENT] the pattern starts at [rect]'s corner instead; with a [FillAnchor.SCREEN] gradient and a positive
     * [fieldW] and [fieldH] the gradient spans that field instead of [rect].
     */
    fun drawRoundRect(
        canvas: Canvas,
        style: FillStyle,
        baseColor: Int,
        rect: Rect,
        radius: Float,
        density: Float,
        alpha: Float = 1f,
        fieldX: Float = 0f,
        fieldY: Float = 0f,
        fieldW: Float = 0f,
        fieldH: Float = 0f
    ) {
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        if (a <= 0) return
        val paint = plainPaint()
        if (style.base == FillBase.GRADIENT) {
            val spanField = style.gradientAnchor == FillAnchor.SCREEN && fieldW > 0f && fieldH > 0f
            paint.shader = gradientShader(style.gradient, if (spanField) Rect(fieldX, fieldY, fieldX + fieldW, fieldY + fieldH) else rect)
            paint.color = alphaColor(a)
        } else {
            paint.color = alphaColor(a, baseColor)
        }
        canvas.drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, radius, radius, paint)

        // Patterns and gradient layers go on one over the other, first in the stack lowest.
        val stack = style.stack()
        if (stack.isEmpty()) return
        val spanField = style.gradientAnchor == FillAnchor.SCREEN && fieldW > 0f && fieldH > 0f
        for (item in stack) {
            when (item) {
                is FillItem.Grad -> {
                    val layer = item.layer
                    if (!layer.isActive) continue
                    val over = plainPaint()
                    over.shader = gradientShader(layer.gradient, if (spanField) Rect(fieldX, fieldY, fieldX + fieldW, fieldY + fieldH) else rect)
                    over.color = alphaColor((layer.opacity.coerceIn(0f, 1f) * a).roundToInt())
                    over.blendMode = layer.blend.bake()
                    canvas.drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, radius, radius, over)
                }

                is FillItem.Pat -> {
                    val p = item.spec
                    if (!p.isActive) continue
                    for (layer in movablePatternLayers(p, density)) {
                        if (style.patternAnchor == FillAnchor.ELEMENT) layer.anchorAt(rect.left, rect.top) else layer.anchorAt(fieldX, fieldY)
                        val over = plainPaint()
                        over.filterQuality = FilterQuality.Low
                        over.shader = layer.shader
                        over.color = alphaColor((p.intensity.coerceIn(0f, 1f) * layer.share * a).roundToInt())
                        canvas.drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, radius, radius, over)
                    }
                }
            }
        }
    }
}

/** White (or [rgb]) at [alpha] 0..255: what an android Paint with that colour and setAlpha is, for a paint that draws a shader. */
internal fun alphaColor(alpha: Int, rgb: Int = 0xFFFFFF): Color = Color((alpha.coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF))

/**
 * One layer of a pattern whose field origin can be moved: the shader, its matrix without the origin (scale and
 * turn only), and the [share] of the pattern's intensity it is drawn at. Not thread safe: it belongs to one element.
 * [shader] is the one to draw with now; after [anchorAt] read it again (Skia makes a new one for every move).
 */
class MovablePattern internal constructor(private val tile: Shader, private val base: Affine, val share: Float) {
    var shader: Shader = tile
        private set

    /** Puts the pattern field's origin at ([x], [y]) in the canvas the shader is drawn on, from the next draw on. */
    fun anchorAt(x: Float, y: Float) {
        shader = tile.withLocalMatrix(base.postTranslate(x, y).toMatrix())
    }
}

// ---------------------------------------------------------------------------------------------
// Compose side
// ---------------------------------------------------------------------------------------------

private fun gradientBrush(g: GradientSpec): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader =
        FillRender.gradientShader(g, Rect(0f, 0f, size.width, size.height))
}

/** One layer of a pattern and how strongly it is drawn (already the share of the fill's intensity); its brush is made at every draw from the layer's shader, so moving the layer moves what is drawn. */
private class PatternOverlay(val layer: MovablePattern, val alpha: Float)

/** The layers of [p] as overlays. */
private fun patternOverlays(p: PatternSpec, density: Float): List<PatternOverlay> =
    FillRender.movablePatternLayers(p, density).map { layer ->
        PatternOverlay(layer, (p.intensity * layer.share).coerceIn(0f, 1f))
    }

/** A gradient laid over the whole screen field, moved to put the element's corner on the field's origin; [brush] draws its current position. */
private class FieldGradientBrush(private val g: GradientSpec, private val fieldW: Float, private val fieldH: Float) {
    private val raw: Shader = FillRender.rawGradientShader(g, Rect(0f, 0f, fieldW, fieldH))
    private val base: Affine? = if (g.kind == GradientKind.SWEEP) {
        Affine.Identity.postRotate(g.angle.toFloat(), max(fieldW, 1f) * g.centerX, max(fieldH, 1f) * g.centerY)
    } else {
        null
    }
    private var shader: Shader = if (base != null) raw.withLocalMatrix(base.toMatrix()) else raw

    fun brush(): Brush = ShaderBrush(shader)

    fun moveTo(x: Float, y: Float) {
        shader = raw.withLocalMatrix((base ?: Affine.Identity).postTranslate(-x, -y).toMatrix())
    }
}

/** The bake, tiled by mirroring, that can be moved: Android moves the shader in place, Skia makes a new one. */
private class BakeBrush(image: ImageBitmap) {
    private val raw: Shader = ImageShader(image, TileMode.Mirror, TileMode.Mirror)
    private var shader: Shader = raw

    fun brush(): Brush = ShaderBrush(shader)

    fun moveTo(dx: Float, dy: Float) {
        shader = raw.withLocalMatrix(Affine.translate(dx, dy).toMatrix())
    }
}

/**
 * Paints [fill] behind this element, clipped to [shape]. A plain colour is a normal background; gradients
 * and patterns are drawn once per size and cached. Null does nothing.
 *
 * A pattern with [FillAnchor.SCREEN] (the default) is one field laid over the whole screen (the root of the
 * composition), and this element shows the piece of it under it: the same pattern on two cards shows two different
 * pieces, and a card that scrolls or moves slides over a pattern that stays put. With [FillAnchor.ELEMENT] it starts at
 * the element's corner and moves with it. A gradient spans its own element, or with [FillAnchor.SCREEN] the whole screen
 * ([LocalFillField]). A pattern whose [ScreenBakes] bake is in memory is drawn from the bake, which also holds the base
 * colour or the stationary gradient when its [BakeId] has one (then the bake is the only draw); while its bake is required
 * and not made yet only the base is drawn; otherwise the tiles are drawn live. The element's position is read only
 * when drawing, and only when an anchor in play is [FillAnchor.SCREEN].
 */
fun Modifier.azndFill(fill: ResolvedFill?, shape: Shape = RectangleShape, preview: Boolean = false): Modifier {
    if (fill == null) return this
    val mode = if (preview) PatternMode.LIVE else PerformanceStore.patternMode
    val style = fill.style
    val base = fill.base
    val active = if (mode == PatternMode.OFF) emptyList() else style.activePatterns
    val hasPatterns = active.isNotEmpty()
    val hasLayers = style.activeLayers.isNotEmpty()
    val id = if (hasPatterns && mode == PatternMode.BAKED) ScreenBakes.idOf(fill) else null
    val gradient = style.base == FillBase.GRADIENT
    if (!gradient && !hasPatterns && !hasLayers) return this.background(base, shape)
    val screenGradient = (gradient || hasLayers) && style.gradientAnchor == FillAnchor.SCREEN
    val screenPattern = hasPatterns && style.patternAnchor == FillAnchor.SCREEN
    if (!hasPatterns && !screenGradient) {
        return this.drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val baseBrush: Brush = if (gradient) gradientBrush(style.gradient) else SolidColor(base)
            val extra = style.activeLayers.map { Triple(gradientBrush(it.gradient), it.opacity.coerceIn(0f, 1f), it.blend.compose()) }
            onDrawBehind {
                drawOutline(outline, baseBrush)
                for ((brush, opacity, blend) in extra) drawOutline(outline, brush, alpha = opacity, blendMode = blend)
            }
        }
    }
    return this.composed {
        val field = LocalFillField.current
        val useField = screenGradient && field.width > 0 && field.height > 0
        val watch = useField || screenPattern
        val corner = remember { mutableStateOf(Offset.Zero) }
        val watcher = if (watch) {
            Modifier.onGloballyPositioned { coordinates ->
                val at = coordinates.positionInRoot()
                if (at != corner.value) corner.value = at
            }
        } else {
            Modifier
        }
        watcher.drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val bakeSize = if (id != null) ScreenBakes.size else null
            val bake = if (id != null && bakeSize != null) ScreenBakes.bakeFor(id, bakeSize) else null
            val bakeOnly = bake != null && id != null && (id.solid != null || id.gradient != null)
            val fieldBrush = if (useField && !bakeOnly && gradient) FieldGradientBrush(style.gradient, field.width.toFloat(), field.height.toFloat()) else null
            val baseBrush: Brush? = when {
                !gradient -> SolidColor(base)
                fieldBrush != null -> null
                else -> gradientBrush(style.gradient)
            }
            val bakeBrush = if (bake != null) BakeBrush(bake) else null
            val live = hasPatterns && bake == null && (mode == PatternMode.LIVE || id == null || !ScreenBakes.isRequired(id))
            // Everything above the base, in order, when it is drawn live (a bake holds it otherwise).
            val steps: List<LiveStep> = if (bake == null && (live || !hasPatterns)) {
                style.stack().mapNotNull { item ->
                    when (item) {
                        is FillItem.Grad -> {
                            val l = item.layer
                            if (!l.isActive) {
                                null
                            } else {
                                val fb = if (useField) FieldGradientBrush(l.gradient, field.width.toFloat(), field.height.toFloat()) else null
                                LiveStep.Layer(gradientBrush(l.gradient), fb, l.opacity.coerceIn(0f, 1f), l.blend.compose())
                            }
                        }

                        is FillItem.Pat -> if (item.spec.isActive && live) LiveStep.Pattern(patternOverlays(item.spec, density)) else null
                    }
                }
            } else {
                emptyList()
            }
            onDrawBehind {
                val origin = if (watch) corner.value else Offset.Zero
                if (!bakeOnly) {
                    fieldBrush?.moveTo(origin.x, origin.y)
                    drawOutline(outline, baseBrush ?: fieldBrush!!.brush())
                }
                if (bakeBrush != null) {
                    if (screenPattern) {
                        bakeBrush.moveTo(-origin.x.roundToInt().toFloat(), -origin.y.roundToInt().toFloat())
                    } else {
                        bakeBrush.moveTo(0f, 0f)
                    }
                    drawOutline(outline, bakeBrush.brush())
                }
                for (step in steps) {
                    when (step) {
                        is LiveStep.Layer -> {
                            step.field?.moveTo(origin.x, origin.y)
                            drawOutline(outline, step.field?.brush() ?: step.brush, alpha = step.opacity, blendMode = step.blend)
                        }

                        is LiveStep.Pattern -> for (overlay in step.overlays) {
                            if (screenPattern) overlay.layer.anchorAt(-origin.x, -origin.y) else overlay.layer.anchorAt(0f, 0f)
                            drawOutline(outline, ShaderBrush(overlay.layer.shader), alpha = overlay.alpha)
                        }
                    }
                }
            }
        }
    }
}

/** One thing drawn over the base of a live fill: a gradient layer, or the overlays of one pattern. */
private sealed interface LiveStep {
    class Layer(val brush: Brush, val field: FieldGradientBrush?, val opacity: Float, val blend: androidx.compose.ui.graphics.BlendMode) : LiveStep
    class Pattern(val overlays: List<PatternOverlay>) : LiveStep
}

/** [azndFill] for one of the theme's surfaces (background, cards, top bar ...), taken from the current theme. */
@Composable
fun Modifier.themedFill(element: ThemeColor, shape: Shape = RectangleShape): Modifier =
    azndFill(LocalAzndStyle.current.fill(element), shape)

// ---------------------------------------------------------------------------------------------
// Pattern tiles
// ---------------------------------------------------------------------------------------------

/**
 * The seamless bitmaps patterns repeat (worked out by [PatternMath], kept on disk by [PatternBake]). A tile holds the
 * pattern at full strength (light and dark as alpha, or the pattern colour); the fill's intensity fades it when drawn.
 *
 * The main thread never makes or reads a tile: [tile] gives null there until a background job has put it in memory, and
 * the Compose state it reads then tells the draw that asked to run again. Other threads (Flex export, thumbnails)
 * get the tile at once, made on the spot if need be.
 */
object PatternTiles {
    /** Least recently used tiles go first (the biggest are 512 × 512), so memory stays bounded. */
    private const val MAX_TILES = 40
    private val cache = LruMap<String, ImageBitmap>(MAX_TILES)

    /** Guards [cache] and [inFlight]; never held while a tile is made, so the main thread does not wait on a bake. */
    private val lock = SynchronizedObject()

    /** One tile at a time is made, so two askers for the same tile make it once. */
    private val genLock = SynchronizedObject()
    private val inFlight = HashSet<String>()

    /** Goes up whenever a tile arrives in memory; a draw that found a tile missing has read it and runs again. */
    private val arrivals = mutableIntStateOf(0)

    private val worker = WorkerPool("pattern-tiles", 1)

    private fun onMainThread(): Boolean = MainThread.isCurrent()

    private fun watchArrivals(): Int = arrivals.intValue

    private fun cached(name: String): ImageBitmap? = synchronized(lock) { cache[name] }

    /**
     * The tile, or null on the main thread while it is not in memory yet (a job is started to bring it, and the caller
     * is told when it arrives, if it is drawing inside a Compose draw or cache block).
     */
    fun tile(kind: PatternKind, tint: Int, seed: Int): ImageBitmap? {
        val name = PatternBake.nameOf(kind, tint, seed)
        cached(name)?.let { return it }
        if (!onMainThread()) return obtain(kind, tint, seed, name)
        // Read before looking again: a tile that lands in between is then seen, not missed.
        watchArrivals()
        cached(name)?.let { return it }
        request(kind, tint, seed, name)
        return null
    }

    /** Starts bringing the tiles into memory (from disk, or made and baked) without waiting for them. */
    fun prefetch(tiles: Collection<PatternBake.TileKey>) {
        for (t in tiles) {
            val name = t.name
            if (cached(name) == null) request(t.kind, t.tint, t.seed, name)
        }
    }

    /** True while the tile called [name] is being loaded or made, so its file must not be deleted. */
    internal fun isBusy(name: String): Boolean = synchronized(lock) { name in inFlight }

    /** Runs [task] on the tile worker after [delayMs], behind the tiles already queued. */
    internal fun background(delayMs: Long, task: () -> Unit) {
        worker.schedule(delayMs, task)
    }

    private fun request(kind: PatternKind, tint: Int, seed: Int, name: String) {
        synchronized(lock) { if (!inFlight.add(name)) return }
        worker.execute {
            var arrived = false
            try {
                arrived = produce(kind, tint, seed, name) != null
            } catch (_: Throwable) {
                // Out of memory or a bad disk: the layer stays out until something asks again.
            } finally {
                synchronized(lock) { inFlight.remove(name) }
                if (arrived) {
                    synchronized(lock) { arrivals.intValue = arrivals.intValue + 1 }
                }
            }
        }
    }

    private fun obtain(kind: PatternKind, tint: Int, seed: Int, name: String): ImageBitmap? {
        val mine = synchronized(lock) { inFlight.add(name) }
        try {
            return produce(kind, tint, seed, name)
        } finally {
            if (mine) synchronized(lock) { inFlight.remove(name) }
        }
    }

    /** Loads the tile from its file, or works it out and bakes it, and keeps it in memory. */
    private fun produce(kind: PatternKind, tint: Int, seed: Int, name: String): ImageBitmap? = synchronized(genLock) {
        cached(name)?.let { return@synchronized it }
        val p = PatternBake.load(name) ?: PatternMath.pixels(kind, tint, seed).also { PatternBake.save(name, it) }
        val made = imageBitmapFromArgb(p.px, p.w, p.h)
        synchronized(lock) { cache[name] = made }
        made
    }
}
