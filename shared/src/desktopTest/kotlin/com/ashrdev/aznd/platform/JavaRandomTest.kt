package com.ashrdev.aznd.platform

import kotlin.test.Test
import kotlin.test.assertEquals

/** [JavaRandom] must give exactly the numbers java.util.Random gives for the same seed, method by method. */
class JavaRandomTest {
    private val seeds = longArrayOf(0L, 1L, 7L, 42L, 1234L, -1L, 7919L * 3 + 11, 1234L + 3, Long.MAX_VALUE, Long.MIN_VALUE, 0x5DEECE66DL, 987654321987L)
    private val n = 10_000

    private fun both(seed: Long) = java.util.Random(seed) to JavaRandom(seed)

    @Test
    fun nextInt() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) { assertEquals(j.nextInt(), k.nextInt(), "seed $s #$it") }
    }

    @Test
    fun nextIntBound() = seeds.forEach { s ->
        val (j, k) = both(s)
        val bounds = intArrayOf(1, 2, 3, 7, 8, 10, 16, 100, 255, 256, 1000, 65536, 1 shl 30, (1 shl 30) + 1, Int.MAX_VALUE, 1_000_000_007)
        repeat(n) { assertEquals(j.nextInt(bounds[it % bounds.size]), k.nextInt(bounds[it % bounds.size]), "seed $s #$it") }
    }

    @Test
    fun nextFloat() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) { assertEquals(j.nextFloat().toRawBits(), k.nextFloat().toRawBits(), "seed $s #$it") }
    }

    @Test
    fun nextDouble() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) { assertEquals(j.nextDouble().toRawBits(), k.nextDouble().toRawBits(), "seed $s #$it") }
    }

    @Test
    fun nextBoolean() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) { assertEquals(j.nextBoolean(), k.nextBoolean(), "seed $s #$it") }
    }

    @Test
    fun nextLong() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) { assertEquals(j.nextLong(), k.nextLong(), "seed $s #$it") }
    }

    @Test
    fun nextGaussian() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) { assertEquals(j.nextGaussian().toRawBits(), k.nextGaussian().toRawBits(), "seed $s #$it") }
    }

    @Test
    fun mixedCallsAndShuffle() = seeds.forEach { s ->
        val (j, k) = both(s)
        repeat(n) {
            when (it % 5) {
                0 -> assertEquals(j.nextFloat().toRawBits(), k.nextFloat().toRawBits())
                1 -> assertEquals(j.nextInt(w(it)), k.nextInt(w(it)))
                2 -> assertEquals(j.nextBoolean(), k.nextBoolean())
                3 -> assertEquals(j.nextGaussian().toRawBits(), k.nextGaussian().toRawBits())
                else -> assertEquals(j.nextInt(), k.nextInt())
            }
        }
        val list = (0 until 500).toList()
        assertEquals(list.shuffled(java.util.Random(s)), list.shuffled(JavaRandom(s)), "shuffle seed $s")
    }

    private fun w(i: Int) = 1 + (i * 37) % 1000
}
