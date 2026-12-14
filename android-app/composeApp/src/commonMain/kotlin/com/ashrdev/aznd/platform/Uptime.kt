package com.ashrdev.aznd.platform

import kotlin.time.TimeSource

private val start = TimeSource.Monotonic.markNow()

/** Milliseconds on a monotonic clock (for measuring intervals, like SystemClock.uptimeMillis); not wall time. */
fun uptimeMillis(): Long = start.elapsedNow().inWholeMilliseconds

/** Nanoseconds on the same monotonic clock (System.nanoTime on the JVM): for names that must not repeat. */
fun uptimeNanos(): Long = start.elapsedNow().inWholeNanoseconds
