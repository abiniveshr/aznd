package com.ashrdev.aznd.ui.common.share

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.CharacterStyle
import android.text.style.MetricAffectingSpan
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas

// Android: the seam is android.text, exactly as the painter used it before.

actual typealias FlexTypeface = Typeface

private fun FlexTextAlign.toNative(): Paint.Align = when (this) {
    FlexTextAlign.LEFT -> Paint.Align.LEFT
    FlexTextAlign.CENTER -> Paint.Align.CENTER
    FlexTextAlign.RIGHT -> Paint.Align.RIGHT
}

private fun Paint.Align.toCommon(): FlexTextAlign = when (this) {
    Paint.Align.LEFT -> FlexTextAlign.LEFT
    Paint.Align.CENTER -> FlexTextAlign.CENTER
    Paint.Align.RIGHT -> FlexTextAlign.RIGHT
}

actual class FlexTextPaint private constructor(internal val native: TextPaint) {
    actual constructor() : this(TextPaint(Paint.ANTI_ALIAS_FLAG))
    actual constructor(other: FlexTextPaint) : this(TextPaint(other.native))

    actual var textSize: Float
        get() = native.textSize
        set(v) { native.textSize = v }
    actual var typeface: FlexTypeface
        get() = native.typeface
        set(v) { native.typeface = v }
    actual var color: Int
        get() = native.color
        set(v) { native.color = v }
    actual var alpha: Int
        get() = native.alpha
        set(v) { native.alpha = v }
    actual var letterSpacing: Float
        get() = native.letterSpacing
        set(v) { native.letterSpacing = v }
    actual var textAlign: FlexTextAlign
        get() = native.textAlign.toCommon()
        set(v) { native.textAlign = v.toNative() }
    actual var fontFeatureSettings: String?
        get() = native.fontFeatureSettings
        set(v) { native.fontFeatureSettings = v }

    actual fun set(other: FlexTextPaint) {
        native.set(other.native)
    }

    actual fun setShadowLayer(radius: Float, dx: Float, dy: Float, color: Int) {
        native.setShadowLayer(radius, dx, dy, color)
    }

    actual fun measureText(text: String): Float = native.measureText(text)
    actual fun ascent(): Float = native.ascent()
    actual fun descent(): Float = native.descent()
}

actual fun Canvas.drawFlexText(text: String, x: Float, y: Float, paint: FlexTextPaint) {
    nativeCanvas.drawText(text, x, y, paint.native)
}

/** Makes the run it covers smaller (a tag), whatever size the paint it is laid out with has. */
private class TagSize(val frac: Float, val bodyPx: Float) : MetricAffectingSpan() {
    override fun updateMeasureState(tp: TextPaint) {
        tp.textSize = tagPx(tp.textSize, frac, bodyPx)
    }

    override fun updateDrawState(tp: TextPaint) = updateMeasureState(tp)
}

private class Run(val f: FormattedText, val i: Int) : CharacterStyle() {
    override fun updateDrawState(tp: TextPaint) {
        when (f.modes[i]) {
            1 -> tp.alpha = (tp.alpha * FORMATTED_DIM).toInt()
            2 -> {
                val color = f.colors[i]
                val a = (tp.alpha * (color ushr 24)) / 255
                tp.color = (color and 0xFFFFFF) or (a shl 24)
            }
        }
    }
}

/** [f] as a spanned text: a span per coloured run, per small tag and per tag line. Made once per text. */
private fun spannedOf(f: FormattedText): SpannableString {
    (f.platform as? SpannableString)?.let { return it }
    val segs = f.segs
    val sp = SpannableString(f.plain)
    var at = 0
    for (i in segs.indices) {
        val n = segs[i].text.length
        if (n > 0 && (segs[i].rule != null || segs[i].dim)) sp.setSpan(Run(f, i), at, at + n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (n > 0 && segs[i].size < 1f) sp.setSpan(TagSize(segs[i].size, segs[i].bodyPx), at, at + n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // The opening tag line sits at the left and the closing one at the right, whatever the text's alignment.
        if (n > 0 && segs[i].para != 0) {
            val align = if (segs[i].para == 1) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
            sp.setSpan(AlignmentSpan.Standard(align), at, at + n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        at += n
    }
    f.platform = sp
    return sp
}

internal actual class FlexTextLayout actual constructor(
    text: CharSequence, formatted: FormattedText?, paint: FlexTextPaint, width: Int, align: FlexLayoutAlign, breakStrategy: Int
) {
    private val layout: StaticLayout
    actual val text: CharSequence

    init {
        val src: CharSequence = formatted?.let { spannedOf(it) } ?: text
        this.text = src
        layout = StaticLayout.Builder.obtain(src, 0, src.length, paint.native, width)
            .setAlignment(
                when (align) {
                    FlexLayoutAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                    FlexLayoutAlign.OPPOSITE -> Layout.Alignment.ALIGN_OPPOSITE
                    FlexLayoutAlign.NORMAL -> Layout.Alignment.ALIGN_NORMAL
                }
            )
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setBreakStrategy(breakStrategy)
            .setIncludePad(false)
            .build()
    }

    actual val lineCount: Int get() = layout.lineCount
    actual val width: Int get() = layout.width
    actual val height: Int get() = layout.height

    actual fun getLineStart(line: Int): Int = layout.getLineStart(line)
    actual fun getLineEnd(line: Int): Int = layout.getLineEnd(line)
    actual fun getLineTop(line: Int): Int = layout.getLineTop(line)
    actual fun getLineBottom(line: Int): Int = layout.getLineBottom(line)
    actual fun getLineBaseline(line: Int): Int = layout.getLineBaseline(line)
    actual fun getLineAscent(line: Int): Int = layout.getLineAscent(line)
    actual fun getLineDescent(line: Int): Int = layout.getLineDescent(line)
    actual fun getLineLeft(line: Int): Float = layout.getLineLeft(line)
    actual fun getLineRight(line: Int): Float = layout.getLineRight(line)
    actual fun getLineWidth(line: Int): Float = layout.getLineWidth(line)

    actual fun draw(canvas: Canvas) {
        layout.draw(canvas.nativeCanvas)
    }
}
