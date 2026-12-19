package com.ashrdev.aznd.ui.decor

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Typeface

private fun fontOf(bold: Boolean, typeface: Any?, size: Float): Font {
    val base = (typeface as? Typeface) ?: FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL) ?: Typeface.makeEmpty()
    val face = if (bold) FontMgr.default.matchFamilyStyle(base.familyName, FontStyle.BOLD) ?: base else base
    return Font(face, size)
}

internal actual fun decorTextWidth(text: String, bold: Boolean, typeface: Any?, size: Float): Float =
    fontOf(bold, typeface, size).measureTextWidth(text)

internal actual fun decorDrawText(canvas: Canvas, text: String, bold: Boolean, typeface: Any?, color: Int, size: Float, maxWidth: Float, cx: Float, cy: Float) {
    var font = fontOf(bold, typeface, size)
    val tw = font.measureTextWidth(text)
    if (tw > maxWidth) font = fontOf(bold, typeface, size * maxWidth / tw)
    val m = font.metrics
    val paint = Paint().apply { isAntiAlias = true; this.color = color }
    canvas.nativeCanvas.drawString(text, cx - font.measureTextWidth(text) / 2f, cy - (m.ascent + m.descent) / 2f, font, paint)
}
