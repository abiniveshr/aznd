package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.theme.ColorEngine
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.GradientStop
import com.ashrdev.aznd.ui.theme.PatternSpec

/** How many looks [shown] remembers: the painter asks for the same few looks again and again while it draws. */
private const val SHOWN_CACHE = 8

/** The last few looks and what they show, newest last. */
private val shownCache = object : LinkedHashMap<FlexStyle, FlexStyle>(SHOWN_CACHE + 2, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FlexStyle, FlexStyle>?): Boolean = size > SHOWN_CACHE
}

/**
 * The look as it is drawn. With no base colour that is the look itself; with one, every colour (background, gradient
 * stops, pattern tints, text, accent, panel colour and fill, borders) is recoloured from [FlexStyle.baseRef] to the
 * base the way the app's themes do it. Alphas are kept. The result has no base colour, so showing it again changes
 * nothing. Everything that paints or measures colours reads the look through this.
 */
fun FlexStyle.shown(): FlexStyle {
    val base = baseColor ?: return this
    synchronized(shownCache) { shownCache[this]?.let { return it } }
    val out = recolouredWith(base)
    synchronized(shownCache) { shownCache[this] = out }
    return out
}

/** This look with base colour [base] (null = off). Turning one on from off makes the accent the colour it replaces. */
fun FlexStyle.withBase(base: Int?): FlexStyle =
    if (base != null && baseColor == null) copy(baseColor = base, baseRef = accent) else copy(baseColor = base)

private fun FlexStyle.recolouredWith(base: Int): FlexStyle {
    fun c(color: Int): Int = ColorEngine.shadeOf(color, base, baseRef, baseTintGreys, baseShade)
    fun gradient(g: GradientSpec): GradientSpec = g.copy(stops = g.stops.map { GradientStop(it.position, c(it.color)) })
    fun pattern(p: PatternSpec): PatternSpec = p.copy(tint = c(p.tint))
    return copy(
        bgA = c(bgA),
        bgB = c(bgB),
        bgGradient = bgGradient?.let { gradient(it) },
        bgPatterns = bgPatterns.map { pattern(it) },
        textColor = c(textColor),
        accent = c(accent),
        panelColor = c(panelColor),
        panelFill = panelFill.copy(gradient = gradient(panelFill.gradient), patterns = panelFill.patterns.map { pattern(it) }),
        panelBorderColor = c(panelBorderColor),
        borderColor = c(borderColor),
        baseColor = null
    )
}
