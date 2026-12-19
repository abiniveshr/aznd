package com.ashrdev.aznd.ui.decor

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas

private fun textPaint(bold: Boolean, typeface: Any?, size: Float, color: Int): Paint {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.style = Paint.Style.FILL; p.color = color; p.textSize = size
    val base = (typeface as? Typeface) ?: Typeface.DEFAULT
    p.typeface = Typeface.create(base, if (bold) Typeface.BOLD else Typeface.NORMAL)
    return p
}

internal actual fun decorTextWidth(text: String, bold: Boolean, typeface: Any?, size: Float): Float =
    textPaint(bold, typeface, size, 0xFF000000.toInt()).measureText(text)

internal actual fun decorDrawText(canvas: Canvas, text: String, bold: Boolean, typeface: Any?, color: Int, size: Float, maxWidth: Float, cx: Float, cy: Float) {
    val p = textPaint(bold, typeface, size, color)
    val tw = p.measureText(text)
    if (tw > maxWidth) p.textSize = p.textSize * maxWidth / tw
    p.textAlign = Paint.Align.CENTER
    canvas.nativeCanvas.drawText(text, cx, cy - (p.ascent() + p.descent()) / 2, p)
}
