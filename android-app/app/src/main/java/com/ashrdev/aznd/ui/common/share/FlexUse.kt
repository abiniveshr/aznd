package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Use screen: [preset] (for a share from a screen, its spec filled for the item) with the data choices it starts from. */
private class UseTarget(val preset: FlexCardPreset, val bindings: FlexBindings, val blueprint: FlexSpec?)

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
    content: @Composable (startUse: (FlexCardPreset) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The person's data to choose from: loaded once per visit, off the main thread.
    val library by produceState<FlexLibrary?>(null) {
        value = runCatching {
            withContext(Dispatchers.IO) { FlexLibrary.load(context, workoutViewModel, streakViewModel) }
        }.getOrNull()
    }
    var using by remember { mutableStateOf<UseTarget?>(null) }
    /** A screen's data is being put on the preset the person tapped (the spinner shows meanwhile). */
    var preparing by remember { mutableStateOf(false) }
    /** Use preset: opens [chosen] on the Use screen, filled with what the start supplies (a screen's item; Home supplies nothing). */
    fun startUse(chosen: FlexCardPreset) {
        val lib = library
        if (lib == null) {
            Toast.makeText(context, "Still loading your data", Toast.LENGTH_SHORT).show()
            return
        }
        if (share == null) {
            using = UseTarget(chosen, emptyMap(), null)
            return
        }
        if (preparing) return
        preparing = true
        scope.launch {
            val shared = runCatching { prepareScreenShare(context, chosen.spec, share, lib, workoutViewModel, streakViewModel) }.getOrNull()
            preparing = false
            if (shared == null) {
                Toast.makeText(context, "Couldn't open the poster maker", Toast.LENGTH_SHORT).show()
            } else {
                val spec = if (aspect != null) shared.spec.copy(style = shared.spec.style.copy(aspect = aspect)) else shared.spec
                using = UseTarget(chosen.copy(spec = spec), shared.bindings, chosen.spec)
            }
        }
    }

    val useTarget = using
    if (useTarget != null) {
        FlexPresetEditor(
            initial = useTarget.preset,
            // "Update preset to current" stores the preset and stays on the Use screen.
            onSaved = { onPresetsChanged() },
            onClose = { using = null },
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            mode = FlexEditorMode.USE,
            library = library,
            initialBindings = useTarget.bindings,
            workoutViewModel = workoutViewModel,
            streakViewModel = streakViewModel,
            onKept = onKept,
            blueprint = useTarget.blueprint,
            share = share
        )
        return
    }
    if (preparing) {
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

    content { chosen -> startUse(chosen) }
}
