package com.ashrdev.aznd.platform

import android.os.Handler
import android.os.Looper

actual object MainThread {
    private val handler = Handler(Looper.getMainLooper())

    actual fun isCurrent(): Boolean = Looper.myLooper() == Looper.getMainLooper()

    actual fun post(block: () -> Unit) {
        handler.post(block)
    }

    actual fun postDelayed(delayMs: Long, block: () -> Unit): () -> Unit {
        val r = Runnable(block)
        handler.postDelayed(r, delayMs)
        return { handler.removeCallbacks(r) }
    }
}
