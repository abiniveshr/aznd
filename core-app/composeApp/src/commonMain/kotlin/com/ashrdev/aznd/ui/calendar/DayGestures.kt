package com.ashrdev.aznd.ui.calendar

import androidx.compose.foundation.background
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.ashrdev.aznd.ui.theme.Space

internal data class DayHit(val dayKey: String, val bounds: IntRect)

internal typealias DayHitTest = (position: Offset, size: IntSize, density: Density) -> DayHit?

/**
 * The day peek: which day it is for, where that day's cell is (in the grid's own pixels), and how it was opened.
 *  - [pressed]: a finger is still down (long press, then slide to move between days).
 *  - [pinned]: the finger was let go (or the day was tapped) and the card stays for a while, with its Open button.
 *  - [hoverOnly]: a mouse rests on the day. The card is then a plain tooltip.
 *
 * The card never takes input away from the days under it: while sliding, the finger always selects the cell it is on (the
 * card moves with it), and the mouse tooltip is not hit-testable at all, so it cannot get between the pointer and the next day.
 */
@Stable
internal class DayHoverState {

    var day by mutableStateOf<String?>(null)
    var bounds by mutableStateOf(IntRect.Zero)
    var pressed by mutableStateOf(false)
    var pinned by mutableStateOf(false)
    var hoverOnly by mutableStateOf(false)

    /** Root positions, written by layout (not state): the grid, and the calendar the card is drawn in. */
    var gridRoot = Offset.Zero
    var hostRoot = Offset.Zero

    fun show(hit: DayHit) {
        day = hit.dayKey
        bounds = hit.bounds
        pressed = true
        pinned = false
        hoverOnly = false
    }

    /** The pointer (a mouse, no button down) rests on [hit]: the tooltip shows without a press. */
    fun showHover(hit: DayHit) {
        day = hit.dayKey
        bounds = hit.bounds
        pressed = false
        pinned = false
        hoverOnly = true
    }

    /** Finger lifted: the card stays for the day it showed. */
    fun pin(hit: DayHit? = null) {
        if (hit != null) {
            day = hit.dayKey
            bounds = hit.bounds
        }
        pressed = false
        pinned = day != null
        hoverOnly = false
    }

    fun clear() {
        day = null
        pressed = false
        pinned = false
        hoverOnly = false
    }
}

private enum class PressOutcome { TAP, CANCEL }

private const val PEEK_LINGER_MS = 10_000L
private val PeekGap = 12.dp
private val PeekMargin = 8.dp

@Composable
internal fun Modifier.dayGestures(
    hover: DayHoverState,
    showHover: Boolean,
    hitTest: DayHitTest,
    onTap: (String) -> Unit,
    onDoubleTap: ((String) -> Unit)?,
    peekOnTap: Boolean = false
): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentHit by rememberUpdatedState(hitTest)
    val currentTap by rememberUpdatedState(onTap)
    val currentDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentShowHover by rememberUpdatedState(showHover)
    val currentPeekOnTap by rememberUpdatedState(peekOnTap)

    return this.pointerInput(hover) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // A mouse already has its tooltip from hover ([hoverPeek]); only a finger or pen peeks by pressing and sliding.
            val peek = currentShowHover && down.type != PointerType.Mouse
            val first = currentHit(down.position, size, this) ?: run {
                // A touch beside the days closes an open card.
                if (hover.pinned) hover.clear()
                return@awaitEachGesture
            }
            if (peek) hover.show(first)
            // After a tap the card stays for that day (when asked); otherwise the press's card goes.
            fun settleTap(hit: DayHit) {
                if (!peek) return
                if (currentPeekOnTap) hover.pin(hit) else hover.clear()
            }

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
                PressOutcome.CANCEL -> if (peek) hover.clear()

                PressOutcome.TAP -> {
                    settleTap(first)
                    currentTap(first.dayKey)
                    val doubleTap = currentDoubleTap ?: return@awaitEachGesture
                    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                        awaitFirstDown()
                    } ?: return@awaitEachGesture
                    val secondHit = currentHit(second.position, size, this) ?: return@awaitEachGesture
                    second.consume()
                    if (peek && secondHit.dayKey != first.dayKey) hover.show(secondHit)
                    val up = waitForUpOrCancellation()
                    if (up == null) {
                        if (peek) hover.clear()
                        return@awaitEachGesture
                    }
                    up.consume()
                    if (secondHit.dayKey == first.dayKey) {
                        if (peek) hover.clear()
                        doubleTap(first.dayKey)
                    } else {
                        settleTap(secondHit)
                        currentTap(secondHit.dayKey)
                    }
                }

                null -> {
                    if (peek) {
                        hover.show(first)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            // Let go: the card stays open on the day the finger was on.
                            if (peek) hover.pin()
                            break
                        }
                        if (!peek) continue
                        // The finger always selects the day under it. The card is drawn above that day and follows it, so it is
                        // never between the finger and the next day.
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

/**
 * Desktop (and any mouse): resting the pointer on a day shows its tooltip, no click needed. The tooltip is not hit-testable, so
 * the pointer goes straight through it onto the days beneath and the tooltip simply follows to the next day. Touch input is left
 * to [dayGestures].
 */
@Composable
internal fun Modifier.hoverPeek(hover: DayHoverState, showHover: Boolean, hitTest: DayHitTest): Modifier {
    val currentHit by rememberUpdatedState(hitTest)
    val currentShow by rememberUpdatedState(showHover)
    return this.pointerInput(hover) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull() ?: continue
                if (change.type != PointerType.Mouse || !currentShow) continue
                when (event.type) {
                    PointerEventType.Exit -> if (hover.hoverOnly) hover.clear()
                    PointerEventType.Enter, PointerEventType.Move -> {
                        if (change.pressed) continue
                        val hit = currentHit(change.position, size, this)
                        when {
                            hit != null -> if (hit.dayKey != hover.day || !hover.hoverOnly) hover.showHover(hit)
                            hover.hoverOnly -> hover.clear()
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
 * The day peek: a small card above the pressed, tapped or hovered day with its date and a one-line summary. For touch it also has
 * an Open button and stays open after the finger is lifted until a touch lands beside it; for a mouse it is a plain tooltip.
 * It is drawn inside the calendar (not in a separate window), above the cell and clear of the finger, below it only when there is
 * no room above; always inside the calendar's width. Only the Open button takes input: the rest of the card lets touches and the
 * mouse through to the days beneath. [modifier] must give it the calendar's exact size (matchParentSize).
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
    if (day == null || summary == null) return
    val bounds = hover.bounds
    val gap = with(LocalDensity.current) { PeekGap.roundToPx() }
    val margin = with(LocalDensity.current) { PeekMargin.roundToPx() }
    // A mouse tooltip has no button: a click on the day itself selects it, a double click opens it.
    val open = if (hover.hoverOnly) null else onOpen

    Layout(
        content = { PeekCard(day, summary(day), open?.let { openDay -> { openDay(day) } }) },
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
        layout(constraints.maxWidth, constraints.maxHeight) { card.place(x, y) }
    }
}

@Composable
private fun PeekCard(day: String, summary: String, onOpen: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    com.ashrdev.aznd.ui.common.CappedFont(1.3f) {
        // Not a Surface: a Surface swallows every touch and click on it, which is what let the card block the days under it.
        CompositionLocalProvider(LocalContentColor provides colors.inverseOnSurface) {
            Row(
                modifier = Modifier
                    .shadow(4.dp, shape)
                    .background(colors.inverseSurface, shape),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = "Open day", onClick = onOpen)
                            .padding(start = Space.xs, end = Space.sm),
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
