package com.ashrdev.aznd.ui.common.share

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.CharacterStyle
import android.text.style.MetricAffectingSpan
import com.ashrdev.aznd.ui.theme.GradientKind
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.mixArgb
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * What the painter needs of a poster style (see FlexPosterStyle.kt for the model):
 *  - [FlexColors]          contrast maths and the colour rules
 *  - [FormattedText]       a text with its tag parts coloured, measured and drawn by the painter like any text
 *  - [PosterStyleRuntime]       a poster style prepared for drawing (templates split, elements sorted), cached by id
 *  - [FlexPosterStyleRuntime]   where those are found: stored poster styles, built-ins and the editor's unsaved previews
 *  - [FlexBackdrop]        the background behind a point of the card, estimated without reading pixels
 */

/** An element's box on the card (card pixels) as the editor needs it to select and move it. */
class FlexElementBox(
    val elementId: String,
    /** The card the element is attached to (its block id) for a Tile anchor, null for a Poster anchor. */
    val blockId: Int?,
    /** The unrotated box. The element is rotated [rotation] degrees clockwise around its centre. */
    val rect: RectF,
    val rotation: Float,
    val flipH: Boolean
) {
    /** True when ([x], [y]) is inside the element's box, allowing for its rotation. */
    fun contains(x: Float, y: Float): Boolean {
        val cx = rect.centerX()
        val cy = rect.centerY()
        if (rotation == 0f) return rect.contains(x, y)
        val rad = Math.toRadians(-rotation.toDouble())
        val dx = x - cx
        val dy = y - cy
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
        return abs(rx) <= rect.width() / 2f && abs(ry) <= rect.height() / 2f
    }
}

/** Where an element's box is inside its anchor box ([ax], [ay], [aw], [ah]), written into [out] (card pixels). */
internal fun flexElementRect(e: FlexElement, ax: Float, ay: Float, aw: Float, ah: Float, out: RectF) {
    val w = if (e.xUnit == FlexUnit.PIXELS) e.w else e.w * aw
    val h = if (e.yUnit == FlexUnit.PIXELS) e.h else e.h * ah
    val x = ax + if (e.xUnit == FlexUnit.PIXELS) e.x else e.x * aw
    val dy = if (e.yUnit == FlexUnit.PIXELS) e.y else e.y * ah
    val y = if (e.pinBottom) ay + ah - dy - h else ay + dy
    out.set(x, y, x + w, y + h)
}

/** The extra margin (top plus bottom, card pixels) the poster style [posterStyleId] reserves; 0 for Plain. */
internal fun flexPosterStyleInsets(posterStyleId: String?): Float {
    if (posterStyleId == null) return 0f
    val rt = FlexPosterStyleRuntime.of(posterStyleId) ?: return 0f
    return rt.insetTop + rt.insetBottom
}

// ---------------------------------------------------------------------------------------------
// Colours
// ---------------------------------------------------------------------------------------------

internal object FlexColors {
    private val linear = FloatArray(256) { i ->
        val c = i / 255f
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    }

    private data class RangeKey(val rule: FlexColorRule.Range, val bg: Int)

    private val ranges = ConcurrentHashMap<RangeKey, Int>()

    /** WCAG relative luminance (0..1) of an opaque colour. */
    fun luminance(c: Int): Float =
        0.2126f * linear[(c shr 16) and 0xFF] + 0.7152f * linear[(c shr 8) and 0xFF] + 0.0722f * linear[c and 0xFF]

    fun contrastOfLuminance(a: Float, b: Float): Float = (max(a, b) + 0.05f) / (min(a, b) + 0.05f)

    fun contrast(a: Int, b: Int): Float = contrastOfLuminance(luminance(a), luminance(b))

    /** [src] (with its own alpha) over the opaque [dst], opaque. */
    fun over(src: Int, dst: Int): Int {
        val a = (src ushr 24) / 255f
        if (a >= 0.999f) return src or (0xFF shl 24)
        val r = (((src shr 16) and 0xFF) * a + ((dst shr 16) and 0xFF) * (1f - a)).roundToInt()
        val g = (((src shr 8) and 0xFF) * a + ((dst shr 8) and 0xFF) * (1f - a)).roundToInt()
        val b = ((src and 0xFF) * a + (dst and 0xFF) * (1f - a)).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** An opaque colour from HSL: [h] 0..360, [s] and [l] 0..1. */
    fun hsl(h: Float, s: Float, l: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = l - c / 2f
        val r: Float
        val g: Float
        val b: Float
        when {
            hh < 60f -> { r = c; g = x; b = 0f }
            hh < 120f -> { r = x; g = c; b = 0f }
            hh < 180f -> { r = 0f; g = c; b = x }
            hh < 240f -> { r = 0f; g = x; b = c }
            hh < 300f -> { r = x; g = 0f; b = c }
            else -> { r = c; g = 0f; b = x }
        }
        fun ch(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    private fun pickRange(r: FlexColorRule.Range, bg: Int): Int {
        val lo = min(r.lightMin, r.lightMax).coerceIn(0f, 1f)
        val hi = max(r.lightMin, r.lightMax).coerceIn(0f, 1f)
        val sat = r.sat.coerceIn(0f, 1f)
        val bgLum = luminance(bg)
        val mid = (lo + hi) / 2f
        var best = hsl(r.hue, sat, mid)
        var bestContrast = -1f
        var d = 0f
        val reach = (hi - lo) / 2f
        while (d <= reach + 0.0001f) {
            var side = 0
            while (side < 2) {
                // The middle first, then one step below and above it, and so on outwards.
                val l = if (side == 0) mid - d else mid + d
                if (side == 1 && d == 0f) break
                if (l >= lo - 0.0001f && l <= hi + 0.0001f) {
                    val rgb = hsl(r.hue, sat, l.coerceIn(0f, 1f))
                    val c = contrastOfLuminance(luminance(rgb), bgLum)
                    if (c >= 4.5f) return rgb
                    if (c > bestContrast) {
                        bestContrast = c
                        best = rgb
                    }
                }
                side++
            }
            d += 0.01f
        }
        return best
    }

    fun resolve(rule: FlexColorRule, theme: FlexThemeColors, bg: Int): Int = when (rule) {
        is FlexColorRule.Theme -> {
            val base = theme.of(rule.which)
            val a = (((base ushr 24) * rule.alpha.coerceIn(0f, 1f)).roundToInt()).coerceIn(0, 255)
            (base and 0xFFFFFF) or (a shl 24)
        }
        is FlexColorRule.Fixed -> rule.argb
        is FlexColorRule.PickTwo -> if (contrast(rule.a, bg) >= contrast(rule.b, bg)) rule.a else rule.b
        is FlexColorRule.Range -> {
            val key = RangeKey(rule, bg)
            ranges[key] ?: run {
                if (ranges.size > 4096) ranges.clear()
                val v = pickRange(rule, bg)
                ranges[key] = v
                v
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Formatted text
// ---------------------------------------------------------------------------------------------

/**
 * One run of a formatted text: [rule] colours it (null: the paint's colour, dimmed when [dim]). [size] is its share of the
 * text's size (1: the text's own; a small tag is less, see [tagPx]) and [bodyPx] the body text size it is kept under.
 * [para] is 0 for the text and an inline tag, 1 for the opening tag line of a corners template, 2 for its closing tag line.
 */
internal class StyleSeg(
    val text: String, val rule: FlexColorRule?, val dim: Boolean,
    val size: Float = 1f, val bodyPx: Float = 0f, val para: Int = 0
)

/**
 * The size a tag run is drawn at when the text around it is [text] px: [frac] of it, but not under the least text size
 * ([FlexRole.STEPS] first, of [bodyPx]) and not over the body text size, and never over the text itself.
 */
internal fun tagPx(text: Float, frac: Float, bodyPx: Float): Float {
    val want = text * frac
    if (bodyPx <= 0f) return want
    return want.coerceIn(bodyPx * FlexRole.STEPS.first(), bodyPx).coerceAtMost(text)
}

/** Makes the run it covers smaller (a tag), whatever size the paint it is laid out with has. */
private class TagSize(val frac: Float, val bodyPx: Float) : MetricAffectingSpan() {
    override fun updateMeasureState(tp: TextPaint) {
        tp.textSize = tagPx(tp.textSize, frac, bodyPx)
    }

    override fun updateDrawState(tp: TextPaint) = updateMeasureState(tp)
}

private const val DIM = 0.55f

private fun applyRunStyle(tp: TextPaint, mode: Int, color: Int) {
    when (mode) {
        1 -> tp.alpha = (tp.alpha * DIM).toInt()
        2 -> {
            val a = (tp.alpha * (color ushr 24)) / 255
            tp.color = (color and 0xFFFFFF) or (a shl 24)
        }
    }
}

/**
 * A text made of coloured runs (the text and the tag parts of a template). It is a [CharSequence] of its plain text,
 * so it measures and wraps like any text; [spanned] is the same text with a span per coloured run. The colours are set
 * for the place it is drawn at ([bind]) just before drawing, so one cached instance serves every draw on a thread:
 * instances are never shared between threads (they live in the painter's per-thread kit).
 */
internal class FormattedText(val segs: Array<StyleSeg>) : CharSequence {
    val plain: String = buildString { for (s in segs) append(s.text) }

    /** True when some run is drawn smaller than the text (a small tag). */
    val hasSmall: Boolean = segs.any { it.size < 1f }

    /** How many lines of their own the tags take (a corners template: 0 to 2), which a title's two lines do not count. */
    val tagLines: Int = segs.count { it.para != 0 && it.text != "\n" }
    private val modes = IntArray(segs.size)
    private val colors = IntArray(segs.size)

    private inner class Run(val i: Int) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) = applyRunStyle(tp, modes[i], colors[i])
    }

    val spanned: SpannableString by lazy(LazyThreadSafetyMode.NONE) {
        val sp = SpannableString(plain)
        var at = 0
        for (i in segs.indices) {
            val n = segs[i].text.length
            if (n > 0 && (segs[i].rule != null || segs[i].dim)) sp.setSpan(Run(i), at, at + n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (n > 0 && segs[i].size < 1f) sp.setSpan(TagSize(segs[i].size, segs[i].bodyPx), at, at + n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            // The opening tag line sits at the left and the closing one at the right, whatever the text's alignment.
            if (n > 0 && segs[i].para != 0) {
                val align = if (segs[i].para == 1) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
                sp.setSpan(AlignmentSpan.Standard(align), at, at + n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            at += n
        }
        sp
    }

    /** [tp] (a copy of the paint the text is drawn with) set up for the size of run [i]. */
    fun sizeRun(i: Int, tp: TextPaint) {
        if (segs[i].size < 1f) tp.textSize = tagPx(tp.textSize, segs[i].size, segs[i].bodyPx)
    }

    /** How wide this text is on one line drawn with [p]: a small tag counts at its own size, a corners template reads as if inline. */
    fun width(p: TextPaint): Float {
        if (!hasSmall && tagLines == 0) return p.measureText(plain)
        val q = TextPaint()
        var w = 0f
        for (i in segs.indices) {
            // The line breaks of a corners template mean nothing on one line.
            if (segs[i].para != 0 && segs[i].text == "\n") continue
            q.set(p)
            sizeRun(i, q)
            w += q.measureText(segs[i].text)
        }
        return w
    }

    /** The widest word of this text drawn with [p] (words break at spaces and new lines; a small tag counts at its own size). */
    fun widestWord(p: TextPaint): Float {
        val q = TextPaint()
        var widest = 0f
        var word = 0f
        for (i in segs.indices) {
            q.set(p)
            sizeRun(i, q)
            val parts = segs[i].text.split(' ', '\n', '\t')
            for (k in parts.indices) {
                // A break before this part ends the word that went on so far.
                if (k > 0) {
                    widest = max(widest, word)
                    word = 0f
                }
                word += q.measureText(parts[k])
            }
        }
        return max(widest, word)
    }

    /** Chooses every run's colour for a place whose background is [bg] (opaque). */
    fun bind(theme: FlexThemeColors, bg: Int) {
        for (i in segs.indices) {
            val s = segs[i]
            val rule = s.rule
            if (rule != null) {
                modes[i] = 2
                colors[i] = FlexColors.resolve(rule, theme, bg)
            } else {
                modes[i] = if (s.dim) 1 else 0
            }
        }
    }

    /** Sets [tp] (a copy of the paint the text is drawn with) up for run [i], as [bind] chose. */
    fun styleRun(i: Int, tp: TextPaint) = applyRunStyle(tp, modes[i], colors[i])

    override val length: Int get() = plain.length
    override fun get(index: Int): Char = plain[index]
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = plain.subSequence(startIndex, endIndex)
    override fun toString(): String = plain
}

private data class StyleKey(val rt: PosterStyleRuntime, val role: Int, val tile: Int, val text: String, val wrap: Boolean, val bodyPx: Float)
private data class JoinKey(val sep: String, val a: CharSequence, val b: CharSequence)

/** a, then [sep], then b, each optional; formatted runs are kept. Cached in [cache] (the painter's per-thread kit) so the same text is the same object on every draw. */
internal fun joinFormatted(cache: HashMap<Any, CharSequence>, sep: String, a: CharSequence?, b: CharSequence?): CharSequence {
    if (a == null) return b ?: ""
    if (b == null) return a
    if (a !is FormattedText && b !is FormattedText) return "$a$sep$b"
    val key = JoinKey(sep, a, b)
    cache[key]?.let { return it }
    val out = ArrayList<StyleSeg>()
    fun add(x: CharSequence) {
        if (x is FormattedText) out.addAll(x.segs) else out.add(StyleSeg(x.toString(), null, false))
    }
    add(a)
    out.add(StyleSeg(sep, null, false))
    add(b)
    val made = FormattedText(out.toTypedArray())
    cache[key] = made
    return made
}

// ---------------------------------------------------------------------------------------------
// A poster style ready to draw
// ---------------------------------------------------------------------------------------------

/** The most a reserving element may keep clear in one band, card pixels (a poster is only so tall). */
private const val FLEX_RESERVE_MAX = 320f

private val ROLES = FlexTextRole.entries
private val TILES = FlexBlockType.entries

/** A role style with its template split: [parts] in order, [isText] true where the original text goes. */
private class Compiled(val style: FlexRoleStyle, val parts: Array<String>, val isText: BooleanArray)

private fun compile(style: FlexRoleStyle): Compiled {
    val parts = ArrayList<String>()
    val text = ArrayList<Boolean>()
    val t = style.template
    var i = 0
    while (true) {
        val at = t.indexOf(FLEX_TEXT_TOKEN, i)
        if (at < 0) {
            if (i < t.length) {
                parts += t.substring(i)
                text += false
            }
            break
        }
        if (at > i) {
            parts += t.substring(i, at)
            text += false
        }
        parts += ""
        text += true
        i = at + FLEX_TEXT_TOKEN.length
    }
    return Compiled(style, parts.toTypedArray(), text.toBooleanArray())
}

/** A poster style prepared for the painter. Immutable and shared by every thread; what changes per draw lives in the kit. */
internal class PosterStyleRuntime(val posterStyle: FlexPosterStyle, val stamp: Long, val draftId: String? = null) {
    val font: FlexFont? = posterStyle.font
    /** The room kept clear above and under the tiles: the style's own margins plus what its reserving Poster elements need. */
    val insetTop: Float = posterStyle.insetTop.coerceIn(0, FLEX_POSTER_STYLE_MAX_INSET).toFloat() +
        posterStyle.reservedTop(FlexAnchor.Poster).coerceIn(0f, FLEX_RESERVE_MAX)
    val insetBottom: Float = posterStyle.insetBottom.coerceIn(0, FLEX_POSTER_STYLE_MAX_INSET).toFloat() +
        posterStyle.reservedBottom(FlexAnchor.Poster).coerceIn(0f, FLEX_RESERVE_MAX)

    /** What the reserving elements of each card type keep clear at the top and the bottom of its tile, card pixels (see [FlexElement.reserve]). */
    private val tileTop = FloatArray(TILES.size) { posterStyle.reservedTop(FlexAnchor.Tile(TILES[it])).coerceIn(0f, FLEX_RESERVE_MAX) }
    private val tileBottom = FloatArray(TILES.size) { posterStyle.reservedBottom(FlexAnchor.Tile(TILES[it])).coerceIn(0f, FLEX_RESERVE_MAX) }
    fun reservedTop(type: FlexBlockType): Float = tileTop[type.ordinal]
    fun reservedBottom(type: FlexBlockType): Float = tileBottom[type.ordinal]
    val below: Array<FlexElement> = posterStyle.elements.filter { it.layer == FlexLayer.BELOW_TILES }.toTypedArray()
    val above: Array<FlexElement> = posterStyle.elements.filter { it.layer == FlexLayer.ABOVE_TILES }.toTypedArray()
    val decor: com.ashrdev.aznd.ui.decor.Decor? = FlexDecorBridge.decorOf(posterStyle.decorId)
    val hasElements: Boolean = below.isNotEmpty() || above.isNotEmpty() || decor != null

    private val base = arrayOfNulls<Compiled>(ROLES.size).also { arr ->
        for ((role, style) in posterStyle.roles) arr[role.ordinal] = compile(style)
    }
    private val tiles = arrayOfNulls<Array<Compiled?>>(TILES.size).also { arr ->
        for ((tile, roles) in posterStyle.tileRoles) {
            val per = arrayOfNulls<Compiled>(ROLES.size)
            for ((role, style) in roles) per[role.ordinal] = compile(style)
            arr[tile.ordinal] = per
        }
    }

    private fun compiled(role: FlexTextRole, tile: FlexBlockType?): Compiled? =
        (if (tile != null) tiles[tile.ordinal]?.get(role.ordinal) else null) ?: base[role.ordinal]

    /** The font text of [role] on a card of type [tile] is drawn in, null for the poster's own. */
    fun fontFor(role: FlexTextRole?, tile: FlexBlockType?): FlexFont? {
        if (role != null) compiled(role, tile)?.style?.font?.let { return it }
        return font
    }

    /**
     * [text] as the poster style says it should be drawn for [role] on a card of type [tile]: the template around it, its
     * case, its colours. [wrap] false leaves the template out (only case and the text colour apply). Returns [text]
     * itself when the poster style does nothing to it. [cache] is the calling thread's. [bodyPx] is the body text size in
     * the paint's units, which small tags are kept under (0: no limit).
     */
    fun styled(
        cache: HashMap<Any, CharSequence>, role: FlexTextRole, tile: FlexBlockType?, text: String, wrap: Boolean, bodyPx: Float = 0f
    ): CharSequence {
        val comp = compiled(role, tile) ?: return text
        val st = comp.style
        val plainText = if (wrap) st.isPlainText else st.textColor == null
        if (plainText && st.case == FlexCase.AS_IS) return text
        val key = StyleKey(this, role.ordinal, tile?.ordinal ?: -1, text, wrap, bodyPx)
        cache[key]?.let { return it }
        val cased = st.case.applyTo(text)
        val size = st.tagSize.coerceIn(0.1f, 1f)
        val made: CharSequence = when {
            plainText -> cased
            !wrap -> FormattedText(arrayOf(StyleSeg(cased, st.textColor, false)))
            st.tagPlacement == FlexTagPlacement.CORNERS && comp.isText.any { it } -> FormattedText(cornered(comp, cased, size, bodyPx))
            else -> FormattedText(Array(comp.parts.size) { i ->
                if (comp.isText[i]) StyleSeg(cased, st.textColor, false)
                else StyleSeg(comp.parts[i], st.tagColor, st.tagColor == null, size, bodyPx)
            })
        }
        cache[key] = made
        return made
    }
}

/**
 * The runs of a corners template: what comes before the first token as a small line of its own, then the text (and what
 * lies between tokens), then what comes after the last token as a small line of its own, each line with no spaces round it.
 */
private fun cornered(comp: Compiled, cased: String, size: Float, bodyPx: Float): Array<StyleSeg> {
    val st = comp.style
    val first = comp.isText.indexOfFirst { it }
    val last = comp.isText.indexOfLast { it }
    val out = ArrayList<StyleSeg>()
    fun tag(s: String, para: Int) = StyleSeg(s, st.tagColor, st.tagColor == null, size, bodyPx, para)
    val open = (0 until first).joinToString("") { comp.parts[it] }.trim()
    if (open.isNotEmpty()) {
        out += tag(open, 1)
        out += tag("\n", 1)
    }
    for (i in first..last) {
        out += if (comp.isText[i]) StyleSeg(cased, st.textColor, false) else StyleSeg(comp.parts[i], st.tagColor, st.tagColor == null)
    }
    val close = (last + 1 until comp.parts.size).joinToString("") { comp.parts[it] }.trim()
    if (close.isNotEmpty()) {
        out += StyleSeg("\n", null, false)
        out += tag(close, 2)
    }
    return out.toTypedArray()
}

/** Where poster styles are found for drawing. */
internal object FlexPosterStyleRuntime {
    private const val DRAFT = "~"
    private const val DRAFTS_KEPT = 32

    private val MISSING = Any()
    private val cache = ConcurrentHashMap<String, Any>()
    private val drafts = ArrayList<PosterStyleRuntime>()
    private var draftSeq = 0L

    /**
     * The poster style [id] ready for drawing: the stored one, else the built-in of that id, else null (Plain). Loaded on
     * first use (the store needs [FlexFonts.appContext]) and kept until [invalidate]d by a save.
     */
    fun of(id: String?): PosterStyleRuntime? {
        if (id == null) return null
        if (id.startsWith(DRAFT)) return synchronized(drafts) { drafts.firstOrNull { it.draftId == id } }
        val hit = cache[id]
        if (hit != null) return if (hit === MISSING) null else hit as PosterStyleRuntime
        val ctx = FlexFonts.appContext ?: return null
        val found = runCatching { FlexPosterStyleStore(ctx).get(id) }.getOrNull() ?: FlexPosterStyles.shippedById(id)
        val rt = found?.let { PosterStyleRuntime(it, it.updatedAt * 31L + it.hashCode() + (FlexDecorBridge.decorOf(it.decorId)?.hashCode() ?: 0)) }
        cache[id] = rt ?: MISSING
        return rt
    }

    /** Forgets what was loaded for [id] (null: everything): the poster style changed or is gone. */
    fun invalidate(id: String?) {
        if (id == null) cache.clear() else cache.remove(id)
    }

    /** The id an unsaved [posterStyle] is drawn under (see [FlexPosterStyles.preview]). */
    fun draft(posterStyle: FlexPosterStyle): String = synchronized(drafts) {
        drafts.firstOrNull { it.posterStyle === posterStyle }?.let { return@synchronized it.draftId!! }
        draftSeq++
        val id = "$DRAFT$draftSeq"
        drafts.add(PosterStyleRuntime(posterStyle, -draftSeq, id))
        while (drafts.size > DRAFTS_KEPT) drafts.removeAt(0)
        id
    }
}

// ---------------------------------------------------------------------------------------------
// The background behind a point
// ---------------------------------------------------------------------------------------------

private val photoAverages = WeakHashMap<Bitmap, Int>()

private fun averageOf(bmp: Bitmap): Int = synchronized(photoAverages) {
    photoAverages.getOrPut(bmp) {
        runCatching { Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0) }.getOrDefault(Color.DKGRAY) or (0xFF shl 24)
    }
}

/**
 * The colour behind a point of the card, worked out from the style (nothing is read back from pixels, so it works on
 * any canvas): the solid colour; the gradient's colour at the point; a photo's average colour darkened by its dim;
 * and, where a tile's panel has been drawn over the point, the panel's colour over that. Patterns and blur are ignored.
 * One per draw; [addPanel] is called as panels are drawn, [colorAt] by text and elements choosing their colour.
 */
internal class FlexBackdrop {
    private var st: FlexStyle = FlexStyle()
    private var photo: Bitmap? = null
    private var w = 1f
    private var h = 1f
    private var prepared = false
    private var kind = GradientKind.LINEAR
    private var pos = FloatArray(0)
    private var col = IntArray(0)
    private var angle = 0
    private var cx = 0f
    private var cy = 0f
    private var radius = 1f
    private var flat = 0

    private val rects = FloatArray(MAX_PANELS * 4)
    private val fills = IntArray(MAX_PANELS)
    private var count = 0

    /** Starts a new draw of a card [w] by [h] in style [st] (whose background photo, if any, is [photo]); forgets every panel. */
    fun reset(st: FlexStyle, photo: Bitmap?, w: Float, h: Float) {
        this.st = st.shown()
        this.photo = photo
        this.w = w
        this.h = h
        prepared = false
        count = 0
    }

    /** A panel drawn over [l], [t], [r], [b] (card pixels) with [argb] (its alpha is its strength). */
    fun addPanel(l: Float, t: Float, r: Float, b: Float, argb: Int) {
        if (count == MAX_PANELS) {
            System.arraycopy(rects, 4, rects, 0, (MAX_PANELS - 1) * 4)
            System.arraycopy(fills, 1, fills, 0, MAX_PANELS - 1)
            count--
        }
        val i = count * 4
        rects[i] = l
        rects[i + 1] = t
        rects[i + 2] = r
        rects[i + 3] = b
        fills[count] = argb
        count++
    }

    private fun prepare() {
        prepared = true
        flat = st.bgA or (0xFF shl 24)
        val photo = photo
        if (st.bgMode == FlexBgMode.PHOTO && photo != null) {
            val dim = (st.photoDim.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            flat = FlexColors.over(dim shl 24, averageOf(photo))
            kind = GradientKind.LINEAR
            pos = FloatArray(0)
            return
        }
        if (st.bgMode != FlexBgMode.GRADIENT) {
            pos = FloatArray(0)
            return
        }
        val g = st.bgGradient ?: GradientSpec.of(GradientKind.LINEAR, st.gradientAngle, st.bgA, st.bgB)
        val stops = g.cleanStops()
        pos = FloatArray(stops.size) { stops[it].position }
        col = IntArray(stops.size) { stops[it].color }
        kind = g.kind
        angle = g.angle
        cx = w * g.centerX
        cy = h * g.centerY
        radius = max(1f, g.radius * hypot(w, h) / 2f)
    }

    private fun gradientAt(t: Float): Int {
        val x = t.coerceIn(0f, 1f)
        if (x <= pos[0]) return col[0]
        for (i in 0 until pos.size - 1) {
            if (x <= pos[i + 1]) {
                val span = (pos[i + 1] - pos[i]).coerceAtLeast(0.0001f)
                return mixArgb(col[i], col[i + 1], (x - pos[i]) / span)
            }
        }
        return col[pos.size - 1]
    }

    private fun baseAt(x: Float, y: Float): Int {
        if (pos.isEmpty()) return flat
        val t = when (kind) {
            GradientKind.LINEAR -> {
                val rad = Math.toRadians(angle.toDouble())
                val dx = cos(rad).toFloat()
                val dy = sin(rad).toFloat()
                val half = (abs(w * dx) + abs(h * dy)) / 2f
                if (half <= 0f) 0.5f else 0.5f + ((x - w / 2f) * dx + (y - h / 2f) * dy) / (2f * half)
            }
            GradientKind.RADIAL -> hypot(x - cx, y - cy) / radius
            GradientKind.SWEEP -> {
                val deg = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat() - angle
                (((deg % 360f) + 360f) % 360f) / 360f
            }
        }
        return gradientAt(t) or (0xFF shl 24)
    }

    /** The opaque colour behind the card point ([x], [y]). */
    fun colorAt(x: Float, y: Float): Int {
        if (!prepared) prepare()
        var c = baseAt(x, y)
        for (i in 0 until count) {
            val k = i * 4
            if (x >= rects[k] && x <= rects[k + 2] && y >= rects[k + 1] && y <= rects[k + 3]) c = FlexColors.over(fills[i], c)
        }
        return c
    }

    private companion object {
        const val MAX_PANELS = 64
    }
}

/**
 * The colour behind the card point ([x], [y]) of a card [cardW] by [cardH] in style [style], worked out the way the
 * painter does for colour rules (solid, gradient at that point, or the average of [photo] darkened by its dim; no panels).
 * For the editor's live swatch: `rule.resolve(FlexThemeColors(style), flexBackdropColor(style, w, h, x, y))`.
 */
fun flexBackdropColor(style: FlexStyle, cardW: Float, cardH: Float, x: Float, y: Float, photo: Bitmap? = null): Int =
    FlexBackdrop().also { it.reset(style, photo, cardW, cardH) }.colorAt(x, y)
