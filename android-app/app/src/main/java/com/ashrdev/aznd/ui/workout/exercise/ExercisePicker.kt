package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.workout.displayName
import com.ashrdev.aznd.ui.theme.Space
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.ui.components.OutlinedTextField as FieldBox

/**
 * Opens the "new custom exercise" form. Provided by MainActivity around the screens that can pick
 * or browse exercises; when it is null there is no "Add custom exercise" button.
 */
val LocalOpenCustomExercise = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Exercise field. Looks like a text field showing the selected name, but tapping it opens the
 * full-screen exercise browser (ExerciseSearchScreen.kt; no dropdown, so the keyboard stays up while typing).
 */
@Composable
fun ExercisePicker(
    selected: Exercise?,
    exercises: List<Exercise>,
    onPick: (Exercise) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Exercise",
    // false for pickers that only look things up (stats): no "Add custom exercise" button
    allowAddCustom: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val openCustom = if (allowAddCustom) LocalOpenCustomExercise.current else null

    Box(modifier) {
        FieldBox(
            value = selected?.name.orEmpty(),
            onValueChange = {},
            label = { Text(label) },
            // Tight (large text or a narrow window): the name may take a second line instead of being cut.
            singleLine = !com.ashrdev.aznd.ui.common.isTight(),
            modifier = Modifier.fillMaxWidth()
        )
        // transparent overlay: swallows the tap so the field never takes focus / opens the keyboard
        Box(Modifier.matchParentSize().clickable { open = true })
    }

    if (open) {
        ExerciseSearchScreen(
            selected = selected,
            exercises = exercises,
            onDismiss = { open = false },
            onPick = {
                open = false
                onPick(it)
            },
            onAddCustom = openCustom?.let { go ->
                {
                    open = false
                    go()
                }
            }
        )
    }
}

/**
 * The exercise as a header, not a form field: badge, the name (two lines allowed) with its muscles under it, and a Change
 * button that opens the same search screen as [ExercisePicker].
 */
@Composable
fun ExerciseHeaderPicker(
    selected: Exercise?,
    exercises: List<Exercise>,
    onPick: (Exercise) -> Unit,
    modifier: Modifier = Modifier,
    badgeSize: androidx.compose.ui.unit.Dp = 44.dp,
    showMuscles: Boolean = true,
    showSwap: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val openCustom = LocalOpenCustomExercise.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (selected != null) MuscleBadge(selected.primaryMuscle, selected.photoPath, size = badgeSize)
        Column(Modifier.weight(1f).clickable { open = true }) {
            Text(selected?.name ?: "Choose exercise", style = MaterialTheme.typography.titleMedium, maxLines = if (showMuscles) 2 else if (showSwap) 2 else 3, overflow = TextOverflow.Ellipsis)
            if (selected != null && showMuscles) {
                val muscles = (listOf(selected.primaryMuscle) + selected.secondaryMuscles).take(3).joinToString(", ") { it.displayName() }
                Text(muscles, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (showSwap) IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.SwapHoriz, contentDescription = "Change exercise") }
    }
    if (open) {
        ExerciseSearchScreen(
            selected = selected,
            exercises = exercises,
            onDismiss = { open = false },
            onPick = { open = false; onPick(it) },
            onAddCustom = openCustom?.let { go -> { open = false; go() } }
        )
    }
}

@Composable
fun ExercisePickerDialog(
    exercises: List<Exercise>,
    onDismiss: () -> Unit,
    onPick: (Exercise) -> Unit
) {
    val openCustom = LocalOpenCustomExercise.current
    ExerciseSearchScreen(
        selected = null,
        exercises = exercises,
        onDismiss = onDismiss,
        onPick = onPick,
        onAddCustom = openCustom?.let { go ->
            {
                onDismiss()
                go()
            }
        }
    )
}
