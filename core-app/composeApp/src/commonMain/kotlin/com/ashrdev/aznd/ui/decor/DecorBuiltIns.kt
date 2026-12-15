package com.ashrdev.aznd.ui.decor

import com.ashrdev.aznd.ui.common.share.FlexBlockType

/** The decors that ship with the app (read-only; duplicate to change). */
object DecorBuiltIns {
    const val CHRISTMAS_ID = "builtin_christmas"

    private fun shape(
        id: String, type: String, content: String, anchor: DecorAnchor, w: Float, h: Float = w,
        ox: Float = 0f, oy: Float = 0f, rotation: Float = 0f, opacity: Float = 1f, layer: DecorLayer = DecorLayer.FRONT,
        clip: Boolean = false, keepRatio: Boolean = true, colors: List<ColorRef> = emptyList(), screens: Set<String> = emptySet(), flip: Boolean = false
    ) = Decoration(
        id = id, kind = DecorKind.SHAPE, content = content, colors = colors, type = type, screens = screens, anchor = anchor,
        ox = ox, oy = oy, w = w, h = h, keepRatio = keepRatio, rotation = rotation, opacity = opacity, layer = layer, clip = clip, flip = flip
    )

    /**
     * Christmas: string lights hanging off the top bar, snow on the tops of cards, a candy stripe over the bottom bar, holly and
     * baubles on highlights and tiles, a few flakes drifting in the screen corner. The Flex half dresses the poster the same way
     * (lights along the top, snow on the tiles, a small tree and star at the foot).
     */
    val christmas: Decor by lazy {
        val flex = setOf(DecorScreens.FLEX_POSTER)
        val wire = listOf(ColorRef.of(DecorRole.OUTLINE))
        val list = mutableListOf(
            shape("c_lights", DecorTypes.TOP_BAR, "lights", DecorAnchor.TOP, w = 1f, h = 0.075f, oy = 1f, colors = wire),
            shape("c_snow_card", DecorTypes.CARD, "snowcap", DecorAnchor.TOP, w = 1f, h = 0.032f, clip = true),
            shape("c_snow_hl", DecorTypes.HIGHLIGHT, "snowcap", DecorAnchor.TOP, w = 1f, h = 0.04f, clip = true),
            shape("c_holly_hl", DecorTypes.HIGHLIGHT, "holly", DecorAnchor.TOP_END, w = 0.2f, ox = -0.025f, oy = -0.2f),
            shape("c_candy", DecorTypes.BOTTOM_BAR, "candy", DecorAnchor.TOP, w = 1f, h = 0.022f),
            shape("c_bauble_tile", DecorTypes.STAT_TILE, "bauble", DecorAnchor.TOP_END, w = 0.13f, ox = -0.05f, oy = -0.1f, rotation = 8f),
            shape("c_flake_cal", DecorTypes.CALENDAR, "snowflake", DecorAnchor.TOP_END, w = 0.14f, ox = -0.02f, oy = -0.03f, opacity = 0.9f),
            shape("c_flake1", DecorTypes.SCREEN, "snowflake", DecorAnchor.TOP_END, w = 0.1f, ox = -0.2f, oy = 0.012f, opacity = 0.7f, layer = DecorLayer.BEHIND, rotation = 12f),
            shape("c_flake2", DecorTypes.SCREEN, "snowflake", DecorAnchor.TOP_END, w = 0.055f, ox = -0.3f, oy = 0.03f, opacity = 0.5f, layer = DecorLayer.BEHIND),
            shape("c_tree", DecorTypes.SCREEN, "tree", DecorAnchor.BOTTOM_END, w = 0.16f, ox = -0.04f, oy = -0.13f, opacity = 0.9f, layer = DecorLayer.BEHIND),
            // The poster
            shape("p_lights", DecorTypes.POSTER, "lights", DecorAnchor.TOP, w = 1f, h = 0.06f, oy = 0.004f, colors = wire, screens = flex),
            shape("p_tree", DecorTypes.POSTER, "tree", DecorAnchor.BOTTOM_END, w = 0.085f, ox = -0.04f, oy = -0.012f, screens = flex),
            shape("p_star", DecorTypes.POSTER, "xstar", DecorAnchor.BOTTOM, w = 0.045f, oy = -0.02f, screens = flex),
            shape("p_holly", FlexBlock(FlexBlockType.HEADER), "holly", DecorAnchor.TOP_END, w = 0.17f, ox = -0.02f, oy = -0.1f, screens = flex)
        )
        for (t in listOf(FlexBlockType.STREAKS, FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN, FlexBlockType.GRAPH, FlexBlockType.CALENDAR, FlexBlockType.DAY_NOTE)) {
            list += shape("p_snow_${t.name}", FlexBlock(t), "snowcap", DecorAnchor.TOP, w = 1f, h = 0.04f, clip = true, screens = flex)
        }
        Decor(CHRISTMAS_ID, "Christmas", list, builtIn = true)
    }

    private fun FlexBlock(t: FlexBlockType) = DecorTypes.flexKey(t)

    val all: List<Decor> get() = listOf(christmas)
}
