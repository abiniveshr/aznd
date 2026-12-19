package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.currentAppDatabase
import com.ashrdev.aznd.platform.currentAppServices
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
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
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
 * Presets page opens it ([onEditPresets]); a preset row's menu has Edit preset, which opens it straight in that preset's
 * editor ([onEditPreset]), and back from there returns to this screen.
 *
 * [preset] is the screen Flex was opened from. With [a], [b] and [s] it tells which session, exercise,
 * workout or streak day the share started at (see [FlexShareContext]); opened from Home there is no such context.
 * Opened from any other screen than Home, Flex skips the pages: it opens the screen's default preset on the quick-share screen
 * filled with that screen's data ([FlexScreenShareFlow]), with the other assigned presets as templates to swap to; back leaves Flex.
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
    onEditPreset: (FlexCardPreset) -> Unit,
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
            onEditPresets = onEditPresets,
            onEditPreset = onEditPreset
        )
        return
    }
    val services = currentAppServices()
    rememberFlexEnv()
    val presetStore = remember { FlexPresetStore(services) }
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
                    PAGE_PRESETS -> FlexUsePage(
                        bottom = bottom,
                        presets = presets,
                        onUse = startUse,
                        onEditPreset = onEditPreset,
                        onEditPresets = onEditPresets,
                        grouped = true
                    )
                    else -> {
                        // "Edit again" on a saved picture opens its poster on the full Use editor with what it was made from.
                        val useAgain = LocalFlexUseFrom.current
                        FlexSavedPage(
                            bottom = bottom,
                            refreshKey = savedKey,
                            onEditAgain = useAgain?.let { again ->
                                { source: FlexSavedSource ->
                                    again(FlexCardPreset(id = source.presetId, name = source.name, spec = source.spec, updatedAt = 0L), source.bindings)
                                }
                            }
                        )
                    }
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
    val services = currentAppServices()
    rememberFlexEnv()
    val database = currentAppDatabase()
    var failed by remember { mutableStateOf(false) }
    val start by produceState<CardStart?>(null, card, then, now) {
        value = runCatching {
            withContext(Dispatchers.IO) {
                val store = FlexPresetStore(services)
                store.ensureShipped()
                val chosen = store.all().first { it.shippedKey == card }
                val library = FlexLibrary.load(database, services.settings, workoutViewModel, streakViewModel)
                val base = defaultBindings(chosen.spec, library, FlexBindingStore.load(services.settings, chosen.id), null)
                val bound = base.mapValues { (id, binding) ->
                    val block = chosen.spec.blocks.firstOrNull { it.id == id }
                    when {
                        // A Before / after container holds both sessions: now on its after side, then (unlinked from the gap) on its before side.
                        block != null && block.type == FlexBlockType.COMPARE -> {
                            val t = binding.time ?: block.time
                            binding.copy(
                                sessionId = now,
                                beforeSessionId = then,
                                time = t.copy(compare = (t.compare ?: FLEX_HOUSING_GAP).copy(linked = false))
                            )
                        }
                        // A before / after card shows both sessions itself: now on its after side, then (unlinked from the gap) on its before side.
                        block != null && block.isHousing -> {
                            val t = binding.time ?: block.time
                            binding.copy(
                                sessionId = now,
                                beforeSessionId = then,
                                time = t.copy(compare = (t.compare ?: FLEX_HOUSING_GAP).copy(linked = false))
                            )
                        }
                        block?.group == FLEX_GROUP_THEN -> binding.copy(sessionId = then)
                        block?.group == FLEX_GROUP_NOW -> binding.copy(sessionId = now)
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
            services.toaster.show("Couldn't open the poster maker")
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
        streakViewModel = streakViewModel,
        quick = true
    )
}

/**
 * A share started on a screen ([source] is not Home; [a], [b], [s] identify the item, see [FlexShareContext]): no pages. With one or
 * more presets assigned to the screen the share opens at once on the quick-share screen ([FlexPresetEditor] in [FlexEditorMode.USE]
 * with `quick`) on the screen's default preset (else the first assigned), with the item's data filled in ([FlexUseHost] does it with
 * [prepareScreenShare]); the cards the screen has no data for are empty slots. Two or more assigned presets are templates in the
 * quick screen's carousel, whose last tile "All presets…" opens the list of them ([FlexUsePage], the same rows as the Flex screen;
 * tapping one opens it the same way). With no preset assigned the list says how to assign one in Settings -> Flex ([FlexNoneAssigned];
 * [onEditPresets] opens it; the top bar pencil and a row's Edit preset ([onEditPreset]) do too). Nothing is remembered between such
 * shares (no [FlexBindingStore]); back from the quick screen leaves Flex ([onBack]), back from the list too.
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
    onEditPresets: () -> Unit,
    onEditPreset: (FlexCardPreset) -> Unit
) {
    val services = currentAppServices()
    rememberFlexEnv()
    val share = remember(source, a, b, s) { FlexShareContext(source, a, b, s) }
    val presetStore = remember { FlexPresetStore(services) }
    var presets by remember { mutableStateOf(presetStore.all()) }
    var loaded by remember { mutableStateOf(false) }
    // The built-in presets are made once (on sample data), the first time Flex opens.
    LaunchedEffect(Unit) {
        presetStore.ensureShipped()
        presets = presetStore.all()
        loaded = true
    }
    val assigned = remember(presets) { presets.filter { source in it.menus } }
    // The screen's default preset (else the first assigned) opens at once on the quick-share screen; the list is behind "All presets…".
    val firstPreset = if (loaded) assigned.firstOrNull { source in it.defaultFor } ?: assigned.firstOrNull() else null

    FlexUseHost(
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onPresetsChanged = { presets = presetStore.all() },
        onKept = {},
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        share = share,
        aspect = aspect,
        templates = assigned,
        autoStart = firstPreset,
        onLeave = onBack
    ) { startUse ->
        ScreenScaffold(
            title = "Flex",
            subtitle = source.label,
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            topBarActions = {
                IconButton(onClick = onEditPresets) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit presets")
                }
            }
        ) { padding ->
            val bottom = padding.calculateBottomPadding()
            when {
                !loaded -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                assigned.isEmpty() -> FlexNoneAssigned(screen = source, bottom = bottom, onOpenFlexSettings = onEditPresets)
                else -> FlexUsePage(
                    bottom = bottom,
                    presets = assigned,
                    onUse = startUse,
                    onEditPreset = onEditPreset,
                    onEditPresets = onEditPresets
                )
            }
        }
    }
}
