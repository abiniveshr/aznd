package com.ashrdev.aznd.ui.calendar

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.ashrdev.aznd.ui.theme.Space

internal data class DayHit(val dayKey: String, val bounds: IntRect)

internal typealias DayHitTest = (position: Offset, size: IntSize, density: Density) -> DayHit?

/**
 * The day peek: which day it is for, where that day's cell is (in the grid's own pixels), whether a finger is still down
 * ([pressed]) or it has been let go and stays open ([pinned]), and where the card and the grid sit on screen so a finger
 * that slides from the day toward the card is recognised as heading into it ([overPeek]) rather than onto the cells beneath.
 */
@Stable
internal class DayHoverState {

    var day by mutableStateOf<String?>(null)
    var bounds by mutableStateOf(IntRect.Zero)
    var pressed by mutableStateOf(false)
    var pinned by mutableStateOf(false)
    var overPeek = false

    /** Root positions, written by layout (not state): the grid, the calendar the card is drawn in, and the card. */
    var gridRoot = Offset.Zero
    var hostRoot = Offset.Zero
    var peekRoot = Rect.Zero

    fun show(hit: DayHit) {
        day = hit.dayKey
        bounds = hit.bounds
        pressed = true
        pinned = false
    }

    /** Finger lifted: the card stays for the day it showed. */
    fun pin(hit: DayHit? = null) {
        if (hit != null) {
            day = hit.dayKey
            bounds = hit.bounds
        }
        pressed = false
        pinned = day != null
        overPeek = false
    }

    fun clear() {
        day = null
        pressed = false
        pinned = false
        overPeek = false
    }

    /** True when [position] (in the grid) is on the card, a little around it, or in the strip between it and the day. */
    fun inPeekZone(position: Offset, slack: Float): Boolean {
        val card = peekRoot
        if (day == null || card.isEmpty) return false
        val p = position + gridRoot
        if (card.inflate(slack).contains(p)) return true
        val cell = Rect(
            gridRoot.x + bounds.left, gridRoot.y + bounds.top,
            gridRoot.x + bounds.right, gridRoot.y + bounds.bottom
        )
        val above = card.center.y < cell.center.y
        val bridge = Rect(
            minOf(cell.left, card.left), if (above) card.bottom else cell.bottom,
            maxOf(cell.right, card.right), if (above) cell.top else card.top
        )
        return !bridge.isEmpty && bridge.contains(p)
    }
}

private enum class PressOutcome { TAP, CANCEL }

private const val PEEK_LINGER_MS = 10_000L
private val PeekGap = 12.dp
private val PeekMargin = 8.dp
private val PeekSlack = 16.dp
@Composable
internal fun Modifier.dayGestures(
    hover: DayHoverState,
    showHover: Boolean,
    hitTest: DayHitTest,
    onTap: (String) -> Unit,
    onDoubleTap: ((String) -> Unit)?,
    peekOnTap: Boolean = false,
    onOpen: ((String) -> Unit)? = null
): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentHit by rememberUpdatedState(hitTest)
    val currentTap by rememberUpdatedState(onTap)
    val currentDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentShowHover by rememberUpdatedState(showHover)
    val currentPeekOnTap by rememberUpdatedState(peekOnTap)
    val currentOpen by rememberUpdatedState(onOpen)

    return this.pointerInput(hover) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val first = currentHit(down.position, size, this) ?: run {
                // A touch beside the days closes an open card.
                if (hover.pinned) hover.clear()
                return@awaitEachGesture
            }
            if (currentShowHover) hover.show(first)
            // After a tap the card stays for that day (when asked); otherwise the press's card goes.
            fun settleTap(hit: DayHit) { if (currentPeekOnTap && currentShowHover) hover.pin(hit) else hover.clear() }

            val outcome: PressOutcome? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var result: PressOutcome? = null
                while (result == null) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    result = when {
                        change == null -> PressOutcome.CANCEL
                        !change.pressed -> if (change.isConsumed) PressOutcome.CANCEL else PressOutcome.TAP
                        change.isConsumed -> PressOutcome.CANCEL
                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop ->
                            PressOutcome.CANCEL
                        else -> null
                    }
                }
                result
            }

            when (outcome) {
                PressOutcome.CANCEL -> hover.clear()

                PressOutcome.TAP -> {
                    settleTap(first)
                    currentTap(first.dayKey)
                    val doubleTap = currentDoubleTap ?: return@awaitEachGesture
                    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                        awaitFirstDown()
                    } ?: return@awaitEachGesture
                    val secondHit = currentHit(second.position, size, this) ?: return@awaitEachGesture
                    second.consume()
                    if (secondHit.dayKey != first.dayKey && currentShowHover) hover.show(secondHit)
                    val up = waitForUpOrCancellation()
                    if (up == null) {
                        hover.clear()
                        return@awaitEachGesture
                    }
                    up.consume()
                    if (secondHit.dayKey == first.dayKey) {
                        hover.clear()
                        doubleTap(first.dayKey)
                    } else {
                        settleTap(secondHit)
                        currentTap(secondHit.dayKey)
                    }
                }

                null -> {
                    if (currentShowHover) {
                        hover.show(first)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    val slack = PeekSlack.toPx()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            // Let go over the card: that opens the day. Anywhere else the card stays open.
                            val day = hover.day
                            if (hover.overPeek && day != null) {
                                hover.clear()
                                currentOpen?.invoke(day)
                            } else if (currentShowHover) hover.pin()
                            break
                        }
                        if (!currentShowHover) continue
                        // Heading for the card (or in it): keep the day, do not slide onto the cells under the card.
                        if (hover.inPeekZone(change.position, slack)) {
                            if (!hover.overPeek) {
                                hover.overPeek = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            continue
                        }
                        hover.overPeek = false
                        val hit = currentHit(change.position, size, this)
                        if (hit != null && hit.dayKey != hover.day) {
                            hover.show(hit)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }
        }
    }
}

private const val PINCH_IN_RATIO = 1.3f
private const val PINCH_OUT_RATIO = 0.77f

@Composable
internal fun Modifier.pinchSteps(
    onPinch: (zoomIn: Boolean, centroid: Offset, density: Density) -> Unit
): Modifier {
    val currentOnPinch by rememberUpdatedState(onPinch)
    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var startDistance = 0f
            var pinching = false
            var fired = false
            do {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    val a = pressed[0].position
                    val b = pressed[1].position
                    val distance = (a - b).getDistance()
                    if (!pinching) {
                        pinching = true
                        startDistance = distance.coerceAtLeast(1f)
                    }
                    val ratio = distance / startDistance
                    if (!fired && (ratio > PINCH_IN_RATIO || ratio < PINCH_OUT_RATIO)) {
                        fired = true
                        currentOnPinch(ratio > 1f, (a + b) / 2f, this)
                    }
                }
                if (pinching) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

/**
 * The day peek: a small card above the pressed (or tapped) day with its date, a one-line summary and an Open button. It is drawn
 * inside the calendar (not in a separate window) so the finger that is still down can slide into it, and it stays open after the
 * finger is lifted until a touch lands beside it. Placed above the cell, clear of the finger, below it only when there is no
 * room above; always inside the calendar's width. [modifier] must give it the calendar's exact size (matchParentSize).
 */
@Composable
internal fun DayPeek(hover: DayHoverState, summary: ((String) -> String)?, onOpen: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    LaunchedEffect(hover.day, hover.pinned) {
        if (hover.pinned) {
            delay(PEEK_LINGER_MS)
            hover.clear()
        }
    }
    val day = hover.day
    if (day == null || summary == null) {
        hover.peekRoot = Rect.Zero
        return
    }
    val bounds = hover.bounds
    val gap = with(LocalDensity.current) { PeekGap.roundToPx() }
    val margin = with(LocalDensity.current) { PeekMargin.roundToPx() }

    Layout(
        content = { PeekCard(day, summary(day), onOpen?.let { open -> { open(day) } }) },
        modifier = modifier
    ) { measurables, constraints ->
        val maxW = (constraints.maxWidth - margin * 2).coerceAtLeast(0)
        val card = measurables.first().measure(Constraints(maxWidth = maxW))
        val cellLeft = (hover.gridRoot.x - hover.hostRoot.x).roundToInt() + bounds.left
        val cellTop = (hover.gridRoot.y - hover.hostRoot.y).roundToInt() + bounds.top
        val cellRight = (hover.gridRoot.x - hover.hostRoot.x).roundToInt() + bounds.right
        val cellBottom = (hover.gridRoot.y - hover.hostRoot.y).roundToInt() + bounds.bottom
        val x = ((cellLeft + cellRight) / 2 - card.width / 2).coerceIn(margin, (constraints.maxWidth - card.width - margin).coerceAtLeast(margin))
        val above = cellTop - gap - card.height
        val y = if (above >= 0) above else (cellBottom + gap).coerceAtMost((constraints.maxHeight - card.height).coerceAtLeast(0))
        hover.peekRoot = Rect(
            hover.hostRoot.x + x, hover.hostRoot.y + y,
            hover.hostRoot.x + x + card.width, hover.hostRoot.y + y + card.height
        )
        layout(constraints.maxWidth, constraints.maxHeight) { card.place(x, y) }
    }
}

@Composable
private fun PeekCard(day: String, summary: String, onOpen: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    com.ashrdev.aznd.ui.common.CappedFont(1.3f) {
        Surface(
            color = colors.inverseSurface,
            contentColor = colors.inverseOnSurface,
            shape = MaterialTheme.shapes.small,
            shadowElevation = 4.dp,
            modifier = if (onOpen != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open day", onClick = onOpen) else Modifier
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(start = Space.md, top = Space.sm, bottom = Space.sm, end = if (onOpen != null) Space.xs else Space.md)
                ) {
                    Text(
                        formatDayLong(day),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inverseOnSurface.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(summary, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (onOpen != null) {
                    Row(
                        modifier = Modifier.heightIn(min = 48.dp).padding(start = Space.xs, end = Space.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Open", style = MaterialTheme.typography.labelLarge, color = colors.inversePrimary)
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.inversePrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
