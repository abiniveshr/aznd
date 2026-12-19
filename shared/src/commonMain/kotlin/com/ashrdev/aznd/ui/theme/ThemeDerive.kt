package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

object ThemeDerive {

    private val elements = ThemeColor.entries

    fun colorsOf(p: Palette): IntArray = IntArray(ColorEngine.SIZE) { p.colorOf(elements[it]).toArgb() }

    fun paletteOf(c: IntArray, unspecifiedBottom: Boolean, fills: Map<ThemeColor, FillStyle>): Palette = Palette(
        background = Color(c[ColorEngine.BACKGROUND]),
        card = Color(c[ColorEngine.CARD]),
        topBar = Color(c[ColorEngine.TOP_BAR]),
        text = Color(c[ColorEngine.TEXT]),
        button = Color(c[ColorEngine.BUTTON]),
        highlight = Color(c[ColorEngine.HIGHLIGHT]),
        outline = Color(c[ColorEngine.OUTLINE]),
        bottomBar = if (unspecifiedBottom) Color.Unspecified else Color(c[ColorEngine.BOTTOM_BAR]),
        fills = fills
    )

    fun mapFill(fill: FillStyle, transform: (Int) -> Int): FillStyle {
        // Palette references are not colours to shade: they are looked up later.
        fun stop(s: GradientStop) = if (ColourRef.isRef(s.color)) s else GradientStop(s.position, (transform(s.color) and 0xFFFFFF) or (s.color and (0xFF shl 24)))
        return fill.copy(
            gradient = fill.gradient.copy(stops = fill.gradient.stops.map { stop(it) }),
            patterns = fill.patterns.map { if (ColourRef.isRef(it.tint)) it else it.copy(tint = transform(it.tint)) },
            layers = fill.layers.map { l -> l.copy(gradient = l.gradient.copy(stops = l.gradient.stops.map { stop(it) })) }
        )
    }

    /**
     * The palette colour each element takes: the ones picked by hand ([ThemeDef.refs]) plus, while the palette drives the theme,
     * the automatic ones (see [PaletteRoles]). Only elements that follow the theme are assigned automatically, so a colour the
     * user fixed is never overwritten. Recomputed whenever the palette changes, so a new harmony re-assigns them.
     */
    fun effectiveRefs(def: ThemeDef): Map<ThemeColor, Int> {
        if (!def.autoRoles || def.kind != ThemeKind.TEMPLATE) return def.refs
        val colours = def.colours.slots.map { it.argb }
        fun follows(e: ThemeColor) = def.variable && e !in def.excluded && e !in def.autoOff
        val auto = LinkedHashMap<ThemeColor, Int>()
        val highlight = PaletteRoles.highlightSlot(colours)
        if (highlight >= 0 && follows(ThemeColor.HIGHLIGHT)) auto[ThemeColor.HIGHLIGHT] = ColourRef.tonedSlot(highlight)
        val outline = PaletteRoles.outlineSlot(colours)
        if (outline >= 0 && follows(ThemeColor.OUTLINE)) auto[ThemeColor.OUTLINE] = ColourRef.tonedSlot(outline)
        return auto + def.refs
    }

    /**
     * [e] as the theme designed it, turned to the hue of palette colour [slot] and kept at its own brightness (so a highlight card
     * stays a dark card and text on it stays readable), then given the same minimum steps from the other surfaces as a followed colour.
     */
    private fun tonedElement(def: ThemeDef, p: Palette, e: ThemeColor, slot: Int): Palette {
        val mode = def.look.templateShade
        fun shade(c: Int) = ColorEngine.shadeOf(c, slot, def.refBase, def.tintGreys, mode)
        val bg = p.background.toArgb()
        val card = p.card.toArgb()
        val c = shade(def.design.colorOf(e).toArgb()).let {
            when (e) {
                ThemeColor.CARD -> ColorEngine.separate(it, bg, ColorEngine.MIN_SURFACE_STEP)
                ThemeColor.TOP_BAR, ThemeColor.BOTTOM_BAR -> ColorEngine.separate(it, bg, ColorEngine.MIN_SURFACE_STEP * 0.6)
                ThemeColor.HIGHLIGHT -> ColorEngine.separate(
                    ColorEngine.separate(it, card, ColorEngine.MIN_ROLE_STEP * 0.6, bg), bg, ColorEngine.MIN_ROLE_STEP * 0.6
                )
                ThemeColor.BUTTON -> ColorEngine.ensureContrast(it, bg, ColorEngine.ACCENT_CONTRAST)
                ThemeColor.OUTLINE -> ColorEngine.ensureContrast(
                    ColorEngine.separate(it, card, ColorEngine.MIN_ROLE_STEP * 0.7, bg), bg, ColorEngine.ACCENT_CONTRAST
                )
                else -> it
            }
        }
        var out = p.withColor(e, Color(c))
        def.design.fills[e]?.let { source -> out = out.withFill(e, mapFill(source) { shade(it) }) }
        return out
    }

    /** The element colours, fills and tints that point at palette colours, looked up. */
    private fun withRefs(def: ThemeDef, p: Palette): Palette {
        var out = p
        val refs = effectiveRefs(def)
        // In element order, so the surfaces are settled before the roles that are kept apart from them.
        for (e in ThemeColor.entries) {
            val r = refs[e] ?: continue
            if (!ColourRef.isRef(r)) continue
            val slot = ColourRef.resolve(r, def.colours)
            out = if (ColourRef.isToned(r)) tonedElement(def, out, e, slot) else out.withColor(e, Color(slot))
        }
        out = out.copy(fills = out.fills.mapValues { (_, f) -> ColourRef.resolveFill(f, def.colours) })
        return out.withDerivedTints()
    }

    fun dark(def: ThemeDef, base: Int, shade: ContrastShade): Palette = when (def.kind) {
        ThemeKind.WALLPAPER -> DefaultDarkPalette
        ThemeKind.MONO -> paletteOf(ColorEngine.monoDark(base, shade == ContrastShade.SATURATION), false, emptyMap())
        ThemeKind.TEMPLATE -> withRefs(def, template(def, base))
    }

    private fun template(def: ThemeDef, base: Int): Palette {
        val design = def.design
        val designColors = colorsOf(design)
        val ref = def.refBase
        val tint = def.tintGreys
        val follow = BooleanArray(ColorEngine.SIZE) { def.variable && elements[it] !in def.excluded }
        val bottomOnCards = design.bottomBar == Color.Unspecified &&
            follow[ColorEngine.BOTTOM_BAR] == follow[ColorEngine.CARD]
        val mode = def.look.templateShade
        val out = ColorEngine.recolorPalette(designColors, follow, base, ref, tint, mode)
        val before = if (follow[ColorEngine.BUTTON]) ColorEngine.shadeOf(designColors[ColorEngine.BUTTON], base, ref, tint, mode)
        else designColors[ColorEngine.BUTTON]
        val shift = ColorEngine.lightness(out[ColorEngine.BUTTON]) - ColorEngine.lightness(before)
        val fills = LinkedHashMap<ThemeColor, FillStyle>()
        for (e in elements) {
            if (!e.fillable) continue
            val source = design.fills[e]
                ?: if (e == ThemeColor.BOTTOM_BAR && design.bottomBar == Color.Unspecified && !bottomOnCards) design.fills[ThemeColor.CARD] else null
            if (source == null) continue
            var fill = if (follow[e.ordinal]) mapFill(source) { ColorEngine.shadeOf(it, base, ref, tint, mode) } else source
            if (e == ThemeColor.BUTTON && shift != 0.0) fill = mapFill(fill) { ColorEngine.shiftLightness(it, shift) }
            fills[e] = fill
        }
        return paletteOf(out, bottomOnCards, fills).withDerivedTints()
    }

    fun light(dark: Palette): Palette {
        val d = colorsOf(dark)
        val l = ColorEngine.lightPalette(d)
        val shift = ColorEngine.buttonShift(d, l)
        val fills = LinkedHashMap<ThemeColor, FillStyle>()
        for ((e, fill) in dark.fills) {
            fills[e] = if (e == ThemeColor.BUTTON) mapFill(fill) { ColorEngine.shiftLightness(it, shift) } else lightFill(fill)
        }
        return paletteOf(l, dark.bottomBar == Color.Unspecified, fills).withDerivedTints()
    }

    private fun lightFill(fill: FillStyle): FillStyle {
        val stops = fill.gradient.stops
        val colors = ColorEngine.gradientToLight(IntArray(stops.size) { stops[it].color })
        return fill.copy(
            gradient = fill.gradient.copy(stops = stops.mapIndexed { i, s -> GradientStop(s.position, colors[i]) }),
            patterns = fill.patterns.map { it.copy(tint = ColorEngine.toLight(it.tint)) }
        )
    }

    fun palette(def: ThemeDef, base: Int, shade: ContrastShade, dark: Boolean): Palette {
        val d = dark(def, base, shade)
        return if (dark) d else lightOf(def, d)
    }

    private fun lightOf(def: ThemeDef, dark: Palette): Palette = when (def.kind) {
        ThemeKind.WALLPAPER -> DefaultLightPalette
        ThemeKind.MONO -> light(dark)
        ThemeKind.TEMPLATE -> light(dark)
    }

    fun look(s: ThemeSettings): ThemeLook = ThemeLook(
        cardBorder = s.cardBorder,
        topBarBorder = s.topBarBorder,
        bottomBarBorder = s.bottomBarBorder,
        fieldBorder = s.fieldBorder,
        outlinedButtonBorder = s.outlinedButtonBorder,
        filledButtonBorder = s.filledButtonBorder,
        cardBorderLine = s.cardBorderLine,
        topBarBorderLine = s.topBarBorderLine,
        bottomBarBorderLine = s.bottomBarBorderLine,
        fieldBorderLine = s.fieldBorderLine,
        outlinedButtonBorderLine = s.outlinedButtonBorderLine,
        filledButtonBorderLine = s.filledButtonBorderLine,
        borderTaper = s.borderTaper,
        innerCard = s.innerCard,
        elements = s.elements,
        shapes = s.shapes,
        cardCorner = s.cardCorner,
        buttonCorner = s.buttonCorner,
        textScale = s.textScale,
        density = s.density,
        templateShade = s.templateShade
    )

    fun withLook(s: ThemeSettings, look: ThemeLook): ThemeSettings = s.copy(
        cardBorder = look.cardBorder,
        topBarBorder = look.topBarBorder,
        bottomBarBorder = look.bottomBarBorder,
        fieldBorder = look.fieldBorder,
        outlinedButtonBorder = look.outlinedButtonBorder,
        filledButtonBorder = look.filledButtonBorder,
        cardBorderLine = look.cardBorderLine,
        topBarBorderLine = look.topBarBorderLine,
        bottomBarBorderLine = look.bottomBarBorderLine,
        fieldBorderLine = look.fieldBorderLine,
        outlinedButtonBorderLine = look.outlinedButtonBorderLine,
        filledButtonBorderLine = look.filledButtonBorderLine,
        borderTaper = look.borderTaper,
        innerCard = look.innerCard,
        elements = look.elements,
        shapes = look.shapes,
        cardCorner = look.cardCorner,
        buttonCorner = look.buttonCorner,
        textScale = look.textScale,
        density = look.density,
        templateShade = look.templateShade
    )

    fun apply(current: ThemeSettings, def: ThemeDef, base: Int, shade: ContrastShade): ThemeSettings {
        val darkPalette = dark(def, base, shade)
        val lightPalette = lightOf(def, darkPalette)
        return withLook(current, resolveLook(def.look, def.colours, def.autoRoles && def.kind != ThemeKind.WALLPAPER)).copy(
            useDynamicColor = def.kind == ThemeKind.WALLPAPER,
            light = lightPalette,
            dark = darkPalette,
            themeId = def.id,
            baseColor = base,
            shade = shade
        )
    }
}
