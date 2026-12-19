package com.ashrdev.aznd.platform

import kotlin.random.Random

/**
 * java.util.Random, bit for bit: the same 48-bit linear congruential generator, so a seed gives the same numbers on every
 * platform (patterns and effects are made from seeded sequences and must not change). Also a [kotlin.random.Random], so
 * Kotlin's shuffled(random) and friends draw from it: [nextBits] is the JDK's next(bits).
 */
class JavaRandom(seed: Long) : Random() {
    private var state: Long = (seed xor MULTIPLIER) and MASK
    private var nextNextGaussian = 0.0
    private var haveNextNextGaussian = false

    fun setSeed(seed: Long) {
        state = (seed xor MULTIPLIER) and MASK
        haveNextNextGaussian = false
    }

    /** The JDK's protected next(bits): the top [bitCount] of the 48 bits, as an Int. */
    override fun nextBits(bitCount: Int): Int {
        state = (state * MULTIPLIER + ADDEND) and MASK
        return (state ushr (48 - bitCount)).toInt()
    }

    override fun nextInt(): Int = nextBits(32)

    override fun nextInt(until: Int): Int {
        require(until > 0) { "bound must be positive" }
        var r = nextBits(31)
        val m = until - 1
        if ((until and m) == 0) {
            r = ((until.toLong() * r.toLong()) shr 31).toInt()
        } else {
            var u = r
            while (true) {
                r = u % until
                if (u - r + m >= 0) break
                u = nextBits(31)
            }
        }
        return r
    }

    override fun nextLong(): Long = (nextBits(32).toLong() shl 32) + nextBits(32)

    override fun nextBoolean(): Boolean = nextBits(1) != 0

    override fun nextFloat(): Float = nextBits(24) / (1 shl 24).toFloat()

    override fun nextDouble(): Double = ((nextBits(26).toLong() shl 27) + nextBits(27)) * DOUBLE_UNIT

    /** java.util.Random.nextGaussian (the polar method, with the second value kept for the next call). */
    fun nextGaussian(): Double {
        if (haveNextNextGaussian) {
            haveNextNextGaussian = false
            return nextNextGaussian
        }
        var v1: Double
        var v2: Double
        var s: Double
        do {
            v1 = 2 * nextDouble() - 1
            v2 = 2 * nextDouble() - 1
            s = v1 * v1 + v2 * v2
        } while (s >= 1 || s == 0.0)
        val multiplier = kotlin.math.sqrt(-2 * strictLn(s) / s)
        nextNextGaussian = v2 * multiplier
        haveNextNextGaussian = true
        return v1 * multiplier
    }

    private companion object {
        const val MULTIPLIER = 0x5DEECE66DL
        const val ADDEND = 0xBL
        const val MASK = (1L shl 48) - 1
        const val DOUBLE_UNIT = 1.0 / (1L shl 53)
    }
}
