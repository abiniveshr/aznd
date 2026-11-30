package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Left to right: the card presets to use (the ones assigned to screens too) and pictures made before. Opens on the first. */
private val FlexRootPages = listOf(
    BarPage("Presets", Icons.Default.Dashboard),
    BarPage("Saved", Icons.Default.PhotoLibrary)
)
private const val PAGE_PRESETS = 0

/**
 * Flex: the poster maker behind every share button. Two swipeable pages, also tabs in the bottom bar: Presets (every card
 * preset, drawn with generic placeholders; tap one to open it on the Use screen, see [FlexUseHost]) and Saved (posters made
 * before). Nothing is edited here: presets and styles (how the text, font, decorations and colours of a poster look: Terminal,
 * HTML, your own) are made and changed in Settings -> Flex ([FlexSettingsScreen]); the edit button in the top bar of the
 * Presets page opens it ([onEditPresets]).
 *
 * [preset] is the screen Flex was opened from. With [a], [b] and [s] it tells which session, exercise,
 * workout or streak day the share started at (see [FlexShareContext]); opened from Home there is no such context.
 * Opened from any other screen than Home, Flex skips the pages: it lists the presets assigned to that screen and opening one
 * fills it with that screen's data ([FlexScreenShareFlow]); back leaves Flex.
 * With [card] (the shipped key of a card preset, e.g. "then_vs_now"), [then] and [a] (history session ids) Flex skips the pages and
 * the list too: it opens that preset on the Use screen with the "then" cards (2 and 3) on session [then] and the "now" cards (4 and 5)
 * on session [a] ([FlexCardShareFlow]).
 */
@Composable
fun FlexScreen(
    preset: FlexPreset,
    a: Long,
    b: Long,
    s: String,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditPresets: () -> Unit,
    aspect: FlexAspect? = null,
    card: String = "",
    then: Long = -1L
) {
    if (card.isNotBlank() && then > 0L && a > 0L) {
        FlexCardShareFlow(
            card = card,
            then = then,
            now = a,
            workoutViewModel = workoutViewModel,
            streakViewModel = streakViewModel,
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings
        )
        return
    }
    // A share from a screen (session, workout, exercise, streak day) has no pages: the list of the presets assigned to it.
    if (preset != FlexPreset.HOME) {
        FlexScreenShareFlow(
            source = preset,
            a = a,
            b = b,
            s = s,
            aspect = aspect,
            workoutViewModel = workoutViewModel,
            streakViewModel = streakViewModel,
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            onEditPresets = onEditPresets
        )
        return
    }
    val context = LocalContext.current
    val presetStore = remember { FlexPresetStore(context) }
    var presets by remember { mutableStateOf(presetStore.all()) }
    // The built-in presets are made once (on sample data), the first time Flex opens.
    LaunchedEffect(Unit) {
        presetStore.ensureShipped()
        presets = presetStore.all()
    }
    var savedKey by remember { mutableIntStateOf(0) }

    val pagerState = rememberPagerState(initialPage = PAGE_PRESETS, pageCount = { FlexRootPages.size })
    val bar = rememberSubPageBar(pagerState, FlexRootPages)

    FlexUseHost(
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onPresetsChanged = { presets = presetStore.all() },
        onKept = { savedKey++ },
        onHome = onHome,
        onOpenSettings = onOpenSettings
    ) { startUse ->
        ScreenScaffold(
            title = "Flex",
            subtitle = preset.label,
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            subPages = bar,
            topBarActions = {
                // Only the Presets page has presets to edit.
                if (pagerState.currentPage == PAGE_PRESETS) {
                    IconButton(onClick = onEditPresets) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit presets")
                    }
                }
            }
        ) { padding ->
            val bottom = padding.calculateBottomPadding()
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                when (page) {
                    PAGE_PRESETS -> FlexUsePage(bottom = bottom, presets = presets, onUse = startUse)
                    else -> FlexSavedPage(bottom = bottom, refreshKey = savedKey)
                }
            }
        }
    }
}

private class CardStart(val preset: FlexCardPreset, val library: FlexLibrary, val bindings: FlexBindings)

@Composable
private fun FlexCardShareFlow(
    card: String,
    then: Long,
    now: Long,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val start by produceState<CardStart?>(null, card, then, now) {
        value = runCatching {
            withContext(Dispatchers.IO) {
                val store = FlexPresetStore(context)
                store.ensureShipped()
                val chosen = store.all().first { it.shippedKey == card }
                val library = FlexLibrary.load(context, workoutViewModel, streakViewModel)
                val base = defaultBindings(chosen.spec, library, FlexBindingStore.load(context, chosen.id), null)
                val bound = base.mapValues { (id, binding) ->
                    when (chosen.spec.blocks.firstOrNull { it.id == id }?.group) {
                        FLEX_GROUP_THEN -> binding.copy(sessionId = then)
                        FLEX_GROUP_NOW -> binding.copy(sessionId = now)
                        else -> binding
                    }
                }
                CardStart(chosen, library, bound)
            }
        }.getOrNull()
        if (value == null) failed = true
    }
    LaunchedEffect(failed) {
        if (failed) {
            Toast.makeText(context, "Couldn't open the poster maker", Toast.LENGTH_SHORT).show()
            onBack()
        }
    }
    val ready = start
    if (ready == null) {
        ScreenScaffold(
            title = "Flex",
            subtitle = "Use preset",
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }
    FlexPresetEditor(
        initial = ready.preset,
        onSaved = {},
        onClose = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        mode = FlexEditorMode.USE,
        library = ready.library,
        initialBindings = ready.bindings,
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel
    )
}

/**
 * A share started on a screen ([source] is not Home; [a], [b], [s] identify the item, see [FlexShareContext]): no pages, just the
 * list of the presets assigned to the screen ([FlexUsePage], the same rows as the Flex screen). Tapping one opens the very same
 * Use screen as a preset ([FlexPresetEditor] in [FlexEditorMode.USE]) with the item's data filled in ([FlexUseHost] does it with
 * [prepareScreenShare]); the cards the screen has no data for are empty slots. With no preset assigned the list says how to assign
 * one in Settings -> Flex ([FlexNoneAssigned]; [onEditPresets] opens it). Nothing is remembered between such shares (no
 * [FlexBindingStore]); back from the Use screen returns to the list, back from the list leaves Flex ([onBack]).
 */
@Composable
private fun FlexScreenShareFlow(
    source: FlexPreset,
    a: Long,
    b: Long,
    s: String,
    aspect: FlexAspect?,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditPresets: () -> Unit
) {
    val context = LocalContext.current
    val share = remember(source, a, b, s) { FlexShareContext(source, a, b, s) }
    val presetStore = remember { FlexPresetStore(context) }
    var presets by remember { mutableStateOf(presetStore.all()) }
    var loaded by remember { mutableStateOf(false) }
    // The built-in presets are made once (on sample data), the first time Flex opens.
    LaunchedEffect(Unit) {
        presetStore.ensureShipped()
        presets = presetStore.all()
        loaded = true
    }
    val assigned = remember(presets) { presets.filter { source in it.menus } }

    FlexUseHost(
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onPresetsChanged = { presets = presetStore.all() },
        onKept = {},
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        share = share,
        aspect = aspect
    ) { startUse ->
        ScreenScaffold(
            title = "Flex",
            subtitle = source.label,
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings
        ) { padding ->
            val bottom = padding.calculateBottomPadding()
            when {
                !loaded -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                assigned.isEmpty() -> FlexNoneAssigned(screen = source, bottom = bottom, onOpenFlexSettings = onEditPresets)
                else -> FlexUsePage(bottom = bottom, presets = assigned, onUse = startUse)
            }
        }
    }
}
