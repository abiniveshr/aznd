package com.ashrdev.aznd.ui.decor

import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.platform.randomHexId

/*
 * Decor: decorations (images, vector shapes, text) attached to element types, saved on their own and applied with any theme.
 * One engine for the app and for Flex (a Flex module is an element type, the poster is a screen):
 *  - DecorModel.kt     this file: the model and its JSON
 *  - DecorRegistry.kt  element types, screens (static catalog + the runtime registry), ScreenId
 *  - DecorStore.kt     saved decors, the active one, the editor's working copy
 *  - DecorRender.kt    draws decorations on an android Canvas (so Compose and the Flex painter share it)
 *  - DecorShapes.kt    the built-in vector art
 *  - Decorated.kt      Modifier.decorated(type), what shared elements call
 */

/** The theme roles a decoration's colour can follow. */
enum class DecorRole(val label: String) {
    PRIMARY("Primary"), SECONDARY("Secondary"), TERTIARY("Tertiary"), TEXT("Text"), SURFACE("Surface"),
    HIGHLIGHT("Highlight"), OUTLINE("Outline"), ERROR("Error")
}

/** A colour: a theme role (follows the theme) or a fixed ARGB override. */
data class ColorRef(val role: DecorRole? = null, val argb: Int = 0) {
    fun encode(): String = role?.name ?: formatUs("#%08X", argb)

    companion object {
        fun of(r: DecorRole) = ColorRef(r)
        fun fixed(argb: Int) = ColorRef(null, argb)
        fun decode(s: String): ColorRef? = when {
            s.startsWith("#") -> s.drop(1).toLongOrNull(16)?.let { fixed(it.toInt()) }
            else -> DecorRole.entries.firstOrNull { it.name == s }?.let { of(it) }
        }
    }
}

enum class DecorKind(val label: String) { SHAPE("Shape"), IMAGE("Image"), TEXT("Text") }

enum class DecorAnchor(val label: String) {
    TOP_START("Top left"), TOP("Top"), TOP_END("Top right"),
    START("Left"), CENTER("Centre"), END("Right"),
    BOTTOM_START("Bottom left"), BOTTOM("Bottom"), BOTTOM_END("Bottom right");

    /** 0 start, .5 centre, 1 end across the element. */
    val fx: Float get() = when (this) { TOP_START, START, BOTTOM_START -> 0f; TOP, CENTER, BOTTOM -> .5f; else -> 1f }
    val fy: Float get() = when (this) { TOP_START, TOP, TOP_END -> 0f; START, CENTER, END -> .5f; else -> 1f }
}

enum class DecorLayer(val label: String) { BEHIND("Behind content"), FRONT("In front of content") }

/**
 * One decoration. The box is [w] x [h] (shares of the element's width and height; with [keepRatio] the height follows the
 * width so the art keeps its proportions), pinned to [anchor] and moved by [ox], [oy] (shares of the element). [type] is
 * the element key (see [DecorTypes]); [screens] empty means every screen.
 */
data class Decoration(
    val id: String = newDecorId(),
    val name: String = "",
    val kind: DecorKind = DecorKind.SHAPE,
    /** SHAPE: a [DecorShapes] id. IMAGE: a uri, "asset:<name>" or "res:<name>". TEXT: the text. */
    val content: String = "star",
    val colors: List<ColorRef> = emptyList(),
    val bold: Boolean = true,
    val type: String = DecorTypes.CARD,
    val screens: Set<String> = emptySet(),
    val anchor: DecorAnchor = DecorAnchor.TOP_END,
    val ox: Float = 0f,
    val oy: Float = 0f,
    val w: Float = 0.16f,
    val h: Float = 0.16f,
    val keepRatio: Boolean = true,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val layer: DecorLayer = DecorLayer.FRONT,
    val clip: Boolean = false,
    val flip: Boolean = false,
    val enabled: Boolean = true,
    /** Across ([pxX]) and down ([pxY]): [ox] / [w] and [oy] / [h] are card pixels, not shares of the element (decorations made from a Flex style's old elements). */
    val pxX: Boolean = false,
    val pxY: Boolean = false
) {
    fun appliesTo(screen: String, t: String): Boolean = enabled && type == t && (screens.isEmpty() || screen in screens)
    fun title(): String = name.ifBlank {
        when (kind) {
            DecorKind.SHAPE -> decorShapeLabel(content) ?: "Shape"
            DecorKind.IMAGE -> "Image"
            DecorKind.TEXT -> content.take(18).ifBlank { "Text" }
        }
    }
}

fun newDecorId(): String = "d" + randomHexId(10)

/** A saved bundle of decorations. Built-ins ([builtIn]) are read-only. */
data class Decor(
    val id: String,
    val name: String,
    val decorations: List<Decoration> = emptyList(),
    val builtIn: Boolean = false,
    val updatedAt: Long = 0L
) {
    fun forElement(screen: String, type: String): List<Decoration> = decorations.filter { it.appliesTo(screen, type) }
    fun hasBehind(screen: String, type: String): Boolean = decorations.any { it.appliesTo(screen, type) && it.layer == DecorLayer.BEHIND }
    fun hasAny(screen: String, type: String): Boolean = decorations.any { it.appliesTo(screen, type) }

    companion object {
        val None = Decor("none", "None", builtIn = true)
        fun newId(): String = "decor_" + randomHexId(10)
    }
}

// --------------------------------------------------------------------------------------------- JSON

private inline fun <reified T : Enum<T>> enumOf(s: String?, d: T): T = enumValues<T>().firstOrNull { it.name == s } ?: d

fun Decoration.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("kind", kind.name).put("content", content)
    .put("colors", JSONArray(colors.map { it.encode() })).put("bold", bold)
    .put("type", type).put("screens", JSONArray(screens.toList().sorted()))
    .put("anchor", anchor.name).put("ox", ox.toDouble()).put("oy", oy.toDouble())
    .put("w", w.toDouble()).put("h", h.toDouble()).put("keepRatio", keepRatio)
    .put("rotation", rotation.toDouble()).put("opacity", opacity.toDouble())
    .put("layer", layer.name).put("clip", clip).put("flip", flip).put("enabled", enabled)
    .apply { if (pxX) put("pxX", true); if (pxY) put("pxY", true) }

fun decorationFromJson(o: JSONObject): Decoration {
    val d = Decoration()
    val cols = ArrayList<ColorRef>()
    o.optJSONArray("colors")?.let { a -> for (i in 0 until a.length()) ColorRef.decode(a.optString(i))?.let { cols += it } }
    val scr = LinkedHashSet<String>()
    o.optJSONArray("screens")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { scr += it } }
    return Decoration(
        id = o.optString("id").ifBlank { newDecorId() }, name = o.optString("name"),
        kind = enumOf(o.optString("kind"), d.kind), content = o.optString("content", d.content),
        colors = cols, bold = o.optBoolean("bold", d.bold),
        type = o.optString("type", d.type), screens = scr,
        anchor = enumOf(o.optString("anchor"), d.anchor),
        ox = o.optDouble("ox", 0.0).toFloat(), oy = o.optDouble("oy", 0.0).toFloat(),
        w = o.optDouble("w", d.w.toDouble()).toFloat().coerceIn(0.01f, if (o.optBoolean("pxX")) 8000f else 3f),
        h = o.optDouble("h", d.h.toDouble()).toFloat().coerceIn(0.01f, if (o.optBoolean("pxY")) 8000f else 3f),
        keepRatio = o.optBoolean("keepRatio", d.keepRatio),
        rotation = o.optDouble("rotation", 0.0).toFloat(), opacity = o.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
        layer = enumOf(o.optString("layer"), d.layer), clip = o.optBoolean("clip", false), flip = o.optBoolean("flip", false),
        enabled = o.optBoolean("enabled", true),
        pxX = o.optBoolean("pxX", false), pxY = o.optBoolean("pxY", false)
    )
}

fun Decor.toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("updatedAt", updatedAt)
    .put("decorations", JSONArray(decorations.map { it.toJson() }))

fun decorFromJson(o: JSONObject): Decor {
    val list = ArrayList<Decoration>()
    o.optJSONArray("decorations")?.let { a -> for (i in 0 until a.length()) runCatching { decorationFromJson(a.getJSONObject(i)) }.getOrNull()?.let { list += it } }
    return Decor(o.optString("id").ifBlank { Decor.newId() }, o.optString("name", "Decor"), list, false, o.optLong("updatedAt"))
}
