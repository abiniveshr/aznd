package com.ashrdev.aznd.ui.calendar

/**
 * Where the glyphs of [text] really sit, as whole pixels (android Paint.getTextBounds): left, top, right, bottom, with x from
 * the text's origin and y from its baseline (top is negative). [typeface] is the platform's own typeface object, or null.
 */
internal expect fun inkBounds(typeface: Any?, textSizePx: Float, text: String): IntArray
