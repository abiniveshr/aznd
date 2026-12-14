package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** The system font scale now in effect. */
@Composable
fun currentFontScale(): Float = LocalDensity.current.fontScale

/** The app UI scale now in effect (Appearance, Global); provided by AzndTheme. */
val LocalUiScale = androidx.compose.runtime.compositionLocalOf { 1f }

/** How much bigger text is against the window than at the design size: system font scale times app UI scale. */
@Composable
fun textGrowth(): Float = currentFontScale() * LocalUiScale.current

/** True once text is big enough that rows should reflow (two lines, stacked) instead of staying in one line. */
@Composable
fun isLargeText(): Boolean = textGrowth() >= 1.3f

/** The window's width in the dp the app now draws in (shrinks as the UI scale grows). */
@Composable
fun windowWidthDp(): androidx.compose.ui.unit.Dp =
    with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() }

/** True when a row with several trailing controls has little room for its text: large text or a narrow window. */
@Composable
fun isTight(): Boolean = isLargeText() || windowWidthDp() < 330.dp

/** True when the top bar or a row has too little width for a full set of icons: narrow window or large text. */
@Composable
fun isCompactBar(): Boolean = isLargeText() || windowWidthDp() < 400.dp

/**
 * Chrome labels (bar items, segmented tabs, field labels, pills) live in a fixed-size container and carry no data, so past [max]
 * they stop growing with the system font scale. Numbers and data text must NOT use this: they keep the full scale and the layout yields.
 */
@Composable
fun CappedFont(max: Float = 1.15f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    if (d.fontScale <= max) content()
    else CompositionLocalProvider(LocalDensity provides Density(d.density, max), content = content)
}

/**
 * Fades the edges of a horizontal list that has more to scroll to, so a clipped last item reads as "scroll for more"
 * instead of as a cut-off one.
 */
fun androidx.compose.ui.Modifier.horizontalEdgeFade(state: androidx.compose.foundation.lazy.LazyListState, width: androidx.compose.ui.unit.Dp = 28.dp): androidx.compose.ui.Modifier =
    this
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val w = width.toPx().coerceAtMost(size.width / 3f)
            if (state.canScrollForward) {
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color.Transparent),
                        startX = size.width - w, endX = size.width
                    ),
                    topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f),
                    size = androidx.compose.ui.geometry.Size(w, size.height),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                )
            }
            if (state.canScrollBackward) {
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black),
                        startX = 0f, endX = w
                    ),
                    size = androidx.compose.ui.geometry.Size(w, size.height),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                )
            }
        }
