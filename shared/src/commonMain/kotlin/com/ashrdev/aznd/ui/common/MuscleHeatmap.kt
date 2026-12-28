package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.domain.workout.displayName
import com.ashrdev.aznd.domain.workout.formatWeightKg
import com.ashrdev.aznd.ui.body3d.BodyColors
import com.ashrdev.aznd.ui.body3d.BodyFace
import com.ashrdev.aznd.ui.body3d.BodyPicture
import com.ashrdev.aznd.ui.body3d.BodyStyle
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.PartStyle
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.settings.HeatColors
import com.ashrdev.aznd.ui.settings.HeatMeasure
import com.ashrdev.aznd.ui.settings.HeatScale
import com.ashrdev.aznd.ui.settings.HeatmapStore
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/** What one muscle did in a workout: sets (a set it only helped in counts half) and kilograms lifted. */
data class MuscleWork(val muscle: Muscle, val sets: Double, val volumeKg: Double)

private const val FIXED_SETS = 10.0

/** Even the least trained muscle has to stand out from the untrained ones. */
private const val LEAST = 0.18f

private val Heat = listOf(Color(0xFFF6D860), Color(0xFFF39A3D), Color(0xFFE5532D), Color(0xFFB3161B))
private val Spectrum = listOf(Color(0xFF3F7FD6), Color(0xFF3DB6A3), Color(0xFFE9CC4B), Color(0xFFEE8535), Color(0xFFCE2A24))

private fun ramp(kind: HeatColors, c: BodyColors): List<Color> = when (kind) {
    HeatColors.THEME -> listOf(lerp(c.neutralMuscle, c.accent, 0.25f), c.accent)
    HeatColors.HEAT -> Heat
    HeatColors.SPECTRUM -> Spectrum
}

private fun at(colors: List<Color>, share: Float): Color {
    val t = share.coerceIn(0f, 1f) * (colors.size - 1)
    val i = t.toInt().coerceAtMost(colors.size - 2)
    return lerp(colors[i], colors[i + 1], t - i)
}

/** The body with every muscle of [work] in the colour of how much it did, the others grey. */
private fun heatStyle(work: List<MuscleWork>, c: BodyColors, kind: HeatColors, measure: HeatMeasure, scale: HeatScale): BodyStyle {
    fun value(w: MuscleWork) = if (measure == HeatMeasure.SETS) w.sets else w.volumeKg
    val most = if (scale == HeatScale.FIXED && measure == HeatMeasure.SETS) FIXED_SETS else work.maxOfOrNull(::value) ?: 1.0
    val colors = ramp(kind, c)
    return BodyStyles.neutral(c, showBones = true).copy(
        byMuscle = work.filter { value(it) > 0.0 }.associate { w -> w.muscle to PartStyle(at(colors, LEAST + (1f - LEAST) * (value(w) / most).toFloat())) }
    )
}

/** Front and back of the body as a heatmap of [work], with its legend and what the muscle last tapped did. The look comes from [HeatmapStore]. */
@Composable
fun MuscleHeatmap(work: List<MuscleWork>, modifier: Modifier = Modifier, height: Dp = 280.dp) {
    val c = rememberBodyColors()
    val kind = HeatmapStore.colors
    val measure = HeatmapStore.measure
    val scale = HeatmapStore.scale
    val style = remember(work, c, kind, measure, scale) { heatStyle(work, c, kind, measure, scale) }
    var tapped by remember(work) { mutableStateOf<Muscle?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    fun sets(v: Double): String = (v * 2.0).roundToInt().let { if (it % 2 == 0) "${it / 2}" else "${it / 2}.5" }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.height(height), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
            for (face in BodyFace.entries) BodyPicture(style, face, onPick = { tapped = it?.muscle })
        }
        val one = tapped
        val did = work.firstOrNull { it.muscle == one }
        Text(
            when {
                one == null -> work.sortedByDescending { if (measure == HeatMeasure.SETS) it.sets else it.volumeKg }.take(3).joinToString(" · ") { it.muscle.displayName() }
                did == null -> "${one.displayName()}: not trained"
                did.volumeKg > 0.0 -> "${one.displayName()}: ${sets(did.sets)} sets · ${formatWeightKg(did.volumeKg.roundToInt().toDouble())}"
                else -> "${one.displayName()}: ${sets(did.sets)} sets"
            },
            style = MaterialTheme.typography.bodyMedium
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text("Less", style = MaterialTheme.typography.labelSmall, color = muted)
            Box(Modifier.weight(1f).height(6.dp).background(Brush.horizontalGradient(ramp(kind, c)), RoundedCornerShape(3.dp)))
            val most = if (measure == HeatMeasure.SETS) (if (scale == HeatScale.FIXED) FIXED_SETS else work.maxOfOrNull { it.sets } ?: 0.0).let { "${sets(it)} sets" }
            else formatWeightKg((work.maxOfOrNull { it.volumeKg } ?: 0.0).roundToInt().toDouble())
            Text(most, style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}
