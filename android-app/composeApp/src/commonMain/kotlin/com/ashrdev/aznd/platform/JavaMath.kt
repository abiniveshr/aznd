package com.ashrdev.aznd.platform

import kotlin.math.roundToInt
import kotlin.math.roundToLong

// java.lang.Math.round for common code: the nearest whole number, halves rounded up, NaN giving 0 (Kotlin's own round
// is half-even, and roundToInt throws on NaN).

fun javaRound(x: Float): Int = if (x.isNaN()) 0 else x.roundToInt()

fun javaRound(x: Double): Long = if (x.isNaN()) 0L else x.roundToLong()
