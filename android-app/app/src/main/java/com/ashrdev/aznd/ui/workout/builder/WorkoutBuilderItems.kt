package com.ashrdev.aznd.ui.workout.builder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.ReorderState
import com.ashrdev.aznd.ui.common.ReorderableItem
import com.ashrdev.aznd.ui.common.dragReorderHandle
import com.ashrdev.aznd.ui.common.dragReorderOnLongPress
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.domain.workout.BuilderState
import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetKind
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.SetTag
import com.ashrdev.aznd.domain.workout.topSetSubtext
import com.ashrdev.aznd.ui.workout.SetTagMenuItems
import com.ashrdev.aznd.domain.workout.formatTarget
import com.ashrdev.aznd.domain.workout.setLabels
import com.ashrdev.aznd.ui.workout.ConnectorInfo
import com.ashrdev.aznd.ui.workout.connectorInfo
import com.ashrdev.aznd.ui.workout.exercise.ExercisePicker
import com.ashrdev.aznd.ui.workout.exercise.MuscleBadge
import com.ashrdev.aznd.ui.workout.treeConnector
import com.ashrdev.aznd.ui.theme.Space

/** Everything the builder UI can ask for; BuilderViewModel.actions implements it. All are instant, inline edits. */
class BuilderActions(
    val onPickCardExercise: (rowId: Long, exerciseId: Long) -> Unit,
    val onPickRowExercise: (rowId: Long, exerciseId: Long) -> Unit,
    val onDuplicate: (rowId: Long) -> Unit,
    val onDelete: (rowId: Long) -> Unit,
    val onDrop: (rowId: Long) -> Unit,
    val onSuperset: (rowId: Long) -> Unit,
    val onTargetText: (rowId: Long, text: String) -> Unit,
    val onAddCard: () -> Unit,
    /** Warm-up / top-set flag; null clears it. */
    val onTag: (rowId: Long, tag: SetTag?) -> Unit = { _, _ -> }
)

private val Indent = 20.dp
private val SmallIcon = 40.dp

/**
 * Emits the exercise cards plus the "Add exercise" button into the caller's LazyColumn.
 * Rows appear/disappear in place: nothing here opens a dialog or sheet, requests focus or scrolls.
 * [showTargets] = the "Target reps" setting (OFF hides all target fields; stored targets are kept).
 * With a [reorder] state, a card can be held and dragged to a new place (the caller applies the move).
 */
fun LazyListScope.builderItems(
    state: BuilderState,
    exercises: List<Exercise>,
    showTargets: Boolean,
    actions: BuilderActions,
    onAddExercise: () -> Unit = actions.onAddCard,
    reorder: ReorderState? = null
) {
    val byId = exercises.associateBy { it.id }
    val depth = state.depthById
    items(state.cards, key = { it.rows.first().id }) { card ->
        val cardKey = card.rows.first().id
        if (reorder == null) {
            ExerciseCard(card, byId, exercises, depth, showTargets, actions)
        } else {
            ReorderableItem(reorder, cardKey) {
                ExerciseCard(
                    card, byId, exercises, depth, showTargets, actions,
                    dragModifier = Modifier.dragReorderOnLongPress(reorder, cardKey),
                    handleModifier = Modifier.dragReorderHandle(reorder, cardKey)
                )
            }
        }
    }
    item(key = "add-exercise") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) {
                Text("Add exercise")
            }
            if (reorder != null && state.cards.size > 1) {
                Text(
                    "Hold an exercise and drag it to reorder",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExerciseCard(
    card: SetCard,
    byId: Map<Long, Exercise>,
    all: List<Exercise>,
    depth: Map<Long, Int>,
    showTargets: Boolean,
    actions: BuilderActions,
    dragModifier: Modifier = Modifier,
    /** Put on the hamburger icon at the end of the header: drag straight away. Null = no handle. */
    handleModifier: Modifier? = null
) {
    val first = card.rows.first()
    val exercise = card.exerciseId?.let { byId[it] }
    var collapsed by rememberSaveable(first.id) { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (collapsed) 0f else 180f, label = "exerciseChevron")
    Card(modifier = Modifier.fillMaxWidth().then(dragModifier)) {
        Column(modifier = Modifier.padding(Space.lg)) {
            Row(
                modifier = Modifier.clickable(enabled = card.exerciseId != null) { collapsed = !collapsed },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                if (exercise != null) MuscleBadge(exercise.primaryMuscle, exercise.photoPath)
                ExercisePicker(
                    selected = exercise,
                    exercises = all,
                    onPick = { actions.onPickCardExercise(first.id, it.id) },
                    modifier = Modifier.weight(1f)
                )
                if (card.exerciseId != null) {
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = if (collapsed) "Expand sets" else "Collapse sets",
                        modifier = Modifier.rotate(chevron)
                    )
                }
                if (handleModifier != null) {
                    Icon(
                        Icons.Default.Menu,
                        contentDescription = "Drag to reorder",
                        modifier = handleModifier
                            .size(40.dp)
                            .padding(Space.sm)
                    )
                }
                if (card.exerciseId == null) {
                    // An empty card has no rows to edit yet; this removes it.
                    IconButton(onClick = { actions.onDelete(first.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove card", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (card.exerciseId != null) {
                AnimatedVisibility(visible = collapsed) {
                    Text(
                        text = setCountText(card),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Space.xs)
                    )
                }
                AnimatedVisibility(visible = !collapsed) {
                    val labels = setLabels(card)
                    val connectors = connectorInfo(card.rows)
                    Column(
                        modifier = Modifier.padding(top = Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.sm)
                    ) {
                        card.rows.forEach { row ->
                            key(row.id) {
                                SetRowLine(
                                    row = row,
                                    connector = connectors[row.id],
                                    depth = depth[row.id] ?: 0,
                                    label = labels[row.id].orEmpty(),
                                    exercise = row.exerciseId?.let { byId[it] },
                                    all = all,
                                    showTargets = showTargets,
                                    actions = actions
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetRowLine(
    row: SetRow,
    connector: ConnectorInfo?,
    depth: Int,
    label: String,
    exercise: Exercise?,
    all: List<Exercise>,
    showTargets: Boolean,
    actions: BuilderActions
) {
    val lineColor = MaterialTheme.colorScheme.outline
    val nested = if (depth > 0 && connector != null) {
        Modifier.treeConnector(lineColor, Indent, connector, gap = 8.dp, elbowY = 28.dp)
    } else {
        Modifier
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Indent * depth)
            .then(nested),
        verticalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        if (row.kind == SetKind.SUPERSET) {
            // A superset part has its own exercise dropdown (closed until tapped).
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (exercise != null) MuscleBadge(exercise.primaryMuscle, exercise.photoPath, size = 28.dp)
                ExercisePicker(
                    selected = exercise,
                    exercises = all,
                    onPick = { actions.onPickRowExercise(row.id, it.id) },
                    modifier = Modifier.weight(1f),
                    label = "Superset exercise"
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.width(76.dp)) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
                // Only an explicit flag is shown; the engine's own pick of the best set stays hidden.
                topSetSubtext(row)?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (showTargets && row.kind != SetKind.DROP) {
                TargetField(
                    row = row,
                    seconds = exercise?.type == ExerciseType.TIME_HELD,
                    onText = { actions.onTargetText(row.id, it) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Box(modifier = Modifier.weight(1f))
            }
            IconButton(onClick = { actions.onDuplicate(row.id) }, modifier = Modifier.size(SmallIcon)) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate")
            }
            IconButton(onClick = { actions.onDelete(row.id) }, modifier = Modifier.size(SmallIcon)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
            }
            RowMenu(
                row = row,
                onSuperset = { actions.onSuperset(row.id) },
                onDrop = { actions.onDrop(row.id) },
                onTag = { actions.onTag(row.id, it) }
            )
        }
    }
}

@Composable
private fun TargetField(row: SetRow, seconds: Boolean, onText: (String) -> Unit, modifier: Modifier) {
    var text by remember(row.id) { mutableStateOf(formatTarget(row.targetMin, row.targetMax)) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onText(it)
        },
        label = { Text(if (seconds) "Target s" else "Target reps") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = modifier.padding(end = Space.xs)
    )
}

@Composable
private fun RowMenu(row: SetRow, onSuperset: () -> Unit, onDrop: () -> Unit, onTag: (SetTag?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(SmallIcon)) {
            Icon(Icons.Default.MoreVert, contentDescription = "More")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Superset") }, onClick = { open = false; onSuperset() })
            DropdownMenuItem(text = { Text("Drop set") }, onClick = { open = false; onDrop() })
            // Drop sets belong to the set above them and carry no flag of their own.
            if (row.kind != SetKind.DROP) {
                SetTagMenuItems(current = row.tag, onTag = { open = false; onTag(it) })
            }
        }
    }
}

/** Collapsed card caption: "4 sets", "4 sets · 2 warm-ups · top set". */
private fun setCountText(card: SetCard): String {
    val n = card.rows.size
    val warmups = card.rows.count { it.tag == SetTag.WARMUP }
    val tops = card.rows.count { it.tag == SetTag.TOP }
    return buildList {
        add(if (n == 1) "1 set" else "$n sets")
        if (warmups > 0) add(if (warmups == 1) "1 warm-up" else "$warmups warm-ups")
        if (tops > 0) add(if (tops == 1) "top set" else "$tops top sets")
    }.joinToString(" · ")
}
