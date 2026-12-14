package com.ashrdev.aznd.ui.calendar

import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Typeface
import kotlin.math.ceil
import kotlin.math.floor

internal actual fun inkBounds(typeface: Any?, textSizePx: Float, text: String): IntArray {
    val face = (typeface as? Typeface) ?: FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL) ?: Typeface.makeEmpty()
    val font = Font(face, textSizePx)
    val r = font.measureText(text)
    // Whole pixels that hold the ink, as android's getTextBounds gives them.
    return intArrayOf(floor(r.left).toInt(), floor(r.top).toInt(), ceil(r.right).toInt(), ceil(r.bottom).toInt())
}
