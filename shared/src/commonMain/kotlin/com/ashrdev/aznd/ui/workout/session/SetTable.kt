package com.ashrdev.aznd.ui.workout.session

import androidx.compose.foundation.BorderStroke
import com.ashrdev.aznd.ui.workout.exercise.ExerciseHeaderPicker
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.InnerCard
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.data.workout.SetMedia
import com.ashrdev.aznd.domain.workout.LogField
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetCompletion
import com.ashrdev.aznd.domain.workout.SetKind
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.canonicalFieldText
import com.ashrdev.aznd.domain.workout.earlierSetFor
import com.ashrdev.aznd.domain.workout.fieldDisplayText
import com.ashrdev.aznd.domain.workout.fieldLayout
import com.ashrdev.aznd.domain.workout.fieldText
import com.ashrdev.aznd.domain.workout.formatRest
import com.ashrdev.aznd.domain.workout.hasRestSlot
import com.ashrdev.aznd.domain.workout.projectSet
import com.ashrdev.aznd.domain.workout.projectedFieldText
import com.ashrdev.aznd.domain.workout.restSecOf
import com.ashrdev.aznd.domain.workout.setLabels
import com.ashrdev.aznd.ui.common.ThemedMenu
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.cornerFor
import com.ashrdev.aznd.ui.workout.SetTagMenuItems
import com.ashrdev.aznd.ui.workout.exercise.ExerciseSearchScreen
import com.ashrdev.aznd.ui.workout.exercise.LocalOpenCustomExercise
import com.ashrdev.aznd.ui.workout.exercise.MuscleBadge

private val RowHeight = 64.dp
private val SetColumn = 44.dp
private val CheckColumn = 44.dp
private val InputHeight = 46.dp
private val ColumnGap = 8.dp
private val Indent = 14.dp

/** Where the keyboard's Next key goes from a box (null on the page's last one). */
internal class FieldFocus(val requester: FocusRequester, val next: FocusRequester?)

/** The previous / next page buttons under a page's sets: the name on the other side and what the button does. */
class PageNav(
    val previousLabel: String?,
    val nextLabel: String,
    val onPrevious: (() -> Unit)?,
    val onNext: () -> Unit
)

/** What one exercise page needs besides the shared [LoggerData]. */
class PageCallbacks(
    val onCamera: (rowId: Long) -> Unit,
    val onViewMedia: (SetMedia) -> Unit,
    val onDeleteExercise: () -> Unit,
    val onNote: (exerciseId: Long, text: String) -> Unit,
    val onStartRest: (sec: Int) -> Unit,
    val onOpenRest: () -> Unit
)

@Composable
internal fun tileCorner(): Dp {
    val az = LocalAzndStyle.current
    return az.innerCard.cornerFor(az.cardCorner).coerceAtMost(12.dp)
}

@Composable
private fun softFill(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)

/**
 * One exercise's page: the header (thumbnail, name in the accent colour, menu), the Rest and Note chips, the set table
 * (SET | PREVIOUS | KG | REPS | tick), Add Set, and subtle previous / next buttons at the bottom of the page. On a
 * large device the sets take two thirds and a side panel the rest ([ExerciseSidePanel]).
 */
@Composable
internal fun ExercisePage(
    card: SetCard,
    data: LoggerData,
    actions: LoggerActions,
    callbacks: PageCallbacks,
    nav: PageNav,
    wide: Boolean,
    modifier: Modifier = Modifier
) {
    val env = data.env
    val exercise = card.exerciseId?.let { env.byId[it] }
    val scroll = rememberScrollState()
    var lastRows by remember { mutableIntStateOf(card.rows.size) }
    LaunchedEffect(card.rows.size) {
        if (card.rows.size > lastRows) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        }
        lastRows = card.rows.size
    }
    val restState = rememberRestSetting(card, data, actions)
    Card(modifier) {
        Column(Modifier.fillMaxSize().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (wide && exercise != null) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                    Column(Modifier.weight(2f).fillMaxHeight().verticalScroll(scroll)) {
                        PageBody(card, exercise, data, actions, callbacks, restState, wide = true)
                    }
                    ExerciseSidePanel(
                        card = card,
                        exercise = exercise,
                        data = data,
                        restState = restState,
                        onNote = { callbacks.onNote(exercise.id, it) },
                        onStartRest = callbacks.onStartRest,
                        onRestAdjust = actions.onRestAdjust,
                        onRestSkip = actions.onRestSkip,
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                    )
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                    PageBody(card, exercise, data, actions, callbacks, restState, wide = false)
                }
            }
            NavButtons(nav)
        }
    }
}

/** The exercise's rest setting (one value for all its sets) and the dialog that changes it. */
internal class RestState(val sec: Int, val edit: () -> Unit)

@Composable
internal fun rememberRestSetting(card: SetCard, data: LoggerData, actions: LoggerActions): RestState {
    val slots = card.rows.filterIndexed { i, _ -> hasRestSlot(card.rows, i) }
    val sec = slots.map { restSecOf(it, data.defaultRestSec) }.firstOrNull { it > 0 } ?: 0
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        RestEditDialog(
            title = "Rest after each set",
            sec = sec.takeIf { it > 0 } ?: data.defaultRestSec,
            onSave = { s -> editing = false; slots.forEach { actions.onRest(it.id, s) } },
            onDelete = { editing = false; slots.forEach { actions.onRest(it.id, 0) } },
            onDismiss = { editing = false }
        )
    }
    return RestState(sec) { editing = true }
}

@Composable
private fun PageBody(
    card: SetCard,
    exercise: Exercise?,
    data: LoggerData,
    actions: LoggerActions,
    callbacks: PageCallbacks,
    restState: RestState,
    wide: Boolean
) {
    val env = data.env
    val first = card.rows.first()
    var notesOpen by remember(first.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        ExerciseHeader(card, exercise, env, actions, callbacks)
        if (exercise != null) {
            val note = data.notes[exercise.id].orEmpty()
            // The phone's one place for the rest; on a large device the side panel has it.
            if (!wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    RestChip(data.rest, restState, callbacks.onOpenRest)
                    InfoChip(label = "Note", icon = false, active = note.isNotBlank() || notesOpen, onClick = { notesOpen = !notesOpen })
                }
                if (notesOpen || note.isNotBlank()) {
                    NoteBox(
                        value = note,
                        placeholder = "Add notes here...",
                        onChange = { callbacks.onNote(exercise.id, it) },
                        tag = "exercise_note"
                    )
                }
            }
            SetTable(card, data, actions, callbacks)
        }
    }
}

// ---------------------------------------------------------------- header and chips

@Composable
private fun ExerciseHeader(card: SetCard, exercise: Exercise?, env: LoggerEnv, actions: LoggerActions, callbacks: PageCallbacks) {
    val first = card.rows.first()
    var menu by remember { mutableStateOf(false) }
    var supersetPick by remember { mutableStateOf(false) }
    if (supersetPick) {
        SupersetPickerDialog(env.exercises, env.workoutExerciseIds, onDismiss = { supersetPick = false }, onPick = { ex ->
                supersetPick = false
                actions.onSupersetWith(card.rows.filter { it.parentId == null }.map { it.id }, ex)
            })
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        ExerciseHeaderPicker(
            selected = exercise,
            exercises = env.exercises,
            onPick = { actions.onPickCardExercise(first.id, it) },
            modifier = Modifier.weight(1f)
        )
        if (card.exerciseId == null) {
            IconButton(onClick = { actions.onDelete(first.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove card", tint = MaterialTheme.colorScheme.error)
            }
        } else {
            Box(Modifier.offset(x = 22.dp)) {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Exercise options") }
                ThemedMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Superset with\u2026") }, onClick = { menu = false; supersetPick = true })
                    DropdownMenuItem(
                        text = { Text("Delete exercise", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; callbacks.onDeleteExercise() }
                    )
                }
            }
        }
    }
}

/** The phone's rest chip: the setting ("Rest: 1:30" / "Rest: OFF", tap to change), or the live countdown while a rest runs (tap for the full-screen rest). */
@Composable
private fun RestChip(rest: RestTimer?, state: RestState, onOpenRest: () -> Unit) {
    if (rest != null) {
        val left = rememberRestLeft(rest)
        InfoChip(label = "Rest " + formatRest(left), icon = true, active = true, onClick = onOpenRest)
    } else {
        InfoChip(label = "Rest: " + if (state.sec > 0) formatRest(state.sec) else "OFF", icon = true, active = state.sec > 0, onClick = state.edit)
    }
}

@Composable
private fun InfoChip(label: String, icon: Boolean, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(tileCorner())
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .border(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        if (icon) Icon(Icons.Default.Timer, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

/** A compact multi-line note box: soft fill, no label; the text is saved as it is typed. */
@Composable
internal fun NoteBox(value: String, placeholder: String, onChange: (String) -> Unit, tag: String, modifier: Modifier = Modifier, minHeight: Dp = 44.dp) {
    var text by remember { mutableStateOf(value) }
    val latest by rememberUpdatedState(value)
    LaunchedEffect(value) { if (value != text) text = value }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(tileCorner())
    BasicTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().testTag(tag).onFocusChanged { focused = it.isFocused; if (!it.isFocused) text = latest },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .clip(shape)
                    .border(1.dp, if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                    .padding(horizontal = Space.md, vertical = Space.md)
            ) {
                if (text.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                inner()
            }
        }
    )
}

// ---------------------------------------------------------------- the table

private fun fieldRank(f: LogField): Int = when (f) {
    LogField.WEIGHT, LogField.ASSIST, LogField.EXTRA_KG -> 0
    LogField.REPS, LogField.SECONDS -> 1
    LogField.RPE -> 2
}

private fun columnLabel(f: LogField): String = when (f) {
    LogField.WEIGHT -> "KG"
    LogField.ASSIST -> "-KG"
    LogField.EXTRA_KG -> "+KG"
    LogField.REPS -> "REPS"
    LogField.SECONDS -> "SEC"
    LogField.RPE -> "RPE"
}

private fun fieldsOf(row: SetRow, env: LoggerEnv): List<LogField> {
    val type = row.exerciseId?.let { env.byId[it]?.type } ?: return emptyList()
    val layout = fieldLayout(type, env.showRpe)
    return (listOf(layout.big) + layout.second).sortedBy(::fieldRank)
}

private fun groupsOf(rows: List<SetRow>): List<List<IndexedValue<SetRow>>> {
    val out = ArrayList<MutableList<IndexedValue<SetRow>>>()
    rows.withIndex().forEach { iv ->
        if (iv.value.parentId == null || out.isEmpty()) out += mutableListOf(iv) else out.last() += iv
    }
    return out
}

@Composable
private fun SetTable(card: SetCard, data: LoggerData, actions: LoggerActions, callbacks: PageCallbacks) {
    val env = data.env
    val labels = setLabels(card)
    val completion = card.rows.associate { it.id to env.completion(it) }
    val firstRow = card.rows.first()
    val headFields = fieldsOf(firstRow, env)
    // The keyboard walks the page's boxes in reading order; the last box's key is Done.
    val keys = card.rows.flatMap { r -> fieldsOf(r, env).map { r.id to it } }
    val focus = remember(keys) {
        val requesters = keys.map { FocusRequester() }
        val byRow = HashMap<Long, MutableMap<LogField, FieldFocus>>()
        keys.forEachIndexed { i, (rowId, field) ->
            byRow.getOrPut(rowId) { HashMap() }[field] = FieldFocus(requesters[i], requesters.getOrNull(i + 1))
        }
        byRow
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        TableHeader(headFields)
        groupsOf(card.rows).forEach { group ->
            key(group.first().value.id) {
                group.forEach { (_, row) ->
                    key(row.id) {
                        val type = row.exerciseId?.let { env.byId[it]?.type }
                        val previous = data.previousOf[row.id]
                        val projection = if (type != null && completion[row.id] != SetCompletion.COMPLETE) {
                            projectSet(
                                row = row, type = type, previous = previous, suggestion = env.suggestions[row.id],
                                earlier = earlierSetFor(row, card.rows), targetsOn = env.showTargets
                            )
                        } else {
                            null
                        }
                        SetLine(
                            row = row,
                            label = labels[row.id].orEmpty(),
                            depth = data.depth[row.id] ?: 0,
                            exercise = row.exerciseId?.let { env.byId[it] },
                            completion = completion[row.id] ?: SetCompletion.EMPTY,
                            previous = previous,
                            projection = projection,
                            focus = focus[row.id].orEmpty(),
                            media = data.media[row.id].orEmpty(),
                            env = env,
                            actions = actions,
                            callbacks = callbacks
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.xs))
        OutlinedButton(onClick = { actions.onAddSet(firstRow.id) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(Space.sm))
            Text("Add set", maxLines = 1)
        }
    }
}

@Composable
private fun TableHeader(fields: List<LogField>) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.labelSmall
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ColumnGap)
    ) {
        Text("SET", style = style, color = muted, textAlign = TextAlign.Center, modifier = Modifier.width(SetColumn), maxLines = 1)
        Text("PREV", style = style, color = muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1.5f), maxLines = 1)
        fields.forEach { Text(columnLabel(it), style = style, color = muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1) }
        Box(Modifier.width(CheckColumn), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp)) }
    }
}

/** "Set 3" -> "3", "Warm-up 2" -> "W", "Drop" -> "D", "Superset" -> "S". */
private fun shortLabel(label: String): String = when {
    label.startsWith("Warm-up") -> "W"
    label == "Drop" -> "D"
    label.endsWith("Superset") || label == "Superset" -> "S"
    else -> label.removePrefix("Set ").ifEmpty { "-" }
}

@Composable
private fun SetLine(
    row: SetRow,
    label: String,
    depth: Int,
    exercise: Exercise?,
    completion: SetCompletion,
    previous: SetRow?,
    projection: com.ashrdev.aznd.domain.workout.SetProjection?,
    focus: Map<LogField, FieldFocus>,
    media: List<SetMedia>,
    env: LoggerEnv,
    actions: LoggerActions,
    callbacks: PageCallbacks
) {
    val complete = completion == SetCompletion.COMPLETE
    val fields = fieldsOf(row, env)
    val type = exercise?.type
    fun shown(f: LogField): String = fieldDisplayText(f, env.emptyFieldDisplay, projection, previous).orEmpty()
    // Ticking an incomplete set takes the greyed expected values first; then it counts as done either way.
    fun tick() {
        if (!complete && projection != null) {
            for (f in fields) {
                if (f == LogField.RPE || fieldText(row, f).isNotEmpty()) continue
                val p = when (f) {
                    LogField.REPS -> projection.repsMin?.toString()
                    LogField.SECONDS -> projection.seconds?.toString()
                    else -> projectedFieldText(f, projection)
                }
                if (!p.isNullOrEmpty()) actions.onField(row.id, f, p)
            }
        }
        actions.onNext(row.id)
    }
    val shape = RoundedCornerShape(tileCorner())
    Box(Modifier.fillMaxWidth().padding(start = Indent * depth)) {
        InnerCard(open = false, shape = shape, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.md)) {
                if (row.kind == SetKind.SUPERSET) PartnerCaption(exercise, env, actions, row.id)
                if (exercise != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = RowHeight),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ColumnGap)
                    ) {
                        SetNumberBox(row, shortLabel(label), media, env, actions, callbacks)
                        val prevText = if (type != null && previous != null) formatPreviousCompact(type, previous) else null
                        Text(
                            prevText ?: "-",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1.5f)
                                .heightIn(min = RowHeight)
                                .clickable(enabled = previous != null, onClickLabel = "Use previous values", role = Role.Button) {
                                    previous?.let { actions.onFillPrevious(row.id, it) }
                                }
                                .wrapContentHeight(Alignment.CenterVertically)
                        )
                        fields.forEach { f ->
                            TableInput(row, f, shown(f), focus[f], actions, onEnter = ::tick, modifier = Modifier.weight(1f))
                        }
                        StatusButton(completion, onClick = ::tick)
                    }
                }
            }
        }
    }
}

/** The superset partner's line: its exercise (or "Choose exercise" until one is picked), tap to change it. */
@Composable
private fun PartnerCaption(exercise: Exercise?, env: LoggerEnv, actions: LoggerActions, rowId: Long) {
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        SupersetPickerDialog(env.exercises, env.workoutExerciseIds, onDismiss = { picking = false }, onPick = { picking = false; actions.onPickRowExercise(rowId, it) })
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { picking = true },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Icon(Icons.Default.AccountTree, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(
            "Superset  \u00b7  " + (exercise?.name ?: "Choose exercise"),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SetNumberBox(row: SetRow, text: String, media: List<SetMedia>, env: LoggerEnv, actions: LoggerActions, callbacks: PageCallbacks) {
    var menu by remember { mutableStateOf(false) }
    var supersetPick by remember { mutableStateOf(false) }
    if (supersetPick) {
        SupersetPickerDialog(env.exercises, env.workoutExerciseIds, onDismiss = { supersetPick = false }, onPick = { supersetPick = false; actions.onSupersetWith(listOf(row.id), it) })
    }
    val top = row.tag == com.ashrdev.aznd.domain.workout.SetTag.TOP
    val tint = when {
        text == "W" -> MaterialTheme.colorScheme.tertiary
        top -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box {
        Box(
            Modifier
                .size(SetColumn, InputHeight)
                .clip(RoundedCornerShape(tileCorner()))
                .clickable(onClickLabel = "Set options", role = Role.Button) { menu = true }
                .semantics { contentDescription = "Set options" },
            contentAlignment = Alignment.Center
        ) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = tint, maxLines = 1)
        }
        ThemedMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (row.kind != SetKind.DROP) {
                SetTagMenuItems(current = row.tag, divider = false, onTag = { menu = false; actions.onTag(row.id, it) })
                HorizontalDivider()
            }
            DropdownMenuItem(text = { Text("Add drop set") }, onClick = { menu = false; actions.onDrop(row.id) })
            DropdownMenuItem(text = { Text("Superset with\u2026") }, onClick = { menu = false; supersetPick = true })
            DropdownMenuItem(text = { Text("Add empty superset") }, onClick = { menu = false; actions.onSuperset(row.id) })
            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; actions.onDuplicate(row.id) })
            DropdownMenuItem(text = { Text("Photo or video") }, onClick = { menu = false; callbacks.onCamera(row.id) })
            media.lastOrNull()?.let { m ->
                DropdownMenuItem(text = { Text("View photos (${media.size})") }, onClick = { menu = false; callbacks.onViewMedia(m) })
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Delete set", color = MaterialTheme.colorScheme.error) },
                onClick = { menu = false; actions.onDelete(row.id) }
            )
        }
    }
}

/**
 * The set's status circle (the logger's own mark): filled primary disc = every required value in; ring of dots with a
 * centre dot = partly; plain ring = not touched. A tap ticks the set.
 */
@Composable
private fun StatusButton(completion: SetCompletion, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val label = when (completion) {
        SetCompletion.COMPLETE -> "Set done"
        SetCompletion.PARTIAL -> "Complete set"
        SetCompletion.EMPTY -> "Complete set"
    }
    Box(
        Modifier
            .size(CheckColumn, InputHeight)
            .clickable(onClickLabel = "Complete set", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Spacer(
            Modifier.size(24.dp).drawWithCache {
                val stroke = 2.dp.toPx()
                val outer = size.minDimension / 2f - 1.dp.toPx()
                val ring = outer - stroke / 2f
                val period = (2f * kotlin.math.PI.toFloat() * ring) / 10f
                val dotted = Stroke(width = stroke, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, period - 0.01f)))
                val solid = Stroke(width = stroke)
                onDrawBehind {
                    when (completion) {
                        SetCompletion.COMPLETE -> drawCircle(primary, radius = outer)
                        SetCompletion.PARTIAL -> { drawCircle(primary, radius = ring, style = dotted); drawCircle(primary, radius = 2.dp.toPx()) }
                        SetCompletion.EMPTY -> drawCircle(primary, radius = ring, style = solid)
                    }
                }
            }
        )
    }
}

/**
 * One centred number box. While empty it shows [placeholder] (the projected or previous value, display only: it is never
 * stored and never completes the set). Only valid text is stored; the text is replaced from the stored value only when
 * that changed from outside or when focus leaves the box. Enter does what the tick does.
 */
@Composable
private fun TableInput(
    row: SetRow,
    field: LogField,
    placeholder: String,
    focus: FieldFocus?,
    actions: LoggerActions,
    onEnter: () -> Unit,
    modifier: Modifier
) {
    val stored = fieldText(row, field)
    var text by remember(row.id, field) { mutableStateOf(stored) }
    val latestStored by rememberUpdatedState(stored)
    LaunchedEffect(stored) { if (canonicalFieldText(field, text) != stored) text = stored }
    val whole = field == LogField.REPS || field == LogField.SECONDS
    val after = focus?.next
    val order = if (focus == null) Modifier else Modifier.focusRequester(focus.requester).focusProperties { if (after != null) next = after }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(tileCorner())
    val onEnterNow by rememberUpdatedState(onEnter)
    BasicTextField(
        value = text,
        onValueChange = {
            text = it
            actions.onField(row.id, field, it)
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            fontFeatureSettings = "tnum"
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal,
            imeAction = if (after != null) ImeAction.Next else ImeAction.Done
        ),
        keyboardActions = if (after != null) KeyboardActions.Default else KeyboardActions(onDone = { actions.onAdvance(row.id) }),
        modifier = modifier
            .height(InputHeight)
            .then(order)
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Enter && e.type == KeyEventType.KeyDown) { onEnterNow(); true } else false
            }
            .onFocusChanged { focused = it.isFocused; if (!it.isFocused) text = latestStored },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .border(
                        BorderStroke(1.dp, if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        shape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (text.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        maxLines = 1
                    )
                }
                inner()
            }
        }
    )
}

// ---------------------------------------------------------------- previous / next

@Composable
internal fun NavButtons(nav: PageNav) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (nav.onPrevious != null) {
            TextButton(onClick = nav.onPrevious, modifier = Modifier.widthIn(max = 180.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp).offset(x = (-6).dp))
                Text(nav.previousLabel.orEmpty(), style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Spacer(Modifier.width(1.dp))
        }
        if (nav.nextLabel.isNotEmpty()) {
            TextButton(onClick = nav.onNext, modifier = Modifier.widthIn(max = 180.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                Text(nav.nextLabel, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp).offset(x = 6.dp))
            }
        }
    }
}
