package com.ashrdev.aznd.ui.workout.session

import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.common.ThemedMenu
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.foundation.layout.BoxScope
import com.ashrdev.aznd.ui.common.CappedFont
import com.ashrdev.aznd.ui.common.currentFontScale
import com.ashrdev.aznd.ui.common.isLargeText
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.ashrdev.aznd.ui.components.Button
import kotlin.math.roundToInt
import androidx.compose.animation.expandHorizontally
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.filled.Timer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.produceState
import com.ashrdev.aznd.domain.workout.formatRest
import com.ashrdev.aznd.domain.workout.hasRestSlot
import com.ashrdev.aznd.domain.workout.restSecOf
import kotlinx.coroutines.delay
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.layout
import com.ashrdev.aznd.ui.theme.InnerCard
import com.ashrdev.aznd.ui.theme.cornerFor
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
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
import com.ashrdev.aznd.ui.common.MediaGalleryDialog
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
import com.ashrdev.aznd.ui.workout.treeConnector
import com.ashrdev.aznd.ui.common.ExpandMotion
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation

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
    val media: Map<Long, List<SetMedia>> = emptyMap(),
    /** The running rest (LoggerViewModel.rest), shown on the strip under its set. */
    val rest: RestTimer? = null,
    /** Rest after a set that has none of its own (WorkoutSettings.defaultRestSec). */
    val defaultRestSec: Int = 90,
    /** A rest is running and no set was opened since: all sets collapsed (LoggerViewModel.restHold). */
    val restHold: Boolean = false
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
    /** The bar button on the workout's very last set: opens the Finish summary (as the bottom bar's Finish does). */
    onFinish: () -> Unit = {},
    undoVisible: Boolean = false
) {
    val cards = data.cards
    val env = data.env
    var cardToDelete by remember { mutableStateOf<SetCard?>(null) }
    // The set whose photos / videos are open in the viewer, and which one it opened on.
    var viewing by remember { mutableStateOf<Pair<Long, Int>?>(null) }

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

    viewing?.let { (setId, start) ->
        val list = data.media[setId].orEmpty()
        if (list.isEmpty()) {
            viewing = null
        } else {
            MediaGalleryDialog(
                uris = list.map { it.uri },
                start = start,
                onDismiss = { viewing = null },
                onDelete = { index ->
                    list.getOrNull(index)?.let { actions.onDeleteMedia(it.id) }
                    // The last one gone: nothing left to show.
                    if (list.size <= 1) viewing = null
                },
                onAdd = {
                    viewing = null
                    mediaFor = setId
                    mediaPicker.launch()
                }
            )
        }
    }

    // A card was added: bring it into view.
    var lastCount by remember { mutableIntStateOf(cards.size) }
    LaunchedEffect(cards.size) {
        if (cards.size > lastCount) pagerState.animateScrollToPage(cards.size - 1)
        lastCount = cards.size
    }

    Column(modifier = modifier) {
        // The workout's progress: a segment per exercise, filled by its complete sets, with the card in view outlined.
        val parts = remember(cards, env) {
            cards.map { c -> WorkoutPart(c.rows.size, c.rows.count { env.completion(it) == SetCompletion.COMPLETE }) }
        }
        val setsDone = parts.sumOf { it.done }
        val setsTotal = parts.sumOf { it.sets }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Space.lg, end = Space.lg, top = Space.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$setsDone of $setsTotal sets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                // The counter drifts and cross-fades with the swipe, like a top-bar title.
                SlidingPageTitle(
                    pageCount = pagerState.pageCount,
                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    title = { page -> if (page < cards.size) "${page + 1} / ${cards.size}" else "Add" },
                    endAligned = true,
                    labelStyle = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.primary)
                )
            }
            WorkoutProgressBar(
                parts = parts,
                position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                modifier = Modifier.padding(top = Space.xs)
            )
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

            // A wide window keeps the card at a readable width, centred.
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(top = Space.sm, bottom = bottomPadding)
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
                        rest = data.rest,
                        defaultRestSec = data.defaultRestSec,
                        restHold = data.restHold,
                        env = env,
                        actions = actions,
                        onCamera = { rowId ->
                            mediaFor = rowId
                            mediaPicker.launch()
                        },
                        onViewMedia = { m ->
                            val list = data.media[m.setId].orEmpty()
                            viewing = m.setId to list.indexOfFirst { it.id == m.id }.coerceAtLeast(0)
                        },
                        onDeleteExercise = { cardToDelete = card },
                        isLastCard = page == cards.lastIndex,
                        onFinish = onFinish
                    )
                } else {
                    OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) { Text("Add exercise") }
                }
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
    rest: RestTimer?,
    defaultRestSec: Int,
    restHold: Boolean,
    env: LoggerEnv,
    actions: LoggerActions,
    onCamera: (rowId: Long) -> Unit,
    onViewMedia: (SetMedia) -> Unit,
    onDeleteExercise: () -> Unit,
    isLastCard: Boolean = false,
    onFinish: () -> Unit = {}
) {
    val first = card.rows.first()
    val exercise = card.exerciseId?.let { env.byId[it] }
    // Exactly one set is open; every other one is collapsed to a line.
    val completion = card.rows.associate { it.id to env.completion(it) }
    // The set that is up next. While a rest runs it stays collapsed with all the others, and opens when the rest is over.
    val nextId = openRowId(card, focused) { completion[it.id] == SetCompletion.COMPLETE }
    // Held collapsed: the rest after one of this card's sets, or the one carried over from the previous exercise.
    val restingHere = restHold && rest != null &&
        (card.rows.any { it.id == rest.rowId } || rest.nextHeadId == card.rows.first().id)
    val openId = if (restingHere) null else nextId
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
        val big = com.ashrdev.aznd.ui.common.isLargeText()
        Column(modifier = Modifier.fillMaxSize().padding(if (big) Space.md else Space.lg), verticalArrangement = Arrangement.spacedBy(if (big) Space.sm else Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                com.ashrdev.aznd.ui.workout.exercise.ExerciseHeaderPicker(
                    selected = exercise,
                    exercises = env.exercises,
                    onPick = { actions.onPickCardExercise(first.id, it) },
                    modifier = Modifier.weight(1f),
                    showMuscles = !big,
                    showSwap = !big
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
                    verticalArrangement = Arrangement.spacedBy(Space.sm)
                ) {
                // Every set has its own tile; superset partners and drop sets sit indented under their set, joined to it
                // by a line. The rest goes under the open set's group.
                val groups = setGroups(card.rows)
                // A running rest of this exercise: it belongs to the set just done (one that follows an exercise's last
                // set is shown on the next exercise's card instead, see carried).
                val runningHere = rest?.takeIf { r -> r.nextHeadId == null && card.rows.any { it.id == r.rowId } }
                // The rest after the previous exercise's last set: counted down here, above this card's first set.
                val carried = rest?.takeIf { r -> r.nextHeadId != null && r.nextHeadId == card.rows.first().id }
                if (carried != null) {
                    RestStrip(
                        sec = carried.totalSec,
                        running = carried,
                        onSave = {},
                        onAdjust = actions.onRestAdjust,
                        onSkip = actions.onRestSkip
                    )
                }
                // One rest shows per card. Running: right under the set that was just done, so it sits between that
                // set and the next one. Idle: under the set that is up next (under the last tile once all are done).
                val restGroup = if (runningHere != null) {
                    groups.indexOfFirst { g -> g.any { it.value.id == runningHere.rowId } }
                } else {
                    groups.indexOfFirst { g -> g.any { it.value.id == nextId } }
                }.let { if (it < 0) groups.lastIndex else it }
                groups.forEachIndexed { groupIndex, group ->
                    val head = group.first().value
                    key(head.id) {
                        run {
                            group.forEach { (rowIndex, row) ->
                                key(row.id) {
                                    val restSlot = hasRestSlot(card.rows, rowIndex)
                                    val restSec = if (restSlot) restSecOf(row, defaultRestSec) else 0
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
                                    // The bar's main button: Finish on the workout's very last set, Skip on a set with
                                    // partial or no data, Done otherwise.
                                    val barAction = when {
                                        isLastCard && row.id == card.rows.last().id -> BarAction.FINISH
                                        rowCompletion != SetCompletion.COMPLETE -> BarAction.SKIP
                                        else -> BarAction.DONE
                                    }
                                    LoggerRow(
                                        row = row,
                                        display = display,
                                        barAction = barAction,
                                        onFinish = onFinish,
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
                                        onViewMedia = onViewMedia,
                                        // Deleted rest: the set's hamburger menu offers it again.
                                        onAddRest = if (restSlot && restSec == 0) ({ actions.onRest(row.id, null) }) else null
                                    )
                                }
                            }
                        }
                        // (Not while the carried-over rest counts down at the top: one rest per card.)
                        if (groupIndex == restGroup && carried == null) {
                            // Idle: the open group's own rest (its last set has the slot, see hasRestSlot), to see or change.
                            val (lastIndex, last) = group.last()
                            val restSec = if (hasRestSlot(card.rows, lastIndex)) restSecOf(last, defaultRestSec) else 0
                            RestStrip(
                                sec = restSec,
                                running = runningHere,
                                onSave = { actions.onRest(last.id, it) },
                                onAdjust = actions.onRestAdjust,
                                onSkip = actions.onRestSkip
                            )
                        }
                    }
                }
                }
                // Add set, with the rarely wanted Delete exercise tucked behind a menu.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    OutlinedButton(onClick = { actions.onAddSet(first.id) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Add set", maxLines = 1)
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Exercise options") }
                        com.ashrdev.aznd.ui.common.ThemedMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete exercise", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; onDeleteExercise() }
                            )
                        }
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
    barAction: BarAction,
    onFinish: () -> Unit,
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
    onViewMedia: (SetMedia) -> Unit,
    onAddRest: (() -> Unit)?
) {
    val exercise = row.exerciseId?.let { env.byId[it] }
    val open = display == SetDisplay.OPEN
    val lineColor = MaterialTheme.colorScheme.outline
    // A nested set's tile is indented, and a line runs from its parent's tile into the middle of its header.
    val nested = if (depth > 0 && connector != null) {
        val elbow = when {
            !open -> CollapsedHeight / 2
            row.kind == SetKind.SUPERSET -> Space.md + 28.dp
            else -> Space.md + StatusSize / 2
        }
        Modifier.treeConnector(lineColor, Indent, connector, gap = Space.sm, elbowY = elbow)
    } else {
        Modifier
    }
    SetTile(
        open = open,
        modifier = Modifier
            .padding(start = Indent * depth)
            .then(nested)
    ) {
        if (open) {
            OpenSetContent(row, completion, label, exercise, projection, previous, suggestion, focus, media, env, actions, onCamera, onViewMedia, onAddRest, barAction, onFinish)
        } else {
            CollapsedSetLine(row, display, projection, label, exercise, media.size, env, onOpen = { actions.onOpen(row.id) })
        }
    }
}

/**
 * The open set: caption, its inputs (showing the projected value while empty, the weight suggestion inside its box),
 * "Previous:", then camera | Done | tools, the tools opening a chin with Branch, Flag, Duplicate and Delete.
 */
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
    onViewMedia: (SetMedia) -> Unit,
    onAddRest: (() -> Unit)?,
    barAction: BarAction = BarAction.DONE,
    onFinish: () -> Unit = {}
) {
    if (row.kind == SetKind.SUPERSET) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            com.ashrdev.aznd.ui.workout.exercise.ExerciseHeaderPicker(
                selected = exercise,
                exercises = env.exercises,
                onPick = { actions.onPickRowExercise(row.id, it) },
                modifier = Modifier.weight(1f),
                badgeSize = 28.dp,
                showMuscles = false
            )
        }
    }
    val prev = if (exercise != null) previous?.let { formatPreviousSet(exercise.type, it, env.showRpe) } else null
    SetHeader(row, completion, label, previous = if (previous != null && prev != null) prev else null, onUsePrevious = { previous?.let { actions.onFillPrevious(row.id, it) } })
    if (exercise != null) {
        LoggerFields(row, exercise, projection, previous, suggestion, focus, env, actions)
    }
    // Bottom row: camera (small, left), Done (the rest of the width), and the set's tools behind a small square
    // on the right that drops out a chin under the row.
    var chin by remember(row.id) { mutableStateOf(false) }
    // One solid bar: rounded only at its two outer ends, square where the three parts meet, thin dividers between.
    val corner = LocalAzndStyle.current.buttonCorner.dp
    val onBar = MaterialTheme.colorScheme.onPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TouchTarget)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.primary),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides onBar) {
            CameraButton(media.lastOrNull()?.uri, onCamera, onView = { media.lastOrNull()?.let(onViewMedia) })
            BarDivider(onBar)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClickLabel = barAction.clickLabel, role = Role.Button) {
                        when (barAction) {
                            BarAction.DONE -> actions.onNext(row.id)
                            BarAction.SKIP -> actions.onSkipSet(row.id)
                            BarAction.FINISH -> onFinish()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(barAction.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(Space.sm))
                Text(barAction.label, style = MaterialTheme.typography.labelLarge, color = onBar, maxLines = 1)
            }
            BarDivider(onBar)
            val turn = rememberChevronRotation(chin)
            BarSegment(onClick = { chin = !chin }) {
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = if (chin) "Hide set tools" else "Show set tools",
                    modifier = Modifier.rotate(turn)
                )
            }
        }
    }
    // No animated visibility here: the tile (SetTile) already animates its own size with the shared motion, and a second
    // size animation inside it would fight that one.
    if (chin) {
        SetChin(
            row = row,
            onSuperset = { actions.onSuperset(row.id) },
            onDrop = { actions.onDrop(row.id) },
            onTag = { actions.onTag(row.id, it) },
            onDuplicate = { actions.onDuplicate(row.id) },
            onDelete = { actions.onDelete(row.id) },
            onAddRest = onAddRest
        )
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
            if (upcoming && isLargeText()) ProjectedTablet()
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
            maxLines = 3,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f)
        )
        if (upcoming && !isLargeText()) ProjectedTablet()
    }
}

/** Width of the status circle column; the rest strip's timer icon sits in a box this wide so labels line up. */
private val StatusSize = 20.dp

/**
 * How much of a set is entered, as an 18 dp circle inside a 20 dp box (all three share the same outer edge):
 * filled primary disc = every required value; ring of 10 round primary dots with a 5 dp primary dot in the middle =
 * partly; plain 2 dp primary ring = not touched yet.
 */
@Composable
private fun CompletionIcon(completion: SetCompletion) {
    val primary = MaterialTheme.colorScheme.primary
    val label = when (completion) {
        SetCompletion.COMPLETE -> "Complete"
        SetCompletion.PARTIAL -> "Partly entered"
        SetCompletion.EMPTY -> "Not started"
    }
    Spacer(
        modifier = Modifier
            .size(StatusSize)
            .semantics { contentDescription = label }
            .drawWithCache {
                val stroke = 2.dp.toPx()
                // Outer edge 1 dp inside the box so the anti-aliased rim never clips.
                val outer = size.minDimension / 2f - 1.dp.toPx()
                val ring = outer - stroke / 2f
                // Zero-length dashes with round caps draw as dots: 10 dots of 2 dp with ~3 dp gaps at this size.
                val period = (2f * kotlin.math.PI.toFloat() * ring) / 10f
                val dotted = Stroke(
                    width = stroke,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, period - 0.01f))
                )
                val solid = Stroke(width = stroke)
                val centreDot = 2.dp.toPx()
                onDrawBehind {
                    when (completion) {
                        SetCompletion.COMPLETE -> drawCircle(primary, radius = outer)
                        SetCompletion.PARTIAL -> {
                            drawCircle(primary, radius = ring, style = dotted)
                            drawCircle(primary, radius = centreDot)
                        }
                        // Same primary colour as the filled and partial circles: only the fill tells them apart.
                        SetCompletion.EMPTY -> drawCircle(primary, radius = ring, style = solid)
                    }
                }
            }
    )
}

/**
 * The rest, shown only under the open set's tile. Idle: "Rest 1:30" centred (tap to change or delete it; nothing when
 * this set has no rest, [sec] 0). Running (after Done): a centred countdown that grows in, with a smooth bar and
 * −15s / +15s / Skip under it, on a soft band as wide as the tiles.
 */
@Composable
private fun RestStrip(
    sec: Int,
    running: RestTimer?,
    onSave: (Int?) -> Unit,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        RestEditDialog(
            sec = sec,
            onSave = {
                editing = false
                onSave(it)
            },
            onDelete = {
                editing = false
                onSave(0)
            },
            onDismiss = { editing = false }
        )
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val tnum = "tnum"
    Column(modifier = Modifier.fillMaxWidth()) {
        ExpandableContent(expanded = running == null && sec > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TouchTarget)
                    .clickable(onClickLabel = "Change rest", role = Role.Button) { editing = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Timer, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(Space.sm))
                Text(
                    "Rest ${formatRest(sec)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = tnum),
                    color = muted
                )
            }
        }
        // Done pressed: the countdown grows in from the middle.
        ExpandableContent(expanded = running != null) {
            // The last timer is kept while the band animates out, so it does not go blank mid-exit.
            val kept = remember { arrayOfNulls<RestTimer>(1) }
            if (running != null) kept[0] = running
            kept[0]?.let { t -> RunningRest(t, onAdjust, onSkip) }
        }
    }
}

/** The running rest's band: "Rest", the centred countdown, a smooth bar, and −15s / +15s / Skip. */
@Composable
private fun RunningRest(t: RestTimer, onAdjust: (Int) -> Unit, onSkip: () -> Unit) {
    val tnum = "tnum"
    val left = rememberRestLeft(t)
    val progress by animateFloatAsState(
        (left.toFloat() / t.totalSec.coerceAtLeast(1)).coerceIn(0f, 1f),
        tween(1000, easing = LinearEasing),
        label = "restProgress"
    )
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(tileCorner()),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(
            modifier = Modifier.padding(Space.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            Text("Rest", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
            Text(
                formatRest(left),
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = tnum),
                color = MaterialTheme.colorScheme.primary
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface,
                strokeCap = StrokeCap.Round
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { onAdjust(-15) }, modifier = Modifier.heightIn(min = TouchTarget)) { Text("−15s") }
                TextButton(onClick = { onAdjust(15) }, modifier = Modifier.heightIn(min = TouchTarget)) { Text("+15s") }
                TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = TouchTarget)) { Text("Skip") }
            }
        }
    }
}

/** Seconds left on [t], ticking (rounded up, so it reads 0:01 until the very end). */
@Composable
internal fun rememberRestLeft(t: RestTimer): Int {
    val left by produceState(initialValue = restLeft(t), t) {
        while (true) {
            value = restLeft(t)
            if (value <= 0) break
            delay(200)
        }
    }
    return left
}

internal fun restLeft(t: RestTimer): Int =
    ((t.endsAt - nowMillis() + 999) / 1000).toInt().coerceAtLeast(0)

/** Change a set's rest: quick picks or minutes and seconds; Delete removes the rest after this set. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun RestEditDialog(sec: Int, onSave: (Int) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var minutes by remember { mutableStateOf((sec / 60).toString()) }
    var seconds by remember { mutableStateOf((sec % 60).toString()) }
    val total = (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rest after this set") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                // Quick picks: two even rows of three, all visible (no hidden sideways scroll).
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(listOf(30, 60, 90), listOf(120, 180, 300)).forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            line.forEach { s ->
                                FilterChip(
                                    selected = total == s,
                                    onClick = {
                                        minutes = (s / 60).toString()
                                        seconds = (s % 60).toString()
                                    },
                                    label = {
                                        Text(
                                            formatRest(s),
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                // Custom value, read like the clock it makes: [ Min ] : [ Sec ].
                val fieldStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { minutes = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        singleLine = true,
                        textStyle = fieldStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        ":",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Nudged down to the boxes' text line (the label on the border sits above it).
                        modifier = Modifier.padding(start = Space.sm, end = Space.sm, top = Space.xs)
                    )
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                        label = { Text("Sec") },
                        singleLine = true,
                        textStyle = fieldStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                // Destructive and separate from Save / Cancel; no start padding so the icon lines up with the fields.
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(start = 0.dp, top = Space.sm, end = Space.md, bottom = Space.sm),
                    modifier = Modifier.heightIn(min = TouchTarget)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(Space.sm))
                    Text("Delete rest timer", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (total > 0) onSave(total) else onDelete() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The single "Projected" pill on an upcoming set. */
@Composable
private fun ProjectedTablet() {
    // Outlined, not filled: it is on every upcoming set, so it stays quiet.
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            "Projected",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xs)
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
    // What an empty box shows is chosen separately from the projection itself (a future setting).
    fun shown(field: LogField): String? = fieldDisplayText(field, env.emptyFieldDisplay, projection, previous)

    // All boxes in one row (the main one a little wider), so the open set stays short with the keyboard up.
    val fields = listOf(layout.big) + layout.second
    // At a large font the boxes wrap onto a second line instead of squeezing the numbers: as many per line as keep [minBox] of
    // room for their digits (Material's own field insists on 280 dp, so a FlowRow cannot decide this).
    val minBox = (68 + 40 * (currentFontScale() - 1f)).coerceAtLeast(60f).dp
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = Space.sm
        val perLine = ((maxWidth + gap) / (minBox + gap)).toInt().coerceIn(1, fields.size)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            fields.chunked(perLine).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
                    line.forEach { f ->
                        // Equal widths, same text size and the label always on the border: the boxes line up exactly.
                        // No suggest button: the expected value (the suggestion first, see projectSet) shows greyed in the empty box.
                        LogInput(
                            row, f, fieldLabelWithTarget(f, target), shown(f) ?: "",
                            big = f == layout.big, actions = actions, focus = focus[f], modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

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
    modifier: Modifier,
    trailing: (@Composable () -> Unit)? = null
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
        label = { CappedFont(1.0f) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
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
        textStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        trailingIcon = trailing,
        displayWhenEmpty = displayWhenEmpty,
        modifier = modifier.then(order).onFocusChanged { if (!it.isFocused) text = latestStored }
    )
}

/** The open set's caption: status circle, label, and "Top set" under it when flagged. */
@Composable
private fun SetHeader(row: SetRow, completion: SetCompletion, label: String, previous: String? = null, onUsePrevious: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = TouchTarget)) {
        CompletionIcon(completion)
        Spacer(modifier = Modifier.width(Space.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            topSetSubtext(row)?.let { TopSetSubtext(it) }
        }
        // The last time's numbers, tucked into the caption row: a tap fills them in.
        if (previous != null) {
            Text(
                text = "Prev: $previous",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1.6f)
                    .heightIn(min = TouchTarget)
                    .clickable(onClickLabel = "Use previous values", role = Role.Button, onClick = onUsePrevious)
                    .wrapContentHeight(Alignment.CenterVertically)
            )
        }
    }
}

/**
 * The open set's camera, the bar's left square. With no media yet it is a plain camera; once the set has a photo or
 * video, the newest one fills most of the square with the camera tilted and tucked behind it, only its corner showing.
 * Then a tap shows the set's photos and videos (more can be added from there).
 */
@Composable
private fun CameraButton(latestUri: String?, onCamera: () -> Unit, onView: () -> Unit) {
    if (latestUri == null) {
        BarSegment(onClick = onCamera) {
            Icon(Icons.Default.AddAPhoto, contentDescription = "Add photo or video to this set")
        }
        return
    }
    BarSegment(onClick = onView, label = "Show this set's photos and videos") {
        Icon(
            Icons.Default.PhotoCamera,
            contentDescription = null,
            modifier = Modifier
                .size(16.dp)
                .offset(x = 12.dp, y = (-12).dp)
                .rotate(-30f)
        )
        MediaThumb(
            uri = latestUri,
            size = 32.dp,
            shape = RoundedCornerShape(Space.xs),
            onClick = onView,
            modifier = Modifier.semantics { contentDescription = "Show this set's photos and videos" }
        )
    }
}

/** A 48 dp square part of the open set's bar (camera, tools); it takes the bar's colours. */
@Composable
private fun BarSegment(onClick: () -> Unit, label: String? = null, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** The thin line between two parts of the bar. */
@Composable
private fun BarDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .padding(vertical = Space.md)
            .background(color.copy(alpha = 0.4f))
    )
}

/**
 * The chin under the open set's bottom row: Branch (superset / drop set), Flag (warm-up / top set; not on drop sets),
 * Duplicate, Delete, and Add rest when this set's rest was deleted. Each is an icon over a short label.
 */
@Composable
private fun SetChin(
    row: SetRow,
    onSuperset: () -> Unit,
    onDrop: () -> Unit,
    onTag: (SetTag?) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onAddRest: (() -> Unit)?
) {
    val ink = LocalContentColor.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tileCorner()))
            .background(ink.copy(alpha = 0.05f))
            .padding(Space.xs)
    ) {
        ChinMenuButton(Icons.Default.AccountTree, "Branch") { close ->
            DropdownMenuItem(text = { Text("Superset") }, onClick = { close(); onSuperset() })
            DropdownMenuItem(text = { Text("Drop set") }, onClick = { close(); onDrop() })
        }
        if (row.kind != SetKind.DROP) {
            ChinMenuButton(
                if (row.tag != null) Icons.Default.Flag else Icons.Outlined.Flag,
                row.tag?.label ?: "Flag",
                tint = if (row.tag != null) MaterialTheme.colorScheme.primary else ink
            ) { close ->
                SetTagMenuItems(current = row.tag, divider = false, onTag = { close(); onTag(it) })
            }
        }
        ChinButton(Icons.Default.ContentCopy, "Duplicate", onClick = onDuplicate)
        ChinButton(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.error, onClick = onDelete)
        if (onAddRest != null) ChinButton(Icons.Default.Timer, "Add rest", onClick = onAddRest)
    }
}

@Composable
private fun RowScope.ChinButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = LocalContentColor.current,
    onClick: () -> Unit
) {
    ChinItem(icon, label, tint, Modifier.weight(1f), onClick)
}

/** A chin button that opens a small menu ([items] gets a close function). */
@Composable
private fun RowScope.ChinMenuButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = LocalContentColor.current,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = Modifier.weight(1f)) {
        ChinItem(icon, label, tint, Modifier.fillMaxWidth()) { open = true }
        ThemedMenu(expanded = open, onDismissRequest = { open = false }) {
            items { open = false }
        }
    }
}

@Composable
private fun ChinItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(tileCorner()))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        CappedFont(1.1f) { Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** A card's rows split into set groups (a top-level set with its superset partner / drop sets), each with its index. */
private fun setGroups(rows: List<SetRow>): List<List<IndexedValue<SetRow>>> {
    val out = ArrayList<MutableList<IndexedValue<SetRow>>>()
    rows.withIndex().forEach { iv ->
        if (iv.value.parentId == null || out.isEmpty()) out += mutableListOf(iv) else out.last() += iv
    }
    return out
}

/**
 * The corner of the set tiles inside the exercise card: the card's corner less its padding, but never under a third
 * of it, on the 4 dp grid and at least 4 dp (12 dp card corner gives 4 dp; 32 gives 16).
 */
@Composable
private fun tileCorner(): Dp {
    val az = LocalAzndStyle.current
    return az.innerCard.cornerFor(az.cardCorner)
}

/**
 * One set's tile: an [InnerCard] in the theme's inner-card look (by default a light wash of the content colour, so it
 * shows on every theme). The tile holding the open set is a little stronger and edged in the primary colour. It grows
 * and shrinks with the shared expand motion when a set opens or closes.
 */
@Composable
private fun SetTile(open: Boolean, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val edge by animateColorAsState(
        if (open) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color.Transparent,
        tween(TILE_MS),
        label = "tileEdge"
    )
    val shape = RoundedCornerShape(tileCorner())
    InnerCard(
        open = open,
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(ExpandMotion.floatSpec())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, edge, shape)
                .padding(horizontal = Space.md, vertical = if (open) (if (com.ashrdev.aznd.ui.common.isLargeText()) Space.sm else Space.md) else 0.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            content = content
        )
    }
}

private const val TILE_MS = 220

/**
 * What the open set's bar does in the middle: DONE (all data in: on to the next set, the rest starts), SKIP (partial or
 * no data: on to the next set, no rest), FINISH (the workout's very last set: opens the Finish summary).
 */
private enum class BarAction(val label: String, val clickLabel: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    DONE("Done", "Done, next set", Icons.Default.Check),
    SKIP("Skip", "Skip to the next set", Icons.Default.SkipNext),
    FINISH("Finish", "Finish the workout", Icons.Default.DoneAll)
}
