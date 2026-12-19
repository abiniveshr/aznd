package com.ashrdev.aznd.ui.workout.session

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.domain.workout.formatWeight
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.workout.formatDuration
import kotlinx.coroutines.delay

/**
 * The compact stats under the top bar: Duration (live, in the accent colour), Volume and Sets, with a tiny front / back
 * muscle map at the end. [progress] is the hairline along its bottom edge.
 */
@Composable
fun StatsStrip(
    startedAt: Long,
    summary: FinishSummary,
    primaryMuscles: Set<Muscle>,
    secondaryMuscles: Set<Muscle>,
    modifier: Modifier = Modifier,
    progress: @Composable () -> Unit = {}
) {
    val elapsed by produceState(initialValue = elapsedSeconds(startedAt), startedAt) {
        while (true) {
            value = elapsedSeconds(startedAt)
            delay(1000)
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xl)
        ) {
            Stat("Duration", formatDuration(elapsed), accent = true)
            Stat("Volume", volumeText(summary.volumeKg))
            Stat("Sets", summary.sets.toString())
            Row(Modifier.weight(1f)) {}
            MuscleMapThumb(primaryMuscles, secondaryMuscles, Modifier.height(34.dp))
        }
        progress()
    }
}

private fun elapsedSeconds(startedAt: Long): Int = ((nowMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)

private fun volumeText(kg: Double): String = if (kg >= 10_000) "${formatWeight(kg / 1000.0)} t" else "${formatWeight(kg)} kg"

@Composable
private fun Stat(label: String, value: String, accent: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/**
 * A small front and back figure with the muscles of the session's exercises lit in the accent colour (primary muscles
 * solid, secondary ones softer). The regions are drawn as simple blobs, enough to read "chest day" at a glance.
 */
@Composable
fun MuscleMapThumb(primary: Set<Muscle>, secondary: Set<Muscle>, modifier: Modifier = Modifier, height: Dp? = null) {
    val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val hi = MaterialTheme.colorScheme.primary
    val figureRatio = 0.46f
    val shown = remember(primary, secondary) { primary.joinToString { it.name } }
    Canvas(
        modifier
            .let { if (height != null) it.height(height) else it }
            .width((height ?: 34.dp) * figureRatio * 2.2f)
            .semantics { contentDescription = "Muscle map: $shown" }
    ) {
        val fw = size.width / 2.2f
        drawFigure(0f, fw, size.height, base, hi, primary, secondary, front = true)
        drawFigure(fw * 1.2f, fw, size.height, base, hi, primary, secondary, front = false)
    }
}

private class Zone(val muscles: Set<Muscle>, val cx: Float, val cy: Float, val rx: Float, val ry: Float)

private val FrontZones = listOf(
    Zone(setOf(Muscle.UPPER_CHEST, Muscle.CHEST, Muscle.LOWER_CHEST, Muscle.SERRATUS_ANTERIOR), .5f, .285f, .20f, .075f),
    Zone(setOf(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.ROTATOR_CUFF), .20f, .225f, .085f, .05f),
    Zone(setOf(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.ROTATOR_CUFF), .80f, .225f, .085f, .05f),
    Zone(setOf(Muscle.BICEPS, Muscle.BRACHIALIS), .13f, .33f, .055f, .07f),
    Zone(setOf(Muscle.BICEPS, Muscle.BRACHIALIS), .87f, .33f, .055f, .07f),
    Zone(setOf(Muscle.FOREARMS), .10f, .47f, .05f, .07f),
    Zone(setOf(Muscle.FOREARMS), .90f, .47f, .05f, .07f),
    Zone(setOf(Muscle.ABS, Muscle.OBLIQUES, Muscle.HIP_FLEXORS), .5f, .42f, .13f, .09f),
    Zone(setOf(Muscle.QUADS, Muscle.ADDUCTORS, Muscle.ABDUCTORS), .36f, .65f, .095f, .13f),
    Zone(setOf(Muscle.QUADS, Muscle.ADDUCTORS, Muscle.ABDUCTORS), .64f, .65f, .095f, .13f),
    Zone(setOf(Muscle.TIBIALIS_ANTERIOR, Muscle.CALVES), .35f, .86f, .06f, .08f),
    Zone(setOf(Muscle.TIBIALIS_ANTERIOR, Muscle.CALVES), .65f, .86f, .06f, .08f),
    Zone(setOf(Muscle.NECK), .5f, .155f, .05f, .025f)
)

private val BackZones = listOf(
    Zone(setOf(Muscle.TRAPS, Muscle.NECK), .5f, .20f, .16f, .05f),
    Zone(setOf(Muscle.REAR_DELTS, Muscle.SIDE_DELTS, Muscle.ROTATOR_CUFF), .20f, .235f, .085f, .05f),
    Zone(setOf(Muscle.REAR_DELTS, Muscle.SIDE_DELTS, Muscle.ROTATOR_CUFF), .80f, .235f, .085f, .05f),
    Zone(setOf(Muscle.UPPER_BACK, Muscle.LATS), .5f, .32f, .19f, .08f),
    Zone(setOf(Muscle.TRICEPS), .13f, .33f, .055f, .07f),
    Zone(setOf(Muscle.TRICEPS), .87f, .33f, .055f, .07f),
    Zone(setOf(Muscle.FOREARMS), .10f, .47f, .05f, .07f),
    Zone(setOf(Muscle.FOREARMS), .90f, .47f, .05f, .07f),
    Zone(setOf(Muscle.LOWER_BACK), .5f, .435f, .12f, .05f),
    Zone(setOf(Muscle.GLUTES), .5f, .53f, .17f, .06f),
    Zone(setOf(Muscle.HAMSTRINGS, Muscle.ADDUCTORS, Muscle.ABDUCTORS), .36f, .67f, .09f, .12f),
    Zone(setOf(Muscle.HAMSTRINGS, Muscle.ADDUCTORS, Muscle.ABDUCTORS), .64f, .67f, .09f, .12f),
    Zone(setOf(Muscle.CALVES), .35f, .86f, .06f, .08f),
    Zone(setOf(Muscle.CALVES), .65f, .86f, .06f, .08f)
)

private fun DrawScope.drawFigure(
    left: Float, w: Float, h: Float, base: Color, hi: Color,
    primary: Set<Muscle>, secondary: Set<Muscle>, front: Boolean
) {
    val cap = StrokeCap.Round
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float) =
        drawLine(base, Offset(left + x1 * w, y1 * h), Offset(left + x2 * w, y2 * h), strokeWidth = width * w, cap = cap)
    drawCircle(base, radius = w * 0.13f, center = Offset(left + w / 2f, h * 0.075f))
    drawRoundRect(base, Offset(left + w * 0.26f, h * 0.17f), Size(w * 0.48f, h * 0.38f), CornerRadius(w * 0.14f))
    line(.17f, .21f, .09f, .50f, .11f)
    line(.83f, .21f, .91f, .50f, .11f)
    line(.40f, .56f, .37f, .93f, .17f)
    line(.60f, .56f, .63f, .93f, .17f)
    for (z in if (front) FrontZones else BackZones) {
        val alpha = when {
            z.muscles.any { it in primary } -> 1f
            z.muscles.any { it in secondary } -> 0.45f
            else -> 0f
        }
        if (alpha > 0f) {
            drawOval(
                hi.copy(alpha = alpha),
                Offset(left + (z.cx - z.rx) * w, (z.cy - z.ry) * h),
                Size(z.rx * 2f * w, z.ry * 2f * h)
            )
        }
    }
}
