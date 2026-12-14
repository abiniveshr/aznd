package com.ashrdev.aznd.ui.settings

import com.ashrdev.aznd.ui.common.pagerInput
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.ui.common.rememberTextDocuments
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.share.FlexFloatingMenu
import com.ashrdev.aznd.ui.common.share.FlexMenuAction
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.decor.Decor
import com.ashrdev.aznd.ui.decor.LocalDecorOverride
import com.ashrdev.aznd.ui.theme.AzndTheme
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeKind
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.ThemeMode
import com.ashrdev.aznd.ui.theme.ThemeStore
import kotlinx.coroutines.launch

private val AppearancePages = listOf(
    BarPage("Theme", Icons.Default.Style),
    BarPage("Preview", Icons.Default.Visibility),
    BarPage("Decor", Icons.Default.AutoAwesome)
)

private const val PAGE_THEME = 0
private const val PAGE_PREVIEW = 1
private const val PAGE_DECOR = 2

private enum class ThemeDialog { SAVE_AS, RENAME, RESET, DELETE, IMPORT_UNSAVED }

@Composable
fun AppearanceScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val toaster = currentAppServices().toaster
    val scope = rememberCoroutineScope()
    val settings by ThemeStore.draft.collectAsState()
    val pending by ThemeStore.pending.collectAsState()
    val working by ThemeLibrary.working.collectAsState()
    val dirty by ThemeLibrary.dirty.collectAsState()
    val appDark = appShowsDark()
    var menuOpen by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ThemeDialog?>(null) }
    val pagerState = rememberPagerState(initialPage = PAGE_PREVIEW) { AppearancePages.size }
    val subPages = rememberSubPageBar(pagerState, AppearancePages)
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    /** The decor editor, when open: the element type it opens on ("" = none). */
    var decorEditor by remember { mutableStateOf<String?>(null) }
    var globalOpen by remember { mutableStateOf(false) }
    var showDecorOnTheme by rememberSaveable { mutableStateOf(false) }
    var showThemeOnDecor by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { ThemeStore.commitNow() } }

    val previewSettings = remember(settings, appDark) {
        settings.copy(mode = if (appDark) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    val documents = rememberTextDocuments(
        onSaveTarget = { write ->
            scope.launch {
                val ok = runCatching { write(ThemeLibrary.exportJson()) }.isSuccess
                toaster.show(if (ok) "Theme exported" else "Couldn't export the theme")
            }
        },
        onOpenSource = { read ->
            scope.launch {
                runCatching { ThemeLibrary.importJson(read()) }.onSuccess {
                    ThemeStore.commitNow()
                    toaster.show("Theme imported")
                }.onFailure {
                    toaster.show("That file isn't an aznd theme")
                }
            }
        }
    )

    when (dialog) {
        ThemeDialog.SAVE_AS -> ThemeNameDialog(
            title = "Save as new theme",
            initial = "${working.name} copy",
            onDismiss = { dialog = null },
            onConfirm = { name ->
                dialog = null
                ThemeLibrary.saveAsNew(name)
                ThemeStore.commitNow()
            }
        )
        ThemeDialog.RENAME -> ThemeNameDialog(
            title = "Rename theme",
            initial = working.name,
            onDismiss = { dialog = null },
            onConfirm = { name ->
                dialog = null
                ThemeLibrary.rename(working.id, name)
            }
        )
        ThemeDialog.RESET -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Reset ${working.name}?") },
            text = { Text("Its colours, gradients, patterns and borders go back to how they shipped.") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    ThemeLibrary.resetBuiltIn()
                    ThemeStore.commitNow()
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        ThemeDialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete ${working.name}?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    ThemeLibrary.delete(working.id)
                    ThemeStore.commitNow()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        ThemeDialog.IMPORT_UNSAVED -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Save changes to ${working.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    ThemeLibrary.save()
                    documents.open()
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { dialog = null }) { Text("Cancel") }
                    TextButton(onClick = {
                        dialog = null
                        ThemeLibrary.discard()
                        documents.open()
                    }) { Text("Discard") }
                }
            }
        )
        null -> {}
    }

    editor?.let { t ->
        ThemeEditorScreen(t, onClose = { editor = null }, onHome = onHome, onOpenSettings = onOpenSettings)
        return
    }
    decorEditor?.let { type ->
        com.ashrdev.aznd.ui.decor.DecorEditorHost(onClose = { decorEditor = null }, onHome = onHome, onOpenSettings = onOpenSettings, type = type.ifEmpty { null })
        return
    }
    if (globalOpen) {
        AppearanceGlobalScreen(onClose = { globalOpen = false }, onHome = onHome, onOpenSettings = onOpenSettings)
        return
    }

    // The Theme page shows the theme alone: its bars and cards drop the decor too, unless "Show decor" is on.
    val hideDecor = pagerState.currentPage == PAGE_THEME && !showDecorOnTheme
    CompositionLocalProvider(LocalDecorOverride provides if (hideDecor) Decor.None else null) {
        ScreenScaffold(
            title = "Appearance",
            onBack = onBack,
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            settingsEnabled = false,
            subPages = subPages,
            topBarActions = {
                if (pending) {
                    IconButton(onClick = { ThemeStore.commitNow() }) {
                        Icon(Icons.Default.Check, contentDescription = "Apply")
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        val page = pagerState.currentPage
                        if (page == PAGE_THEME) DropdownMenuItem(
                            text = { Text("Show decor") },
                            trailingIcon = { if (showDecorOnTheme) Icon(Icons.Default.Check, contentDescription = "On") },
                            onClick = { showDecorOnTheme = !showDecorOnTheme; menuOpen = false }
                        )
                        if (page == PAGE_DECOR) DropdownMenuItem(
                            text = { Text("Show theme") },
                            trailingIcon = { if (showThemeOnDecor) Icon(Icons.Default.Check, contentDescription = "On") },
                            onClick = { showThemeOnDecor = !showThemeOnDecor; menuOpen = false }
                        )
                        if (page == PAGE_THEME) {
                            val userTheme = !working.builtIn
                            if (working.kind == ThemeKind.TEMPLATE) {
                                DropdownMenuItem(
                                    text = { Text("Save as new theme…") },
                                    onClick = {
                                        menuOpen = false
                                        dialog = ThemeDialog.SAVE_AS
                                    }
                                )
                            }
                            if (userTheme) {
                                DropdownMenuItem(
                                    text = { Text("Rename theme…") },
                                    onClick = {
                                        menuOpen = false
                                        dialog = ThemeDialog.RENAME
                                    }
                                )
                            }
                            if (working.builtIn && ThemeLibrary.isModified(working.id)) {
                                DropdownMenuItem(
                                    text = { Text("Reset theme") },
                                    onClick = {
                                        menuOpen = false
                                        dialog = ThemeDialog.RESET
                                    }
                                )
                            }
                            if (userTheme) {
                                DropdownMenuItem(
                                    text = { Text("Delete theme") },
                                    onClick = {
                                        menuOpen = false
                                        dialog = ThemeDialog.DELETE
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Export theme") },
                                onClick = {
                                    menuOpen = false
                                    val safe = working.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '-')
                                    documents.saveAs("${safe.ifEmpty { "aznd-theme" }}.json")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import theme") },
                                onClick = {
                                    menuOpen = false
                                    if (dirty) dialog = ThemeDialog.IMPORT_UNSAVED
                                    else documents.open()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Global settings") },
                            onClick = { menuOpen = false; globalOpen = true }
                        )
                    }
                }
            }
        ) { padding ->
            val bottom = padding.calculateBottomPadding()
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize().pagerInput(pagerState)) { page ->
                when (page) {
                    PAGE_THEME -> AppearanceThemePage(bottomPadding = bottom, showDecor = showDecorOnTheme, onEdit = { editor = it })
                    PAGE_PREVIEW -> AppearancePreviewPage(bottomPadding = bottom)
                    else -> AppearanceDecorPage(bottomPadding = bottom, showTheme = showThemeOnDecor, onEdit = { type -> decorEditor = type ?: "" })
                }
            }
        }
    }
}
