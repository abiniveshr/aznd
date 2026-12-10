package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.ui.common.rememberFileThumb

/** A short readable word for the badge (a muscle group, not a code): "Chest", "Back", "Delts", "Quads". */
fun Muscle.badgeWord(): String = when (this) {
    Muscle.UPPER_CHEST, Muscle.CHEST, Muscle.LOWER_CHEST -> "Chest"
    Muscle.SERRATUS_ANTERIOR, Muscle.OBLIQUES -> "Core"
    Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS, Muscle.ROTATOR_CUFF -> "Delts"
    Muscle.TRICEPS -> "Tris"
    Muscle.BICEPS -> "Bis"
    Muscle.BRACHIALIS, Muscle.FOREARMS -> "Arms"
    Muscle.NECK -> "Neck"
    Muscle.TRAPS -> "Traps"
    Muscle.UPPER_BACK, Muscle.LOWER_BACK -> "Back"
    Muscle.LATS -> "Lats"
    Muscle.ABS -> "Abs"
    Muscle.HIP_FLEXORS -> "Hips"
    Muscle.GLUTES -> "Glutes"
    Muscle.QUADS -> "Quads"
    Muscle.HAMSTRINGS -> "Hams"
    Muscle.ADDUCTORS, Muscle.ABDUCTORS -> "Legs"
    Muscle.CALVES -> "Calves"
    Muscle.TIBIALIS_ANTERIOR -> "Shins"
}

/** One hue per body group, so the tile reads at a glance (chest warm, back blue, legs green, arms purple, core amber). */
private fun Muscle.hue(): Float = when (this) {
    Muscle.UPPER_CHEST, Muscle.CHEST, Muscle.LOWER_CHEST, Muscle.SERRATUS_ANTERIOR -> 8f
    Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS, Muscle.ROTATOR_CUFF, Muscle.NECK, Muscle.TRAPS -> 30f
    Muscle.TRICEPS, Muscle.BICEPS, Muscle.BRACHIALIS, Muscle.FOREARMS -> 280f
    Muscle.UPPER_BACK, Muscle.LATS, Muscle.LOWER_BACK -> 215f
    Muscle.ABS, Muscle.OBLIQUES, Muscle.HIP_FLEXORS -> 48f
    else -> 140f
}

/**
 * Small rounded square showing the exercise photo if available, or falling back to a tile coloured by muscle group
 * with the group's name ("Chest", "Back"...). Under 32 dp there is no room for a word, so it shows the initial.
 */
@Composable
fun MuscleBadge(
    muscle: Muscle,
    photoPath: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val shape = RoundedCornerShape(8.dp)
    val targetPx = with(LocalDensity.current) { (size * 2).roundToPx() }
    val bitmap = rememberFileThumb(photoPath, targetPx)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape)
        )
    } else {
        val dark = androidx.compose.foundation.isSystemInDarkTheme() || MaterialTheme.colorScheme.background.luminance() < 0.5f
        val tint = androidx.compose.ui.graphics.Color.hsl(muscle.hue(), 0.55f, if (dark) 0.32f else 0.82f)
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(tint),
            contentAlignment = Alignment.Center
        ) {
            // The badge is a fixed square: its label ignores the system font scale (the name also shows next to it).
            com.ashrdev.aznd.ui.common.CappedFont(1.0f) {
                Text(
                    text = if (size < 32.dp) muscle.badgeWord().take(1) else muscle.badgeWord(),
                    fontSize = if (size >= 48.dp) 12.sp else 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    color = if (dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF1C1B1F)
                )
            }
        }
    }
}
