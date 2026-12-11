package com.ashrdev.aznd.ui.common.share

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// The editor's tool strip: the bottom row of tools, and the panel header and undo bar that go with it.
// ---------------------------------------------------------------------------------------------

/**
 * A tool of the preset editor's strips. The Look page's strip has the poster tools (STYLE .. SPACING); the Poster page's strip, with a
 * card selected, has that card's tools (DATA .. PLACE, one per [CardTab] the card has, then NUDGE). A tool opens its panel
 * above the strip. [tab] is the [CardTab] a card tool draws; [poster] tells the two groups apart.
 */
internal enum class FlexTool(val label: String, val icon: ImageVector, val tab: CardTab? = null, val poster: Boolean = false) {
    STYLE("Style", Icons.Default.Style, poster = true),
    COLOURS("Colours", Icons.Default.Palette, poster = true),
    LAYOUT("Layout", Icons.Default.Dashboard, poster = true),
    TEXT("Text", Icons.Default.TextFields, poster = true),
    SPACING("Spacing", Icons.Default.FormatLineSpacing, poster = true),
    DATA("Data", Icons.Default.Storage, CardTab.DATA),
    INSIDE("Inside", Icons.Default.Layers, CardTab.INSIDE),
    CONTENT("Content", Icons.Default.Edit, CardTab.CONTENT),
    DATES("Dates", Icons.Default.DateRange, CardTab.DATES),
    LOOK("Style", Icons.Default.Style, CardTab.STYLE),
    ADJUST("Adjust", Icons.Default.Tune, CardTab.ADJUST),
    FILTERS("Filters", Icons.Default.PhotoFilter, CardTab.FILTERS),
    ON_PHOTO("On photo", Icons.Default.Layers, CardTab.ON_PHOTO),
    PLACE("Layout", Icons.Default.Dashboard, CardTab.LAYOUT),
    NUDGE("Nudge", Icons.Default.OpenWith);

    companion object {
        /** The poster tools, in the strip's order. */
        val posterTools: List<FlexTool> = entries.filter { it.poster }

        /** The card tool of the card tab [tab]. */
        fun of(tab: CardTab): FlexTool = entries.first { it.tab == tab }
    }
}

/** The height of a tool strip (a 48 dp touch target and the strip's own padding), for the bars that sit above it. */
internal val FLEX_STRIP_HEIGHT = 56.dp

/** What a strip shows; a change of tools (poster tools to a card's, or another card's) swaps the row with a short slide and fade. */
private data class StripState(
    val tools: List<FlexTool>,
    val cardName: String?,
    val cardIcon: ImageVector?,
    val crumb: String?
)

/**
 * The strip along the bottom of a page of the editor (above the scaffold's bottom bar): [tools] as icon-over-label buttons in a row that scrolls sideways
 * (its ends fade where there is more), [active] marked with a tonal pill that grows behind its icon. It sits on the app's Cards fill like the panel
 * above it. With a card selected, a chip at its start names the card ([cardName] with its type [cardIcon]; tapping it reopens the last tool
 * through [onCardChip]), and a card inside a Before / after container has a chip "In Before / after" before it ([crumb], [onCrumb]) that
 * selects the container. When the tools change (a card is selected, or another kind of card) the row slides and fades to the new one.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun FlexToolStrip(
    tools: List<FlexTool>,
    active: FlexTool?,
    onTool: (FlexTool) -> Unit,
    modifier: Modifier = Modifier,
    cardName: String? = null,
    cardIcon: ImageVector? = null,
    onCardChip: (() -> Unit)? = null,
    crumb: String? = null,
    onCrumb: (() -> Unit)? = null,
    /** False while the strip leaves (nothing is selected any more): it slides down and fades, then takes no room. */
    visible: Boolean = true,
    /** Landscape: a column standing on the right edge instead of a row along the bottom. */
    vertical: Boolean = false
) {
    val appear = remember { Animatable(0f) }
    var gone by remember { mutableStateOf(!visible) }
    LaunchedEffect(visible) {
        if (visible) gone = false
        appear.animateTo(if (visible) 1f else 0f, if (visible) FlexChrome.panelSpring() else tween(FlexChrome.FADE_MS))
        if (!visible) gone = true
    }
    if (gone) return
    val style = LocalAzndStyle.current
    Surface(
        modifier = modifier
            .then(if (vertical) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
            .graphicsLayer {
                // The strip rises into place when it shows (a card was selected) and sinks back when it hides.
                alpha = appear.value
                if (vertical) translationX = (1f - appear.value) * 16.dp.toPx()
                else translationY = (1f - appear.value) * 16.dp.toPx()
            },
        color = style.card,
        contentColor = style.onCard
    ) {
        AnimatedContent(
            targetState = StripState(tools, cardName, cardIcon, crumb),
            modifier = Modifier.flexSurfaceFill(RectangleShape),
            transitionSpec = {
                (slideInVertically(tween(FlexChrome.FADE_MS)) { it / 3 } + fadeIn(tween(FlexChrome.FADE_MS, delayMillis = FlexChrome.IN_DELAY_MS))) togetherWith
                    (slideOutVertically(tween(FlexChrome.OUT_MS)) { -it / 4 } + fadeOut(tween(FlexChrome.OUT_MS))) using
                    SizeTransform(clip = false)
            },
            contentKey = { it.tools to (it.cardName != null) },
            label = "flexStrip"
        ) { shown ->
            val scroll = rememberScrollState()
            val items: @Composable () -> Unit = {
                if (shown.crumb != null && onCrumb != null) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = FlexChrome.Touch)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(onClick = onCrumb)
                            .padding(horizontal = Space.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(shown.crumb, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    }
                }
                if (shown.cardName != null && shown.cardIcon != null) {
                    // The card's name chip: the app's chip look (small corner, tonal container), a thin divider after it.
                    Row(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .widthIn(max = 160.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .then(if (onCardChip != null) Modifier.clickable(onClick = onCardChip) else Modifier)
                            .padding(horizontal = Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        Icon(shown.cardIcon, contentDescription = null, modifier = Modifier.size(Space.lg), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(
                            shown.cardName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = Space.xs)
                            .then(if (vertical) Modifier.width(Space.xl).height(1.dp) else Modifier.width(1.dp).height(Space.xl))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }
                shown.tools.forEach { tool -> StripButton(tool, active = tool == active) { onTool(tool) } }
            }
            if (vertical) {
                Column(
                    modifier = Modifier
                        .verticalScroll(scroll)
                        .padding(horizontal = Space.xs, vertical = Space.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.xs)
                ) { items() }
            } else {
                Row(
                    modifier = Modifier
                        .flexFadingEdges(scroll)
                        .horizontalScroll(scroll)
                        .padding(horizontal = Space.sm, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs)
                ) { items() }
            }
        }
    }
}

/**
 * One tool of the strip: its icon over its label. The open tool has a tonal pill behind its icon that grows in (and fades out again), its icon
 * and label take the accent colour and the icon swells a little; all drawn on the graphics layer, so the strip does not recompose for it.
 */
@Composable
private fun StripButton(tool: FlexTool, active: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val on = animateFloatAsState(if (active) 1f else 0f, FlexChrome.pop(), label = "stripOn")
    val ink by animateColorAsState(
        if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        tween(FlexChrome.FADE_MS),
        label = "stripInk"
    )
    Column(
        modifier = Modifier
            .heightIn(min = FlexChrome.Touch)
            .widthIn(min = 64.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = active },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(width = 56.dp, height = 32.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val t = on.value
                        alpha = t.coerceIn(0f, 1f)
                        scaleX = 0.5f + 0.5f * t
                    }
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer)
            )
            Icon(
                tool.icon,
                contentDescription = null,
                tint = ink,
                modifier = Modifier
                    .size(Space.xl)
                    .graphicsLayer {
                        val v = 1f + 0.08f * on.value
                        scaleX = v
                        scaleY = v
                    }
            )
        }
        Text(tool.label, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
    }
}

/**
 * The header of a tool's panel: the tool's name, a reset button ([onReset], poster tools only; null shows none) and Done, a tonal check that
 * closes the panel ([onDone]; the selection stays). Every button is a 48 dp target; the row sits on the 4 px grid.
 */
@Composable
internal fun FlexPanelHeader(title: String, onDone: () -> Unit, modifier: Modifier = Modifier, onReset: (() -> Unit)? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FlexChrome.Touch)
            .padding(start = Space.lg, end = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Both buttons carry a word with their icon, so nothing here is guessed from a picture alone.
        if (onReset != null) {
            TextButton(onClick = onReset, modifier = Modifier.heightIn(min = FlexChrome.Touch)) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Reset", modifier = Modifier.padding(start = Space.xs))
            }
        }
        FilledTonalButton(onClick = onDone, modifier = Modifier.heightIn(min = FlexChrome.Touch)) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Done", modifier = Modifier.padding(start = Space.xs))
        }
    }
}

/** How long the "Card deleted" bar stays. */
private const val UNDO_BAR_MS = 4000L

/**
 * The bar that follows a deleted card: [message] and Undo, a card-coloured surface like a snackbar that slides up into place and, after a few
 * seconds, slides down and goes (when [token], which says which deletion it is for, changes, the time starts again); [onGone] is called then
 * and after Undo.
 */
@Composable
internal fun FlexUndoBar(message: String, token: Long, onUndo: () -> Unit, onGone: () -> Unit, modifier: Modifier = Modifier) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(token) {
        rise.animateTo(1f, FlexChrome.panelSpring())
        delay(UNDO_BAR_MS)
        rise.animateTo(0f, tween(FlexChrome.FADE_MS))
        onGone()
    }
    Surface(
        modifier = modifier
            .padding(horizontal = Space.lg)
            .graphicsLayer {
                alpha = rise.value.coerceIn(0f, 1f)
                translationY = (1f - rise.value) * 24.dp.toPx()
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = FlexChrome.Touch)
                .padding(start = Space.lg, end = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                onUndo()
                onGone()
            }) { Text("Undo", color = MaterialTheme.colorScheme.primary) }
        }
    }
}

/**
 * [st] with the style fields the poster tool [tool] edits put back to the defaults of [FlexStyle]: what the panel's reset arrow
 * does, as one change. Only that tool's own fields move (the layout mode, which re-flows the poster, is not one of them).
 */
internal fun flexResetToolStyle(tool: FlexTool, st: FlexStyle): FlexStyle {
    val d = FlexStyle()
    return when (tool) {
        FlexTool.STYLE -> st.withPalette(FlexPalettes.Midnight).copy(
            posterStyleId = d.posterStyleId, baseColor = d.baseColor, baseRef = d.baseRef, baseShade = d.baseShade, baseTintGreys = d.baseTintGreys
        )
        FlexTool.COLOURS -> st.copy(
            bgMode = d.bgMode, bgA = d.bgA, bgB = d.bgB, gradientAngle = d.gradientAngle, bgGradient = d.bgGradient, bgPatterns = d.bgPatterns,
            photoUri = d.photoUri, photoBlur = d.photoBlur, photoDim = d.photoDim, photoTurns = d.photoTurns,
            photoStraighten = d.photoStraighten, photoFlipH = d.photoFlipH, backgroundAdjust = d.backgroundAdjust, scrim = d.scrim,
            textColor = d.textColor, accent = d.accent,
            panel = d.panel, panelColor = d.panelColor, panelAlpha = d.panelAlpha, panelRadius = d.panelRadius, panelFill = d.panelFill,
            panelBorderWidth = d.panelBorderWidth, panelBorderColor = d.panelBorderColor, panelBorderKind = d.panelBorderKind,
            panelBorderDash = d.panelBorderDash,
            cardRadius = d.cardRadius, borderWidth = d.borderWidth, borderColor = d.borderColor, borderKind = d.borderKind,
            watermark = d.watermark, watermarkText = d.watermarkText, watermarkAlign = d.watermarkAlign
        )
        FlexTool.LAYOUT -> st.copy(aspect = d.aspect, moduleScale = d.moduleScale, moduleScaleSet = d.moduleScaleSet, lineTaper = d.lineTaper)
        FlexTool.TEXT -> st.copy(font = d.font, text = d.text)
        FlexTool.SPACING -> st.copy(
            padding = d.padding, paddingV = d.paddingV, spacing = d.spacing, panelPadding = d.panelPadding, marginsLinked = d.marginsLinked
        )
        else -> st
    }
}

/** Whether the tool has style fields to reset: every poster tool (the card tools have none). */
internal fun FlexTool.resettable(): Boolean = poster

/**
 * The panel of a poster tool (the Look page): the Look sections flattened (see [LocalFlexFlat]) for Style, Colours, Layout, Text and
 * Spacing. [onStyle] hands over a transform of the poster's style (one undo step); [onPickPhoto] opens the gallery for the
 * background photo.
 */
@Composable
internal fun FlexPosterToolPanel(
    tool: FlexTool,
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    onMode: (FlexLayoutMode) -> Unit,
    onAutoAlign: () -> Unit,
    aligning: Boolean,
    onPickPhoto: () -> Unit,
    /** Text tool: the kind of text being sized (null: all text), the most the poster takes of it now, and how a size is set (see [LookTextSection]). */
    textType: FlexTextType? = null,
    onTextType: (FlexTextType?) -> Unit = {},
    textMax: Float? = null,
    onTextSize: (FlexTextType?, Float) -> Unit = { _, _ -> }
) {
    val st = spec.style
    val themeSources = rememberLookThemeSources()
    CompositionLocalProvider(LocalFlexFlat provides FlexFlat(titles = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            when (tool) {
                FlexTool.STYLE -> {
                    LookStarterRows(onStyle, st)
                    LookPosterStyleRow(st, onStyle)
                }
                FlexTool.COLOURS -> {
                    // The colours first (the most used); the rest is one chip away, each chip showing what it is set to.
                    val parts = buildList {
                        add(FlexPart("Colours") { LookColoursSection(st, onStyle) })
                        add(FlexPart("Background", st.bgMode.label) {
                            LookBackgroundSection(st, onStyle, themeSources, hasDefaultPhoto = content.photoUri != null, onPickPhoto = onPickPhoto)
                        })
                        // A photo background can be adjusted and filtered like a photo card (the same panels, writing the style's backgroundAdjust).
                        if (st.bgMode == FlexBgMode.PHOTO && (st.photoUri ?: content.photoUri) != null) {
                            val change: FlexAdjustChange = { _, f -> onStyle { it.copy(backgroundAdjust = f(it.backgroundAdjust)) } }
                            add(FlexPart("Photo filters") { FlexPhotoFilters(st.backgroundAdjust, assets.background, change) })
                            add(FlexPart("Photo adjust") { FlexPhotoAdjustPanel(st.backgroundAdjust, change) })
                        }
                        // A photo card used as the poster's background has a scrim behind the text laid over it; how dark it is is set here.
                        if (spec.blocks.any { it.enabled && it.type == FlexBlockType.PHOTO && it.variant == FLEX_PHOTO_BACKGROUND_VARIANT }) {
                            add(FlexPart("Scrim", "${(st.scrim * 100).roundToInt()}%") {
                                LabeledSlider(
                                    "Scrim", "${(st.scrim * 100).roundToInt()}%", st.scrim, 0f..1f,
                                    default = FlexStyle().scrim, toField = ::flexPercentToField, fromField = ::flexPercentFromField
                                ) { v -> onStyle { it.copy(scrim = v) } }
                            })
                        }
                        add(FlexPart("Panels", st.panel.label) { LookPanelsSection(st, onStyle, themeSources) })
                        add(FlexPart("Poster", "corners ${st.cardRadius}") { LookPosterSection(st, onStyle) })
                    }
                    FlexParts("colours", parts)
                }
                FlexTool.LAYOUT -> {
                    val suggested = rememberSuggestedAspect(spec, content, assets)
                    FlexParts("layout", buildList {
                        add(FlexPart("Layout") {
                            LookLayoutSection(st, onStyle, onMode, onAutoAlign = onAutoAlign, aligning = aligning, suggestedAspect = suggested)
                        })
                        if (st.usesLineShape()) add(FlexPart("Line shape", st.lineTaper.shape.label) { LookLineShapeSection(st, onStyle) })
                    })
                }
                FlexTool.TEXT -> LookTextSection(st, onStyle, textType, onTextType, textMax, onTextSize)
                FlexTool.SPACING -> LookSpacingSection(st, onStyle)
                else -> Unit
            }
        }
    }
}
