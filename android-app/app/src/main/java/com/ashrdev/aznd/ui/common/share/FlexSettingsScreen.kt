package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.settings.ThemeNameDialog
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Left to right: card presets (assigned to screens or not), then the styles (FlexPosterStyle): Theme | Preview | Decor. */
private val FlexSettingsPages = listOf(
    BarPage("Presets", Icons.Default.Dashboard),
    BarPage("Theme", Icons.Default.Palette),
    BarPage("Preview", Icons.Default.Visibility),
    BarPage("Decor", Icons.Default.AutoAwesome)
)
private const val PAGE_PRESETS = 0
private const val PAGE_THEME = 1
private const val PAGE_PREVIEW = 2
private const val PAGE_DECOR = 3

/** What the editor was opened for: [initial] null is a new preset, else that preset (edited on sample data). */
private class EditTarget(val initial: FlexCardPreset?)

/**
 * Settings -> Flex: where presets and styles are made and changed. Four swipeable pages, also tabs in the bottom bar:
 * Presets (the designs, drawn with generic placeholders; tap one to edit it on sample data, or choose Use preset in its
 * menu to open it on the Use screen, see [FlexUseHost]; Assign in the menu picks the screens whose Share lists the preset),
 * then the styles (how the text, font, decorations and, if the style has a theme, the colours of a poster look: Terminal, HTML,
 * your own) as Theme | Preview | Decor, see FlexStyleHub.kt: a chooser of the style, a card per element (the poster and each card
 * type) with Edit opening the editor at it, and in the top bar's menu Show decor / Show theme and the style's own actions. The
 * + in the top bar (presets), or Edit on a preset or a style, replaces the screen with the editor while it is open.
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presetStore = remember { FlexPresetStore(context) }
    val styleStore = remember { FlexPosterStyleStore(context) }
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
    /** The style editor's target: a style at a page and card type, or at a card type of its decor (the Decor editor). */
    var editingStyle by remember { mutableStateOf<FlexStyleJump?>(null) }
    /** Changes when a style was saved, so the Styles pages load and draw them again. */
    var stylesKey by remember { mutableIntStateOf(0) }
    var styles by remember { mutableStateOf<List<FlexPosterStyle>?>(null) }
    var stylesFailed by remember { mutableStateOf(false) }
    var styleId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDecorOnTheme by rememberSaveable { mutableStateOf(false) }
    var showThemeOnDecor by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var styleDialog by remember { mutableStateOf<FlexStyleDialog?>(null) }
    var duplicateFor by remember { mutableStateOf<FlexStyleJump?>(null) }

    LaunchedEffect(stylesKey) {
        val loaded = withContext(Dispatchers.IO) { runCatching { styleStore.ensureShipped(); styleStore.all() }.getOrNull() }
        stylesFailed = loaded == null
        if (loaded != null) styles = loaded
    }
    val sample by produceState<StyleEdSample?>(null) { value = runCatching { styleEdLoadSample(context) }.getOrNull() }
    val chosen = styles?.let { all -> all.firstOrNull { it.id == styleId } ?: all.firstOrNull() }

    val pagerState = rememberPagerState(initialPage = PAGE_PRESETS, pageCount = { FlexSettingsPages.size })
    val bar = rememberSubPageBar(pagerState, FlexSettingsPages)

    /** Opens the style editor; a built-in style is read-only, so it is copied first (named by the person). */
    fun openEditor(jump: FlexStyleJump) {
        if (jump.style.isShipped) duplicateFor = jump else editingStyle = jump
    }

    fun openDecorEditor(style: FlexPosterStyle, type: String?, fresh: Boolean) {
        scope.launch {
            val ready = withContext(Dispatchers.IO) {
                val s = flexStyleWithDecorToEdit(style, fresh)
                if (s == style) s else styleStore.save(s)
            }
            if (ready != style) stylesKey++
            editingStyle = FlexStyleJump(ready, decor = true, decorType = type)
        }
    }

    FlexUseHost(
        workoutViewModel = workoutViewModel,
        streakViewModel = streakViewModel,
        onPresetsChanged = { presets = presetStore.all() },
        onKept = {},
        onHome = onHome,
        onOpenSettings = onOpenSettings
    ) { startUse ->
        val target = editing
        val styleTarget = editingStyle
        if (styleTarget != null) {
            FlexStyleEditHost(
                jump = styleTarget,
                onClose = { editingStyle = null; stylesKey++ },
                onSaved = {
                    stylesKey++
                    styleId = styleTarget.style.id
                    editingStyle = null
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
            duplicateFor?.let { jump ->
                ThemeNameDialog("Duplicate and edit", "${jump.style.name} copy", { duplicateFor = null }, "Style name") { name ->
                    duplicateFor = null
                    scope.launch {
                        val copy = withContext(Dispatchers.IO) {
                            runCatching { styleStore.duplicate(jump.style.id)?.let { styleStore.save(it.copy(name = name.trim())) } }.getOrNull()
                        }
                        if (copy == null) {
                            Toast.makeText(context, "Couldn't copy the style", Toast.LENGTH_SHORT).show()
                        } else {
                            stylesKey++
                            styleId = copy.id
                            editingStyle = jump.copy(style = copy)
                        }
                    }
                }
            }
            chosen?.let { FlexStyleDialogs(styleDialog, it, { styleDialog = null }, { stylesKey++ }) }
            val page = pagerState.currentPage
            ScreenScaffold(
                title = "Flex",
                onBack = onBack,
                onHome = onHome,
                onOpenSettings = onOpenSettings,
                settingsEnabled = false,
                subPages = bar,
                topBarActions = {
                    if (page == PAGE_PRESETS) {
                        IconButton(onClick = { editing = EditTarget(null) }) {
                            Icon(Icons.Default.Add, contentDescription = "New preset")
                        }
                    } else if (chosen != null && page != PAGE_PREVIEW) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (page == PAGE_THEME) {
                                    DropdownMenuItem(
                                        text = { Text("Show decor") },
                                        trailingIcon = { if (showDecorOnTheme) Icon(Icons.Default.Check, contentDescription = "On") },
                                        onClick = { showDecorOnTheme = !showDecorOnTheme; menuOpen = false }
                                    )
                                    DropdownMenuItem(text = { Text("Rename style…") }, onClick = { menuOpen = false; styleDialog = FlexStyleDialog.RENAME })
                                    DropdownMenuItem(text = { Text("Duplicate style") }, onClick = {
                                        menuOpen = false
                                        scope.launch {
                                            val copy = withContext(Dispatchers.IO) { runCatching { styleStore.duplicate(chosen.id) }.getOrNull() }
                                            if (copy != null) { stylesKey++; styleId = copy.id }
                                            Toast.makeText(context, if (copy != null) "Copied as ${copy.name}" else "Couldn't copy the style", Toast.LENGTH_SHORT).show()
                                        }
                                    })
                                    if (chosen.isShipped) {
                                        val original = chosen.shippedKey?.let { FlexPosterStyles.shippedByKey(it) }
                                        if (original == null || !original.sameDesign(chosen)) {
                                            DropdownMenuItem(text = { Text("Reset to original") }, onClick = { menuOpen = false; styleDialog = FlexStyleDialog.RESET })
                                        }
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("Delete style", color = androidx.compose.material3.MaterialTheme.colorScheme.error) },
                                            onClick = { menuOpen = false; styleDialog = FlexStyleDialog.DELETE }
                                        )
                                    }
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Show theme") },
                                        trailingIcon = { if (showThemeOnDecor) Icon(Icons.Default.Check, contentDescription = "On") },
                                        onClick = { showThemeOnDecor = !showThemeOnDecor; menuOpen = false }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                val bottom = padding.calculateBottomPadding()
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIndex ->
                    if (pageIndex == PAGE_PRESETS) {
                        FlexPresetsPage(
                            bottom = bottom,
                            presets = presets,
                            onUse = startUse,
                            onEdit = { editing = EditTarget(it) },
                            onChanged = { presets = presetStore.all() }
                        )
                    } else if (chosen == null) {
                        Box(Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.Center) {
                            if (stylesFailed) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                                    Text("Couldn't load styles")
                                    OutlinedButton(onClick = { stylesKey++ }) { Text("Try again") }
                                }
                            }
                        }
                    } else {
                        val hub = FlexStyleHub(
                            styles = styles.orEmpty(),
                            style = chosen,
                            sample = sample,
                            onSelect = { styleId = it },
                            onNew = { editingStyle = FlexStyleJump(FlexPosterStyles.blank()) },
                            onEdit = { stylePage, tile -> openEditor(FlexStyleJump(chosen, stylePage, tile)) },
                            onSetDecor = { id ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { runCatching { styleStore.save(chosen.copy(decorId = id)) } }
                                    stylesKey++
                                }
                            },
                            onEditDecor = { type, fresh -> openDecorEditor(chosen, type, fresh) }
                        )
                        when (pageIndex) {
                            PAGE_THEME -> FlexStyleThemePage(hub, bottom, showDecorOnTheme)
                            PAGE_PREVIEW -> FlexStylePreviewPage(hub, bottom)
                            else -> FlexStyleDecorPage(hub, bottom, showThemeOnDecor)
                        }
                    }
                }
            }
        }
    }
}
