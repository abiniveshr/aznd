package com.ashrdev.aznd.platform

import javax.swing.SwingUtilities
import javax.swing.Timer

actual object MainThread {
    actual fun isCurrent(): Boolean = SwingUtilities.isEventDispatchThread()

    actual fun post(block: () -> Unit) {
        SwingUtilities.invokeLater(block)
    }

    actual fun postDelayed(delayMs: Long, block: () -> Unit): () -> Unit {
        val timer = Timer(delayMs.toInt().coerceAtLeast(0)) { block() }.apply { isRepeats = false; start() }
        return { timer.stop() }
    }
}
