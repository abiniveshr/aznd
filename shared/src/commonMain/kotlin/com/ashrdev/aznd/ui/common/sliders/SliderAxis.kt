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

/** One value to be set, as the dial and the list show it. [onNudge] moves it by one fine step down (-1) or up (1), [onDone] is called when a drag has ended. */
@Immutable
class SliderAxis(
    val id: String,
    val label: String,
    val short: String,
    val position: Float,
    val text: String,
    val less: String = "",
    val more: String = "",
    val usual: ClosedFloatingPointRange<Float>? = null,
    val changed: Boolean = false,
    val onChange: (Float) -> Unit,
    val onNudge: (Int) -> Unit,
    val onReset: () -> Unit,
    val onDone: () -> Unit
)
