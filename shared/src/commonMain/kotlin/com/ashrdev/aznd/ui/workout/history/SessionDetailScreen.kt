package com.ashrdev.aznd.ui.workout.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.platform.currentAppServices
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.LoggedSetEntity
import com.ashrdev.aznd.data.workout.SessionEntity
import com.ashrdev.aznd.data.workout.SessionWithSets
import com.ashrdev.aznd.ui.common.PhotoCard
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.ThirdAction
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import com.ashrdev.aznd.ui.workout.formatClock
import com.ashrdev.aznd.ui.workout.formatDuration
import com.ashrdev.aznd.ui.workout.formatExerciseShare
import com.ashrdev.aznd.ui.workout.formatSet
import com.ashrdev.aznd.ui.workout.formatSingleSetShare
import com.ashrdev.aznd.ui.workout.formatTimestamp
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation
import androidx.compose.ui.draw.rotate

@Composable
fun SessionDetailScreen(
    sessionId: Long,
    viewModel: WorkoutViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    // Opens Flex on the workout preset for this session.
    onShare: () -> Unit
) {
    var data by remember { mutableStateOf<SessionWithSets?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var exerciseNotes by remember { mutableStateOf(emptyMap<String, String>()) }

    LaunchedEffect(sessionId) {
        data = viewModel.getSession(sessionId)
        exerciseNotes = viewModel.exerciseNotes(sessionId)
        loaded = true
    }

    if (!loaded) return
    val item = data
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val grouped = item.sets.sortedBy { it.orderIndex }.groupBy { it.exerciseName }
    val elapsed = ((item.session.finishedAt - item.session.startedAt) / 1000L).toInt()

    ScreenScaffold(
        title = item.session.workoutName,
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        third = ThirdAction(
            icon = Icons.Default.Share,
            label = "Share",
            onClick = onShare
        )
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Space.lg, end = Space.lg, top = Space.lg, bottom = padding.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            item {
                Column {
                    Text(
                        formatTimestamp(item.session.startedAt),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Finished ${formatClock(item.session.finishedAt)} · ${formatDuration(elapsed)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            item.session.photoUri?.let { uri ->
                item { PhotoCard(uri) }
            }
            item.session.notes?.takeIf { it.isNotBlank() }?.let { note ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(Space.lg)) {
                            Text("Session notes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(note, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            grouped.forEach { (exerciseName, sets) ->
                item {
                    ExerciseGroupCard(
                        session = item.session,
                        exerciseName = exerciseName,
                        sets = sets,
                        note = exerciseNotes[exerciseName],
                        expanded = exerciseName in expanded,
                        onToggle = {
                            expanded = if (exerciseName in expanded) expanded - exerciseName
                            else expanded + exerciseName
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseGroupCard(
    session: SessionEntity,
    exerciseName: String,
    sets: List<LoggedSetEntity>,
    note: String?,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val sharer = currentAppServices().sharer
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Space.lg)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(exerciseName, style = MaterialTheme.typography.titleMedium)
                    Text("${sets.size} sets", style = MaterialTheme.typography.bodySmall)
                    if (!note.isNullOrBlank()) {
                        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        sharer.shareText(
                            subject = "$exerciseName · ${formatTimestamp(session.startedAt)}",
                            body = formatExerciseShare(session, exerciseName, sets)
                        )
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share exercise")
                    }
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.rotate(rememberChevronRotation(expanded))
                    )
                }
            }
            ExpandableContent(expanded = expanded) {
                Column {
                    sets.forEachIndexed { index, set ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Set ${index + 1}: ${formatSet(set)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            IconButton(onClick = {
                                sharer.shareText(
                                    subject = "$exerciseName set ${index + 1}",
                                    body = formatSingleSetShare(session, exerciseName, index, set)
                                )
                            }) {
                                Icon(Icons.Default.Share, contentDescription = "Share set")
                            }
                        }
                    }
                }
            }
        }
    }
}
