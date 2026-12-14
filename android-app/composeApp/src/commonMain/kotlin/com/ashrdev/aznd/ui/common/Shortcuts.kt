package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** One keyboard shortcut: [key] plus the exact modifier set, a human [label] and what it does. */
class Shortcut(
    val key: Key,
    val ctrl: Boolean,
    val shift: Boolean,
    val alt: Boolean,
    val label: String,
    val action: () -> Unit
) {
    /** Text for the help list, e.g. "Ctrl+Shift+Tab". */
    val keyText: String
        get() = buildString {
            if (ctrl) append("Ctrl+")
            if (alt) append("Alt+")
            if (shift) append("Shift+")
            append(keyName(key))
        }
}

private fun keyName(key: Key): String = when (key) {
    Key.Comma -> ","
    Key.Slash -> "/"
    Key.Escape -> "Esc"
    Key.PageDown -> "Page Down"
    Key.PageUp -> "Page Up"
    Key.DirectionLeft -> "Left"
    Key.DirectionRight -> "Right"
    Key.Zero -> "0"; Key.One -> "1"; Key.Two -> "2"; Key.Three -> "3"; Key.Four -> "4"
    Key.Five -> "5"; Key.Six -> "6"; Key.Seven -> "7"; Key.Eight -> "8"; Key.Nine -> "9"
    else -> key.toString().substringAfter("Key: ").ifBlank { key.toString() }
}

/** Holds the shortcuts screens have registered; later registrations win over earlier ones for the same key. */
class ShortcutRegistry {
    private val entries = mutableStateListOf<Shortcut>()

    /** Whether the shortcut-help dialog is showing. */
    var helpOpen by mutableStateOf(false)

    /** The effective shortcuts (the latest registration per key combination), newest first. */
    val active: List<Shortcut>
        get() = entries.asReversed().distinctBy { listOf(it.key, it.ctrl, it.shift, it.alt) }

    internal fun add(s: Shortcut) { entries.add(s) }
    internal fun remove(s: Shortcut) { entries.remove(s) }

    /**
     * Runs the matching shortcut for a key-down [event]; true when one ran (the event is then consumed).
     * Without Ctrl or Alt only Escape and function keys are considered: plain keys belong to text fields.
     */
    fun dispatch(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val ctrl = event.isCtrlPressed
        val alt = event.isAltPressed
        val shift = event.isShiftPressed
        if (!ctrl && !alt && !event.key.isNonTextKey()) return false
        val hit = entries.asReversed().firstOrNull {
            it.key == event.key && it.ctrl == ctrl && it.alt == alt && it.shift == shift
        } ?: return false
        hit.action()
        return true
    }
}

private fun Key.isNonTextKey(): Boolean =
    this == Key.Escape || this in setOf(
        Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12
    )

/** The registry [RegisterShortcut] writes to; null outside App (registrations then do nothing). */
val LocalShortcuts = compositionLocalOf<ShortcutRegistry?> { null }

/** Registers a shortcut while this composable is in the composition; [label] is what the help dialog shows. */
@Composable
fun RegisterShortcut(
    key: Key,
    ctrl: Boolean = false,
    shift: Boolean = false,
    alt: Boolean = false,
    label: String,
    action: () -> Unit
) {
    val registry = LocalShortcuts.current ?: return
    val current by rememberUpdatedState(action)
    DisposableEffect(registry, key, ctrl, shift, alt, label) {
        val s = Shortcut(key, ctrl, shift, alt, label) { current() }
        registry.add(s)
        onDispose { registry.remove(s) }
    }
}
