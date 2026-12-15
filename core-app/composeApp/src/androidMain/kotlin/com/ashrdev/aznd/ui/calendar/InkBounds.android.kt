package com.ashrdev.aznd.ui.calendar

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface

internal actual fun inkBounds(typeface: Any?, textSizePx: Float, text: String): IntArray {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = textSizePx
        if (typeface is Typeface) this.typeface = typeface
    }
    val r = Rect()
    paint.getTextBounds(text, 0, text.length, r)
    return intArrayOf(r.left, r.top, r.right, r.bottom)
}
