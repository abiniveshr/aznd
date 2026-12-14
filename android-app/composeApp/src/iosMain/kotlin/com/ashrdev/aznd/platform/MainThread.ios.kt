package com.ashrdev.aznd.platform

import kotlin.concurrent.AtomicInt
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSThread
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

actual object MainThread {
    actual fun isCurrent(): Boolean = NSThread.isMainThread

    actual fun post(block: () -> Unit) {
        dispatch_async(dispatch_get_main_queue()) { block() }
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun postDelayed(delayMs: Long, block: () -> Unit): () -> Unit {
        val cancelled = AtomicInt(0)
        val whenNs = dispatch_time(DISPATCH_TIME_NOW, delayMs.coerceAtLeast(0L) * NSEC_PER_MSEC.toLong())
        dispatch_after(whenNs, dispatch_get_main_queue()) { if (cancelled.value == 0) block() }
        return { cancelled.value = 1 }
    }
}
