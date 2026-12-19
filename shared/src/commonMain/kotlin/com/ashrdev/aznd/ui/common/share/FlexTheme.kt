package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.toArgb
import com.ashrdev.aznd.ui.theme.AzndStyle
import com.ashrdev.aznd.ui.theme.BorderKind
import com.ashrdev.aznd.ui.theme.FillBase
import com.ashrdev.aznd.ui.theme.ThemeDef
import com.ashrdev.aznd.ui.theme.ThemeDerive
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.ThemeMode
import com.ashrdev.aznd.ui.theme.ThemeSettings
import com.ashrdev.aznd.ui.theme.azndStyleOf
import com.ashrdev.aznd.ui.theme.ThemeColor
import kotlin.math.roundToInt

/** Card pixels per dp when an app measurement (corner, border) is carried onto a Flex card. */
private const val PX_PER_DP = 3f

/**
 * Makes a card look like the app: the System theme starter look. The screen's colour, gradient and
 * pattern become the card's background; the Cards fill becomes the panels' (opaque, with the same gradient
 * or pattern); the Outlines colour and the border widths, corner size, text and accent colours follow.
 *
 * The app's borders are carried over scaled to the card: panels get the Cards border and the card itself
 * the widest of the card / top bar / bottom bar borders (the card is the whole "screen"), at 3 card pixels
 * per dp (outer border doubled, so it still reads on a 1080 px poster). Layout, font, size and photo
 * choices are left alone.
 */
fun FlexStyle.withAppTheme(app: AzndStyle): FlexStyle {
    val bg = app.fill(ThemeColor.BACKGROUND)
    val card = app.fill(ThemeColor.CARD)
    val gradient = bg.style.gradient
    val isGradient = bg.style.base == FillBase.GRADIENT
    val stops = gradient.cleanStops()
    val outline = app.outline.toArgb()
    val outer = maxOf(app.cardBorder, app.topBarBorder, app.bottomBarBorder)
    val outerLine = when (outer) {
        app.cardBorder -> app.cardBorderLine
        app.topBarBorder -> app.topBarBorderLine
        else -> app.bottomBarBorderLine
    }
    return copy(
        bgMode = if (isGradient) FlexBgMode.GRADIENT else FlexBgMode.SOLID,
        bgA = if (isGradient) stops.first().color else bg.base.toArgb(),
        bgB = if (isGradient) stops.last().color else card.base.toArgb(),
        gradientAngle = gradient.angle,
        bgGradient = if (isGradient) gradient else null,
        bgPatterns = bg.style.patterns,
        textColor = app.onBackground.toArgb(),
        accent = app.button.toArgb(),
        panel = FlexPanel.FILLED,
        panelColor = card.base.toArgb(),
        panelAlpha = 1f,
        panelFill = card.style,
        panelRadius = (app.cardCorner * PX_PER_DP).roundToInt(),
        panelBorderWidth = (app.cardBorder.value * PX_PER_DP).roundToInt(),
        panelBorderColor = outline,
        borderWidth = (outer.value * PX_PER_DP * 2f).roundToInt(),
        borderColor = outline,
        panelBorderKind = if (app.cardBorderLine) BorderKind.LINE else BorderKind.OUTLINE,
        borderKind = if (outerLine) BorderKind.LINE else BorderKind.OUTLINE,
        lineTaper = app.borderTaper,
        // The app theme's own base colour is already in these colours, so the card's base colour goes off (it would recolour twice).
        baseColor = null
    )
}

/**
 * The style the app itself shows for the library theme [def]: its colours worked out with the base colour and shade the user
 * picked for that theme (the same call the app's Appearance tiles use), in the light or dark the app is in now ([app]), with
 * the app's card corner. The starter chips and the "App theme presets" cards must use this, not the theme's built-in default
 * base colour (which only matches while nobody has changed it) and not a forced dark look.
 */
fun appStyleOfTheme(def: ThemeDef, app: AzndStyle): AzndStyle {
    val settings = ThemeDerive.apply(
        ThemeSettings(mode = if (app.dark) ThemeMode.DARK else ThemeMode.LIGHT, cardCorner = app.cardCorner),
        def,
        ThemeLibrary.baseOf(def.id),
        ThemeLibrary.shadeOf(def.id)
    )
    return azndStyleOf(settings, app.dark)
}
