package com.ashrdev.aznd.platform

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Android's `Color.HSVToColor` for shared code: hue 0..360, saturation and value 0..1 to an opaque ARGB int
 * (same sector maths and rounding as Skia's SkHSVToColor).
 */
fun hsvToArgbInt(h: Float, s: Float, v: Float): Int {
    val sat = s.coerceIn(0f, 1f)
    val value = v.coerceIn(0f, 1f)
    val r: Float
    val g: Float
    val b: Float
    if (sat == 0f) {
        r = value; g = value; b = value
    } else {
        val hx = if (h < 0f || h >= 360f) 0f else h / 60f
        val w = floor(hx)
        val f = hx - w
        val p = value * (1 - sat)
        val q = value * (1 - sat * f)
        val t = value * (1 - sat * (1 - f))
        when (w.toInt()) {
            0 -> { r = value; g = t; b = p }
            1 -> { r = q; g = value; b = p }
            2 -> { r = p; g = value; b = t }
            3 -> { r = p; g = q; b = value }
            4 -> { r = t; g = p; b = value }
            else -> { r = value; g = p; b = q }
        }
    }
    return (0xFF shl 24) or ((r * 255f).roundToInt() shl 16) or ((g * 255f).roundToInt() shl 8) or (b * 255f).roundToInt()
}

/** Android's `Color.colorToHSV` for shared code: writes hue (0..360), saturation and value (0..1) into [out]. */
fun argbToHsv(argb: Int, out: FloatArray) {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = (max - min).toFloat()
    out[2] = max / 255f
    if (max == 0) {
        out[1] = 0f
        out[0] = 0f
        return
    }
    out[1] = delta / max
    if (delta == 0f) {
        out[0] = 0f
        return
    }
    var h = when (max) {
        r -> (g - b) / delta
        g -> 2f + (b - r) / delta
        else -> 4f + (r - g) / delta
    }
    h *= 60f
    if (h < 0f) h += 360f
    out[0] = h
}
