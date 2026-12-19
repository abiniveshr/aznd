package com.ashrdev.aznd.ui.workout.session

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** One exercise page's share of the workout: its sets, and how many of them are complete. */
class WorkoutPart(val sets: Int, val done: Int)

/**
 * The workout's progress as a hairline: a segment per exercise page as wide as its sets, filled by the sets that are done,
 * and a short last segment for the final page. The segment of the page being looked at is brighter, and the brightness
 * glides with the swipe ([position] is the pager's page plus its offset fraction). It is the bottom edge of the stats
 * strip, so it needs no space of its own, and it is one Canvas: a swipe redraws it without recomposing anything.
 */
@Composable
fun WorkoutProgressBar(parts: List<WorkoutPart>, position: () -> Float, modifier: Modifier = Modifier) {
    val fills = parts.map { p ->
        animateFloatAsState(
            if (p.sets == 0) 0f else p.done.toFloat() / p.sets,
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
            label = "partDone"
        )
    }
    val track = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(3.dp)) {
        if (parts.isEmpty()) return@Canvas
        val gap = 3.dp.toPx()
        val endWidth = 28.dp.toPx()
        val usable = size.width - gap * parts.size - endWidth
        val total = parts.sumOf { it.sets.coerceAtLeast(1) }.toFloat()
        val r = CornerRadius(size.height / 2f)
        val pos = position()
        var x = 0f
        for (i in 0..parts.size) {
            val w = if (i < parts.size) usable * parts[i].sets.coerceAtLeast(1) / total else endWidth
            val near = (1f - abs(pos - i)).coerceIn(0f, 1f)
            drawRoundRect(track.copy(alpha = 0.10f + 0.20f * near), Offset(x, 0f), Size(w, size.height), r)
            if (i < parts.size) {
                val f = fills[i].value.coerceIn(0f, 1f)
                if (f > 0f) drawRoundRect(accent.copy(alpha = 0.55f + 0.45f * near), Offset(x, 0f), Size(w * f, size.height), r)
            }
            x += w + gap
        }
    }
}
