package com.ashrdev.aznd.ui.common.share

/** A rectangle that is set again and again (android RectF): the style editor's gesture code works with these. */
internal class FlexRectF {
    var left = 0f
    var top = 0f
    var right = 0f
    var bottom = 0f

    fun set(l: Float, t: Float, r: Float, b: Float) {
        left = l; top = t; right = r; bottom = b
    }

    fun width(): Float = right - left
    fun height(): Float = bottom - top
    fun centerX(): Float = (left + right) * 0.5f
    fun centerY(): Float = (top + bottom) * 0.5f
}
