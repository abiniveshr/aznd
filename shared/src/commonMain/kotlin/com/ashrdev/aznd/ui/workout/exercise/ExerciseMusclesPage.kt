package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.domain.workout.displayName
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.BodyModelPlaceholder
import com.ashrdev.aznd.ui.common.BodyModelSplit
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space

/**
 * The viewer's Exercise page: which muscles an exercise trains. The 3D model shows the primary muscles in the
 * accent colour and the secondary ones lighter; tapping a part names it. The muscles are also listed. On a large
 * device in landscape the model has its own pane beside the list.
 */
@Composable
fun ExerciseMusclesPage(item: Exercise, bottomPadding: Dp) {
    val colors = rememberBodyColors()
    val style = remember(colors, item) {
        BodyStyles.exercise(colors, primary = setOf(item.primaryMuscle), secondary = item.secondaryMuscles.toSet())
    }
    var picked by remember(item) { mutableStateOf<String?>(null) }
    BodyModelSplit(
        bottomPadding = bottomPadding,
        model = { inSidePane ->
            BodyModelPlaceholder(
                title = "Active muscles",
                detail = picked,
                style = style,
                onPick = { picked = it?.label },
                fillHeight = inSidePane,
                allowPitch = inSidePane,
                modifier = if (inSidePane) Modifier.fillMaxHeight() else Modifier
            )
        }
    ) { modelShown ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            if (!modelShown) {
                item(key = "model") {
                    BodyModelPlaceholder(
                        title = "Active muscles",
                        detail = picked,
                        style = style,
                        onPick = { picked = it?.label }
                    )
                }
            }
            item(key = "type") {
                Text(
                    "Type: ${item.type.formLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item(key = "primary") { MuscleRow(item.primaryMuscle, primary = true) }
            items(item.secondaryMuscles, key = { it.name }) { muscle -> MuscleRow(muscle, primary = false) }
        }
    }
}

@Composable
private fun MuscleRow(muscle: Muscle, primary: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(muscle.displayName(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                if (primary) "Primary" else "Secondary",
                style = MaterialTheme.typography.labelMedium,
                color = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
