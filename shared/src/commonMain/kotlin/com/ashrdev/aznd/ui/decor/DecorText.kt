package com.ashrdev.aznd.ui.decor

import androidx.compose.ui.graphics.Canvas

// Text on a decor canvas: the one place decor drawing needs the platform's own text engine (Compose has no text drawing on a bare Canvas).

/** The width of [text] at [size] pixels in [typeface] (bold or not): android Paint.measureText. */
internal expect fun decorTextWidth(text: String, bold: Boolean, typeface: Any?, size: Float): Float

/**
 * Draws [text] centred on ([cx], [cy]) (by its ascent and descent) in [color], [size] pixels high, made smaller to fit
 * [maxWidth] when it is wider.
 */
internal expect fun decorDrawText(canvas: Canvas, text: String, bold: Boolean, typeface: Any?, color: Int, size: Float, maxWidth: Float, cx: Float, cy: Float)
