package com.ashrdev.aznd.ui.workout.session

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.toMeta
import com.ashrdev.aznd.domain.workout.formatRest
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.common.OnHostPause
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.ThemedMenu
import com.ashrdev.aznd.ui.common.WorkoutMediaDialog
import com.ashrdev.aznd.ui.common.rememberMediaPicker
import com.ashrdev.aznd.ui.common.rememberNotificationPermissionRequest
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.workout.exercise.ExercisePickerDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The notification follows typing this long after the last change. */
private const val NOTIFICATION_DEBOUNCE_MS = 400L

/** The last page's title. */
private const val END_TITLE = "Nice work"

/**
 * Screen for logging an active workout session. Exercises are swipeable pages (see [LoggerPager]) with the end page
 * after the last one. The top bar holds the rest timer, Add exercise and Finish (which jumps to the end page, where
 * Finish ends the workout); under it a compact strip shows duration, volume and sets.
 * Finish on the end page finishes the session and then calls [onSummary] with the history session id
 * instead of [onFinished] (when there is no history row, [onFinished] is called): the caller swaps this
 * screen for the workout summary screen.
 */
@Composable
fun WorkoutSessionScreen(
    workoutId: Long,
    workoutName: String,
    viewModel: LoggerViewModel,
    onFinished: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onSummary: ((historySessionId: Long) -> Unit)? = null
) {
    LaunchedEffect(workoutId) { viewModel.begin(workoutId) }
    // Typed values are written shortly after the last keystroke; leaving the app writes them at once.
    val notifier = currentAppServices().notifier
    OnHostPause { viewModel.saveNow() }
    val scope = rememberCoroutineScope()
    val phase by viewModel.phase.collectAsState()
    val session by viewModel.session.collectAsState()
    val state by viewModel.state.collectAsState()
    val exercises by viewModel.exercises.collectAsState()
    val previous by viewModel.previousRows.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val deleted by viewModel.deletedSet.collectAsState()
    val setMedia by viewModel.setMedia.collectAsState()
    val notes by viewModel.exerciseNotes.collectAsState()
    val history by viewModel.exerciseHistory.collectAsState()

    // The "workout in progress" notification: asked for once, then kept in step with the logged sets.
    val askNotifications = rememberNotificationPermissionRequest { granted ->
        if (granted) notifier.syncActiveWorkout()
    }
    LaunchedEffect(phase) {
        if (phase == LoggerPhase.Active && notifier.claimNotificationPermissionAsk()) askNotifications()
    }
    val setCounts = remember(state, exercises) {
        val types = exercises.associate { it.id to it.type }
        activeSetCounts(state.rows, { types[it] }, false)
    }
    LaunchedEffect(session?.id, workoutName, setCounts, phase) {
        val s = session
        if (s == null || phase != LoggerPhase.Active || workoutName.isEmpty()) return@LaunchedEffect
        delay(NOTIFICATION_DEBOUNCE_MS)
        if (viewModel.isClosing) return@LaunchedEffect
        notifier.showActiveWorkout(s.id, workoutName, s.startedAt, setCounts.first, setCounts.second)
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    var showAddPicker by remember { mutableStateOf(false) }
    var showPhoto by remember { mutableStateOf(false) }
    var restOpen by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState { state.cards.size + 1 }
    val rest by viewModel.rest.collectAsState()
    val exerciseDone by viewModel.exerciseDone.collectAsState()

    // The last set of an exercise was done: swipe on to the next page (the rest counts down at the top of it).
    var handledDone by rememberSaveable { mutableIntStateOf(exerciseDone.seq) }
    LaunchedEffect(exerciseDone) {
        if (exerciseDone.seq != handledDone && exerciseDone.cardIndex >= 0) {
            handledDone = exerciseDone.seq
            pagerState.animateScrollToPage(exerciseDone.cardIndex + 1)
        }
    }

    // The "Rest over" notification follows the running rest: (re)scheduled when it starts or is adjusted, cancelled
    // when skipped. A rest that simply ran out leaves its alarm alone (it is firing right then).
    var lastRest by remember { mutableStateOf<RestTimer?>(null) }
    LaunchedEffect(rest) {
        val now = rest
        if (now != null) {
            notifier.scheduleRestTimer(now.endsAt)
        } else {
            val prev = lastRest
            if (prev != null && nowMillis() < prev.endsAt - 1000) notifier.cancelRestTimer()
            restOpen = false
        }
        lastRest = now
    }
    // The workout's own photo or video: taken / picked here, or chosen from the sets' pool.
    val workoutMediaPicker = rememberMediaPicker(prefix = "session") { uri, _ -> viewModel.setPhoto(uri) }

    if (showAddPicker) {
        ExercisePickerDialog(
            exercises = exercises,
            onDismiss = { showAddPicker = false },
            onPick = {
                showAddPicker = false
                viewModel.addCardWithExercise(it)
            }
        )
    }

    // The summary replaces this screen in one step: leaving first would start a
    // screen transition, and navigation is ignored while one is running.
    LaunchedEffect(phase) {
        if (phase == LoggerPhase.Closed) {
            notifier.cancelRestTimer()
            // Read from the view model: it is set before the phase closes, the collected copy may lag a frame.
            val id = viewModel.shareId.value
            if (id != null && onSummary != null) onSummary(id) else onFinished()
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("Everything logged in this session will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.discard()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep") } }
        )
    }

    val photoUri = session?.photoUri
    if (showPhoto) {
        WorkoutMediaDialog(
            current = photoUri,
            pool = setMedia.map { it.uri },
            onAssign = { viewModel.setPhoto(it) },
            onAdd = {
                showPhoto = false
                workoutMediaPicker.launch()
            },
            onRemove = { viewModel.setPhoto(null) },
            onDismiss = { showPhoto = false }
        )
    }

    val exerciseById = remember(exercises) { exercises.associateBy { it.id } }
    val metaById = remember(exercises) { exercises.associate { it.id to it.toMeta() } }
    val derivedCache = remember { LoggerDerivedCache() }
    val derived = remember(state, previous) {
        deriveLogger(state, previous, derivedCache.last).also { derivedCache.last = it }
    }
    val cards = derived.cards
    val mediaBySet = remember(setMedia) { setMedia.groupBy { it.setId } }
    val exerciseNames = remember(cards, exerciseById) {
        cards.map { card -> card.exerciseId?.let { id -> exerciseById[id]?.name } }
    }
    val bodyweightKg = session?.bodyweightKg ?: 0.0
    val env = remember(exercises, exerciseById, metaById, suggestions, bodyweightKg, settings, state.rows) {
        LoggerEnv(
            exercises = exercises,
            byId = exerciseById,
            meta = metaById,
            suggestions = suggestions,
            bodyweightKg = bodyweightKg,
            showRpe = settings.trackRpe,
            showTargets = settings.targetReps,
            emptyFieldDisplay = settings.emptyFieldDisplay,
            workoutExerciseIds = state.rows.mapNotNull { it.exerciseId }.toSet()
        )
    }

    // The rest the top bar opened, over the whole screen; Hide (or back) shrinks it to the strip in the set table again.
    rest?.takeIf { restOpen && phase == LoggerPhase.Active }?.let { r ->
        RestFullscreen(
            timer = r,
            nextName = exerciseNames.getOrNull(pagerState.currentPage),
            onAdjust = { viewModel.adjustRest(it) },
            onSkip = { viewModel.skipRest() },
            onHide = { restOpen = false }
        )
    }

    val endIndex = cards.size
    fun goToEnd() { scope.launch { pagerState.animateScrollToPage(endIndex) } }

    ScreenScaffold(
        title = workoutName,
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        topBarActions = {
            if (phase == LoggerPhase.Active) {
                IconButton(onClick = { showAddPicker = true }) { Icon(Icons.Default.Add, contentDescription = "Add exercise") }
                TextButton(onClick = { goToEnd() }, modifier = Modifier.padding(end = Space.xs - 1.5.dp)) {
                    Text("Finish", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
        }
    ) { padding ->
        when (phase) {
            LoggerPhase.EmptyWorkout -> Text(
                text = "This workout has no exercises yet. Edit it to add some.",
                modifier = Modifier.padding(Space.lg),
                style = MaterialTheme.typography.bodyLarge
            )
            LoggerPhase.Active -> {
                val sess = session
                val summary = remember(sess, state.rows, exercises) {
                    sess?.let { buildFinishSummary(it, state.rows, exercises, nowMillis()) }
                        ?: FinishSummary(0, 0, 0, 0.0, 0.0)
                }
                val inSession = remember(cards, exerciseById) {
                    cards.flatMap { c -> c.rows.mapNotNull { it.exerciseId } }.distinct().mapNotNull { exerciseById[it] }
                }
                val parts = remember(cards, env, state.rows) {
                    cards.map { c -> WorkoutPart(c.rows.size, c.rows.count { env.completion(it) == com.ashrdev.aznd.domain.workout.SetCompletion.COMPLETE }) }
                }
                val data = LoggerData(
                    rows = state.rows,
                    cards = cards,
                    depth = derived.depth,
                    previousOf = derived.previousOf,
                    env = env,
                    media = mediaBySet,
                    rest = rest,
                    defaultRestSec = settings.defaultRestSec,
                    notes = notes,
                    history = history
                )
                val recap = remember(cards, exerciseById, state.rows) { buildRecap(cards, exerciseById) }
                val end = EndPageState(
                    summary = summary,
                    recap = recap,
                    notes = sess?.notes.orEmpty(),
                    photoUri = photoUri,
                    onNotes = { viewModel.setSessionNotes(it) },
                    onAddExercise = { showAddPicker = true },
                    onPhoto = { if (photoUri == null) workoutMediaPicker.launch() else showPhoto = true },
                    onFinish = { viewModel.finish(share = true) },
                    onDiscard = { confirmDiscard = true }
                )
                Column(Modifier.fillMaxSize()) {
                    StatsStrip(
                        startedAt = sess?.startedAt ?: nowMillis(),
                        summary = summary,
                        primaryMuscles = inSession.map { it.primaryMuscle }.toSet(),
                        secondaryMuscles = inSession.flatMap { it.secondaryMuscles }.toSet(),
                        progress = {
                            WorkoutProgressBar(
                                parts = parts,
                                position = { pagerState.currentPage + pagerState.currentPageOffsetFraction }
                            )
                        }
                    )
                    LoggerPager(
                        data = data,
                        actions = viewModel.actions,
                        pagerState = pagerState,
                        bottomPadding = padding.calculateBottomPadding(),
                        end = end,
                        endTitle = END_TITLE,
                        onStartRest = { viewModel.startRestNow(it) },
                        onOpenRest = { if (rest != null) restOpen = true },
                        onNote = { ex, text -> viewModel.setExerciseNote(ex, text) },
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        undoVisible = deleted != null
                    )
                }
            }
            else -> Unit
        }
    }
}
