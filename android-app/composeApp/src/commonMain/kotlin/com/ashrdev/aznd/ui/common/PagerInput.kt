package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isShiftPressed
import kotlinx.coroutines.launch

private const val WheelCooldownMs = 400L

/**
 * Mouse and keyboard paging for a tab pager: a horizontal wheel notch (or Shift + vertical wheel) moves one page, and
 * Ctrl+Tab / Ctrl+Shift+Tab / Ctrl+PageDown / Ctrl+PageUp move to the next / previous page. Plain vertical wheel
 * events are left alone so scrolling inside a page still works.
 */
@Composable
fun Modifier.pagerInput(state: PagerState): Modifier {
    val scope = rememberCoroutineScope()
    fun step(delta: Int) {
        val target = (state.currentPage + delta).coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        if (target != state.currentPage) scope.launch { state.animateScrollToPage(target) }
    }
    // Also reachable without focus inside the pager (the root dispatcher), listed in the shortcut help.
    RegisterShortcut(Key.Tab, ctrl = true, label = "Next tab") { step(1) }
    RegisterShortcut(Key.Tab, ctrl = true, shift = true, label = "Previous tab") { step(-1) }
    RegisterShortcut(Key.PageDown, ctrl = true, label = "Next tab") { step(1) }
    RegisterShortcut(Key.PageUp, ctrl = true, label = "Previous tab") { step(-1) }
    return this
        .pointerInput(state) {
            var last = 0L
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type != PointerEventType.Scroll) continue
                    val change = event.changes.firstOrNull() ?: continue
                    val d = change.scrollDelta
                    val shift = event.keyboardModifiers.isShiftPressed
                    val amount = when {
                        d.x != 0f && kotlin.math.abs(d.x) >= kotlin.math.abs(d.y) -> d.x
                        shift && d.y != 0f -> d.y
                        else -> continue
                    }
                    change.consume()
                    val now = change.uptimeMillis
                    if (now - last < WheelCooldownMs || state.isScrollInProgress) continue
                    last = now
                    step(if (amount > 0f) 1 else -1)
                }
            }
        }
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || !e.isCtrlPressed) return@onPreviewKeyEvent false
            when (e.key) {
                Key.Tab -> step(if (e.isShiftPressed) -1 else 1)
                Key.PageDown -> step(1)
                Key.PageUp -> step(-1)
                else -> return@onPreviewKeyEvent false
            }
            true
        }
}

/** Left / Right arrow keys page a viewer pager (the photo viewer), for when it or a child has focus. */
fun Modifier.arrowKeyPaging(state: PagerState, scope: kotlinx.coroutines.CoroutineScope): Modifier =
    this.onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || e.isCtrlPressed) return@onPreviewKeyEvent false
        val delta = when (e.key) {
            Key.DirectionRight -> 1
            Key.DirectionLeft -> -1
            else -> return@onPreviewKeyEvent false
        }
        val target = (state.currentPage + delta).coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        if (target != state.currentPage) scope.launch { state.animateScrollToPage(target) }
        true
    }
