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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/** One exercise card's share of the workout: its sets, and how many of them are complete. */
class WorkoutPart(val sets: Int, val done: Int)

/**
 * The workout's progress as one segmented bar: a segment per exercise card, as wide as its number of sets, filled
 * by the sets that are complete (with a soft gradient and a glow at the fill's edge). The card being looked at is
 * outlined, and the outline glides with the swipe ([position] is the pager's page plus its offset fraction).
 * Drawn on one Canvas, so a swipe redraws the bar without recomposing anything.
 */
@Composable
fun WorkoutProgressBar(parts: List<WorkoutPart>, position: () -> Float, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.sets }.coerceAtLeast(1)
    val doneShare by animateFloatAsState(
        parts.sumOf { it.done }.toFloat() / total,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "workoutDone"
    )
    val fills = parts.map { p ->
        animateFloatAsState(
            if (p.sets == 0) 0f else p.done.toFloat() / p.sets,
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
            label = "partDone"
        )
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val start = MaterialTheme.colorScheme.primary
    val end = MaterialTheme.colorScheme.tertiary
    val outline = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        if (parts.isEmpty()) return@Canvas
        val gap = 4.dp.toPx()
        val barH = 8.dp.toPx()
        val top = (size.height - barH) / 2f
        val r = CornerRadius(barH / 2f)
        val usable = size.width - gap * (parts.size - 1)
        // The whole bar's gradient runs left to right, so filled segments read as one rising sweep.
        val sweep = Brush.horizontalGradient(listOf(start, end), startX = 0f, endX = size.width)
        val lefts = FloatArray(parts.size)
        val widths = FloatArray(parts.size)
        var x = 0f
        parts.forEachIndexed { i, p ->
            val w = usable * p.sets.coerceAtLeast(1) / parts.sumOf { it.sets.coerceAtLeast(1) }
            lefts[i] = x; widths[i] = w
            drawRoundRect(track, Offset(x, top), Size(w, barH), r)
            val f = fills[i].value
            if (f > 0f) {
                val fw = (w * f).coerceAtLeast(barH)
                drawRoundRect(sweep, Offset(x, top), Size(fw, barH), r)
                // A soft glow at the leading edge of a part that is still in progress.
                if (f < 1f) drawCircle(start.copy(alpha = 0.35f), radius = barH * 0.9f, center = Offset(x + fw - barH / 2f, top + barH / 2f))
            }
            x += w + gap
        }
        // The outline of the card in view, gliding between cards with the swipe.
        val pos = position().coerceIn(0f, (parts.size - 1).toFloat())
        val i = floor(pos).toInt().coerceIn(0, parts.size - 1)
        val j = (i + 1).coerceAtMost(parts.size - 1)
        val t = pos - i
        val ol = lefts[i] + (lefts[j] - lefts[i]) * t
        val ow = widths[i] + (widths[j] - widths[i]) * t
        val stroke = 1.5.dp.toPx()
        drawRoundRect(
            outline.copy(alpha = 0.85f), Offset(ol - stroke, top - stroke), Size(ow + stroke * 2f, barH + stroke * 2f),
            CornerRadius(barH / 2f + stroke), style = Stroke(stroke)
        )
        // A faint wash over the whole bar once the workout is finished.
        if (doneShare >= 0.999f) drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(0f, top), Size(size.width, barH), r)
    }
}
