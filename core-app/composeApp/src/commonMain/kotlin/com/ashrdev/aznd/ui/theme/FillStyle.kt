package com.ashrdev.aznd.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import com.ashrdev.aznd.platform.parseColorArgb

/*
 * How a surface (background, cards, bars, buttons, a Flex card ...) is filled.
 *
 * A fill is a BASE (one solid colour, or a multi-colour gradient) with optional PATTERNS laid over it
 * (grain, brushed metal, clouds, topographic lines, marble ..., see PatternPixels.kt). The solid colour itself is not stored here: it is the element's
 * normal colour (a palette colour in the app, a card colour in Flex), so the plain colour pickers keep
 * working. Colours inside a fill are plain ARGB ints so the same classes serve Compose and android.graphics.
 */

enum class FillBase(val label: String) { SOLID("Solid"), GRADIENT("Gradient") }

/**
 * Where a fill starts. The stored names (SCREEN, ELEMENT) are kept as they are in saved files; only the words differ:
 * [SCREEN] reads "Spans the screen" (one continuous fill behind everything, each element a window onto it) and
 * [ELEMENT] "Per element" (every element gets its own copy, starting at its own corner).
 */
enum class FillAnchor(val label: String) { SCREEN("Spans the screen"), ELEMENT("Per element") }

/** How a fill layer mixes with what is under it. */
enum class FillBlend(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    SOFT_LIGHT("Soft light"),
    HARD_LIGHT("Hard light"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    DODGE("Colour dodge"),
    BURN("Colour burn")
}

enum class GradientKind(val label: String) { LINEAR("Linear"), RADIAL("Radial"), SWEEP("Sweep") }

/**
 * Overlay patterns. [tinted] patterns use the pattern colour; the others are neutral light/dark grain that
 * works on any base. [defaultScale] / [defaultIntensity] are what picking the pattern starts with.
 */
enum class PatternKind(
    val label: String,
    val tinted: Boolean,
    val defaultScale: Float,
    val defaultIntensity: Float,
    /** True when the pattern is random, so a new seed gives a new arrangement (the regular ones look the same). */
    val seeded: Boolean = false
) {
    NONE("None", false, 1f, 0f),
    NOISE("Noise", false, 1f, 0.16f, seeded = true),
    CLOUDS("Clouds", true, 1f, 0.20f, seeded = true),
    SPECKLE("Speckle", true, 1f, 0.70f, seeded = true),
    BRUSHED("Brushed", false, 1f, 0.14f, seeded = true),
    CARBON("Carbon", false, 1f, 0.30f),
    DOTS("Dots", true, 1.2f, 0.12f),
    LINES("Lines", true, 1.2f, 0.10f),
    GRID("Grid", true, 1.2f, 0.10f),
    TOPO("Topographic", true, 1f, 0.22f, seeded = true),
    CELLS("Cells", true, 1f, 0.16f, seeded = true),
    MARBLE("Marble", true, 1f, 0.30f, seeded = true),
    HEX("Honeycomb", true, 1.2f, 0.14f),
    WAVES("Waves", true, 1.2f, 0.14f),
    HALFTONE("Halftone", true, 1f, 0.16f, seeded = true)
}

/**
 * Where a tinted pattern's colour comes from. [CUSTOM] is the picked [PatternSpec.tint]; the others work it out
 * from the colour under the pattern (the surface's colour, or its gradient's average) by [PatternSpec.tintAmount]:
 * lighter / darker, more / less saturated, or the surface's contrast colour (black or white) laid over it at that
 * opacity. Worked out colours are written into [PatternSpec.tint] whenever the fill or its colour changes
 * ([FillStyle.withDerivedTints]), so everything that draws patterns just reads [PatternSpec.tint].
 */
enum class PatternTintMode(val label: String, val signed: Boolean) {
    CUSTOM("Custom", false),
    LIGHTNESS("Lightness", true),
    SATURATION("Saturation", true),
    OPACITY("Opacity", false)
}

/** A colour at a position (0..1) along a gradient. */
@Immutable
data class GradientStop(val position: Float, val color: Int)

/**
 * A multi-colour gradient. [angle] is in degrees: 0 runs left to right, 90 top to bottom (linear), and is
 * the start angle of a sweep. [centerX] / [centerY] (0..1 spans the surface; presets reach a little outside, so -0.5..1.5 is kept) place radial and sweep gradients;
 * [radius] is a share of the half-diagonal (1 reaches the corners).
 */
@Immutable
data class GradientSpec(
    val kind: GradientKind = GradientKind.LINEAR,
    val angle: Int = 90,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val radius: Float = 1f,
    val stops: List<GradientStop> = listOf(GradientStop(0f, 0xFF000000.toInt()), GradientStop(1f, 0xFF444444.toInt())),
    /** Linear only: where the line starts and ends, as shares of the surface (0..1, may reach outside). Null: along [angle], edge to edge. */
    val startX: Float? = null,
    val startY: Float? = null,
    val endX: Float? = null,
    val endY: Float? = null
) {
    val hasPoints: Boolean get() = startX != null && startY != null && endX != null && endY != null

    /** The linear line as shares of a [w] x [h] surface: start x, start y, end x, end y. */
    fun linearEnds(w: Float, h: Float): FloatArray {
        if (hasPoints) return floatArrayOf(startX!!, startY!!, endX!!, endY!!)
        val rad = angle.toDouble() * 0.017453292519943295 /* Math.toRadians */
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val half = (abs(w * dx) + abs(h * dy)) / 2f
        val sw = max(w, 1f)
        val sh = max(h, 1f)
        return floatArrayOf(0.5f - dx * half / sw, 0.5f - dy * half / sh, 0.5f + dx * half / sw, 0.5f + dy * half / sh)
    }

    /** Stops sorted by position, positions kept inside 0..1, never fewer than two. */
    fun cleanStops(): List<GradientStop> {
        val s = stops.map { GradientStop(it.position.coerceIn(0f, 1f), it.color) }.sortedBy { it.position }
        return when {
            s.size >= 2 -> s
            s.size == 1 -> listOf(GradientStop(0f, s[0].color), GradientStop(1f, s[0].color))
            else -> listOf(GradientStop(0f, 0xFF000000.toInt()), GradientStop(1f, 0xFF000000.toInt()))
        }
    }

    /** The gradient's colour at [t] (0..1), blended in RGB. */
    fun colorAt(t: Float): Int {
        val s = cleanStops()
        val x = t.coerceIn(0f, 1f)
        if (x <= s.first().position) return s.first().color
        if (x >= s.last().position) return s.last().color
        for (i in 0 until s.size - 1) {
            val a = s[i]
            val b = s[i + 1]
            if (x <= b.position) {
                val span = (b.position - a.position).coerceAtLeast(0.0001f)
                return mixArgb(a.color, b.color, (x - a.position) / span)
            }
        }
        return s.last().color
    }

    /** The average colour of the whole gradient: stands in for it where one flat colour is needed. */
    fun meanColor(): Int {
        val n = 16
        var r = 0f
        var g = 0f
        var b = 0f
        for (i in 0..n) {
            val c = colorAt(i / n.toFloat())
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
        }
        val k = (n + 1).toFloat()
        return (0xFF shl 24) or ((r / k).roundToInt() shl 16) or ((g / k).roundToInt() shl 8) or (b / k).roundToInt()
    }

    fun reversed(): GradientSpec = copy(stops = stops.map { GradientStop(1f - it.position, it.color) }.sortedBy { it.position })

    companion object {
        /** Evenly spaced [colors]. */
        fun of(kind: GradientKind, angle: Int, vararg colors: Int): GradientSpec {
            val n = colors.size.coerceAtLeast(2)
            return GradientSpec(
                kind = kind,
                angle = angle,
                stops = colors.mapIndexed { i, c -> GradientStop(i / (n - 1).toFloat(), c) }
            )
        }

        fun radial(vararg colors: Int, centerX: Float = 0.5f, centerY: Float = 0.4f, radius: Float = 1f): GradientSpec =
            of(GradientKind.RADIAL, 0, *colors).copy(centerX = centerX, centerY = centerY, radius = radius)
    }
}

/**
 * One extra gradient laid over the base of a fill: its [gradient], how strongly ([opacity]), how it mixes with what is
 * under it ([blend]), and where it sits among the patterns ([slot]: how many of the fill's patterns lie below it, so 0 is
 * under all of them). [visible] false keeps it in the list without drawing it.
 */
@Immutable
data class GradientLayer(
    val gradient: GradientSpec = GradientSpec.of(GradientKind.LINEAR, 90, 0xFFFFFFFF.toInt(), 0x00FFFFFF),
    val opacity: Float = 1f,
    val blend: FillBlend = FillBlend.NORMAL,
    val visible: Boolean = true,
    val slot: Int = 0,
    val name: String = ""
) {
    val isActive: Boolean get() = visible && opacity > 0.001f
}

/** One entry of a fill's stack above its base, bottom to top: a gradient layer or a pattern, with its index in its own list. */
sealed interface FillItem {
    data class Grad(val layer: GradientLayer, val index: Int) : FillItem
    data class Pat(val spec: PatternSpec, val index: Int) : FillItem
}

@Immutable
data class PatternSpec(
    val kind: PatternKind = PatternKind.NONE,
    /** Colour of [PatternKind.tinted] patterns. */
    val tint: Int = 0xFFFFFFFF.toInt(),
    /** 0..1, how strongly the pattern shows. */
    val intensity: Float = 0.16f,
    /** 0.5..4, how big its grain / cells are. */
    val scale: Float = 1f,
    /** Another number, another random arrangement of the same pattern. */
    val seed: Int = 1,
    /** A switched-off pattern stays in the list (with its settings) but is not drawn. */
    val enabled: Boolean = true,
    /** Where [tint] comes from. */
    val tintMode: PatternTintMode = PatternTintMode.CUSTOM,
    /** -1..1 for [PatternTintMode.signed] modes, 0..1 otherwise. */
    val tintAmount: Float = 0.3f
) {
    /** The pattern colour on a surface of colour [under]: [tint] itself when [tintMode] is custom. */
    fun tintOn(under: Int): Int {
        val base = under or (0xFF shl 24)
        val a = tintAmount.coerceIn(-1f, 1f).toDouble()
        return when (tintMode) {
            PatternTintMode.CUSTOM -> tint
            PatternTintMode.LIGHTNESS -> {
                val c = ColorEngine.toOklch(base)
                val l = if (a >= 0) c[0] + (1.0 - c[0]) * a else c[0] * (1.0 + a)
                ColorEngine.fromOklch(l, c[1], c[2])
            }
            PatternTintMode.SATURATION -> {
                val c = ColorEngine.toOklch(base)
                val chroma = if (a >= 0) c[1] + (MAX_CHROMA - c[1]).coerceAtLeast(0.0) * a else c[1] * (1.0 + a)
                ColorEngine.fromOklch(c[0], chroma, c[2])
            }
            PatternTintMode.OPACITY -> {
                val contrast = if (ColorEngine.lightness(base) > 0.6) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                mixArgb(base, contrast, kotlin.math.abs(tintAmount))
            }
        }
    }

    /** Whether this pattern puts anything on the surface. */
    val isActive: Boolean get() = enabled && kind != PatternKind.NONE && intensity > 0f

    companion object {
        fun of(kind: PatternKind, intensity: Float = kind.defaultIntensity, scale: Float = kind.defaultScale, tint: Int = 0xFFFFFFFF.toInt()) =
            PatternSpec(kind, tint, intensity, scale)
    }
}

@Immutable
data class FillStyle(
    val base: FillBase = FillBase.SOLID,
    val gradient: GradientSpec = GradientSpec(),
    /** Any number of patterns, drawn over the base in this order (first = lowest). */
    val patterns: List<PatternSpec> = emptyList(),
    val gradientAnchor: FillAnchor = FillAnchor.ELEMENT,
    val patternAnchor: FillAnchor = FillAnchor.SCREEN,
    /** Extra gradients over the base (see [GradientLayer]); the base gradient above is the bottom layer. */
    val layers: List<GradientLayer> = emptyList()
) {
    /** The gradient layers that are on and draw something. */
    val activeLayers: List<GradientLayer> get() = layers.filter { it.isActive }

    /**
     * Everything above the base in drawing order (first = lowest): patterns and gradient layers interleaved by each
     * layer's [GradientLayer.slot]. Switched-off ones are included (the editor lists them); renderers skip them.
     */
    fun stack(): List<FillItem> {
        val out = ArrayList<FillItem>()
        val n = patterns.size
        for (slot in 0..n) {
            layers.forEachIndexed { i, l -> if (l.slot.coerceIn(0, n) == slot) out += FillItem.Grad(l, i) }
            if (slot < n) out += FillItem.Pat(patterns[slot], slot)
        }
        return out
    }

    /** This fill rebuilt from a [stack] that was reordered, edited, added to or removed from. */
    fun withStack(items: List<FillItem>): FillStyle {
        val pats = ArrayList<PatternSpec>()
        val grads = ArrayList<GradientLayer>()
        for (it in items) when (it) {
            is FillItem.Pat -> pats += it.spec
            is FillItem.Grad -> grads += it.layer.copy(slot = pats.size)
        }
        return copy(patterns = pats, layers = grads)
    }

    /** The patterns that are switched on and actually draw something, in drawing order. */
    val activePatterns: List<PatternSpec> get() = patterns.filter { it.isActive }

    /** Just a flat colour: nothing to draw beyond it. */
    val isPlain: Boolean get() = base == FillBase.SOLID && activePatterns.isEmpty() && activeLayers.isEmpty()

    /**
     * This fill with the colours of its worked-out patterns (any [PatternSpec.tintMode] but custom) made from
     * [solid], the colour it sits on (its gradient's average when it is a gradient).
     */
    fun withDerivedTints(solid: Int): FillStyle {
        if (patterns.none { it.tintMode != PatternTintMode.CUSTOM }) return this
        val under = representative(solid)
        return copy(patterns = patterns.map { if (it.tintMode == PatternTintMode.CUSTOM) it else it.copy(tint = it.tintOn(under)) })
    }

    /** One flat ARGB colour that stands in for the fill (text contrast, dialogs and menus that can only be flat). */
    fun representative(solid: Int): Int = if (base == FillBase.GRADIENT) gradient.meanColor() else solid

    /** Short description for a settings row. */
    fun summary(): String {
        val baseText = when (base) {
            FillBase.SOLID -> "Solid"
            FillBase.GRADIENT -> "${gradient.kind.label} gradient, ${gradient.cleanStops().size} colours"
        }
        val active = activePatterns
        val extra = activeLayers.size
        val gradients = if (extra > 0) " + $extra gradient layer" + (if (extra > 1) "s" else "") else ""
        return when {
            active.isEmpty() -> baseText + gradients
            active.size == 1 -> "$baseText$gradients + ${active[0].kind.label.lowercase()}"
            else -> "$baseText$gradients + ${active.size} patterns"
        }
    }

    companion object {
        val Plain = FillStyle()

        /** Solid colour with a pattern over it. */
        fun patterned(kind: PatternKind, intensity: Float = kind.defaultIntensity, scale: Float = kind.defaultScale, tint: Int = 0xFFFFFFFF.toInt()) =
            FillStyle(patterns = listOf(PatternSpec.of(kind, intensity, scale, tint)))

        /** A gradient, optionally with a pattern over it. */
        fun ofGradient(g: GradientSpec, pattern: PatternSpec = PatternSpec()) =
            FillStyle(
                base = FillBase.GRADIENT,
                gradient = g,
                patterns = if (pattern.kind == PatternKind.NONE) emptyList() else listOf(pattern)
            )
    }
}

/** A fill together with the solid colour it sits on: everything needed to paint a surface. */
@Immutable
data class ResolvedFill(val base: Color, val style: FillStyle = FillStyle.Plain) {
    val isPlain: Boolean get() = style.isPlain

    /** One flat colour standing in for the whole fill. */
    fun representative(): Color = Color(style.representative(base.toArgb()))
}

/** Roughly the most saturated (OKLCH chroma) a colour in sRGB gets. */
private const val MAX_CHROMA = 0.32

fun mixArgb(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(shift: Int): Int {
        val x = (a shr shift) and 0xFF
        val y = (b shr shift) and 0xFF
        return (x + (y - x) * k).roundToInt().coerceIn(0, 255)
    }
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

// ---------------------------------------------------------------------------------------------
// JSON (theme files and Flex cards store fills the same way)
// ---------------------------------------------------------------------------------------------

/** #RRGGBB, or #AARRGGBB when the colour is not opaque (gradient layers fade out through transparent stops). */
private fun hex(c: Int): String =
    if ((c ushr 24) == 0xFF) formatUs("#%06X", 0xFFFFFF and c) else formatUs("#%08X", c)

private fun parseColorInt(text: String?, fallback: Int): Int {
    if (text == null) return fallback
    return runCatching { parseColorArgb(text) }.getOrDefault(fallback)
}

private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

fun GradientSpec.toJson(): JSONObject = JSONObject().apply {
    put("kind", kind.name)
    put("angle", angle)
    put("centerX", centerX.toDouble())
    put("centerY", centerY.toDouble())
    put("radius", radius.toDouble())
    if (hasPoints) {
        put("startX", startX!!.toDouble()); put("startY", startY!!.toDouble())
        put("endX", endX!!.toDouble()); put("endY", endY!!.toDouble())
    }
    put("stops", JSONArray().also { arr ->
        cleanStops().forEach { arr.put(JSONObject().put("at", it.position.toDouble()).put("color", hex(it.color))) }
    })
}

fun gradientFromJson(o: JSONObject?, fallback: GradientSpec = GradientSpec()): GradientSpec {
    if (o == null) return fallback
    val stops = ArrayList<GradientStop>()
    val arr = o.optJSONArray("stops")
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            stops += GradientStop(
                position = s.optDouble("at", 0.0).toFloat().coerceIn(0f, 1f),
                color = parseColorInt(s.optString("color"), 0xFF000000.toInt())
            )
        }
    }
    return GradientSpec(
        kind = enumOrDefault(o.optString("kind"), fallback.kind),
        angle = o.optInt("angle", fallback.angle),
        centerX = o.optDouble("centerX", fallback.centerX.toDouble()).toFloat().coerceIn(-0.5f, 1.5f),
        centerY = o.optDouble("centerY", fallback.centerY.toDouble()).toFloat().coerceIn(-0.5f, 1.5f),
        radius = o.optDouble("radius", fallback.radius.toDouble()).toFloat().coerceIn(0.1f, 3f),
        stops = if (stops.size >= 2) stops else fallback.stops,
        startX = if (o.has("startX")) o.optDouble("startX").toFloat().coerceIn(-1f, 2f) else null,
        startY = if (o.has("startY")) o.optDouble("startY").toFloat().coerceIn(-1f, 2f) else null,
        endX = if (o.has("endX")) o.optDouble("endX").toFloat().coerceIn(-1f, 2f) else null,
        endY = if (o.has("endY")) o.optDouble("endY").toFloat().coerceIn(-1f, 2f) else null
    )
}

fun PatternSpec.toJson(): JSONObject = JSONObject().apply {
    put("kind", kind.name)
    put("tint", hex(tint))
    put("intensity", intensity.toDouble())
    put("scale", scale.toDouble())
    put("seed", seed)
    put("enabled", enabled)
    if (tintMode != PatternTintMode.CUSTOM) {
        put("tintMode", tintMode.name)
        put("tintAmount", tintAmount.toDouble())
    }
}

fun patternFromJson(o: JSONObject?): PatternSpec {
    if (o == null) return PatternSpec()
    val d = PatternSpec()
    return PatternSpec(
        kind = enumOrDefault(o.optString("kind"), d.kind),
        tint = parseColorInt(o.optString("tint"), d.tint),
        intensity = o.optDouble("intensity", d.intensity.toDouble()).toFloat().coerceIn(0f, 1f),
        scale = o.optDouble("scale", d.scale.toDouble()).toFloat().coerceIn(0.25f, 6f),
        seed = o.optInt("seed", d.seed),
        enabled = o.optBoolean("enabled", d.enabled),
        tintMode = enumOrDefault(o.optString("tintMode"), d.tintMode),
        tintAmount = o.optDouble("tintAmount", d.tintAmount.toDouble()).toFloat().coerceIn(-1f, 1f)
    )
}

fun List<PatternSpec>.toJsonArray(): JSONArray = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }

/** Reads a list of patterns. Anything that is not an object is skipped. */
fun patternsFromJson(arr: JSONArray?): List<PatternSpec> {
    if (arr == null) return emptyList()
    val out = ArrayList<PatternSpec>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out += patternFromJson(o)
    }
    return out
}

/**
 * Reads the patterns of a fill or Flex card: the "patterns" list, or the single "pattern" object that
 * files saved before several patterns were possible have ([legacyKey]).
 */
fun patternsFromJson(o: JSONObject?, listKey: String, legacyKey: String): List<PatternSpec> {
    if (o == null) return emptyList()
    o.optJSONArray(listKey)?.let { return patternsFromJson(it) }
    o.optJSONObject(legacyKey)?.let { legacy ->
        val p = patternFromJson(legacy)
        return if (p.kind == PatternKind.NONE) emptyList() else listOf(p)
    }
    return emptyList()
}

fun FillStyle.toJson(): JSONObject = JSONObject().apply {
    put("base", base.name)
    put("gradient", gradient.toJson())
    put("patterns", patterns.toJsonArray())
    put("gradientAnchor", gradientAnchor.name)
    put("patternAnchor", patternAnchor.name)
    if (layers.isNotEmpty()) put("layers", JSONArray().also { arr -> layers.forEach { arr.put(it.toJson()) } })
}

fun GradientLayer.toJson(): JSONObject = JSONObject().apply {
    put("gradient", gradient.toJson())
    put("opacity", opacity.toDouble())
    put("blend", blend.name)
    put("visible", visible)
    put("slot", slot)
    if (name.isNotEmpty()) put("name", name)
}

fun gradientLayerFromJson(o: JSONObject?): GradientLayer {
    val d = GradientLayer()
    if (o == null) return d
    return GradientLayer(
        gradient = gradientFromJson(o.optJSONObject("gradient"), d.gradient),
        opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat().coerceIn(0f, 1f),
        blend = enumOrDefault(o.optString("blend"), d.blend),
        visible = o.optBoolean("visible", true),
        slot = o.optInt("slot", 0).coerceAtLeast(0),
        name = o.optString("name", "")
    )
}

fun fillStyleFromJson(o: JSONObject?): FillStyle {
    if (o == null) return FillStyle.Plain
    return FillStyle(
        base = enumOrDefault(o.optString("base"), FillBase.SOLID),
        gradient = gradientFromJson(o.optJSONObject("gradient")),
        patterns = patternsFromJson(o, "patterns", "pattern"),
        gradientAnchor = enumOrDefault(o.optString("gradientAnchor"), FillAnchor.ELEMENT),
        patternAnchor = enumOrDefault(o.optString("patternAnchor"), FillAnchor.SCREEN),
        // Files from before gradient layers have none: their one gradient is the base, the bottom layer.
        layers = o.optJSONArray("layers")?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::gradientLayerFromJson) } } ?: emptyList()
    )
}
