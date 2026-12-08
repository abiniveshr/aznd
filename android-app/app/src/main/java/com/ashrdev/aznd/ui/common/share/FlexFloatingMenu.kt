package com.ashrdev.aznd.ui.common.share

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

internal class FlexMenuAction(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
internal fun FlexFloatingMenu(
    actions: List<FlexMenuAction>,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    label: String = "Poster tools"
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var spotX by rememberSaveable { mutableStateOf(1f) }
    var spotY by rememberSaveable { mutableStateOf(0f) }
    var area by remember { mutableStateOf(IntSize(0, 0)) }
    var self by remember { mutableStateOf(IntSize(0, 0)) }
    Box(modifier = modifier.onSizeChanged { area = it }) {
        if (!hidden) {
            val freeW = (area.width - self.width).coerceAtLeast(0)
            val freeH = (area.height - self.height).coerceAtLeast(0)
            val low = spotY > 0.5f
            Surface(
                shape = if (open) RoundedCornerShape(22.dp) else CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset((spotX * freeW).roundToInt(), (spotY * freeH).roundToInt()) }
                    .onSizeChanged { self = it }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { spotX = if (spotX < 0.5f) 0f else 1f },
                            onDragCancel = { spotX = if (spotX < 0.5f) 0f else 1f }
                        ) { change, step ->
                            change.consume()
                            val w = (area.width - self.width).coerceAtLeast(1)
                            val h = (area.height - self.height).coerceAtLeast(1)
                            spotX = (spotX + step.x / w).coerceIn(0f, 1f)
                            spotY = (spotY + step.y / h).coerceIn(0f, 1f)
                        }
                    }
            ) {
                if (!open) {
                    IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = label)
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = Space.xs)
                    ) {
                        val toggle: @Composable () -> Unit = {
                            IconButton(onClick = { open = false }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Hide ${label.lowercase()}")
                            }
                        }
                        if (!low) toggle()
                        val shown = if (low) actions.reversed() else actions
                        shown.forEach { action ->
                            IconButton(onClick = action.onClick, enabled = action.enabled, modifier = Modifier.size(48.dp)) {
                                Icon(action.icon, contentDescription = action.label)
                            }
                        }
                        if (low) toggle()
                    }
                }
            }
        }
    }
}

/**
 * The poster's one floating tool: a small tonal FAB the person can drag to any corner or edge of the poster area (it snaps to the left or
 * right side when let go). It runs [onClick] (Best fit, or Tile it in Free mode); while [busy] it shows a pulsing progress ring
 * instead of the icon and does nothing; [hidden] takes it away (while a tile is dragged) by shrinking and fading it, and it grows back.
 */
@Composable
internal fun FlexFloatingButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    hidden: Boolean = false
) {
    var spotX by rememberSaveable { mutableStateOf(1f) }
    var spotY by rememberSaveable { mutableStateOf(0f) }
    var area by remember { mutableStateOf(IntSize(0, 0)) }
    var self by remember { mutableStateOf(IntSize(0, 0)) }
    Box(modifier = modifier.onSizeChanged { area = it }) {
        // Hidden (a tile is being dragged) it shrinks and fades on the graphics layer and takes no touches; shown it grows back.
        val shown = animateFloatAsState(if (hidden) 0f else 1f, FlexChrome.pop(), label = "fabShown")
        run {
            val freeW = (area.width - self.width).coerceAtLeast(0)
            val freeH = (area.height - self.height).coerceAtLeast(0)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset((spotX * freeW).roundToInt(), (spotY * freeH).roundToInt()) }
                    .onSizeChanged { self = it }
                    .graphicsLayer {
                        val v = shown.value
                        alpha = v.coerceIn(0f, 1f)
                        scaleX = 0.6f + 0.4f * v
                        scaleY = 0.6f + 0.4f * v
                    }
                    .pointerInput(hidden) {
                        if (hidden) return@pointerInput
                        detectDragGestures(
                            onDragEnd = { spotX = if (spotX < 0.5f) 0f else 1f },
                            onDragCancel = { spotX = if (spotX < 0.5f) 0f else 1f }
                        ) { change, step ->
                            change.consume()
                            val w = (area.width - self.width).coerceAtLeast(1)
                            val h = (area.height - self.height).coerceAtLeast(1)
                            spotX = (spotX + step.x / w).coerceIn(0f, 1f)
                            spotY = (spotY + step.y / h).coerceIn(0f, 1f)
                        }
                    }
            ) {
                IconButton(onClick = onClick, enabled = !busy && !hidden, modifier = Modifier.size(FlexChrome.Touch)) {
                    if (busy) {
                        val pulse by rememberInfiniteTransition(label = "fabBusy").animateFloat(
                            initialValue = 0.85f,
                            targetValue = 1.1f,
                            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                            label = "fabPulse"
                        )
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(Space.xl)
                                .graphicsLayer {
                                    scaleX = pulse
                                    scaleY = pulse
                                },
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
    }
}
