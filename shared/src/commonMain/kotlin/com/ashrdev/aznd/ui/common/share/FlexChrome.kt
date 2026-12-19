package com.ashrdev.aznd.ui.common.share

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.azndFill

// ---------------------------------------------------------------------------------------------
// The editor's chrome: the surfaces, motion and small parts the strips, panels, labels and controls share, taken from the app's own
// look (the bottom bar's tray and its handle, the cards' fill, the shared expand motion) so the editor reads as part of the app.
// ---------------------------------------------------------------------------------------------

/** The sizes and timings of the editor's chrome. Springs are the app's tray motion (no bounce, medium-low stiffness). */
internal object FlexChrome {
    /** The smallest touch target of any button. */
    val Touch = 48.dp

    /** The pull handle: the app's tray handle (a 36 × 4 pill at 30% of the text colour) in an area [HandleArea] high. */
    val HandleWidth = 36.dp
    val HandleHeight = 4.dp
    val HandleArea: Dp get() = Space.xl

    /** A short fade or swap, in milliseconds. */
    const val FADE_MS = 160
    const val OUT_MS = 90
    const val IN_DELAY_MS = 90

    /** How long a selection outline takes to grow. */
    const val OUTLINE_MS = 180

    /** The panel and the poster's share of the area: the same spring as the app's bottom tray. */
    fun <T> panelSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /** Small things appearing or being selected (an indicator, a pill, a badge). */
    fun <T> pop(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
}

/** The top-rounded shape of a panel or tray (the bottom bar's shape: large corners on top, square below). */
@Composable
internal fun flexSheetShape(): Shape = MaterialTheme.shapes.large.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)

/** The app's Cards fill (colour, gradient or pattern) painted behind an editor surface, which is how the panels and strips take the theme. */
@Composable
internal fun Modifier.flexSurfaceFill(shape: Shape): Modifier = azndFill(LocalAzndStyle.current.fill(ThemeColor.CARD), shape)

/** The pull handle of a panel, in the look of the bottom bar's handle. */
@Composable
internal fun FlexDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(FlexChrome.HandleWidth)
            .height(FlexChrome.HandleHeight)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
    )
}

/**
 * The one chip of the editor's controls (choices of a card's settings, the sub-rows of the photo panels): a filter chip with a tick when
 * it is chosen (or the caller's own [leadingIcon]) that eases to its new width.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun FlexChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, maxLines = 1) },
        leadingIcon = leadingIcon ?: if (selected) ({
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
        }) else null,
        trailingIcon = trailingIcon,
        modifier = modifier.animateContentSize()
    )
}

/**
 * Fades the ends of a sideways-scrolling row that has more to show there: [scroll] is the row's scroll state. Only the row's own
 * content is faded (a mask over it), so any fill behind it stays whole. Drawn, not recomposed, while it scrolls.
 */
internal fun Modifier.flexFadingEdges(scroll: ScrollState, edge: Dp = Space.lg): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = edge.toPx().coerceAtMost(size.width / 4f)
        if (scroll.value > 0) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = w),
                size = Size(w, size.height), blendMode = BlendMode.DstIn
            )
        }
        if (scroll.value < scroll.maxValue) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - w, endX = size.width),
                topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), blendMode = BlendMode.DstIn
            )
        }
    }

/**
 * A small thing that appears (a pill, a badge, a label) grows and fades in from [origin] (the corner it belongs to). The change is
 * made on the graphics layer, so nothing recomposes while it plays.
 */
@Composable
internal fun Modifier.flexPopIn(origin: TransformOrigin = TransformOrigin.Center): Modifier {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, FlexChrome.pop()) }
    return graphicsLayer {
        val v = t.value
        alpha = v
        scaleX = 0.8f + 0.2f * v
        scaleY = 0.8f + 0.2f * v
        transformOrigin = origin
    }
}

/** The last non-null [value]: lets a panel keep drawing what it showed while it closes (its tool is already null). */
@Composable
internal fun <T : Any> rememberHeld(value: T?): T? {
    val held = remember { arrayOfNulls<Any>(1) }
    if (value != null) held[0] = value
    @Suppress("UNCHECKED_CAST")
    return value ?: held[0] as T?
}

/** Content that is swapped for other content with a short fade-through (the old one fades out, then the new one fades in), without moving or resizing. */
@Composable
@OptIn(ExperimentalAnimationApi::class)
internal fun <T : Any> FlexFadeThrough(state: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            fadeIn(tween(FlexChrome.FADE_MS, delayMillis = FlexChrome.IN_DELAY_MS)) togetherWith fadeOut(tween(FlexChrome.OUT_MS))
        },
        label = "flexFadeThrough"
    ) { content(it) }
}
