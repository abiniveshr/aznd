package com.ashrdev.aznd.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What the app's own components (see ui/components) need from the theme beyond Material's colour scheme:
 * border widths, button shape, the surfaces' fills, and the palette they were worked out from (which Flex
 * copies when a card is set to "App theme").
 */
data class AzndStyle(
    val cardBorder: Dp,
    val topBarBorder: Dp,
    val bottomBarBorder: Dp,
    val fieldBorder: Dp,
    val outlinedButtonBorder: Dp,
    val filledButtonBorder: Dp,
    val cardBorderLine: Boolean,
    val topBarBorderLine: Boolean,
    val bottomBarBorderLine: Boolean,
    val fieldBorderLine: Boolean,
    val outlinedButtonBorderLine: Boolean,
    val filledButtonBorderLine: Boolean,
    val borderTaper: TaperLine,
    val buttonCorner: Int,
    val buttonShape: Shape,
    val cardCorner: Int,
    val outline: Color,
    val card: Color,
    val topBar: Color,
    val onTopBar: Color,
    val bottomBar: Color,
    /** The text colour chosen for the bottom bar's fill. */
    val onBottomBar: Color,
    val background: Color,
    /** The text colours chosen for the background, cards, buttons and highlight cards, each from its own fill. */
    val onBackground: Color,
    val onCard: Color,
    val onButton: Color,
    val onHighlight: Color,
    val text: Color,
    val button: Color,
    val highlight: Color,
    val dark: Boolean,
    /** The palette's gradients / patterns; empty while wallpaper colours are on. */
    val fills: Map<ThemeColor, FillStyle>,
    /** Cards inside cards: see [InnerCardStyle]. */
    val innerCard: InnerCardStyle = InnerCardStyle(),
    /** Calendar and graph looks: see [ElementStyles]. */
    val elements: ElementStyles = ElementStyles(),
    /** Per-element shape settings (corner, opacity, text size, padding ...). */
    val shapes: ShapeOverrides = emptyMap()
) {
    /** The base colour of [element] with its fill. */
    fun fill(element: ThemeColor): ResolvedFill {
        val base = when (element) {
            ThemeColor.BACKGROUND -> background
            ThemeColor.CARD -> card
            ThemeColor.TOP_BAR -> topBar
            ThemeColor.BOTTOM_BAR -> bottomBar
            ThemeColor.BUTTON -> button
            ThemeColor.HIGHLIGHT -> highlight
            ThemeColor.TEXT -> text
            ThemeColor.OUTLINE -> outline
        }
        return ResolvedFill(base, fills[element] ?: FillStyle.Plain)
    }
}

val LocalAzndStyle = staticCompositionLocalOf<AzndStyle> { error("AzndTheme is missing") }

/** Black or white, whichever reads better on [background] (the one with the higher contrast). */
fun readableOn(background: Color): Color =
    if (background.luminance() > 0.179f) Color.Black else Color.White

private fun shapesFor(r: Int) = Shapes(
    extraSmall = RoundedCornerShape((r * 0.33f).dp),
    small = RoundedCornerShape((r * 0.67f).dp),
    medium = RoundedCornerShape(r.dp),
    large = RoundedCornerShape((r * 1.33f).dp),
    extraLarge = RoundedCornerShape((r * 2.33f).dp)
)

/** [p] must already be [effective] (gradients worked down to one colour); [on] is the text colour of each of its surfaces. */
private fun buildColorScheme(p: Palette, dark: Boolean, on: SurfaceTexts): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    // Component roles must pass on their own: the accent reads at 3:1 against the screen and the card, its text at
    // 4.5:1 (switch track / thumb, filled button), and the outline (unchecked switch thumb, borders) at 3:1 on both.
    fun fix(c: Color, against: List<Color>, min: Double): Color =
        Color(ColorEngine.ensureContrastAll(c.toArgb(), IntArray(against.size) { against[it].toArgb() }, min))
    val primary = fix(p.button, listOf(p.background, p.card), min = ColorEngine.ACCENT_CONTRAST)
    val onPrimary = fix(on.button, listOf(primary), min = ColorEngine.TEXT_CONTRAST)
    val outline = fix(p.outline, listOf(p.background, p.card), min = ColorEngine.ACCENT_CONTRAST)
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = p.highlight,
        onPrimaryContainer = on.highlight,
        secondaryContainer = p.highlight,
        onSecondaryContainer = on.highlight,
        background = p.background,
        onBackground = on.background,
        surface = p.background,
        onSurface = on.card,
        surfaceVariant = p.card,
        onSurfaceVariant = on.card.copy(alpha = 0.75f),
        surfaceContainerLowest = p.background,
        surfaceContainerLow = p.card,
        surfaceContainer = p.card,
        surfaceContainerHigh = p.card,
        surfaceContainerHighest = p.card,
        outline = outline,
        outlineVariant = outline.copy(alpha = 0.5f)
    )
}

/**
 * The style [settings] give in light or dark, without wallpaper colours. [AzndTheme] uses it, and Flex uses
 * it to copy a theme (the live one, or a preset's) onto a card.
 */
fun azndStyleOf(base: ThemeSettings, dark: Boolean): AzndStyle {
    val settings = base.withOverridesApplied()
    val palette = if (dark) settings.dark else settings.light
    val flat = palette.effective()
    val on = surfaceTextsOf(palette)
    val scheme = buildColorScheme(flat, dark, on)
    return AzndStyle(
        cardBorder = settings.cardBorder.dp,
        topBarBorder = settings.topBarBorder.dp,
        bottomBarBorder = settings.bottomBarBorder.dp,
        fieldBorder = settings.fieldBorder.dp,
        outlinedButtonBorder = settings.outlinedButtonBorder.dp,
        filledButtonBorder = settings.filledButtonBorder.dp,
        cardBorderLine = settings.cardBorderLine,
        topBarBorderLine = settings.topBarBorderLine,
        bottomBarBorderLine = settings.bottomBarBorderLine,
        fieldBorderLine = settings.fieldBorderLine,
        outlinedButtonBorderLine = settings.outlinedButtonBorderLine,
        filledButtonBorderLine = settings.filledButtonBorderLine,
        borderTaper = settings.borderTaper,
        buttonCorner = settings.buttonCorner,
        buttonShape = RoundedCornerShape(settings.buttonCorner.dp),
        cardCorner = settings.cardCorner,
        outline = scheme.outline,
        card = flat.card,
        topBar = flat.topBar,
        onTopBar = on.topBar,
        bottomBar = flat.bottomBar,
        onBottomBar = on.bottomBar,
        background = flat.background,
        onBackground = on.background,
        onCard = on.card,
        onButton = on.button,
        onHighlight = on.highlight,
        text = flat.text,
        button = flat.button,
        highlight = flat.highlight,
        dark = dark,
        fills = ThemeColor.entries.filter { it.fillable }.associateWith { palette.fillOf(it) },
        innerCard = settings.innerCard,
        elements = settings.elements,
        shapes = settings.shapes
    ).withTextOverrides()
}

/** The style with any element's own text colour (the editor's per-element override) in place of the colour chosen for its fill. */
private fun AzndStyle.withTextOverrides(): AzndStyle {
    if (shapes.isEmpty()) return this
    fun c(e: ShapeElement, fallback: Color) = shapes[e]?.textColor?.let { Color(it) } ?: fallback
    return copy(
        onCard = c(ShapeElement.CARD, onCard), onHighlight = c(ShapeElement.HIGHLIGHT, onHighlight), onButton = c(ShapeElement.BUTTON, onButton),
        onTopBar = c(ShapeElement.TOP_BAR, onTopBar), onBottomBar = c(ShapeElement.BOTTOM_BAR, onBottomBar)
    )
}

@Composable
fun AzndTheme(content: @Composable () -> Unit) {
    val settings by ThemeStore.settings.collectAsState()
    AzndTheme(settings, content)
}

/** The theme for [settings] (the committed ones for the app; the Appearance preview passes the draft). */
@Composable
fun AzndTheme(themeSettings: ThemeSettings, content: @Composable () -> Unit) {
    val settings = remember(themeSettings) { themeSettings.withOverridesApplied().copy(shapes = themeSettings.shapes) }
    val dark = when (settings.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (dark) settings.dark else settings.light
    val context = LocalContext.current
    val useDynamic = settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val colorScheme = remember(palette, dark, useDynamic, context) {
        if (useDynamic) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            buildColorScheme(palette.effective(), dark, surfaceTextsOf(palette))
        }
    }

    val style = remember(settings, dark, useDynamic, colorScheme) {
        val flat = palette.effective()
        val topBar = if (useDynamic) colorScheme.surface else flat.topBar
        val card = if (useDynamic) colorScheme.surfaceVariant else flat.card
        // Wallpaper colours bring their own text colours; the palette's fills are not in play then.
        val on = if (useDynamic) null else surfaceTextsOf(palette)
        AzndStyle(
            cardBorder = settings.cardBorder.dp,
            topBarBorder = settings.topBarBorder.dp,
            bottomBarBorder = settings.bottomBarBorder.dp,
            fieldBorder = settings.fieldBorder.dp,
            outlinedButtonBorder = settings.outlinedButtonBorder.dp,
            filledButtonBorder = settings.filledButtonBorder.dp,
            cardBorderLine = settings.cardBorderLine,
            topBarBorderLine = settings.topBarBorderLine,
            bottomBarBorderLine = settings.bottomBarBorderLine,
            fieldBorderLine = settings.fieldBorderLine,
            outlinedButtonBorderLine = settings.outlinedButtonBorderLine,
            filledButtonBorderLine = settings.filledButtonBorderLine,
            borderTaper = settings.borderTaper,
            buttonCorner = settings.buttonCorner,
            buttonShape = RoundedCornerShape(settings.buttonCorner.dp),
            cardCorner = settings.cardCorner,
            outline = colorScheme.outline,
            card = card,
            topBar = topBar,
            onTopBar = on?.topBar ?: readableOn(topBar),
            bottomBar = if (useDynamic) card else flat.bottomBar,
            onBottomBar = on?.bottomBar ?: colorScheme.onSurface,
            background = colorScheme.background,
            onBackground = colorScheme.onBackground,
            onCard = colorScheme.onSurface,
            onButton = colorScheme.onPrimary,
            onHighlight = colorScheme.onPrimaryContainer,
            text = colorScheme.onBackground,
            button = colorScheme.primary,
            highlight = colorScheme.primaryContainer,
            dark = dark,
            // Wallpaper colours replace the palette entirely, so its fills are off too.
            fills = if (useDynamic) emptyMap() else ThemeColor.entries.filter { it.fillable }.associateWith { palette.fillOf(it) },
            innerCard = settings.innerCard,
            elements = settings.elements,
            shapes = settings.shapes
        ).withTextOverrides()
    }
    val shapes = remember(settings.cardCorner) { shapesFor(settings.cardCorner) }
    val fontFamily = remember(settings.appFont, context) { AppFonts.familyOf(settings.appFont, context) }
    val typography = remember(fontFamily, settings.textScale) { azndTypography(fontFamily, settings.textScale) }

    // App-wide UI scale on top of the system's: every dp and sp grows by it, and the system font scale is held to a range the
    // layouts are known to survive (see appDensity).
    val system = androidx.compose.ui.platform.LocalDensity.current
    val density = remember(system.density, system.fontScale, settings.uiScale) { appDensity(system, settings.uiScale) }
    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides density,
        com.ashrdev.aznd.ui.common.LocalUiScale provides settings.uiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = typography
        ) {
            CompositionLocalProvider(LocalAzndStyle provides style, content = content)
        }
    }
}

/** Smallest system font scale the app follows. */
const val MIN_SYSTEM_FONT_SCALE = 0.85f

/**
 * Most the text may grow against the window: system font scale times app UI scale. Past it the layouts (sized for the phone's
 * width) start to wrap words, so the system font scale yields (e.g. at 130% UI the system font counts up to about 115%).
 */
const val MAX_TEXT_GROWTH = 1.5f

/** The density the app draws in: the system's, times the app [uiScale] (clamped), with the system font scale held so text growth stays within [MAX_TEXT_GROWTH]. */
fun appDensity(system: androidx.compose.ui.unit.Density, uiScale: Float): androidx.compose.ui.unit.Density {
    val ui = uiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
    return androidx.compose.ui.unit.Density(
        system.density * ui,
        system.fontScale.coerceIn(MIN_SYSTEM_FONT_SCALE, maxOf(MIN_SYSTEM_FONT_SCALE, MAX_TEXT_GROWTH / ui))
    )
}
