package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontFeature
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.TextBlobBuilder
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.paragraph.Alignment
import org.jetbrains.skia.paragraph.FontCollection
import org.jetbrains.skia.paragraph.Paragraph
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skia.paragraph.TextStyle
import kotlin.math.ceil

// iOS: the seam on Skia (the same code as desktop: skiko renders on both). Line breaking is the Skia paragraph's (greedy; "balanced" is approximated by narrowing the
// width while the line count stays), so lines can differ from Android's StaticLayout.

actual typealias FlexTypeface = Typeface

internal fun defaultFlexTypeface(): Typeface =
    FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL) ?: Typeface.makeEmpty()

actual class FlexTextPaint {
    actual constructor()

    actual constructor(other: FlexTextPaint) {
        set(other)
    }

    private var fontCache: Font? = null

    actual var textSize: Float = 12f
        set(v) { field = v; fontCache = null }
    actual var typeface: FlexTypeface = defaultFlexTypeface()
        set(v) { field = v; fontCache = null }

    /** ARGB; the alpha is part of it. */
    actual var color: Int = 0xFF000000.toInt()
    actual var alpha: Int
        get() = color ushr 24
        set(v) { color = (color and 0xFFFFFF) or (v.coerceIn(0, 255) shl 24) }
    actual var letterSpacing: Float = 0f
    actual var textAlign: FlexTextAlign = FlexTextAlign.LEFT
    actual var fontFeatureSettings: String? = null
    private var shadow: IntArray? = null
    private var shadowGeom: FloatArray? = null

    actual fun set(other: FlexTextPaint) {
        textSize = other.textSize
        typeface = other.typeface
        color = other.color
        letterSpacing = other.letterSpacing
        textAlign = other.textAlign
        fontFeatureSettings = other.fontFeatureSettings
        shadow = other.shadow
        shadowGeom = other.shadowGeom
    }

    actual fun setShadowLayer(radius: Float, dx: Float, dy: Float, color: Int) {
        if (radius <= 0f) {
            shadow = null
            shadowGeom = null
        } else {
            shadow = intArrayOf(color)
            shadowGeom = floatArrayOf(radius, dx, dy)
        }
    }

    internal val font: Font
        get() = fontCache ?: Font(typeface, textSize).also {
            it.isSubpixel = true
            fontCache = it
        }

    actual fun measureText(text: String): Float {
        if (text.isEmpty()) return 0f
        return font.measureTextWidth(text) + letterSpacing * textSize * text.length
    }

    actual fun ascent(): Float = font.metrics.ascent
    actual fun descent(): Float = font.metrics.descent

    internal fun skiaPaint(): Paint = Paint().also { p ->
        p.isAntiAlias = true
        p.color = color
        val g = shadowGeom
        val c = shadow
        if (g != null && c != null) {
            val sigma = g[0] * 0.57735f + 0.5f
            p.imageFilter = ImageFilter.makeDropShadow(g[1], g[2], sigma, sigma, c[0])
        }
    }
}

actual fun Canvas.drawFlexText(text: String, x: Float, y: Float, paint: FlexTextPaint) {
    if (text.isEmpty()) return
    val total = paint.measureText(text)
    val left = when (paint.textAlign) {
        FlexTextAlign.LEFT -> x
        FlexTextAlign.CENTER -> x - total / 2f
        FlexTextAlign.RIGHT -> x - total
    }
    val font = paint.font
    val sk = paint.skiaPaint()
    if (paint.letterSpacing == 0f) {
        nativeCanvas.drawString(text, left, y, font, sk)
    } else {
        val glyphs = font.getStringGlyphs(text)
        val widths = font.getWidths(glyphs)
        val xs = FloatArray(glyphs.size)
        var at = left
        val gap = paint.letterSpacing * paint.textSize
        for (i in glyphs.indices) {
            xs[i] = at
            at += widths[i] + gap
        }
        val blob = TextBlobBuilder().appendRunPosH(font, glyphs, xs, y).build()
        if (blob != null) nativeCanvas.drawTextBlob(blob, 0f, 0f, sk)
    }
}

private val collection: FontCollection by lazy { FontCollection().setDefaultFontManager(FontMgr.default) }

internal actual class FlexTextLayout actual constructor(
    text: CharSequence, formatted: FormattedText?, paint: FlexTextPaint, width: Int, align: FlexLayoutAlign, breakStrategy: Int
) {
    actual val text: CharSequence = formatted ?: text
    private val paragraph: Paragraph
    private val metrics: Array<org.jetbrains.skia.paragraph.LineMetrics>
    private val useWidth: Int

    init {
        val plain = this.text.toString()
        fun build(w: Int): Paragraph {
            val ps = ParagraphStyle()
            ps.alignment = when (align) {
                FlexLayoutAlign.NORMAL -> Alignment.LEFT
                FlexLayoutAlign.CENTER -> Alignment.CENTER
                FlexLayoutAlign.OPPOSITE -> Alignment.RIGHT
            }
            val b = ParagraphBuilder(ps, collection)
            fun style(size: Float, color: Int): TextStyle {
                val ts = TextStyle()
                ts.typeface = paint.typeface
                ts.fontSize = size
                ts.color = color
                ts.letterSpacing = paint.letterSpacing * size
                paint.fontFeatureSettings?.split(',')?.map { it.trim().trim('\'', '"') }?.filter { it.isNotEmpty() }
                    ?.forEach { ts.addFontFeature(FontFeature(it, 1)) }
                return ts
            }
            if (formatted == null) {
                b.pushStyle(style(paint.textSize, paint.color))
                b.addText(plain)
                b.popStyle()
            } else {
                for (i in formatted.segs.indices) {
                    val seg = formatted.segs[i]
                    if (seg.text.isEmpty()) continue
                    val p = FlexTextPaint(paint)
                    formatted.styleRun(i, p)
                    formatted.sizeRun(i, p)
                    b.pushStyle(style(p.textSize, p.color))
                    b.addText(seg.text)
                    b.popStyle()
                }
            }
            val para = b.build()
            para.layout(w.toFloat())
            return para
        }
        var w = width.coerceAtLeast(1)
        var para = build(w)
        if (breakStrategy == FlexBreak.BALANCED && para.lineMetrics.size > 1) {
            // Balanced: the narrowest width that still gives the same number of lines.
            val lines = para.lineMetrics.size
            var lo = (width * 0.4f).toInt().coerceAtLeast(1)
            var hi = w
            while (hi - lo > 2) {
                val mid = (lo + hi) / 2
                val probe = build(mid)
                if (probe.lineMetrics.size <= lines) hi = mid else lo = mid
            }
            if (hi != w) {
                // Lay it out in the narrow width, but keep the alignment inside the full one.
                w = hi
                para = build(hi)
            }
        }
        useWidth = width
        paragraph = para
        metrics = para.lineMetrics
    }

    actual val lineCount: Int get() = metrics.size
    actual val width: Int get() = useWidth
    actual val height: Int get() = ceil(paragraph.height).toInt()

    actual fun getLineStart(line: Int): Int = metrics[line].startIndex
    actual fun getLineEnd(line: Int): Int = metrics[line].endIncludingNewline
    actual fun getLineTop(line: Int): Int = (metrics[line].baseline - metrics[line].ascent).toInt()
    actual fun getLineBottom(line: Int): Int = ceil(metrics[line].baseline + metrics[line].descent).toInt()
    actual fun getLineBaseline(line: Int): Int = metrics[line].baseline.toInt()
    actual fun getLineAscent(line: Int): Int = (-metrics[line].ascent).toInt()
    actual fun getLineDescent(line: Int): Int = ceil(metrics[line].descent).toInt()
    actual fun getLineLeft(line: Int): Float = metrics[line].left.toFloat()
    actual fun getLineRight(line: Int): Float = metrics[line].right.toFloat()
    actual fun getLineWidth(line: Int): Float = metrics[line].width.toFloat()

    actual fun draw(canvas: Canvas) {
        paragraph.paint(canvas.nativeCanvas, 0f, 0f)
    }
}
