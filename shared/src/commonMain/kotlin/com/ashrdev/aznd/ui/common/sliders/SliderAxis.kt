package com.ashrdev.aznd.ui.common.sliders

import androidx.compose.runtime.Immutable
import kotlin.math.pow

/**
 * The values of one slider. Its middle is always [neutral], whatever lies on the two sides, so that sliders with different units can be read together.
 * [usual] is the span most people lie in and [curve] above 1 gives the values near the middle more room than the far upper ones.
 */
data class AxisRange(
    val low: Float,
    val neutral: Float,
    val high: Float,
    val usual: ClosedFloatingPointRange<Float>? = null,
    val curve: Float = 1f
) {
    /** Where [value] lies on the slider, 0..1. */
    fun position(value: Float): Float {
        if (value.isNaN()) return 0.5f
        return if (value <= neutral) (0.5f * (value - low) / (neutral - low)).coerceIn(0f, 0.5f)
        else 0.5f + 0.5f * ((value - neutral) / (high - neutral)).coerceIn(0f, 1f).pow(1f / curve)
    }

    fun value(position: Float): Float {
        val p = position.coerceIn(0f, 1f)
        return if (p <= 0.5f) low + (neutral - low) * p * 2f else neutral + (high - neutral) * ((p - 0.5f) * 2f).pow(curve)
    }
}

/**
 * One value to be set, as the dial and the list show it. [detail] is its anatomical name. [onNudge] moves it by fine steps down or up, [onDone] is called when
 * a drag has ended and [onType] takes a number in [unit], which [typed] is now.
 *
 * Neighbours with the same [group] belong together: the dial shows them as one part of its ring.
 *
 * A typed number may lie past the ends of the slider; it is [beyond] what is natural then, and [onNatural] brings it back to the nearest end.
 *
 * Other values may hold this one: it stays between [floor] and [ceiling], which are marked, and [onBlocked] hears of every pull that wanted to go past them.
 */
@Immutable
class SliderAxis(
    val id: String,
    val label: String,
    val detail: String,
    val position: Float,
    val text: String,
    val typed: String,
    val unit: String,
    val less: String = "",
    val more: String = "",
    val usual: ClosedFloatingPointRange<Float>? = null,
    val changed: Boolean = false,
    val beyond: Boolean = false,
    val group: String = "",
    val floor: Float = 0f,
    val ceiling: Float = 1f,
    val onChange: (Float) -> Unit,
    val onNudge: (Int) -> Unit,
    val onType: (Float) -> Unit,
    val onReset: () -> Unit,
    val onNatural: () -> Unit = {},
    val onDone: () -> Unit,
    val onBlocked: (Float) -> Unit = {}
) {
    private val low get() = usual?.start ?: 0.2f
    private val high get() = usual?.endInclusive ?: 0.8f

    /** Whether a drag from [start] to [to] is held up at an edge of the usual span. */
    fun stops(start: Float, to: Float): Boolean = (to > high && start < high - EDGE) || (to < low && start > low + EDGE)

    /**
     * Where a drag that began at [start] may go when it wants to [to]: it stops at the edge of the usual span. One that begins at the edge or beyond it goes
     * further out, but slower. Extreme values take a second pull that way and do not come by accident.
     */
    fun held(start: Float, to: Float): Float = freely(start, to).coerceIn(floor, maxOf(floor, ceiling))

    /** Whether a drag to [to] pushes against a limit that others set. */
    fun blocks(to: Float): Boolean = (floor > 0f && to < floor - PUSH) || (ceiling < 1f && to > ceiling + PUSH)

    private fun freely(start: Float, to: Float): Float = when {
        stops(start, to) -> if (to > high) high else low
        (to > start && start >= high - EDGE) || (to < start && start <= low + EDGE) -> (start + (to - start) * BEYOND).coerceIn(0f, 1f)
        else -> to.coerceIn(0f, 1f)
    }

    private companion object {
        const val EDGE = 0.02f
        const val BEYOND = 0.4f
        const val PUSH = 0.03f
    }
}
