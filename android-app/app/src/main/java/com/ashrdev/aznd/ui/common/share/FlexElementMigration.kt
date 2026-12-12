package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.net.Uri
import com.ashrdev.aznd.ui.decor.ColorRef
import com.ashrdev.aznd.ui.decor.Decor
import com.ashrdev.aznd.ui.decor.DecorAnchor
import com.ashrdev.aznd.ui.decor.DecorKind
import com.ashrdev.aznd.ui.decor.DecorLayer
import com.ashrdev.aznd.ui.decor.DecorRole
import com.ashrdev.aznd.ui.decor.DecorScreens
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.DecorTypes
import com.ashrdev.aznd.ui.decor.Decoration
import java.io.File
import kotlin.math.roundToInt

/**
 * The one-time move of a poster style's own elements ([FlexPosterStyle.elements], the old drawing path) onto the shared Decor engine:
 * the elements Decor can draw exactly as they were (a picture, a plain rectangle or circle filled with a poster colour or a fixed
 * colour, on the poster or on every card of a type) become decorations of a decor of their own ([decorIdOf]) that the poster style
 * then names ([FlexPosterStyle.decorId]). What Decor cannot say (text with tokens and alignment, outlines, rounded and line shapes,
 * colours picked against the background, elements that reserve room on a card, a style that already names a shared decor, the
 * built-in styles) stays an element and is drawn as before. The room a converted Poster element reserved moves to
 * [FlexPosterStyle.insetTop] / [FlexPosterStyle.insetBottom]. Old JSON stays readable: decoding is unchanged, this runs after it.
 */
internal object FlexElementMigration {
    /** [style] after the move ([decor] null: nothing was converted and [style] is the one that came in). */
    class Result(val style: FlexPosterStyle, val decor: Decor?)

    /** The id of the decor made from the elements of poster style [styleId]. */
    fun decorIdOf(styleId: String): String = "flexstyle_$styleId"

    /** [imageRef] gives a stable reference (a uri) for the picture of an image element, null when it cannot be kept. */
    fun migrate(style: FlexPosterStyle, imageRef: (FlexElement.Image) -> String?): Result {
        if (style.isShipped || style.decorId != null || style.elements.isEmpty()) return Result(style, null)
        var converted = LinkedHashMap<String, Decoration>()
        for (e in style.elements) toDecoration(e, imageRef)?.let { converted[e.id] = it }
        if (converted.isEmpty()) return Result(style, null)

        // What the converted Poster elements reserved goes to the insets, so the tiles keep their place.
        fun withInsets(c: Map<String, Decoration>): FlexPosterStyle? {
            val rest = style.copy(elements = style.elements.filter { it.id !in c })
            val top = style.insetTop + (style.reservedTop(FlexAnchor.Poster) - rest.reservedTop(FlexAnchor.Poster)).roundToInt()
            val bottom = style.insetBottom + (style.reservedBottom(FlexAnchor.Poster) - rest.reservedBottom(FlexAnchor.Poster)).roundToInt()
            if (top > FLEX_POSTER_STYLE_MAX_INSET || bottom > FLEX_POSTER_STYLE_MAX_INSET) return null
            return rest.copy(insetTop = top, insetBottom = bottom)
        }
        var moved = withInsets(converted)
        if (moved == null) {
            // Too much reserved room for the insets: those elements stay elements.
            converted = LinkedHashMap(converted.filterKeys { id -> style.elements.first { it.id == id }.reserve.not() })
            if (converted.isEmpty()) return Result(style, null)
            moved = withInsets(converted) ?: return Result(style, null)
        }
        val id = decorIdOf(style.id)
        val decor = Decor(id, "${style.name} decor", converted.values.toList())
        return Result(moved.copy(decorId = id), decor)
    }

    private fun toDecoration(e: FlexElement, imageRef: (FlexElement.Image) -> String?): Decoration? {
        // A card's reserved room (padding of that card type) has no decor equivalent.
        if (e.reserve && e.anchor != FlexAnchor.Poster) return null
        val type = when (val a = e.anchor) {
            FlexAnchor.Poster -> DecorTypes.POSTER
            is FlexAnchor.Tile -> DecorTypes.flexKey(a.type)
        }
        var opacity = e.opacity
        val base = Decoration(
            id = e.id, type = type, screens = setOf(DecorScreens.FLEX_POSTER),
            anchor = if (e.pinBottom) DecorAnchor.BOTTOM_START else DecorAnchor.TOP_START,
            ox = e.x, oy = if (e.pinBottom) -e.y else e.y, w = e.w, h = e.h, keepRatio = false,
            rotation = e.rotation, opacity = e.opacity,
            layer = if (e.layer == FlexLayer.BELOW_TILES) DecorLayer.BEHIND else DecorLayer.FRONT,
            flip = e.flipH, pxX = e.xUnit == FlexUnit.PIXELS, pxY = e.yUnit == FlexUnit.PIXELS
        )
        return when (e) {
            is FlexElement.Image -> imageRef(e)?.let { base.copy(kind = DecorKind.IMAGE, content = it) }
            is FlexElement.Text -> null
            is FlexElement.Shape -> {
                if (e.stroke != null || e.fill == null) return null
                val content = when (e.kind) {
                    FlexShapeKind.RECT -> "bar"
                    FlexShapeKind.CIRCLE -> "circle"
                    else -> return null
                }
                val colour = when (val f = e.fill) {
                    is FlexColorRule.Theme -> {
                        opacity *= f.alpha
                        ColorRef.of(when (f.which) {
                            FlexThemeColor.TEXT -> DecorRole.TEXT
                            FlexThemeColor.ACCENT -> DecorRole.PRIMARY
                            FlexThemeColor.PANEL -> DecorRole.SURFACE
                        })
                    }
                    is FlexColorRule.Fixed -> ColorRef.fixed(f.argb)
                    else -> return null
                }
                base.copy(kind = DecorKind.SHAPE, content = content, colors = listOf(colour), opacity = opacity)
            }
        }
    }

    /** What the store does on load: moves every own style's convertible elements to decors (pictures are copied out of the style's folder first). True when anything changed. */
    fun run(context: Context, list: MutableList<FlexPosterStyle>): Boolean {
        val app = context.applicationContext
        var changed = false
        for (i in list.indices) {
            val st = list[i]
            if (st.isShipped || st.decorId != null || st.elements.isEmpty()) continue
            val r = migrate(st) { img -> keepPicture(app, st.id, img.path) }
            val decor = r.decor ?: continue
            DecorStore.init(app)
            DecorStore.put(decor)
            list[i] = r.style
            changed = true
        }
        return changed
    }

    /** Copies a style's picture to the decor pictures folder (a decor must not lose it when the style folder is pruned); its uri, or null when it is missing. */
    private fun keepPicture(context: Context, styleId: String, name: String): String? {
        val src = FlexPosterStyleFiles.file(context, styleId, name)?.takeIf { it.isFile } ?: return null
        val dir = File(context.filesDir, "decor_images").also { it.mkdirs() }
        val dst = File(dir, "${styleId}_$name")
        if (!dst.exists()) src.copyTo(dst, overwrite = true)
        return Uri.fromFile(dst).toString()
    }
}
