package com.ashrdev.aznd.platform

import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

// JVM implementation (identical copies in androidMain and desktopMain).

actual class ConcurrentMap<K : Any, V : Any> actual constructor() {
    private val map = ConcurrentHashMap<K, V>()

    actual val size: Int get() = map.size

    actual operator fun get(key: K): V? = map[key]

    actual operator fun set(key: K, value: V) {
        map[key] = value
    }

    actual fun remove(key: K): V? = map.remove(key)

    actual fun clear() {
        map.clear()
    }
}

actual class WeakKeyMap<K : Any, V : Any> actual constructor() {
    private val map = java.util.WeakHashMap<K, V>()

    actual val size: Int get() = map.size

    actual operator fun get(key: K): V? = map[key]

    actual operator fun set(key: K, value: V) {
        map[key] = value
    }

    actual fun remove(key: K): V? = map.remove(key)

    actual fun clear() {
        map.clear()
    }

    actual fun getOrPut(key: K, make: () -> V): V = map[key] ?: make().also { map[key] = it }
}

actual class IdentityKeyMap<K : Any, V : Any> actual constructor() {
    private val map = java.util.IdentityHashMap<K, V>()

    actual val size: Int get() = map.size

    actual operator fun get(key: K): V? = map[key]

    actual operator fun set(key: K, value: V) {
        map[key] = value
    }

    actual fun remove(key: K): V? = map.remove(key)

    actual fun clear() {
        map.clear()
    }

    actual fun getOrPut(key: K, make: () -> V): V = map[key] ?: make().also { map[key] = it }
}

actual fun identityHashCode(o: Any?): Int = System.identityHashCode(o)

actual fun strictLn(x: Double): Double = StrictMath.log(x)

actual fun isOutOfMemory(t: Throwable): Boolean = t is OutOfMemoryError

actual class ThreadLocalValue<T : Any> actual constructor(initial: () -> T) {
    private val local = object : ThreadLocal<T>() {
        override fun initialValue(): T = initial()
    }

    actual fun get(): T = local.get()!!
}

actual class ParallelPool actual constructor(name: String, threads: Int) {
    private val pool = Executors.newFixedThreadPool(threads, ThreadFactory { r ->
        Thread(r, name).apply { isDaemon = true }
    })

    actual fun <T> runAll(jobs: List<() -> T>): List<T> {
        val futures = jobs.map { job -> pool.submit(Callable { job() }) }
        try {
            return futures.map { it.get() }
        } catch (e: ExecutionException) {
            futures.forEach { it.cancel(true) }
            throw e.cause ?: e
        }
    }
}
