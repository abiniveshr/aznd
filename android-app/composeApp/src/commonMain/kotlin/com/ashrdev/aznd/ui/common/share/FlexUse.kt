package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.currentAppDatabase
import com.ashrdev.aznd.platform.currentAppServices
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Use screen: [preset] (for a share from a screen, its spec filled for the item) with the data choices it starts from. [quick]
 * opens the quick-share screen, [leaves] makes back from it leave Flex (a share that skipped the list) instead of returning to the list.
 */
private class UseTarget(
    val preset: FlexCardPreset,
    val bindings: FlexBindings,
    val blueprint: FlexSpec?,
    val quick: Boolean = true,
    val leaves: Boolean = false,
    /** A share's start worked out ahead (see [flexPrepareStart]); the editor opens from it without loading or fitting again. */
    val prepared: FlexPrepared? = null
)

/**
 * Starts the Use screen on the full editor with a given preset and data choices (what a picture on the Saved page was made from);
 * provided by [FlexUseHost] to its content. Null outside a host.
 */
internal val LocalFlexUseFrom = compositionLocalOf<((FlexCardPreset, FlexBindings) -> Unit)?> { null }

/**
 * The Use flow of a card preset, shared by the Flex screen (tap a preset), Settings -> Flex (Use preset in a row's menu) and
 * the Share button of a screen (its list of assigned presets). It loads the person's data once per visit, off the main
 * thread. [content] is the screen it wraps and gets `startUse`: call it with a preset to open the poster on the Use screen
 * at once. A card that needs data the start does not supply is an empty slot on the poster (see [isUnfilled]) that the person
 * fills with its +. While the Use screen is open it replaces [content]; its back returns to [content]. [onPresetsChanged] says
 * "Update preset to current" stored the preset, [onKept] that an export was added to the Saved page.
 *
 * [share] is where a share from a screen started (see [FlexShareContext]); the poster then opens with that screen's data
 * ([prepareScreenShare]), with the shape [aspect] when the screen asked for one. Without it nothing is supplied: Home and
 * Settings start with every data card empty.
 *
 * The Use screen opens on the quick-share screen ([FlexPresetEditor] with `quick`; its pencil opens the full editor). With [templates]
 * (a screen share: the presets assigned to the screen) the quick screen shows them as a carousel to swap between; the swap opens
 * the other preset, prepared ahead by the quick screen (same share data, same size), without loading or fitting it again. [autoStart] skips the list: that preset opens at once, and back from
 * it calls [onLeave]; "All presets…" in the carousel returns to [content] (the list).
 *
 * `startUse` is the one place to change how a poster is started.
 */
@Composable
internal fun FlexUseHost(
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onPresetsChanged: () -> Unit,
    onKept: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    share: FlexShareContext? = null,
    aspect: FlexAspect? = null,
    templates: List<FlexCardPreset> = emptyList(),
    autoStart: FlexCardPreset? = null,
    onLeave: () -> Unit = {},
    content: @Composable (startUse: (FlexCardPreset) -> Unit) -> Unit
) {
    val services = currentAppServices()
    rememberFlexEnv()
    val database = currentAppDatabase()
    val scope = rememberCoroutineScope()
    // The person's data to choose from: loaded once per visit, off the main thread.
    var libraryFailed by remember { mutableStateOf(false) }
    val library by produceState<FlexLibrary?>(null) {
        value = runCatching {
            withContext(Dispatchers.IO) { FlexLibrary.load(database, services.settings, workoutViewModel, streakViewModel) }
        }.getOrNull()
        if (value == null) libraryFailed = true
    }
    var using by remember { mutableStateOf<UseTarget?>(null) }
    /** A screen's data is being put on the preset the person tapped (the spinner shows meanwhile). */
    var preparing by remember { mutableStateOf(false) }
    /** Use preset: opens [chosen] on the Use screen, filled with what the start supplies (a screen's item; Home supplies nothing). */
    fun startUse(chosen: FlexCardPreset, keepAspect: FlexAspect? = null, leaves: Boolean = false) {
        val lib = library
        if (lib == null) {
            services.toaster.show("Still loading your data")
            return
        }
        if (share == null) {
            using = UseTarget(chosen, flexStartBindings(chosen.shippedKey, chosen.spec, flexToday()), null)
            return
        }
        if (preparing) return
        preparing = true
        scope.launch {
            val shape = keepAspect ?: aspect
            // Worked out already when the quick screen prepared it (swiping to a template); else now, the same way.
            val ready = runCatching {
                flexPeekPrepared(chosen, share, shape) ?: flexPrepareStart(chosen, share, shape, lib, workoutViewModel, streakViewModel)
            }.getOrNull()
            preparing = false
            if (ready == null) {
                services.toaster.show("Couldn't open the poster maker")
            } else {
                using = UseTarget(ready.preset, ready.bindings, ready.blueprint, leaves = leaves, prepared = ready)
            }
        }
    }

    /** A share that skips the list opens its first preset once the person's data is there. */
    var autoStarted by remember { mutableStateOf(false) }
    LaunchedEffect(library, autoStart) {
        if (!autoStarted && autoStart != null && library != null) {
            autoStarted = true
            startUse(autoStart, leaves = true)
        }
    }

    val useTarget = using
    if (useTarget != null) {
        // A new target (another template, a picture made again) is a new editor: nothing of the one before is kept.
        key(useTarget) {
            FlexPresetEditor(
                initial = useTarget.preset,
                // "Update preset to current" stores the preset and stays on the Use screen.
                onSaved = { onPresetsChanged() },
                onClose = { if (useTarget.leaves) onLeave() else using = null },
                onHome = onHome,
                onOpenSettings = onOpenSettings,
                mode = FlexEditorMode.USE,
                library = library,
                initialBindings = useTarget.bindings,
                workoutViewModel = workoutViewModel,
                streakViewModel = streakViewModel,
                onKept = onKept,
                blueprint = useTarget.blueprint,
                share = share,
                quick = useTarget.quick,
                templates = if (share != null && useTarget.quick) templates else emptyList(),
                onSwitchTemplate = { picked, shape -> startUse(picked, keepAspect = shape, leaves = useTarget.leaves) },
                prepared = useTarget.prepared,
                onAllPresets = if (share != null && templates.size >= 2) ({ using = null }) else null
            )
        }
        return
    }
    if (preparing || (autoStart != null && !autoStarted && !libraryFailed)) {
        ScreenScaffold(
            title = "Flex",
            subtitle = "Use preset",
            onBack = {},
            onHome = onHome,
            onOpenSettings = onOpenSettings
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }

    CompositionLocalProvider(
        LocalFlexUseFrom provides { preset: FlexCardPreset, bindings: FlexBindings ->
            if (library == null) {
                services.toaster.show("Still loading your data")
            } else {
                using = UseTarget(preset, bindings, null, quick = false)
            }
        }
    ) {
        content { chosen -> startUse(chosen) }
    }
}
