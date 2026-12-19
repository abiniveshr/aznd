package com.ashrdev.aznd.ui.workout.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.ui.theme.InnerCard
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.displayName
import com.ashrdev.aznd.domain.workout.formatRest
import com.ashrdev.aznd.domain.workout.setLabels
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.ui.theme.Space

/**
 * The large-device layout's right-hand panel for one exercise: the rest timer, last session's sets of this exercise, its
 * best set and recent sessions, the muscles it trains, and its note. Everything the phone layout hides behind chips and menus.
 */
@Composable
internal fun ExerciseSidePanel(
    card: SetCard,
    exercise: Exercise,
    data: LoggerData,
    restState: RestState,
    onNote: (String) -> Unit,
    onStartRest: (Int) -> Unit,
    onRestAdjust: (Int) -> Unit,
    onRestSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val env = data.env
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        val rest = data.rest
        // The large layout's one place for the rest: the setting, Start, and the live countdown with its controls.
        PanelCard("Rest") {
            if (rest != null) {
                RunningRestBar(rest, onRestAdjust, onRestSkip)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "After each set  " + if (restState.sec > 0) formatRest(restState.sec) else "OFF",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = restState.edit) { Text("Change") }
                if (rest == null) TextButton(onClick = { onStartRest(restState.sec.takeIf { it > 0 } ?: data.defaultRestSec) }) { Text("Start") }
            }
        }

        val labels = setLabels(card)
        val lastTime = card.rows.mapNotNull { r ->
            val prev = data.previousOf[r.id] ?: return@mapNotNull null
            if (r.exerciseId != exercise.id) return@mapNotNull null
            val text = formatPreviousCompact(exercise.type, prev) ?: return@mapNotNull null
            labels[r.id].orEmpty() to text
        }
        if (lastTime.isNotEmpty()) {
            PanelCard("Last time") {
                lastTime.forEach { (label, text) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                    }
                }
            }
        }

        val history = data.history[exercise.id].orEmpty()
        if (history.isNotEmpty()) {
            val sessions = remember(history, exercise.type) {
                history.sortedByDescending { it.finishedAt }.mapNotNull { h ->
                    val rows = h.sets.map { SetRow(id = 0, kind = it.kind, weightKg = it.weightKg, reps = it.reps, durationSec = it.durationSec, rpe = it.rpe, tag = it.tag) }
                    val logged = rows.filter(::isLoggedRow).filter { !it.isWarmup }
                    bestSetText(exercise.type, logged)?.let { h.finishedAt to it }
                }
            }
            if (sessions.isNotEmpty()) {
                PanelCard("History") {
                    sessions.take(3).forEach { (at, best) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(formatDate(at, "d MMM"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(best, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                }
            }
        }

        PanelCard("Muscles") {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                MuscleMapThumb(setOf(exercise.primaryMuscle), exercise.secondaryMuscles.toSet(), height = 96.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(exercise.primaryMuscle.displayName(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    exercise.secondaryMuscles.take(4).forEach {
                        Text(it.displayName(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        PanelCard("Note") {
            NoteBox(value = data.notes[exercise.id].orEmpty(), placeholder = "Add notes here...", onChange = onNote, tag = "exercise_note", minHeight = 72.dp)
        }
    }
}

@Composable
private fun PanelCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    InnerCard(open = false, shape = RoundedCornerShape(tileCorner()), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
