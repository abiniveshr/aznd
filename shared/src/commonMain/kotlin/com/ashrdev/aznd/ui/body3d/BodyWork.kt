package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.platform.ParallelPool
import com.ashrdev.aznd.platform.availableProcessors

/** Loops over the vertices of the body, shared between a few threads. Not to be called from inside one of its own jobs. */
internal object BodyWork {
    private val threads = (availableProcessors() - 1).coerceIn(1, 4)
    private val pool by lazy { ParallelPool("body", threads) }

    /** Runs [block] over 0 until [n] in pieces that may run side by side, and returns when all are done. Call it off the main thread. */
    fun ranges(n: Int, block: (from: Int, to: Int) -> Unit) {
        parts(n) { _, from, to -> block(from, to) }
    }

    /** As [ranges], with the number of the piece; returns what the pieces give, in order. */
    fun <T> parts(n: Int, block: (piece: Int, from: Int, to: Int) -> T): List<T> {
        if (threads == 1 || n < SMALL) return listOf(block(0, 0, n))
        return pool.runAll(List(threads) { i -> { block(i, (n.toLong() * i / threads).toInt(), (n.toLong() * (i + 1) / threads).toInt()) } })
    }

    /** Runs [block] for every one of [items], side by side where it can. */
    fun <T> each(items: List<T>, block: (T) -> Unit) {
        if (threads == 1 || items.size < 2) items.forEach(block) else pool.runAll(items.map { { block(it) } })
    }

    private const val SMALL = 4096
}
