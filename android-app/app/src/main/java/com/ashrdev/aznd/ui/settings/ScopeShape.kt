package com.ashrdev.aznd.ui.settings

import com.ashrdev.aznd.ui.theme.InnerCardStyle
import com.ashrdev.aznd.ui.theme.ShapeElement
import com.ashrdev.aznd.ui.theme.ShapeOverride
import com.ashrdev.aznd.ui.theme.ShapeProp
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.ThemeLook
import com.ashrdev.aznd.ui.theme.cornerFor
import com.ashrdev.aznd.ui.theme.edit
import kotlin.math.roundToInt

/** A value read across the picked elements: [mixed] while they differ (then [value] is the first one's). */
internal data class Reading<T>(val value: T, val mixed: Boolean)

/**
 * What the shape controls of the editor read and write for a scope: [els] is the set of picked element types, or null for the whole theme.
 * A value is what an element shows now (its own override, else what it follows); a write goes to every picked element in one edit
 * (one undo step); [overridden] / [reset] say whether a control differs from the theme-wide value and put it back.
 */
internal class ScopeShape(private val look: ThemeLook, val els: Set<ShapeElement>?) {
    private val ic get() = look.innerCard

    /** Inner cards keep these three in their own style (their look is separate from the cards around them); "All" leaves them alone. */
    private fun ShapeElement.ownInner(p: ShapeProp) = this == ShapeElement.INNER && p in setOf(ShapeProp.CORNER, ShapeProp.BORDER, ShapeProp.OPACITY)

    /** The elements a control of [p] changes. */
    fun shown(p: ShapeProp): List<ShapeElement> =
        if (els != null) els.filter { p in it.props } else ShapeElement.entries.filter { p in it.props && !it.ownInner(p) }

    fun has(p: ShapeProp) = els == null || els.any { p in it.props }
    val hasInner get() = els != null && ShapeElement.INNER in els

    // ---- reading
    private fun wideBorder(e: ShapeElement) = when (e) {
        ShapeElement.CARD, ShapeElement.HIGHLIGHT, ShapeElement.DIALOG -> look.cardBorder
        ShapeElement.INNER -> ic.borderDp
        ShapeElement.BUTTON -> look.outlinedButtonBorder
        ShapeElement.FIELD -> look.fieldBorder
        ShapeElement.TOP_BAR -> look.topBarBorder
        ShapeElement.BOTTOM_BAR -> look.bottomBarBorder
    }

    private fun wideLine(e: ShapeElement) = when (e) {
        ShapeElement.BUTTON -> look.outlinedButtonBorderLine
        ShapeElement.FIELD -> look.fieldBorderLine
        ShapeElement.TOP_BAR -> look.topBarBorderLine
        ShapeElement.BOTTOM_BAR -> look.bottomBarBorderLine
        else -> look.cardBorderLine
    }

    fun cornerOf(e: ShapeElement): Int = when (e) {
        ShapeElement.INNER -> if (ic.cornerDp < 0) ic.cornerFor(look.cardCorner).value.roundToInt() else ic.cornerDp
        ShapeElement.BUTTON -> look.shapes[e]?.corner ?: look.buttonCorner
        else -> look.shapes[e]?.corner ?: look.cardCorner
    }

    fun borderOf(e: ShapeElement) = if (e == ShapeElement.INNER) ic.borderDp else look.shapes[e]?.border ?: wideBorder(e)
    fun lineOf(e: ShapeElement) = look.shapes[e]?.borderLine ?: wideLine(e)
    fun opacityOf(e: ShapeElement) = if (e == ShapeElement.INNER) ic.opacity else look.shapes[e]?.opacity ?: 1f
    fun textOf(e: ShapeElement) = look.shapes[e]?.textScale ?: look.textScale
    fun paddingOf(e: ShapeElement) = look.shapes[e]?.padding ?: 0
    fun borderColourOf(e: ShapeElement): Int? = look.shapes[e]?.borderColor
    fun textColourOf(e: ShapeElement): Int? = look.shapes[e]?.textColor

    /** The value of [p]: the picked elements' (mixed while they differ); for the whole theme the one every element shares (else the cards'). */
    fun <T> read(p: ShapeProp, get: (ShapeElement) -> T): Reading<T> {
        val es = shown(p)
        val vs = es.map(get).distinct()
        return when {
            vs.size == 1 -> Reading(vs.first(), false)
            els == null || es.isEmpty() -> Reading(get(ShapeElement.CARD), false)
            else -> Reading(get(es.first()), true)
        }
    }

    // ---- overrides
    private fun overriddenOf(e: ShapeElement, p: ShapeProp): Boolean {
        val o = look.shapes[e]
        return when {
            e.ownInner(p) -> when (p) {
                ShapeProp.CORNER -> ic.cornerDp >= 0
                ShapeProp.BORDER -> ic.borderDp != 0f
                else -> ic.opacity != InnerCardStyle().opacity
            }
            else -> when (p) {
                ShapeProp.CORNER -> o?.corner != null
                ShapeProp.BORDER -> o?.border != null
                ShapeProp.LINE -> o?.borderLine != null || o?.taper != null
                ShapeProp.OPACITY -> o?.opacity != null
                ShapeProp.TEXT -> o?.textScale != null
                ShapeProp.PADDING -> o?.padding != null
                ShapeProp.BORDER_COLOR -> o?.borderColor != null
                ShapeProp.TEXT_COLOR -> o?.textColor != null
            }
        }
    }

    /** True when a picked element's [p] differs from the theme-wide value (never for the whole theme). */
    fun overridden(p: ShapeProp) = els != null && shown(p).any { overriddenOf(it, p) }
    val anyOverride get() = els != null && els.any { e -> ShapeProp.entries.any { p -> p in e.props && overriddenOf(e, p) } }

    // ---- writing
    /** Changes [p] of every picked element in one edit: [t] on the element's override, [ti] on the inner-card style where inner cards keep their own. */
    fun edit(p: ShapeProp, ti: ((InnerCardStyle) -> InnerCardStyle)? = null, t: (ShapeOverride) -> ShapeOverride) {
        val es = shown(p)
        ThemeLibrary.editLook { l ->
            var out = l.copy(shapes = l.shapes.edit(es.filter { !it.ownInner(p) }, t))
            if (ti != null && ShapeElement.INNER in es && ShapeElement.INNER.ownInner(p)) out = out.copy(innerCard = ti(out.innerCard))
            out
        }
    }

    /** Puts [p] back to the theme-wide value on every picked element. */
    fun reset(p: ShapeProp) = when (p) {
        ShapeProp.CORNER -> edit(p, { it.copy(cornerDp = InnerCardStyle.AUTO_CORNER) }) { it.copy(corner = null) }
        ShapeProp.BORDER -> edit(p, { it.copy(borderDp = 0f) }) { it.copy(border = null) }
        ShapeProp.LINE -> edit(p) { it.copy(borderLine = null, taper = null) }
        ShapeProp.OPACITY -> edit(p, { it.copy(opacity = InnerCardStyle().opacity) }) { it.copy(opacity = null) }
        ShapeProp.TEXT -> edit(p) { it.copy(textScale = null) }
        ShapeProp.PADDING -> edit(p) { it.copy(padding = null) }
        ShapeProp.BORDER_COLOR -> edit(p) { it.copy(borderColor = null) }
        ShapeProp.TEXT_COLOR -> edit(p) { it.copy(textColor = null) }
    }

    /** Every override of the picked elements, inner-card style included, back to the theme. */
    fun resetAll() {
        val picked = els ?: return
        ThemeLibrary.editLook { l ->
            val reset = l.copy(shapes = l.shapes.edit(picked) { ShapeOverride() })
            if (ShapeElement.INNER in picked) reset.copy(innerCard = reset.innerCard.copy(cornerDp = InnerCardStyle.AUTO_CORNER, borderDp = 0f, opacity = InnerCardStyle().opacity)) else reset
        }
    }
}
