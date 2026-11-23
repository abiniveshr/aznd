package com.ashrdev.aznd.ui.workout.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.rotate
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.data.workout.SetMedia
import com.ashrdev.aznd.domain.workout.EmptyFieldDisplay
import com.ashrdev.aznd.domain.workout.ExerciseMeta
import com.ashrdev.aznd.domain.workout.LogField
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetCompletion
import com.ashrdev.aznd.domain.workout.SetDisplay
import com.ashrdev.aznd.domain.workout.SetKind
import com.ashrdev.aznd.domain.workout.SetProjection
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.SetTag
import com.ashrdev.aznd.domain.workout.Suggestion
import com.ashrdev.aznd.domain.workout.canonicalFieldText
import com.ashrdev.aznd.domain.workout.collapsedValues
import com.ashrdev.aznd.domain.workout.completedText
import com.ashrdev.aznd.domain.workout.completionOf
import com.ashrdev.aznd.domain.workout.displayOf
import com.ashrdev.aznd.domain.workout.earlierSetFor
import com.ashrdev.aznd.domain.workout.fieldDisplayText
import com.ashrdev.aznd.domain.workout.fieldLabelWithTarget
import com.ashrdev.aznd.domain.workout.fieldLayout
import com.ashrdev.aznd.domain.workout.fieldText
import com.ashrdev.aznd.domain.workout.openRowId
import com.ashrdev.aznd.domain.workout.projectSet
import com.ashrdev.aznd.domain.workout.projectionText
import com.ashrdev.aznd.domain.workout.setLabels
import com.ashrdev.aznd.domain.workout.suggestionField
import com.ashrdev.aznd.domain.workout.suggestionText
import com.ashrdev.aznd.domain.workout.targetLabel
import com.ashrdev.aznd.domain.workout.topSetSubtext
import com.ashrdev.aznd.ui.common.MediaThumb
import com.ashrdev.aznd.ui.common.MediaViewerDialog
import com.ashrdev.aznd.ui.common.SlidingPageTitle
import com.ashrdev.aznd.ui.common.rememberMediaPicker
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.workout.ConnectorInfo
import com.ashrdev.aznd.ui.workout.SetTagMenuItems
import com.ashrdev.aznd.ui.workout.connectorInfo
import com.ashrdev.aznd.ui.workout.exercise.ExercisePicker
import com.ashrdev.aznd.ui.workout.exercise.MuscleBadge
import com.ashrdev.aznd.ui.workout.treeConnector

private val Indent = 20.dp
private val TouchTarget = 48.dp

/** Height of a collapsed set line; the tree connector's elbow meets its middle. */
private val CollapsedHeight = 48.dp

/**
 * What does not change while typing. One instance is shared by every card, so a card whose own
 * rows are unchanged skips recomposition.
 * [emptyFieldDisplay] is what an empty input box shows (WorkoutSettings.emptyFieldDisplay).
 */
class LoggerEnv(
    val exercises: List<Exercise>,
    val byId: Map<Long, Exercise>,
    val meta: Map<Long, ExerciseMeta>,
    val suggestions: Map<Long, Suggestion>,
    val bodyweightKg: Double,
    val showRpe: Boolean,
    val showTargets: Boolean,
    val emptyFieldDisplay: EmptyFieldDisplay = EmptyFieldDisplay.PROJECTED
) {
    val metaOf: (Long) -> ExerciseMeta? = { id -> meta[id] }

    fun completion(row: SetRow): SetCompletion {
        val type = row.exerciseId?.let { byId[it]?.type } ?: return SetCompletion.EMPTY
        return completionOf(row, type, showRpe)
    }
}

/** Everything the card list needs; bundled so the stateless composables stay readable. */
class LoggerData(
    val rows: List<SetRow>,
    val cards: List<SetCard>,
    val depth: Map<Long, Int>,
    val previousOf: Map<Long, SetRow>,
    val env: LoggerEnv,
    /** The set the user opened last (LoggerViewModel.focusedRow); see openRowId. */
    val focused: Long? = null,
    /** Photos / videos per set id (LoggerViewModel.setMedia). */
    val media: Map<Long, List<SetMedia>> = emptyMap()
)

/** The focus order of one card's inputs: [next] is where the keyboard's Next key goes (null on the last). */
private class FieldFocus(val requester: FocusRequester, val next: FocusRequester?)

/**
 * The running workout: one exercise card per page, swiped horizontally with snapping (the next
 * and previous cards peek in at the edges). A card taller than the screen scrolls vertically.
 *
 * Inside each card exactly one set is open; the rest are one-line summaries. "Add set" and
 * "Delete exercise" (skips the exercise in this session only) sit at the bottom of the card. The
 * last page holds "Add exercise"; adding one swipes to the new card. A header shows which exercise
 * this is. [bottomPadding] keeps the content clear of the bottom bar. The caller owns [pagerState]
 * (it needs the current page for the top bar title) and must give it cards.size + 1 pages.
 * [undoVisible] shows the "Set deleted" strip that calls [LoggerActions.onUndoDelete].
 */
@Composable
fun LoggerPager(
    data: LoggerData,
    actions: LoggerActions,
    pagerState: PagerState,
    bottomPadding: Dp,
    onAddExercise: () -> Unit,
    modifier: Modifier = Modifier,
    undoVisible: Boolean = false
) {
    val cards = data.cards
    val env = data.env
    var cardToDelete by remember { mutableStateOf<SetCard?>(null) }
    var viewing by remember { mutableStateOf<SetMedia?>(null) }

    // One picker for every set: the camera button says which set the result belongs to.
    var mediaFor by remember { mutableLongStateOf(0L) }
    val mediaPicker = rememberMediaPicker(prefix = "set") { uri, video ->
        actions.onSetMedia(mediaFor, uri.toString(), video)
    }

    cardToDelete?.let { card ->
        val name = card.exerciseId?.let { env.byId[it]?.name } ?: "this exercise"
        AlertDialog(
            onDismissRequest = { cardToDelete = null },
            title = { Text("Delete exercise?") },
            text = { Text("$name and everything logged for it will be removed from this session. Your saved workout is not changed.") },
            confirmButton = {
                TextButton(onClick = {
                    cardToDelete = null
                    actions.onDeleteCard(card.rows.map { it.id })
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { cardToDelete = null }) { Text("Keep") } }
        )
    }

    viewing?.let { m ->
        MediaViewerDialog(
            uri = m.uri,
            onDismiss = { viewing = null },
            onDelete = {
                viewing = null
                actions.onDeleteMedia(m.id)
            }
        )
    }

    // A card was added: bring it into view.
    var lastCount by remember { mutableIntStateOf(cards.size) }
    LaunchedEffect(cards.size) {
        if (cards.size > lastCount) pagerState.animateScrollToPage(cards.size - 1)
        lastCount = cards.size
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.lg, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            // The counter drifts and cross-fades with the swipe, like a top-bar title.
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.primary)) {
                SlidingPageTitle(
                    pageCount = pagerState.pageCount,
                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    title = { page -> if (page < cards.size) "${page + 1} / ${cards.size}" else "Add" },
                    endAligned = true
                )
            }
        }
        if (undoVisible) UndoStrip(onUndo = actions.onUndoDelete)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Space.lg),
            pageSpacing = Space.lg,
            verticalAlignment = Alignment.Top,
            key = { index ->
                val k: Any = cards.getOrNull(index)?.rows?.firstOrNull()?.id ?: "add-exercise"
                k
            }
        ) { page ->
            val card = cards.getOrNull(page)
            val scroll = rememberScrollState()

            // A set was added: scroll down to it.
            if (card != null) {
                var lastRows by remember { mutableIntStateOf(card.rows.size) }
                LaunchedEffect(card.rows.size) {
                    if (card.rows.size > lastRows) {
                        withFrameNanos { }
                        scroll.animateScrollTo(scroll.maxValue)
                    }
                    lastRows = card.rows.size
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = Space.lg, bottom = bottomPadding)
            ) {
                if (card != null) {
                    LoggerCard(
                        card = card,
                        scroll = scroll,
                        modifier = Modifier.fillMaxSize(),
                        depth = data.depth,
                        previousOf = data.previousOf,
                        focused = data.focused,
                        media = data.media,
                        env = env,
                        actions = actions,
                        onCamera = { rowId ->
                            mediaFor = rowId
                            mediaPicker.launch()
                        },
                        onViewMedia = { viewing = it },
                        onDeleteExercise = { cardToDelete = card }
                    )
                } else {
                    OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) { Text("Add exercise") }
                }
            }
        }
    }
}

/** "Set deleted" with Undo; the view model hides it after a few seconds. */
@Composable
private fun UndoStrip(onUndo: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(
            modifier = Modifier.padding(start = Space.lg, end = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Set deleted", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = TouchTarget)) {
                Text("Undo", color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

@Composable
private fun LoggerCard(
    card: SetCard,
    scroll: androidx.compose.foundation.ScrollState,
    modifier: Modifier,
    depth: Map<Long, Int>,
    previousOf: Map<Long, SetRow>,
    focused: Long?,
    media: Map<Long, List<SetMedia>>,
    env: LoggerEnv,
    actions: LoggerActions,
    onCamera: (rowId: Long) -> Unit,
    onViewMedia: (SetMedia) -> Unit,
    onDeleteExercise: () -> Unit
) {
    val first = card.rows.first()
    val exercise = card.exerciseId?.let { env.byId[it] }
    // Exactly one set is open; every other one is collapsed to a line.
    val completion = card.rows.associate { it.id to env.completion(it) }
    val openId = openRowId(card, focused) { completion[it.id] == SetCompletion.COMPLETE }
    // Connectors only depend on which rows exist, not on typed values.
    val shape = card.rows.map { it.id to it.parentId }
    val connectors = remember(shape) { connectorInfo(card.rows) }
    // Only the open set has input boxes, so the keyboard's Next key walks through that set alone.
    val openRow = card.rows.firstOrNull { it.id == openId }
    val fieldKeys = openRow?.let { row ->
        val type = row.exerciseId?.let { env.byId[it]?.type } ?: return@let emptyList()
        val layout = fieldLayout(type, env.showRpe)
        (listOf(layout.big) + layout.second).map { row.id to it }
    }.orEmpty()
    val focus = remember(fieldKeys) {
        val requesters = fieldKeys.map { FocusRequester() }
        val byRow = HashMap<Long, MutableMap<LogField, FieldFocus>>()
        fieldKeys.forEachIndexed { i, (rowId, field) ->
            byRow.getOrPut(rowId) { HashMap() }[field] = FieldFocus(requesters[i], requesters.getOrNull(i + 1))
        }
        byRow
    }
    // The card takes the whole page: the exercise on top, the sets scrolling in the middle, Add set and Delete
    // exercise pinned to the card's bottom.
    Card(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (exercise != null) MuscleBadge(exercise.primaryMuscle, exercise.photoPath)
                ExercisePicker(
                    selected = exercise,
                    exercises = env.exercises,
                    onPick = { actions.onPickCardExercise(first.id, it) },
                    modifier = Modifier.weight(1f)
                )
                if (card.exerciseId == null) {
                    IconButton(onClick = { actions.onDelete(first.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove card", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (card.exerciseId != null) {
                val labels = setLabels(card)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                card.rows.forEach { row ->
                    key(row.id) {
                        val rowCompletion = completion[row.id] ?: SetCompletion.EMPTY
                        val display = displayOf(row, openId, rowCompletion)
                        val rowType = row.exerciseId?.let { env.byId[it]?.type }
                        // The projection is worked out on its own; the open set's boxes and the
                        // collapsed line each decide how to show it.
                        val projection = if (rowType != null && (display == SetDisplay.OPEN || display == SetDisplay.UPCOMING)) {
                            projectSet(
                                row = row,
                                type = rowType,
                                previous = previousOf[row.id],
                                suggestion = env.suggestions[row.id],
                                earlier = earlierSetFor(row, card.rows),
                                targetsOn = env.showTargets
                            )
                        } else {
                            null
                        }
                        LoggerRow(
                            row = row,
                            display = display,
                            completion = rowCompletion,
                            projection = projection,
                            depth = depth[row.id] ?: 0,
                            label = labels[row.id].orEmpty(),
                            connector = connectors[row.id],
                            previous = previousOf[row.id],
                            suggestion = env.suggestions[row.id],
                            focus = focus[row.id].orEmpty(),
                            media = media[row.id].orEmpty(),
                            env = env,
                            actions = actions,
                            onCamera = { onCamera(row.id) },
                            onViewMedia = onViewMedia
                        )
                    }
                }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    OutlinedButton(onClick = { actions.onAddSet(first.id) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Add set", maxLines = 1)
                    }
                    OutlinedButton(onClick = onDeleteExercise, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Delete exercise", maxLines = 1, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoggerRow(
    row: SetRow,
    display: SetDisplay,
    completion: SetCompletion,
    projection: SetProjection?,
    depth: Int,
    label: String,
    connector: ConnectorInfo?,
    previous: SetRow?,
    suggestion: Suggestion?,
    focus: Map<LogField, FieldFocus>,
    media: List<SetMedia>,
    env: LoggerEnv,
    actions: LoggerActions,
    onCamera: () -> Unit,
    onViewMedia: (SetMedia) -> Unit
) {
    val exercise = row.exerciseId?.let { env.byId[it] }
    val open = display == SetDisplay.OPEN
    val lineColor = MaterialTheme.colorScheme.outline
    val nested = if (depth > 0 && connector != null) {
        val elbow = when {
            !open -> CollapsedHeight / 2
            row.kind == SetKind.SUPERSET -> 28.dp
            else -> TouchTarget / 2
        }
        Modifier.treeConnector(lineColor, Indent, connector, gap = 8.dp, elbowY = elbow)
    } else {
        Modifier
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Indent * depth)
            .then(nested)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        if (open) {
            OpenSetContent(row, completion, label, exercise, projection, previous, suggestion, focus, media, env, actions, onCamera, onViewMedia)
        } else {
            CollapsedSetLine(row, display, projection, label, exercise, media.size, env, onOpen = { actions.onOpen(row.id) })
        }
    }
}

/** The open set: its inputs (showing the projected value while empty), hints, "Previous:", camera and media. */
@Composable
private fun OpenSetContent(
    row: SetRow,
    completion: SetCompletion,
    label: String,
    exercise: Exercise?,
    projection: SetProjection?,
    previous: SetRow?,
    suggestion: Suggestion?,
    focus: Map<LogField, FieldFocus>,
    media: List<SetMedia>,
    env: LoggerEnv,
    actions: LoggerActions,
    onCamera: () -> Unit,
    onViewMedia: (SetMedia) -> Unit
) {
    if (row.kind == SetKind.SUPERSET) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (exercise != null) MuscleBadge(exercise.primaryMuscle, exercise.photoPath, size = 28.dp)
            ExercisePicker(
                selected = exercise,
                exercises = env.exercises,
                onPick = { actions.onPickRowExercise(row.id, it) },
                modifier = Modifier.weight(1f),
                label = "Superset exercise"
            )
        }
    }
    SetHeader(row, completion, label, media.lastOrNull(), actions, onCamera)
    if (exercise != null) {
        LoggerFields(row, exercise, projection, previous, suggestion, focus, env, actions)
        val prev = previous?.let { formatPreviousSet(exercise.type, it, env.showRpe) }
        if (previous != null && prev != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TouchTarget)
                    .clickable(onClickLabel = "Use previous values", role = Role.Button) {
                        actions.onFillPrevious(row.id, previous)
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Previous: $prev",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (media.isNotEmpty()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            media.forEach { m -> MediaThumb(m.uri, size = 56.dp, onClick = { onViewMedia(m) }) }
        }
    }
}

/**
 * A collapsed set: one tappable line. Completed and partial sets show what was entered; upcoming
 * sets show their projected values and a single "Projected" tablet. Tapping opens the set (and
 * collapses the one that was open).
 */
@Composable
private fun CollapsedSetLine(
    row: SetRow,
    display: SetDisplay,
    projection: SetProjection?,
    label: String,
    exercise: Exercise?,
    mediaCount: Int,
    env: LoggerEnv,
    onOpen: () -> Unit
) {
    val type = exercise?.type
    val upcoming = display == SetDisplay.UPCOMING
    val glimpse = when {
        type == null -> null
        upcoming -> projection?.let { collapsedValues(row, type, it) }?.takeIf { !it.isEmpty }?.let { projectionText(type, it) }
        else -> completedText(type, row, env.showRpe)
    } ?: "—"
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CollapsedHeight)
            .clickable(onClickLabel = "Open set", role = Role.Button, onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        CompletionIcon(
            when (display) {
                SetDisplay.COMPLETED -> SetCompletion.COMPLETE
                SetDisplay.PARTIAL -> SetCompletion.PARTIAL
                else -> SetCompletion.EMPTY
            }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            if (row.kind == SetKind.SUPERSET && exercise != null) {
                Text(
                    exercise.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            topSetSubtext(row)?.let { TopSetSubtext(it) }
        }
        if (mediaCount > 0) {
            Icon(
                Icons.Default.PhotoCamera,
                contentDescription = "$mediaCount photos or videos",
                tint = muted,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = glimpse,
            style = MaterialTheme.typography.bodyMedium,
            color = if (upcoming) muted else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f)
        )
        if (upcoming) ProjectedTablet()
    }
}

/**
 * Filled tick = every required value entered; hollow tick on a dashed ring = partly entered;
 * empty ring = nothing entered yet.
 */
@Composable
private fun CompletionIcon(completion: SetCompletion) {
    val size = Modifier.size(20.dp)
    when (completion) {
        SetCompletion.COMPLETE -> Icon(
            Icons.Default.CheckCircle,
            contentDescription = "Complete",
            tint = MaterialTheme.colorScheme.primary,
            modifier = size
        )
        SetCompletion.PARTIAL -> PartialTick(MaterialTheme.colorScheme.primary, size.semantics { contentDescription = "Partly entered" })
        SetCompletion.EMPTY -> Icon(
            Icons.Outlined.Circle,
            contentDescription = "Not started",
            tint = MaterialTheme.colorScheme.outline,
            modifier = size
        )
    }
}

/** A hollow tick inside a dashed circle. */
@Composable
private fun PartialTick(color: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.8.dp.toPx()
        val radius = size.minDimension / 2f - stroke
        val dash = (2f * Math.PI.toFloat() * radius) / 16f
        drawCircle(
            color = color,
            radius = radius,
            style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash * 0.6f, dash * 0.4f)))
        )
        val w = size.width
        val h = size.height
        val tick = Path().apply {
            moveTo(w * 0.30f, h * 0.52f)
            lineTo(w * 0.45f, h * 0.66f)
            lineTo(w * 0.71f, h * 0.38f)
        }
        drawPath(tick, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The single "Projected" pill on an upcoming set. */
@Composable
private fun ProjectedTablet() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            "Projected",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = Space.sm, vertical = 2.dp)
        )
    }
}

/** "Top set" under the caption: only for a set the user flagged explicitly. */
@Composable
private fun TopSetSubtext(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun LoggerFields(
    row: SetRow,
    exercise: Exercise,
    projection: SetProjection?,
    previous: SetRow?,
    suggestion: Suggestion?,
    focus: Map<LogField, FieldFocus>,
    env: LoggerEnv,
    actions: LoggerActions
) {
    val layout = fieldLayout(exercise.type, env.showRpe)
    val target = targetLabel(row, exercise.type, env.showTargets)
    val fillsField = suggestionField(exercise.type)
    // Hide the hint once the field already holds that value.
    val hint = suggestion?.takeIf { fillsField != null && fieldText(row, fillsField) != fieldText(applySuggestion(row, exercise, it), fillsField) }
    // What an empty box shows is chosen separately from the projection itself (a future setting).
    fun shown(field: LogField): String? = fieldDisplayText(field, env.emptyFieldDisplay, projection, previous)

    @Composable
    fun hintFor(field: LogField) {
        if (hint != null && fillsField == field) {
            Text(
                text = suggestionText(exercise.type, hint.fieldKg),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable { actions.onSuggest(row.id, hint) }
                    .padding(vertical = Space.xs)
            )
        }
    }

    hintFor(layout.big)
    LogInput(
        row, layout.big, fieldLabelWithTarget(layout.big, target), shown(layout.big),
        big = true, actions = actions, focus = focus[layout.big], modifier = Modifier.fillMaxWidth()
    )
    if (layout.second.isNotEmpty()) {
        Column {
            layout.second.forEach { hintFor(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                layout.second.forEach { f ->
                    LogInput(
                        row, f, fieldLabelWithTarget(f, target), shown(f),
                        big = false, actions = actions, focus = focus[f], modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** What the row would hold after tapping the hint (only used to decide whether to still show it). */
private fun applySuggestion(row: SetRow, exercise: Exercise, s: Suggestion): SetRow =
    com.ashrdev.aznd.domain.workout.applySuggestionTo(row, exercise.type, s.fieldKg)

/**
 * One input box. The label ("Weight kg") sits on the border; while the box is empty it shows
 * [displayWhenEmpty] greyed (the projected value by default). That text is display only: it is
 * never stored and never makes the set complete.
 * The user's text is kept locally while typing; only valid text is stored (invalid keeps the old
 * value, blank clears it). The text is replaced from the stored value only when that value
 * CHANGED from outside (a tapped suggestion) or when focus leaves the box.
 * The keyboard's action key goes to [FieldFocus.next]; on the set's last box it is Done, which
 * closes the keyboard and, once the set is complete, opens the next unfinished set.
 */
@Composable
private fun LogInput(
    row: SetRow,
    field: LogField,
    label: String,
    displayWhenEmpty: String?,
    big: Boolean,
    actions: LoggerActions,
    focus: FieldFocus?,
    modifier: Modifier
) {
    val stored = fieldText(row, field)
    var text by remember(row.id, field) { mutableStateOf(stored) }
    val latestStored by rememberUpdatedState(stored)
    LaunchedEffect(stored) {
        if (canonicalFieldText(field, text) != stored) text = stored
    }
    val whole = field == LogField.REPS || field == LogField.SECONDS
    val after = focus?.next
    val order = if (focus == null) {
        Modifier
    } else {
        Modifier
            .focusRequester(focus.requester)
            .focusProperties { if (after != null) next = after }
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            actions.onField(row.id, field, it)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal,
            imeAction = if (after != null) ImeAction.Next else ImeAction.Done
        ),
        keyboardActions = if (after != null) {
            KeyboardActions.Default
        } else {
            KeyboardActions(onDone = {
                defaultKeyboardAction(ImeAction.Done)
                actions.onAdvance(row.id)
            })
        },
        textStyle = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
        displayWhenEmpty = displayWhenEmpty,
        modifier = modifier.then(order).onFocusChanged { if (!it.isFocused) text = latestStored }
    )
}

/**
 * The open set's header: completion icon and caption, the camera (always there), the tick, then the tools — split (Superset /
 * Drop set), flag (Warm-up / Top set) and the hamburger menu (Duplicate / Delete) — behind a sideways arrow. The tools
 * start hidden.
 *
 * While they are hidden a tick sits at the end: hollow while the set is unchanged since it opened, filled once it was
 * changed and holds data (an edit also slides the tools away). Tapping either moves on to the next unfinished set.
 * Opening the tools with the arrow hides the tick.
 */
@Composable
private fun SetHeader(
    row: SetRow,
    completion: SetCompletion,
    label: String,
    latestMedia: SetMedia?,
    actions: LoggerActions,
    onCamera: () -> Unit
) {
    // What the set held when it opened; a change is any difference from it.
    val atOpen = remember(row.id) { listOf(row.weightKg, row.reps, row.durationSec, row.rpe) }
    val now = listOf(row.weightKg, row.reps, row.durationSec, row.rpe)
    val changed = now != atOpen
    val hasData = completion != SetCompletion.EMPTY
    var toolsOpen by remember(row.id) { mutableStateOf(false) }
    LaunchedEffect(now) {
        if (changed && hasData) toolsOpen = false
    }
    val filledTick = changed && hasData

    Row(verticalAlignment = Alignment.CenterVertically) {
        CompletionIcon(completion)
        Spacer(modifier = Modifier.width(Space.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            topSetSubtext(row)?.let { TopSetSubtext(it) }
        }
        // Only the open set has a camera: photos / videos go to this set (and the workout's pool).
        CameraButton(latestMedia?.uri, onCamera)
        // The tick sits between the camera and the tools' arrow (shown only while the tools are hidden).
        // Its width grows and shrinks with it, so the camera glides aside instead of jumping when the tick goes.
        AnimatedVisibility(
            visible = !toolsOpen,
            enter = expandHorizontally(expandFrom = Alignment.Start) + scaleIn() + fadeIn(),
            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + scaleOut() + fadeOut()
        ) {
            IconButton(onClick = { actions.onNext(row.id) }, modifier = Modifier.size(TouchTarget)) {
                val primary = MaterialTheme.colorScheme.primary
                Crossfade(targetState = filledTick, label = "setTick") { filled ->
                    Icon(
                        Icons.Default.Check,
                        contentDescription = if (filled) "Done, next set" else "Next set",
                        tint = if (filled) MaterialTheme.colorScheme.onPrimary else primary,
                        modifier = Modifier
                            .size(32.dp)
                            .then(
                                if (filled) Modifier.background(primary, CircleShape)
                                else Modifier.border(2.dp, primary, CircleShape)
                            )
                            .padding(4.dp)
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = toolsOpen,
            enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
            exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SplitMenu(
                    onSuperset = { actions.onSuperset(row.id) },
                    onDrop = { actions.onDrop(row.id) }
                )
                // Drop sets belong to the set above them and carry no flag of their own.
                if (row.kind != SetKind.DROP) FlagMenu(current = row.tag, onTag = { actions.onTag(row.id, it) })
                SetMenu(
                    onDuplicate = { actions.onDuplicate(row.id) },
                    onDelete = { actions.onDelete(row.id) }
                )
            }
        }
        IconButton(onClick = { toolsOpen = !toolsOpen }, modifier = Modifier.size(TouchTarget)) {
            Icon(
                if (toolsOpen) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = if (toolsOpen) "Hide set tools" else "Show set tools"
            )
        }
    }
}

/**
 * The open set's camera. With no media yet it is a plain camera button. Once the set has a photo or video, the newest
 * one shows as a small square thumbnail (rounded like the theme's buttons) with the camera tilted sideways, peeking
 * out from behind its corner. Either way a tap adds another photo or video.
 */
@Composable
private fun CameraButton(latestUri: String?, onCamera: () -> Unit) {
    if (latestUri == null) {
        IconButton(onClick = onCamera, modifier = Modifier.size(TouchTarget)) {
            Icon(Icons.Default.AddAPhoto, contentDescription = "Add photo or video to this set")
        }
        return
    }
    val shape = LocalAzndStyle.current.buttonShape
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .clickable(onClickLabel = "Add photo or video to this set", role = Role.Button, onClick = onCamera),
        contentAlignment = Alignment.Center
    ) {
        // Behind: the camera, turned on its side, its top edge showing past the thumbnail's top-right corner.
        Icon(
            Icons.Default.PhotoCamera,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(22.dp)
                .offset(x = 11.dp, y = (-10).dp)
                .rotate(-30f)
        )
        // In front: the newest photo / video of the set (a video shows its first frame with a small play mark).
        Box(modifier = Modifier.offset(x = (-3).dp, y = 3.dp)) {
            MediaThumb(
                uri = latestUri,
                size = 30.dp,
                shape = shape,
                onClick = onCamera,
                modifier = Modifier.semantics { contentDescription = "Add photo or video to this set" }
            )
        }
    }
}

/** Tree-split button: turn the set into a superset pair, or add a drop set under it. */
@Composable
private fun SplitMenu(onSuperset: () -> Unit, onDrop: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(TouchTarget)) {
            Icon(Icons.Default.AccountTree, contentDescription = "Superset or drop set")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Superset") }, onClick = { open = false; onSuperset() })
            DropdownMenuItem(text = { Text("Drop set") }, onClick = { open = false; onDrop() })
        }
    }
}

/** Flag button: Warm-up or Top set (filled and tinted while the set carries one). */
@Composable
private fun FlagMenu(current: SetTag?, onTag: (SetTag?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(TouchTarget)) {
            Icon(
                if (current != null) Icons.Default.Flag else Icons.Outlined.Flag,
                contentDescription = current?.let { "Flag: ${it.label}" } ?: "Flag as warm-up or top set",
                tint = if (current != null) MaterialTheme.colorScheme.primary else LocalContentColor.current
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SetTagMenuItems(current = current, divider = false, onTag = { open = false; onTag(it) })
        }
    }
}

/** Hamburger menu: Duplicate and Delete. */
@Composable
private fun SetMenu(onDuplicate: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(TouchTarget)) {
            Icon(Icons.Default.Menu, contentDescription = "More")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Duplicate") },
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                onClick = { open = false; onDuplicate() }
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = { open = false; onDelete() }
            )
        }
    }
}
