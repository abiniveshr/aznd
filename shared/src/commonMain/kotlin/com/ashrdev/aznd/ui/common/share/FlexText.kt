package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.Canvas

// The narrow text seam of the Flex painter. The painter wraps and measures text itself (runt prices, balanced and high
// quality breaks, tag runs), so on Android these are android.text.StaticLayout / TextPaint exactly as before and posters
// stay pixel-identical; desktop (and later iOS) implement them on Skia (paragraphs, fonts), best effort.

/** The platform's typeface object (android.graphics.Typeface on Android, a Skia Typeface on desktop). */
expect class FlexTypeface

enum class FlexTextAlign { LEFT, CENTER, RIGHT }

/** How a [FlexTextLayout] aligns its lines in its width (android Layout.Alignment): [OPPOSITE] is the right edge for left-to-right text. */
enum class FlexLayoutAlign { NORMAL, CENTER, OPPOSITE }

/** Line breaking strategies (the values of android Layout.BREAK_STRATEGY_*). */
object FlexBreak {
    const val HIGH_QUALITY = 1
    const val BALANCED = 2
}

/**
 * A text paint (android TextPaint with the anti-alias flag): size, typeface, colour, letter spacing and alignment, with the
 * measures the painter reads. [color] is ARGB; [alpha] (0..255) replaces the colour's own alpha, as android Paint.alpha does.
 */
expect class FlexTextPaint {
    constructor()
    constructor(other: FlexTextPaint)

    var textSize: Float
    var typeface: FlexTypeface
    var color: Int
    var alpha: Int
    var letterSpacing: Float
    var textAlign: FlexTextAlign

    /** OpenType features, as in CSS ("tnum"); null for none. */
    var fontFeatureSettings: String?

    /** Copies everything of [other] into this paint (android Paint.set). */
    fun set(other: FlexTextPaint)

    fun setShadowLayer(radius: Float, dx: Float, dy: Float, color: Int)

    /** How wide [text] is on one line. */
    fun measureText(text: String): Float

    /** The distance from the baseline up to the top of the font (negative, as android Paint.ascent()). */
    fun ascent(): Float

    /** The distance from the baseline down to the bottom of the font (positive). */
    fun descent(): Float
}

/** Draws [text] with its baseline at [y]; [x] is its left, middle or right per the paint's [FlexTextPaint.textAlign]. */
expect fun Canvas.drawFlexText(text: String, x: Float, y: Float, paint: FlexTextPaint)

/**
 * [text] wrapped in [width] pixels on whole lines: no hyphens, no ellipsis, no line limit, no font padding (android
 * StaticLayout with HYPHENATION_FREQUENCY_NONE and includePad false). [formatted], when given, is the same text with its coloured and
 * smaller runs (see [FormattedText]); it is [text] too.
 */
internal expect class FlexTextLayout(
    text: CharSequence, formatted: FormattedText?, paint: FlexTextPaint, width: Int, align: FlexLayoutAlign, breakStrategy: Int
) {
    val text: CharSequence
    val lineCount: Int
    val width: Int
    val height: Int

    fun getLineStart(line: Int): Int
    fun getLineEnd(line: Int): Int
    fun getLineTop(line: Int): Int
    fun getLineBottom(line: Int): Int
    fun getLineBaseline(line: Int): Int
    fun getLineAscent(line: Int): Int
    fun getLineDescent(line: Int): Int
    fun getLineLeft(line: Int): Float
    fun getLineRight(line: Int): Float
    fun getLineWidth(line: Int): Float

    /** Draws the text with its top left corner at the canvas origin. */
    fun draw(canvas: Canvas)
}
