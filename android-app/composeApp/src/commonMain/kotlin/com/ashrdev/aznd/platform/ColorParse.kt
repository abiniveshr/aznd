package com.ashrdev.aznd.platform

/**
 * Android's `Color.parseColor`, for shared code: "#RRGGBB" (made opaque), "#AARRGGBB", or one of Android's colour
 * names ("red", "grey", "teal", …, any case). Throws [IllegalArgumentException] for anything else, as Android does.
 */
fun parseColorArgb(text: String): Int {
    if (text.startsWith("#")) {
        var color = text.substring(1).toLong(16)
        when (text.length) {
            7 -> color = color or 0x00000000FF000000L
            9 -> {}
            else -> throw IllegalArgumentException("Unknown color")
        }
        return color.toInt()
    }
    return COLOR_NAMES[text.lowercase()] ?: throw IllegalArgumentException("Unknown color")
}

private val COLOR_NAMES: Map<String, Int> = mapOf(
    "black" to 0xFF000000.toInt(), "darkgray" to 0xFF444444.toInt(), "gray" to 0xFF888888.toInt(),
    "lightgray" to 0xFFCCCCCC.toInt(), "white" to 0xFFFFFFFF.toInt(), "red" to 0xFFFF0000.toInt(),
    "green" to 0xFF00FF00.toInt(), "blue" to 0xFF0000FF.toInt(), "yellow" to 0xFFFFFF00.toInt(),
    "cyan" to 0xFF00FFFF.toInt(), "magenta" to 0xFFFF00FF.toInt(), "aqua" to 0xFF00FFFF.toInt(),
    "fuchsia" to 0xFFFF00FF.toInt(), "darkgrey" to 0xFF444444.toInt(), "grey" to 0xFF888888.toInt(),
    "lightgrey" to 0xFFCCCCCC.toInt(), "lime" to 0xFF00FF00.toInt(), "maroon" to 0xFF800000.toInt(),
    "navy" to 0xFF000080.toInt(), "olive" to 0xFF808000.toInt(), "purple" to 0xFF800080.toInt(),
    "silver" to 0xFFC0C0C0.toInt(), "teal" to 0xFF008080.toInt(),
)
