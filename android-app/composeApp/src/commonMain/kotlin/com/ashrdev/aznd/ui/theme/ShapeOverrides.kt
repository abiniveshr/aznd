package com.ashrdev.aznd.ui.theme

import com.ashrdev.aznd.platform.json.JSONObject

/** The shape settings an element honours (a control for anything else would do nothing, so the editor leaves it out). */
enum class ShapeProp { CORNER, BORDER, LINE, OPACITY, TEXT, PADDING, BORDER_COLOR, TEXT_COLOR }

/** The kinds of surface a theme's shape settings can vary for. Each can override the theme-wide value. */
enum class ShapeElement(val label: String, val props: Set<ShapeProp>) {
    CARD("Cards", ShapeProp.entries.toSet()),
    HIGHLIGHT("Highlight cards", ShapeProp.entries.toSet()),
    INNER("Inner cards", setOf(ShapeProp.CORNER, ShapeProp.BORDER, ShapeProp.OPACITY, ShapeProp.TEXT, ShapeProp.PADDING, ShapeProp.BORDER_COLOR)),
    BUTTON("Buttons", setOf(ShapeProp.CORNER, ShapeProp.BORDER, ShapeProp.LINE, ShapeProp.BORDER_COLOR, ShapeProp.TEXT_COLOR)),
    FIELD("Text fields", setOf(ShapeProp.CORNER, ShapeProp.BORDER, ShapeProp.LINE, ShapeProp.BORDER_COLOR, ShapeProp.TEXT_COLOR)),
    TOP_BAR("Top bar", setOf(ShapeProp.BORDER, ShapeProp.LINE, ShapeProp.BORDER_COLOR, ShapeProp.TEXT_COLOR)),
    BOTTOM_BAR("Bottom bar", setOf(ShapeProp.BORDER, ShapeProp.LINE, ShapeProp.BORDER_COLOR, ShapeProp.TEXT_COLOR)),
    DIALOG("Dialogs and menus", setOf(ShapeProp.CORNER, ShapeProp.BORDER_COLOR, ShapeProp.TEXT_COLOR))
}

/**
 * One element's own shape settings; a null field follows the theme-wide value. [corner] dp, [border] dp, [opacity] of the
 * element's fill, [textScale] on top of the theme's text size, [padding] extra inner room in dp, [borderColor] and [textColor]
 * (ARGB) in place of the theme's outline and text colours.
 */
data class ShapeOverride(
    val corner: Int? = null,
    val border: Float? = null,
    val borderLine: Boolean? = null,
    val taper: TaperLine? = null,
    val opacity: Float? = null,
    val textScale: Float? = null,
    val padding: Int? = null,
    val borderColor: Int? = null,
    val textColor: Int? = null
) {
    val isEmpty get() = corner == null && border == null && borderLine == null && taper == null && opacity == null && textScale == null && padding == null &&
        borderColor == null && textColor == null

    fun toJson(): JSONObject = JSONObject().apply {
        corner?.let { put("corner", it) }; border?.let { put("border", it.toDouble()) }; borderLine?.let { put("borderLine", it) }
        taper?.let { put("taper", it.toJson()) }; opacity?.let { put("opacity", it.toDouble()) }
        textScale?.let { put("textScale", it.toDouble()) }; padding?.let { put("padding", it) }
        borderColor?.let { put("borderColor", it) }; textColor?.let { put("textColor", it) }
    }

    companion object {
        fun fromJson(o: JSONObject) = ShapeOverride(
            corner = if (o.has("corner")) o.optInt("corner") else null,
            border = if (o.has("border")) o.optDouble("border").toFloat().coerceIn(0f, MAX_BORDER_DP) else null,
            borderLine = if (o.has("borderLine")) o.optBoolean("borderLine") else null,
            taper = if (o.has("taper")) taperLineFromJson(o.optJSONObject("taper")) else null,
            opacity = if (o.has("opacity")) o.optDouble("opacity").toFloat().coerceIn(0f, 1f) else null,
            textScale = if (o.has("textScale")) o.optDouble("textScale").toFloat().coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE) else null,
            padding = if (o.has("padding")) o.optInt("padding").coerceIn(0, 32) else null,
            borderColor = if (o.has("borderColor")) o.optInt("borderColor") else null,
            textColor = if (o.has("textColor")) o.optInt("textColor") else null
        )
    }
}

typealias ShapeOverrides = Map<ShapeElement, ShapeOverride>

fun ShapeOverrides.toJson(): JSONObject = JSONObject().also { o -> forEach { (k, v) -> if (!v.isEmpty) o.put(k.name, v.toJson()) } }

fun shapeOverridesFromJson(o: JSONObject?): ShapeOverrides =
    if (o == null) emptyMap()
    else ShapeElement.entries.mapNotNull { k -> o.optJSONObject(k.name)?.let { k to ShapeOverride.fromJson(it) } }.toMap()

/** Changes [elements]' overrides in one go; an override that ends up empty is dropped. */
fun ShapeOverrides.edit(elements: Collection<ShapeElement>, t: (ShapeOverride) -> ShapeOverride): ShapeOverrides {
    val out = LinkedHashMap(this)
    for (e in elements) {
        val next = t(this[e] ?: ShapeOverride())
        if (next.isEmpty) out.remove(e) else out[e] = next
    }
    return out
}

/** The settings with each element's border / corner overrides folded into the theme-wide fields the components read. */
internal fun ThemeSettings.withOverridesApplied(): ThemeSettings {
    if (shapes.isEmpty()) return this
    val c = shapes[ShapeElement.CARD]; val t = shapes[ShapeElement.TOP_BAR]; val b = shapes[ShapeElement.BOTTOM_BAR]
    val f = shapes[ShapeElement.FIELD]; val bt = shapes[ShapeElement.BUTTON]
    return copy(
        cardBorder = c?.border ?: cardBorder, cardBorderLine = c?.borderLine ?: cardBorderLine,
        topBarBorder = t?.border ?: topBarBorder, topBarBorderLine = t?.borderLine ?: topBarBorderLine,
        bottomBarBorder = b?.border ?: bottomBarBorder, bottomBarBorderLine = b?.borderLine ?: bottomBarBorderLine,
        fieldBorder = f?.border ?: fieldBorder, fieldBorderLine = f?.borderLine ?: fieldBorderLine,
        outlinedButtonBorder = bt?.border ?: outlinedButtonBorder, outlinedButtonBorderLine = bt?.borderLine ?: outlinedButtonBorderLine,
        filledButtonBorder = bt?.border ?: filledButtonBorder, filledButtonBorderLine = bt?.borderLine ?: filledButtonBorderLine,
        buttonCorner = bt?.corner ?: buttonCorner,
        borderTaper = c?.taper ?: borderTaper
    )
}

/** [fill] with [opacity] of its colours (base, gradient stops, pattern tints). */
fun ResolvedFill.withOpacity(opacity: Float?): ResolvedFill {
    if (opacity == null || opacity >= 0.999f) return this
    fun a(argb: Int): Int = ((argb ushr 24) * opacity).toInt().coerceIn(0, 255) shl 24 or (argb and 0xFFFFFF)
    return ResolvedFill(base.copy(alpha = base.alpha * opacity), ThemeDerive.mapFill(style, ::a))
}

/** The border colour of [element]: its own override, else the theme's outline. */
fun AzndStyle.borderColourOf(element: ShapeElement): androidx.compose.ui.graphics.Color =
    shapes[element]?.borderColor?.let { androidx.compose.ui.graphics.Color(it) } ?: outline

/** The shape settings of [element] with the theme-wide corner as the default. */
fun AzndStyle.cornerOf(element: ShapeElement): Int = shapes[element]?.corner ?: cardCorner

