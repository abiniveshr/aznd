package com.ashrdev.aznd.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The UI thread (Android main looper, desktop Swing event thread). */
expect object MainThread {
    /** True when called on the UI thread. */
    fun isCurrent(): Boolean

    /** Runs [block] on the UI thread soon (after the current message). */
    fun post(block: () -> Unit)

    /** Runs [block] on the UI thread after [delayMs]; the returned function cancels it if it hasn't run. */
    fun postDelayed(delayMs: Long, block: () -> Unit): () -> Unit
}

/**
 * Runs jobs one at a time, in the order they were submitted, off the UI thread (replaces a single-thread executor,
 * e.g. for saves that must land in commit order).
 */
class SerialExecutor {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun execute(block: () -> Unit) {
        scope.launch { block() }
    }
}
