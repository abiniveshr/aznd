package com.ashrdev.aznd.platform

/** Android's `android.graphics.Color` for shared code: ARGB ints made, taken apart and named the way Android does it. */
object AColor {
    const val BLACK: Int = 0xFF000000.toInt()
    const val DKGRAY: Int = 0xFF444444.toInt()
    const val GRAY: Int = 0xFF888888.toInt()
    const val LTGRAY: Int = 0xFFCCCCCC.toInt()
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val TRANSPARENT: Int = 0

    fun alpha(color: Int): Int = color ushr 24
    fun red(color: Int): Int = (color shr 16) and 0xFF
    fun green(color: Int): Int = (color shr 8) and 0xFF
    fun blue(color: Int): Int = color and 0xFF

    fun rgb(red: Int, green: Int, blue: Int): Int = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int = (alpha shl 24) or (red shl 16) or (green shl 8) or blue

    /** Android's Color.colorToHSV. */
    fun colorToHSV(color: Int, hsv: FloatArray) = argbToHsv(color, hsv)

    /** Android's Color.HSVToColor (opaque). */
    fun HSVToColor(hsv: FloatArray): Int = hsvToArgbInt(hsv[0], hsv[1], hsv[2])
}
