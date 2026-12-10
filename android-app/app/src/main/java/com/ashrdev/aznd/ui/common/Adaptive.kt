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

/** True once text is big enough that rows should reflow (two lines, stacked) instead of staying in one line. */
@Composable
fun isLargeText(): Boolean = currentFontScale() >= 1.3f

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
