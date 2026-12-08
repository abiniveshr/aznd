package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.themedFill

/*
 * Filling an empty card: the + on a card with no data opens FlexFillDialog, which asks for that card's data with the same
 * FlexDataChoice the card's "Data" fold uses.
 */

/** What a card is called in the dialog: the card's type, a Workout stats card by its stat. */
private fun cardName(block: FlexBlock): String =
    if (block.type == FlexBlockType.WORKOUT_STATS) block.stat.label else block.type.label

/**
 * The popup (a full-screen dialog) that chooses the data of the empty card [block] (its real type, not the empty look it is
 * drawn with). The choice is kept in the dialog until Done, which is on only when the choice fills the card (see
 * [isUnfilled]); [onDone] gets it. [onCancel] is the close button and the system back button.
 */
@Composable
internal fun FlexFillDialog(
    block: FlexBlock,
    library: FlexLibrary,
    onDone: (FlexBinding) -> Unit,
    onCancel: () -> Unit,
    /** The date windows end on (an epoch day): the shared item's, else today. */
    anchor: Int = flexToday(),
    /** A Before / after container: the cards inside it (it asks for sessions when one shows a session). */
    inside: List<FlexBlock> = emptyList()
) {
    var choice by remember(block.id) { mutableStateOf(block.startingChoice(library.calendars.isNotEmpty())) }
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().themedFill(ThemeColor.BACKGROUND),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = Space.xs)) {
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
                    Text("Choose data", style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.lg, vertical = Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.lg)
                ) {
                    Text(cardName(block), style = MaterialTheme.typography.titleMedium)
                    FlexDataChoice(block = block, binding = choice, library = library, onChange = { choice = it }, anchor = anchor, inside = inside)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(enabled = !block.isUnfilled(choice), onClick = { onDone(choice) }) { Text("Done") }
                }
            }
        }
    }
}

/**
 * One card's data choice, by what the card needs (see [dataNeed]): a title and date, a text, a session, the lifts, a
 * workout, streaks, a graph's variables, a photo, a calendar's days and period, or a day note's streak. Draws nothing
 * for a card with nothing to choose. [binding] is the card's current choice; [onChange] gets the changed copy.
 * Auto (all lifts, the top streaks) is kept as an empty list, so a card that was filled stays filled.
 */
@Composable
internal fun FlexDataChoice(
    block: FlexBlock,
    binding: FlexBinding,
    library: FlexLibrary,
    onChange: (FlexBinding) -> Unit,
    modifier: Modifier = Modifier,
    /** A Graph card does not ask for its subject (the exercise, the streak): the screen the poster was shared from supplies it. */
    subjectFixed: Boolean = false,
    /** The date windows end on (an epoch day): the shared item's, else today. */
    anchor: Int = flexToday(),
    /** A Then session card: the pair's gap, link and steps changed. Null: the card has no such control here. */
    onThen: ((FlexCompare) -> Unit)? = null,
    /** A Before / after container: the cards inside it. */
    inside: List<FlexBlock> = emptyList()
) {
    // A Before / after container asks once for its dates, and for its sessions when a card inside shows a session.
    if (block.type == FlexBlockType.COMPARE) {
        val time = binding.time ?: block.time
        val holdsSessions = inside.any { it.enabled && it.showsSession }
        val pair = (block.pair ?: FlexPair()).withAutoLabels(time, holdsSessions)
        val linked = time.compare?.linked != false
        val afterSession = library.sessions.firstOrNull { it.id == binding.sessionId }
        val beforeSession = if (linked) null else library.sessions.firstOrNull { it.id == binding.beforeSessionId }
        FlexCompareDates(
            time = time,
            anchor = anchor,
            beforeLabel = pair.beforeLabel,
            afterLabel = pair.afterLabel,
            points = pair.points,
            labels = pair.pointLabels(time, holdsSessions),
            onChange = { t -> onChange(binding.copy(time = t)) },
            // The chosen sessions' names and dates sit under each side's dates.
            beforeNote = if (holdsSessions) (beforeSession?.let { sessionLine(it) } ?: "Nearest session") else null,
            afterNote = if (holdsSessions) afterSession?.let { sessionLine(it) } else null,
            // Swap the two sessions (the Before one is then picked, so the sides stop following the gap).
            onSwap = if (holdsSessions && binding.sessionId != null && binding.beforeSessionId != null) ({
                onChange(
                    binding.copy(
                        sessionId = binding.beforeSessionId,
                        beforeSessionId = binding.sessionId,
                        time = time.withLinked(false)
                    )
                )
            }) else null,
            sessions = if (holdsSessions) ({
                FlexCompareSessions(
                    sessions = library.sessions,
                    afterId = binding.sessionId,
                    beforeId = binding.beforeSessionId,
                    linked = linked,
                    onAfter = { id -> onChange(binding.copy(sessionId = id)) },
                    // A picked Before session stands on its own; the nearest one is the sides following the gap again.
                    onBefore = { id ->
                        onChange(
                            if (id != null) binding.copy(beforeSessionId = id, time = time.withLinked(false))
                            else binding.copy(beforeSessionId = null, time = time.withLinked(true))
                        )
                    },
                    beforeLabel = pair.beforeLabel,
                    afterLabel = pair.afterLabel
                )
            }) else null
        )
        return
    }
    val need = block.dataNeed() ?: return
    // A card inside a container never asks for dates: the container does.
    val dated = block.parent == 0
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        when (need) {
            FlexDataNeed.TITLE -> FlexTitlePicker(block, binding, onChange)
            FlexDataNeed.TEXT -> FlexTextPicker(block, binding, onChange)
            FlexDataNeed.SESSION -> if (dated) {
                FlexSessionPicker(
                    sessions = library.sessions,
                    selectedId = binding.sessionId,
                    onPick = { id -> onChange(binding.copy(sessionId = id)) }
                )
                ThenControl(block, binding, onThen)
            }
            FlexDataNeed.SESSION_EXERCISES -> {
                if (dated) {
                    FlexSessionPicker(
                        sessions = library.sessions,
                        selectedId = binding.sessionId,
                        // Another session has other exercises: back to all of them.
                        onPick = { id -> onChange(binding.copy(sessionId = id, exerciseNames = null)) }
                    )
                    ThenControl(block, binding, onThen)
                }
                // The exercises can be narrowed once there is a session.
                if (dated && binding.sessionId != null) {
                    FlexSessionExercisesPicker(
                        session = library.sessions.firstOrNull { it.id == binding.sessionId },
                        names = binding.exerciseNames,
                        onChange = { names -> onChange(binding.copy(exerciseNames = names)) }
                    )
                }
            }
            FlexDataNeed.LIFTS -> FlexLiftsPicker(
                exercises = library.exercisesWithData,
                names = binding.exerciseNames?.takeIf { it.isNotEmpty() },
                single = block.variantLabels.getOrNull(block.variant) == "Hero",
                autoLimit = block.limit,
                onChange = { names -> onChange(binding.copy(exerciseNames = names ?: emptyList())) }
            )
            FlexDataNeed.WORKOUT -> FlexWorkoutPicker(
                workouts = library.workouts,
                selectedId = binding.workoutId,
                onPick = { id -> onChange(binding.copy(workoutId = id)) }
            )
            FlexDataNeed.STREAKS -> FlexStreaksPicker(
                streaks = library.streaks,
                ids = binding.streakIds?.takeIf { it.isNotEmpty() },
                autoLimit = block.limit,
                onChange = { ids -> onChange(binding.copy(streakIds = ids ?: emptyList())) }
            )
            FlexDataNeed.GRAPH -> FlexGraphPicker(block, binding, library.graphs, anchor, subjectFixed, onChange, showTime = dated)
            FlexDataNeed.PERIOD -> if (dated) FlexTimeUse(binding.time ?: block.time, anchor) { t -> onChange(binding.copy(time = t)) }
            FlexDataNeed.PHOTO -> if (dated) {
                FlexPhotoPicker(
                    photos = library.photos,
                    uri = binding.photoUri,
                    onPick = { uri -> onChange(binding.copy(photoUri = uri)) }
                )
            } else {
                FlexPhotoSidesPicker(
                    photos = library.photos,
                    afterUri = binding.photoUri,
                    beforeUri = binding.beforePhotoUri,
                    onAfter = { uri -> onChange(binding.copy(photoUri = uri)) },
                    onBefore = { uri -> onChange(binding.copy(beforePhotoUri = uri)) }
                )
            }
            FlexDataNeed.CALENDAR -> FlexCalendarPicker(block, binding, library.calendars, onChange)
            FlexDataNeed.DAY_NOTE -> FlexDayNotePicker(
                streaks = library.streaks,
                selectedId = binding.noteStreakId,
                onPick = { id -> onChange(binding.copy(noteStreakId = id)) }
            )
            // A kind of data added after this was written: nothing to choose here.
            else -> Unit
        }
    }
}

/** The control of a Then session card ([FlexBlock.then]): how far before Now it is and whether it follows Now. Nothing for any other card. */
@Composable
private fun ThenControl(block: FlexBlock, binding: FlexBinding, onThen: ((FlexCompare) -> Unit)?) {
    val then = block.thenOf(binding)
    if (onThen != null && then != null) FlexThenUse(then, onThen)
}
