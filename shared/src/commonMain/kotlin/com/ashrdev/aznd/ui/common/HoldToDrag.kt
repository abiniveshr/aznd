package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Dev aid: when set, each step of a hold-and-drag is reported to it (desktop: run with the environment variable AZND_DRAG_TRACE=1,
 * see Main.kt), so a gesture that does nothing shows where it stopped.
 */
var holdDragTrace: ((String) -> Unit)? = null

/**
 * Whether a pointer behaves like a mouse: anything that is not a finger, pen or eraser. Some platforms (X11 or Wayland via XWayland)
 * report a mouse as [PointerType.Unknown], so this is the one place that decides, rather than comparing with [PointerType.Mouse].
 */
val PointerType.isMouseLike: Boolean
    get() = this != PointerType.Touch && this != PointerType.Stylus && this != PointerType.Eraser

/**
 * What a surface does with a hold-and-drag (see [holdToDrag]). Positions are in px within the surface the modifier is on.
 * The surface keeps one of these for its lifetime (the gesture restarts when the instance changes).
 */
interface HoldDragHandler {
    /** Whether something draggable is under [position]. Asked on a mouse press, before any drag starts, so a press on empty space is left to everything else. */
    fun canGrab(position: Offset): Boolean

    /** Picks the thing under [position] up; false when nothing is there (the gesture then lets go of the pointer). [mouse]: it was a press-and-drag, not a hold. */
    fun begin(position: Offset, mouse: Boolean): Boolean

    /** The pointer moved to [position] while something is held. */
    fun move(position: Offset)

    /** The pointer was let go ([apply] true: drop it here) or the gesture was taken away ([apply] false: put it back). May be called again after it ended; the second call must do nothing. */
    fun end(apply: Boolean)

    /** The mouse wheel / trackpad scrolled by [delta] (lines, as the platform reports them) while something is held. */
    fun wheel(delta: Offset) {}
}

/**
 * Hold-and-drag for tiles, blocks and rows, the same on every device:
 *  - Touch and pen: hold still for the long-press time, then drag. Moving earlier is a scroll and is left to the scrolling parent.
 *  - Mouse: press on something draggable and drag; no hold is needed (a still click is left alone for taps and clicks).
 *  - While something is held it takes every move before the children see it (the Initial pass), so nothing under the pointer scrolls,
 *    and a wheel turn is passed to [HoldDragHandler.wheel] instead of scrolling the page under the drag.
 */
fun Modifier.holdToDrag(handler: HoldDragHandler): Modifier = pointerInput(handler) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val mouse = down.type.isMouseLike
        holdDragTrace?.invoke("down ${down.type} at ${down.position}")
        var start = down.position
        var first: Offset? = null
        if (mouse) {
            val grab = handler.canGrab(down.position)
            holdDragTrace?.invoke("canGrab=$grab")
            if (!grab) return@awaitEachGesture
            val slop = 5.dp.toPx()
            while (first == null) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                // Let go before moving: a click, for the tap detector.
                if (!change.pressed) {
                    holdDragTrace?.invoke("released before moving: a click")
                    return@awaitEachGesture
                }
                if ((change.position - down.position).getDistance() >= slop) {
                    change.consume()
                    first = change.position
                }
            }
        } else {
            val long = awaitLongPressOrCancellation(down.id)
            holdDragTrace?.invoke(if (long == null) "hold cancelled (moved, lifted or taken by a scroll)" else "hold recognised")
            if (long == null) return@awaitEachGesture
            start = long.position
            val took = handler.begin(start, false)
            holdDragTrace?.invoke("begin=$took")
            if (!took) return@awaitEachGesture
            long.consume()
        }
        // The mouse picks the tile up where it was pressed, then follows to where it has moved.
        if (mouse) {
            val took = handler.begin(start, true)
            holdDragTrace?.invoke("begin=$took")
            if (!took) return@awaitEachGesture
            first?.let { handler.move(it) }
        }
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Scroll) {
                    var delta = Offset.Zero
                    for (c in event.changes) {
                        delta += c.scrollDelta
                        c.consume()
                    }
                    holdDragTrace?.invoke("wheel $delta")
                    handler.wheel(delta)
                    continue
                }
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    handler.end(false)
                    break
                }
                change.consume()
                if (!change.pressed) {
                    holdDragTrace?.invoke("released: drop")
                    handler.end(true)
                    break
                }
                handler.move(change.position)
            }
        } finally {
            handler.end(false)
        }
    }
}
