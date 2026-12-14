package com.ashrdev.aznd.platform

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * A cache bounded by what its entries weigh ([sizeOf], in bytes or any unit), least recently used out first: android.util.LruCache
 * for shared code. [get] and [put] count as use. Safe to call from several threads. It is also a lock itself, for callers that
 * need several calls to happen together.
 */
class ByteLruCache<K : Any, V : Any>(private val maxSize: Long, private val sizeOf: (K, V) -> Long) : SynchronizedObject() {
    // Kept in access order by hand: the entry used last is moved to the end.
    private val map = LinkedHashMap<K, V>()
    private val lock = SynchronizedObject()
    private var size = 0L

    fun get(key: K): V? = synchronized(lock) { map.remove(key)?.also { map[key] = it } }

    fun put(key: K, value: V) {
        synchronized(lock) {
            val old = map.remove(key)
            map[key] = value
            old?.let { size -= sizeOf(key, it) }
            size += sizeOf(key, value)
            trim()
        }
    }

    fun remove(key: K): V? = synchronized(lock) { map.remove(key)?.also { size -= sizeOf(key, it) } }

    fun evictAll() {
        synchronized(lock) {
            map.clear()
            size = 0L
        }
    }

    private fun trim() {
        while (size > maxSize && map.isNotEmpty()) {
            val eldest = map.entries.iterator().next()
            val key = eldest.key
            val value = eldest.value
            map.remove(key)
            size -= sizeOf(key, value)
        }
    }
}

/** What an ARGB picture takes in memory (android Bitmap.byteCount). */
val ImageBitmap.byteCount: Long get() = width.toLong() * height * 4
