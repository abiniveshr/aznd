package com.ashrdev.aznd.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSThread
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.identityHashCode

// iOS implementations of the concurrent helpers: lock-guarded plain maps and coroutines.

actual class ConcurrentMap<K : Any, V : Any> actual constructor() {
    private val lock = SynchronizedObject()
    private val map = HashMap<K, V>()

    actual val size: Int get() = synchronized(lock) { map.size }

    actual operator fun get(key: K): V? = synchronized(lock) { map[key] }

    actual operator fun set(key: K, value: V) {
        synchronized(lock) { map[key] = value }
    }

    actual fun remove(key: K): V? = synchronized(lock) { map.remove(key) }

    actual fun clear() {
        synchronized(lock) { map.clear() }
    }
}

/**
 * Keys are held strongly (Kotlin/Native has no weak-keyed map): entries live until [remove] or [clear]. The one use caches a
 * number per photo bitmap, so the cost is a few bytes per bitmap ever measured.
 */
actual class WeakKeyMap<K : Any, V : Any> actual constructor() {
    private val map = HashMap<K, V>()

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

@OptIn(ExperimentalNativeApi::class)
private class IdentityKey(val ref: Any) {
    override fun hashCode(): Int = ref.identityHashCode()
    override fun equals(other: Any?): Boolean = other is IdentityKey && other.ref === ref
}

actual class IdentityKeyMap<K : Any, V : Any> actual constructor() {
    private val map = HashMap<IdentityKey, V>()

    actual val size: Int get() = map.size

    actual operator fun get(key: K): V? = map[IdentityKey(key)]

    actual operator fun set(key: K, value: V) {
        map[IdentityKey(key)] = value
    }

    actual fun remove(key: K): V? = map.remove(IdentityKey(key))

    actual fun clear() {
        map.clear()
    }

    actual fun getOrPut(key: K, make: () -> V): V = map[IdentityKey(key)] ?: make().also { map[IdentityKey(key)] = it }
}

@OptIn(ExperimentalNativeApi::class)
actual fun identityHashCode(o: Any?): Int = o?.identityHashCode() ?: 0

/**
 * java.lang.StrictMath.log, bit for bit: a port of fdlibm's __ieee754_log (e_log.c), which is what StrictMath uses. It is
 * not the system libm (even where that is correctly rounded it can differ from fdlibm in the last bit). It matters because
 * JavaRandom.nextGaussian feeds the pattern bake (PatternPixels), whose tiles must match the other platforms.
 */
actual fun strictLn(x: Double): Double {
    val ln2Hi = Double.fromBits(0x3fe62e42fee00000L)
    val ln2Lo = Double.fromBits(0x3dea39ef35793c76L)
    val two54 = 1.80143985094819840000e+16
    val lg1 = Double.fromBits(0x3FE5555555555593L)
    val lg2 = Double.fromBits(0x3FD999999997FA04L)
    val lg3 = Double.fromBits(0x3FD2492494229359L)
    val lg4 = Double.fromBits(0x3FCC71C51D8E78AFL)
    val lg5 = Double.fromBits(0x3FC7466496CB03DEL)
    val lg6 = Double.fromBits(0x3FC39A09D078C69FL)
    val lg7 = Double.fromBits(0x3FC2F112DF3E5244L)

    var v = x
    var bits = v.toRawBits()
    var hx = (bits ushr 32).toInt()
    val lx = bits.toInt()
    var k = 0
    if (hx < 0x00100000) { // x < 2**-1022
        if (((hx and 0x7fffffff) or lx) == 0) return Double.NEGATIVE_INFINITY // log(+-0) = -inf
        if (hx < 0) return Double.NaN // log(-#) = NaN
        k -= 54
        v *= two54 // subnormal: scale up
        bits = v.toRawBits()
        hx = (bits ushr 32).toInt()
    }
    if (hx >= 0x7ff00000) return v + v // inf or NaN
    k += (hx shr 20) - 1023
    hx = hx and 0x000fffff
    var i = (hx + 0x95f64) and 0x100000
    // Normalise x (or x/2): set its exponent to 0 or -1.
    v = Double.fromBits((((hx or (i xor 0x3ff00000)).toLong()) shl 32) or (bits and 0xFFFFFFFFL))
    k += i shr 20
    val f = v - 1.0
    if ((0x000fffff and (2 + hx)) < 3) { // |f| < 2**-20
        if (f == 0.0) {
            if (k == 0) return 0.0
            val dk = k.toDouble()
            return dk * ln2Hi + dk * ln2Lo
        }
        val r = f * f * (0.5 - 0.33333333333333333 * f)
        if (k == 0) return f - r
        val dk = k.toDouble()
        return dk * ln2Hi - ((r - dk * ln2Lo) - f)
    }
    val s = f / (2.0 + f)
    val dk = k.toDouble()
    val z = s * s
    i = hx - 0x6147a
    val w = z * z
    val j = 0x6b851 - hx
    val t1 = w * (lg2 + w * (lg4 + w * lg6))
    val t2 = z * (lg1 + w * (lg3 + w * (lg5 + w * lg7)))
    i = i or j
    val r = t2 + t1
    return if (i > 0) {
        val hfsq = 0.5 * f * f
        if (k == 0) f - (hfsq - s * (hfsq + r)) else dk * ln2Hi - ((hfsq - (s * (hfsq + r) + dk * ln2Lo)) - f)
    } else {
        if (k == 0) f - s * (f - r) else dk * ln2Hi - ((s * (f - r) - dk * ln2Lo) - f)
    }
}

/** There is no OutOfMemoryError to tell apart on Kotlin/Native (it aborts the process). */
actual fun isOutOfMemory(t: Throwable): Boolean = false

/** A value per thread, kept in a lock-guarded map keyed by the NSThread (a thread that ends leaves its small entry behind). */
actual class ThreadLocalValue<T : Any> actual constructor(private val initial: () -> T) {
    private val lock = SynchronizedObject()
    private val values = HashMap<NSThread, T>()

    actual fun get(): T {
        val thread = NSThread.currentThread
        synchronized(lock) { values[thread] }?.let { return it }
        val made = initial() // outside the lock: only this thread asks for its own entry
        synchronized(lock) { values[thread] = made }
        return made
    }
}

/** The jobs run as coroutines on Dispatchers.Default, [threads] at a time; the caller blocks until all are done. */
@OptIn(ExperimentalCoroutinesApi::class)
actual class ParallelPool actual constructor(name: String, threads: Int) {
    private val dispatcher = Dispatchers.Default.limitedParallelism(threads.coerceAtLeast(1))

    /** If a job throws, coroutineScope cancels the others (cooperatively: a running job finishes) and rethrows that exception. */
    actual fun <T> runAll(jobs: List<() -> T>): List<T> = runBlocking {
        coroutineScope { jobs.map { job -> async(dispatcher) { job() } }.awaitAll() }
    }
}
