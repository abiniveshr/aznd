package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.platform.nowMillis

/**
 * An undo / redo history of values (card specs). The owner keeps the current value and tells the stack what it was
 * before each change ([push]); [undo] and [redo] take the current value and give back the one to go to.
 * Changes marked continuous (a slider being dragged, a handle being pulled) count as one step, so one drag is one Undo,
 * not hundreds. What is one drag is told by the finger: [gestureDown] / [gestureUp] bracket it (the editor watches the
 * pointer), and continuous changes made within one finger-down..up (plus a short grace for a value a slider delivers just
 * after the finger left) are one step, however long the drag takes; a new touch is always a new step. Continuous changes made
 * with no finger on the screen (typing) still merge by the clock ([mergeMs]).
 */
internal class UndoStack<T>(
    private val maxSteps: Int = 100,
    private val mergeMs: Long = 800L
) {
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private val undoStack = ArrayList<T>()
    private val redoStack = ArrayList<T>()
    private var lastAt = 0L
    private var lastContinuous = false
    private var gesture = 0
    private var touching = false

    /** True while a finger is down (an engine fix waits for it to lift, so it never cuts a drag in two undo steps). */
    val fingerDown: Boolean get() = touching
    private var upAt = 0L
    private var lastGesture = 0

    /** A finger went down: what changes until it goes up (and a moment after) is one gesture. */
    fun gestureDown() {
        gesture++
        touching = true
    }

    /** The last finger went up. */
    fun gestureUp() {
        touching = false
        upAt = nowMillis()
    }

    /** The value was [previous] and has just been changed. */
    fun push(previous: T, continuous: Boolean = false) {
        val now = nowMillis()
        val g = if (touching || now - upAt < GESTURE_GRACE_MS) gesture else 0
        val merge = continuous && lastContinuous && undoStack.isNotEmpty() &&
            (if (g != 0) g == lastGesture else lastGesture == 0 && now - lastAt < mergeMs)
        lastGesture = g
        if (!merge) {
            undoStack.add(previous)
            if (undoStack.size > maxSteps) undoStack.removeAt(0)
        }
        lastAt = now
        lastContinuous = continuous
        redoStack.clear()
        sync()
    }

    /** The value before the last change, or null when there is none. [current] can be redone to. */
    fun undo(current: T): T? {
        if (undoStack.isEmpty()) return null
        redoStack.add(current)
        val back = undoStack.removeAt(undoStack.lastIndex)
        lastContinuous = false
        sync()
        return back
    }

    /** The value that was undone, or null when there is none. [current] can be undone to again. */
    fun redo(current: T): T? {
        if (redoStack.isEmpty()) return null
        undoStack.add(current)
        val forward = redoStack.removeAt(redoStack.lastIndex)
        lastContinuous = false
        sync()
        return forward
    }

    private companion object {
        /** How long after the finger went up a change still belongs to its gesture (a slider hands its last value over a little late). */
        const val GESTURE_GRACE_MS = 250L
    }

    private fun sync() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }
}
