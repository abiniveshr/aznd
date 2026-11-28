package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.TextFields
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

/** Left to right: pictures made before, card presets (the menu presets of the screens too), styles (FlexPosterStyle). Opens on the middle one. */
private val FlexRootPages = listOf(
    BarPage("Saved", Icons.Default.PhotoLibrary),
    BarPage("Presets", Icons.Default.Dashboard),
    BarPage("Styles", Icons.Default.TextFields)
)
private const val PAGE_PRESETS = 1
private const val PAGE_STYLES = 2

/** What the editor was opened for: [initial] null is a new preset, else that preset (edited on sample data). */
private class EditTarget(val initial: FlexCardPreset?)

/** The Use screen: [preset] with the choices Configure ended with. */
private class UseTarget(val preset: FlexCardPreset, val bindings: FlexBindings)

/**
 * Flex: the poster maker behind every share button. Three swipeable pages, also tabs in the bottom bar: Saved
 * (posters made before), Presets (the designs, drawn with the person's real data; tap one to Configure it and then
 * Use it; a preset can carry a menu flag for the screens that share from it) and Styles (how the text, font, decorations and, if the
 * style has a theme, the colours of a poster look: Terminal, HTML, your own).
 * The + in the top bar, or Edit on a preset (or a style), replaces the screen with the editor while it is open.
 *
 * [preset] is the screen Flex was opened from. With [a], [b] and [s] it tells Configure which session, exercise,
 * workout or streak day the share started at (see [FlexShareContext]); opened from Home there is no such context.
 * Opened from any other screen than Home, Flex skips the pages: it goes straight to the Use screen with that screen's
 * default menu preset filled with that screen's data ([FlexScreenShareFlow]); back leaves Flex.
 * With [card] (the shipped key of a card preset, e.g. "then_vs_now"), [then] and [a] (history session ids) Flex skips the pages and
 * Configure too: it opens that preset on the Use screen with the "then" cards (2 and 3) on session [then] and the "now" cards (4 and 5)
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
    // A share from a screen (session, workout, exercise, streak day) has no pages: straight to the Use screen.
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
            onOpenSettings = onOpenSettings
        )
        return
    }
    val context = LocalContext.current
    val presetStore = remember { FlexPresetStore(context) }
    // The person's data to choose from: loaded once per visit, off the main thread.
    val library by produceState<FlexLibrary?>(null) {
        value = runCatching {
            withContext(Dispatchers.IO) { FlexLibrary.load(context, workoutViewModel, streakViewModel) }
        }.getOrNull()
    }
    // A share from a specific screen (a workout, an exercise ...) carries ids; from Home there is nothing to start from.
    val share = remember(preset, a, b, s) {
        if (preset == FlexPreset.HOME || (a < 0L && b < 0L && s.isBlank())) null else FlexShareContext(preset, a, b, s)
    }
    var presets by remember { mutableStateOf(presetStore.all()) }
    // The built-in presets are made once (on sample data), the first time Flex opens.
    LaunchedEffect(Unit) {
        presetStore.ensureShipped()
        presets = presetStore.all()
    }
    var savedKey by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<EditTarget?>(null) }
    var configuring by remember { mutableStateOf<FlexCardPreset?>(null) }
    var using by remember { mutableStateOf<UseTarget?>(null) }
    /** The style (FlexPosterStyle) open in the style editor (a new one from the + on the Styles page, or one from its list). */
    var editingPosterStyle by remember { mutableStateOf<FlexPosterStyle?>(null) }
    /** Changes when a style was saved, so the Styles page draws its pictures again. */
    var stylesKey by remember { mutableIntStateOf(0) }

    val pagerState = rememberPagerState(initialPage = PAGE_PRESETS, pageCount = { FlexRootPages.size })
    val bar = rememberSubPageBar(pagerState, FlexRootPages)

    val target = editing
    val useTarget = using
    val posterStyleTarget = editingPosterStyle
    if (posterStyleTarget != null) {
        FlexStyleEditor(
            initial = posterStyleTarget,
            onClose = { editingPosterStyle = null },
            onSaved = {
                stylesKey++
                editingPosterStyle = null
            },
            onHome = onHome,
            onOpenSettings = onOpenSettings
        )
        return
    }
    if (target != null) {
        FlexPresetEditor(
            initial = target.initial,
            onSaved = {
                presets = presetStore.all()
                editing = null
            },
            onClose = { editing = null },
            onHome = onHome,
            onOpenSettings = onOpenSettings
        )
        return
    }
    if (useTarget != null) {
        FlexPresetEditor(
            initial = useTarget.preset,
            // "Update preset to current" stores the preset and stays on the Use screen.
            onSaved = { presets = presetStore.all() },
            onClose = { using = null },
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            mode = FlexEditorMode.USE,
            library = library,
            initialBindings = useTarget.bindings,
            workoutViewModel = workoutViewModel,
            streakViewModel = streakViewModel,
            onKept = { savedKey++ }
        )
        return
    }

    ScreenScaffold(
        title = "Flex",
        subtitle = preset.label,
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        subPages = bar,
        topBarActions = {
            // Only the Presets page makes presets and only the Styles page makes styles.
            if (pagerState.currentPage == PAGE_PRESETS) {
                IconButton(onClick = { editing = EditTarget(null) }) {
                    Icon(Icons.Default.Add, contentDescription = "New preset")
                }
            } else if (pagerState.currentPage == PAGE_STYLES) {
                IconButton(onClick = { editingPosterStyle = FlexPosterStyles.blank() }) {
                    Icon(Icons.Default.Add, contentDescription = "New style")
                }
            }
        }
    ) { padding ->
        val bottom = padding.calculateBottomPadding()
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> FlexSavedPage(bottom = bottom, refreshKey = savedKey)
                PAGE_PRESETS -> FlexPresetsPage(
                    bottom = bottom,
                    library = library,
                    share = share,
                    workoutViewModel = workoutViewModel,
                    streakViewModel = streakViewModel,
                    presets = presets,
                    onConfigure = { chosen ->
                        if (library == null) {
                            Toast.makeText(context, "Still loading your data", Toast.LENGTH_SHORT).show()
                        } else {
                            configuring = chosen
                        }
                    },
                    onEdit = { editing = EditTarget(it) },
                    onChanged = { presets = presetStore.all() }
                )
                else -> FlexStylesPage(
                    bottom = bottom,
                    refreshKey = stylesKey,
                    onEdit = { editingPosterStyle = it },
                    onChanged = { stylesKey++ }
                )
            }
        }
    }

    val configTarget = configuring
    val lib = library
    if (configTarget != null && lib != null) {
        val start = remember(configTarget, lib, share) {
            defaultBindings(configTarget.spec, lib, FlexBindingStore.load(context, configTarget.id), share)
        }
        FlexConfigureDialog(
            spec = configTarget.spec,
            library = lib,
            initial = start,
            previewContent = { chosen ->
                loadBoundContent(context, configTarget.spec, chosen, lib, workoutViewModel, streakViewModel)
            },
            onDone = { chosen ->
                configuring = null
                using = UseTarget(configTarget, chosen)
            },
            onCancel = { configuring = null }
        )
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
 * What the screen-share flow starts from: the person's data, the screen's menu preset ([chosen], null for the built-in layout
 * when none is flagged), every preset flagged for the screen, the preset's spec and that spec filled for this item.
 */
private class ScreenStart(
    val library: FlexLibrary,
    val chosen: FlexCardPreset?,
    val flagged: List<FlexCardPreset>,
    val blueprint: FlexSpec,
    val shared: FlexScreenShare
)

/**
 * A share started on a screen ([source] is not Home; [a], [b], [s] identify the item, see [FlexShareContext]): no pages,
 * no presets list, no Configure. It loads the person's data and the screen's default menu preset ([FlexPresetStore.defaultFor],
 * else the built-in layout [flexBuiltInBlueprint]), fills it with the item ([prepareScreenShare]) and opens the very same Use
 * screen as a preset ([FlexPresetEditor] in [FlexEditorMode.USE]) on it, titled with the preset's name. With two or more
 * flagged presets the Use screen can switch to another one ([chosenId]: the poster is made again for it). Share goes to the
 * Export screen as usual. Nothing is remembered between such shares (no [FlexBindingStore]); back leaves Flex ([onBack]).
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
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val share = remember(source, a, b, s) { FlexShareContext(source, a, b, s) }
    var failed by remember { mutableStateOf(false) }
    /** The preset the person switched to; null = the screen's default. */
    var chosenId by remember { mutableStateOf<Long?>(null) }
    /** The person's data is loaded once, however often the preset is switched. */
    val libraryHolder = remember { arrayOfNulls<FlexLibrary>(1) }
    val start by produceState<ScreenStart?>(null, share, chosenId) {
        // A switch shows the spinner again until the poster for the new preset is ready.
        value = null
        value = runCatching {
            withContext(Dispatchers.IO) {
                val library = libraryHolder[0] ?: FlexLibrary.load(context, workoutViewModel, streakViewModel).also { libraryHolder[0] = it }
                val store = FlexPresetStore(context)
                store.ensureShipped()
                val flagged = store.flaggedFor(source)
                val chosen = flagged.firstOrNull { it.id == chosenId } ?: store.defaultFor(source)
                val blueprint = (chosen?.spec ?: flexBuiltInBlueprint(source)).restrictedTo(source)
                val shared = prepareScreenShare(context, blueprint, share, library, workoutViewModel, streakViewModel)
                ScreenStart(library, chosen, flagged, blueprint, shared)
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
            title = source.label + " share",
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
    val preset = remember(ready, aspect) {
        val spec = ready.shared.spec
        FlexCardPreset(
            id = ready.chosen?.id ?: 0L,
            name = ready.chosen?.name ?: (source.label + " share"),
            spec = if (aspect != null) spec.copy(style = spec.style.copy(aspect = aspect)) else spec,
            updatedAt = 0L,
            menus = ready.chosen?.menus.orEmpty(),
            defaultFor = ready.chosen?.defaultFor.orEmpty()
        )
    }
    FlexPresetEditor(
        initial = preset,
        onSaved = {},
        onClose = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        mode = FlexEditorMode.USE,
        library = ready.library,
        initialBindings = ready.shared.bindings,
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        blueprint = ready.blueprint,
        share = share,
        switcher = ready.flagged,
        onSwitch = { chosenId = it.id }
    )
}
