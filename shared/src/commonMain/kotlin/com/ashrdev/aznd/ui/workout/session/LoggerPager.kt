package com.ashrdev.aznd.ui.workout.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.data.workout.SetMedia
import com.ashrdev.aznd.domain.workout.ExerciseMeta
import com.ashrdev.aznd.domain.workout.EmptyFieldDisplay
import com.ashrdev.aznd.domain.workout.SessionHistory
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetCompletion
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.Suggestion
import com.ashrdev.aznd.domain.workout.completionOf
import com.ashrdev.aznd.ui.common.MediaGalleryDialog
import com.ashrdev.aznd.ui.common.isLargeDevice
import com.ashrdev.aznd.ui.common.rememberMediaPicker
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.launch

private val TouchTarget = 48.dp

/**
 * What does not change while typing. One instance is shared by every page, so a page whose own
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
    val emptyFieldDisplay: EmptyFieldDisplay = EmptyFieldDisplay.PROJECTED,
    /** Exercises already in this workout (the superset popup lists them first). */
    val workoutExerciseIds: Set<Long> = emptySet()
) {
    val metaOf: (Long) -> ExerciseMeta? = { id -> meta[id] }

    /** A set is complete once its weight and reps (or seconds) are in; RPE is an optional column of the table. */
    fun completion(row: SetRow): SetCompletion {
        val type = row.exerciseId?.let { byId[it]?.type } ?: return SetCompletion.EMPTY
        return completionOf(row, type, rpeOn = false)
    }
}

/** Everything the pages need; bundled so the stateless composables stay readable. */
class LoggerData(
    val rows: List<SetRow>,
    val cards: List<SetCard>,
    val depth: Map<Long, Int>,
    val previousOf: Map<Long, SetRow>,
    val env: LoggerEnv,
    /** Photos / videos per set id (LoggerViewModel.setMedia). */
    val media: Map<Long, List<SetMedia>> = emptyMap(),
    /** The running rest (LoggerViewModel.rest), shown in the table under its set. */
    val rest: RestTimer? = null,
    /** Rest after a set that has none of its own (WorkoutSettings.defaultRestSec). */
    val defaultRestSec: Int = 90,
    /** Exercise id -> its note in this session. */
    val notes: Map<Long, String> = emptyMap(),
    /** Exercise id -> its earlier sessions (the large layout's history panel). */
    val history: Map<Long, List<SessionHistory>> = emptyMap()
)

/**
 * The running workout: one exercise per page, swiped horizontally with snapping, and the end page after the last one
 * ([end]). The pages take the whole width; that there is a page on either side is hinted without taking any room:
 * the neighbour's name stands ghosted along the screen edge, inside the margin the page already keeps, and fades
 * while you swipe (see [EdgeHints]). Each exercise page has subtle previous / next buttons under its sets.
 * [bottomPadding] keeps the content clear of the bottom bar. The caller owns [pagerState]
 * (it needs the current page) and must give it cards.size + 1 pages.
 * [undoVisible] shows the "Set deleted" strip that calls [LoggerActions.onUndoDelete].
 */
@Composable
fun LoggerPager(
    data: LoggerData,
    actions: LoggerActions,
    pagerState: PagerState,
    bottomPadding: Dp,
    end: EndPageState,
    endTitle: String,
    onStartRest: (sec: Int) -> Unit,
    onOpenRest: () -> Unit,
    onNote: (exerciseId: Long, text: String) -> Unit,
    modifier: Modifier = Modifier,
    undoVisible: Boolean = false
) {
    val cards = data.cards
    val env = data.env
    val wide = isLargeDevice()
    val scope = rememberCoroutineScope()
    var cardToDelete by remember { mutableStateOf<SetCard?>(null) }
    // The set whose photos / videos are open in the viewer, and which one it opened on.
    var viewing by remember { mutableStateOf<Pair<Long, Int>?>(null) }

    // One picker for every set: the set's menu says which set the result belongs to.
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

    // An exercise was added: bring its page into view.
    var lastCount by remember { mutableIntStateOf(cards.size) }
    LaunchedEffect(cards.size) {
        if (cards.size > lastCount) pagerState.animateScrollToPage(cards.size - 1)
        lastCount = cards.size
    }

    val names = remember(cards, env) {
        cards.map { c -> c.exerciseId?.let { env.byId[it]?.name } ?: "New exercise" } + endTitle
    }

    Column(modifier) {
        if (undoVisible) UndoStrip(onUndo = actions.onUndoDelete)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Top,
                key = { index -> cards.getOrNull(index)?.rows?.firstOrNull()?.id ?: "end" }
            ) { page ->
                val card = cards.getOrNull(page)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier
                            .widthIn(max = if (wide) 2200.dp else 640.dp)
                            .fillMaxSize()
                            .padding(horizontal = Space.lg)
                            .padding(top = Space.md, bottom = bottomPadding)
                    ) {
                        val previous = if (page > 0) ({ scope.launch { pagerState.animateScrollToPage(page - 1) }; Unit }) else null
                        if (card != null) {
                            ExercisePage(
                                card = card,
                                data = data,
                                actions = actions,
                                callbacks = PageCallbacks(
                                    onCamera = { rowId -> mediaFor = rowId; mediaPicker.launch() },
                                    onViewMedia = { m ->
                                        val list = data.media[m.setId].orEmpty()
                                        viewing = m.setId to list.indexOfFirst { it.id == m.id }.coerceAtLeast(0)
                                    },
                                    onDeleteExercise = { cardToDelete = card },
                                    onNote = onNote,
                                    onStartRest = onStartRest,
                                    onOpenRest = onOpenRest
                                ),
                                nav = PageNav(
                                    previousLabel = names.getOrNull(page - 1),
                                    nextLabel = names.getOrNull(page + 1).orEmpty(),
                                    onPrevious = previous,
                                    onNext = { scope.launch { pagerState.animateScrollToPage(page + 1) } }
                                ),
                                wide = wide,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            EndPage(
                                state = end,
                                nav = PageNav(names.getOrNull(page - 1), "", previous, {}),
                                wide = wide,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
            EdgeHints(pagerState, names)
        }
    }
}

/**
 * The no-room page indicator: the previous and next page's names, small and ghosted, standing along the left and right
 * edge (a short accent tab, then the name set vertically) in the margin every page keeps anyway. They fade out while a
 * swipe is under way, so they never compete with the content that is moving.
 */
@Composable
private fun BoxScope.EdgeHints(pagerState: PagerState, names: List<String>) {
    val page = pagerState.currentPage
    val fade: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
        alpha = (1f - kotlin.math.abs(pagerState.currentPageOffsetFraction) * 3f).coerceIn(0f, 1f)
    }
    names.getOrNull(page - 1)?.let { EdgeHint(it, start = true, modifier = Modifier.align(Alignment.CenterStart).graphicsLayer(fade)) }
    names.getOrNull(page + 1)?.let { EdgeHint(it, start = false, modifier = Modifier.align(Alignment.CenterEnd).graphicsLayer(fade)) }
}

@Composable
private fun EdgeHint(text: String, start: Boolean, modifier: Modifier) {
    val tint = MaterialTheme.colorScheme.onSurface
    Column(modifier.width(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(width = 3.dp, height = 22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = tint.copy(alpha = 0.38f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.layout { measurable, c ->
                val p = measurable.measure(Constraints(maxWidth = 150.dp.roundToPx()))
                layout(p.height, p.width) {
                    p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = if (start) -90f else 90f }
                }
            }
        )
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
