package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.currentAppServices
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel

/** Left to right: card presets (assigned to screens or not), styles (FlexPosterStyle). */
private val FlexSettingsPages = listOf(
    BarPage("Presets", Icons.Default.Dashboard),
    BarPage("Styles", Icons.Default.TextFields)
)
private const val PAGE_PRESETS = 0
private const val PAGE_STYLES = 1

/** What the editor was opened for: [initial] null is a new preset, else that preset (edited on sample data). */
private class EditTarget(val initial: FlexCardPreset?)

/**
 * Settings -> Flex: where presets and styles are made and changed. Two swipeable pages, also tabs in the bottom bar:
 * Presets (the designs, drawn with generic placeholders; tap one to edit it on sample data, or choose Use preset in its
 * menu to open it on the Use screen, see [FlexUseHost]; Assign in the menu picks the screens whose Share lists the preset)
 * and Styles (how the text, font, decorations and, if the style has a theme, the colours of a poster look: Terminal, HTML,
 * your own). The + in the top bar, or Edit on a preset (or a style), replaces the screen with the editor while it is open.
 * Back leaves to Settings (or to the Flex screen, which opens this one from its edit button). With [openPresetId] (Edit preset on a
 * Flex row) that preset's editor is open at once, and leaving the editor goes back to the screen it was opened from.
 */
@Composable
fun FlexSettingsScreen(
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    openPresetId: Long = -1L
) {
    val services = currentAppServices()
    rememberFlexEnv()
    val presetStore = remember { FlexPresetStore(services) }
    var presets by remember { mutableStateOf(presetStore.all()) }
    // The built-in presets are made once (on sample data), the first time Flex opens.
    LaunchedEffect(Unit) {
        presetStore.ensureShipped()
        presets = presetStore.all()
    }
    // Opened for one preset (Edit preset on a Flex row): its editor is open at once, and closing it goes back to where we came from.
    val openedForPreset = openPresetId != -1L
    var editing by remember {
        mutableStateOf(if (openedForPreset) presets.firstOrNull { it.id == openPresetId }?.let { EditTarget(it) } else null)
    }
    /** The style (FlexPosterStyle) open in the style editor (a new one from the + on the Styles page, or one from its list). */
    var editingPosterStyle by remember { mutableStateOf<FlexPosterStyle?>(null) }
    /** Changes when a style was saved, so the Styles page draws its pictures again. */
    var stylesKey by remember { mutableIntStateOf(0) }

    val pagerState = rememberPagerState(initialPage = PAGE_PRESETS, pageCount = { FlexSettingsPages.size })
    val bar = rememberSubPageBar(pagerState, FlexSettingsPages)

    FlexUseHost(
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onPresetsChanged = { presets = presetStore.all() },
        onKept = {},
        onHome = onHome,
        onOpenSettings = onOpenSettings
    ) { startUse ->
        val target = editing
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
        } else if (target != null) {
            FlexPresetEditor(
                initial = target.initial,
                onSaved = {
                    presets = presetStore.all()
                    editing = null
                    if (openedForPreset) onBack()
                },
                onClose = {
                    editing = null
                    if (openedForPreset) onBack()
                },
                onHome = onHome,
                onOpenSettings = onOpenSettings
            )
        } else {
            ScreenScaffold(
                title = "Flex",
                onBack = onBack,
                onHome = onHome,
                onOpenSettings = onOpenSettings,
                settingsEnabled = false,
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
                        PAGE_PRESETS -> FlexPresetsPage(
                            bottom = bottom,
                            presets = presets,
                            onUse = startUse,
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
        }
    }
}
