package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.material3.MaterialTheme

/**
 * Runs [action] with the pointer position (px) on a right mouse click (or a secondary button press) on this element and
 * consumes it, so the same menu a long press opens can open on right-click. Put it after the element's own clickable.
 */
@Composable
fun Modifier.onSecondaryClickAt(action: (Offset) -> Unit): Modifier {
    val current by rememberUpdatedState(action)
    return this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Press || !event.buttons.isSecondaryPressed) continue
                val change = event.changes.firstOrNull() ?: continue
                if (change.isConsumed) continue
                change.consume()
                current(change.position)
            }
        }
    }
}

/** Runs [action] on a right mouse click on this element; see [onSecondaryClickAt]. */
@Composable
fun Modifier.onSecondaryClick(action: () -> Unit): Modifier = onSecondaryClickAt { action() }

/**
 * Paints a faint wash over this element while a mouse pointer hovers it; nothing changes otherwise (touch never hovers).
 * Put it after the element's own clickable so its clip shape, if any, is already applied.
 */
@Composable
fun Modifier.hoverHighlight(shape: Shape = RectangleShape): Modifier {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val wash = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    return this
        .hoverable(source)
        .drawWithContent {
            drawContent()
            if (hovered) drawOutline(shape.createOutline(size, layoutDirection, this), wash)
        }
}
