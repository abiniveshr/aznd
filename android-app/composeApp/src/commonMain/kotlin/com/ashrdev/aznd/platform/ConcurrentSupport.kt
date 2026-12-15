package com.ashrdev.aznd.platform

import kotlinx.atomicfu.locks.SynchronizedObject

// The few concurrent and identity-keyed collections, thread-locals and a thread pool that common code needs and Kotlin's
// common library does not have. On Android and desktop each is the JDK class the app has always used (identical
// copies in androidMain and desktopMain); iOS has its own lock-based versions in iosMain.

/**
 * A map that keeps the [maxEntries] most recently used entries: [get] and [set] count as use, and adding an entry beyond
 * the limit drops the least recently used one (a LinkedHashMap in access order whose removeEldestEntry says size > limit).
 * Not safe by itself: callers lock it (it is its own lock: `synchronized(map) { ... }`).
 */
class LruMap<K : Any, V : Any>(private val maxEntries: Int) : SynchronizedObject() {
    private val map = LinkedHashMap<K, V>()

    val size: Int get() = map.size

    operator fun get(key: K): V? {
        val v = map.remove(key) ?: return null
        map[key] = v
        return v
    }

    operator fun set(key: K, value: V) {
        val had = map.remove(key) != null
        map[key] = value
        if (!had && map.size > maxEntries) map.remove(map.keys.iterator().next())
    }

    fun getOrPut(key: K, make: () -> V): V {
        get(key)?.let { return it }
        val v = make()
        set(key, v)
        return v
    }

    fun clear() {
        map.clear()
    }
}

/** java.util.concurrent.ConcurrentHashMap: safe for many threads at once, no null keys or values. */
expect class ConcurrentMap<K : Any, V : Any>() {
    val size: Int
    operator fun get(key: K): V?
    operator fun set(key: K, value: V)
    fun remove(key: K): V?
    fun clear()
}

/** java.util.WeakHashMap: keys held weakly. Not thread-safe; callers lock it. */
expect class WeakKeyMap<K : Any, V : Any>() {
    val size: Int
    operator fun get(key: K): V?
    operator fun set(key: K, value: V)
    fun remove(key: K): V?
    fun clear()
    fun getOrPut(key: K, make: () -> V): V
}

/** java.util.IdentityHashMap: keys compared by identity (===). Not thread-safe. */
expect class IdentityKeyMap<K : Any, V : Any>() {
    val size: Int
    operator fun get(key: K): V?
    operator fun set(key: K, value: V)
    fun remove(key: K): V?
    fun clear()
    fun getOrPut(key: K, make: () -> V): V
}

/** java.lang.System.identityHashCode. */
expect fun identityHashCode(o: Any?): Int

/** java.lang.StrictMath.log: the natural logarithm exactly as fdlibm gives it (what java.util.Random.nextGaussian uses). */
expect fun strictLn(x: Double): Double

/** True for a java.lang.OutOfMemoryError (memory ran out: let it through instead of treating it as a failed job). */
expect fun isOutOfMemory(t: Throwable): Boolean

/** A value of its own for each thread, made by [initial] the first time the thread asks (java.lang.ThreadLocal). */
expect class ThreadLocalValue<T : Any>(initial: () -> T) {
    fun get(): T
}

/**
 * A fixed pool of [threads] daemon threads called [name], to run a batch of jobs side by side (an ExecutorService from
 * Executors.newFixedThreadPool).
 */
expect class ParallelPool(name: String, threads: Int) {
    /**
     * Runs every job on the pool and returns their results in order. If a job throws, the others are cancelled and that
     * exception is thrown from here.
     */
    fun <T> runAll(jobs: List<() -> T>): List<T>
}
