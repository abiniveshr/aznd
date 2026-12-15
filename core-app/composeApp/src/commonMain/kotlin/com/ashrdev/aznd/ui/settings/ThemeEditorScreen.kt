package com.ashrdev.aznd.ui.settings

import com.ashrdev.aznd.ui.common.pagerInput
import com.ashrdev.aznd.ui.common.configuredScreenHeightDp
import com.ashrdev.aznd.ui.common.configuredScreenWidthDp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.ashrdev.aznd.ui.common.MultiChoiceDropdown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.EditorPreviewShell
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.*

/** Where the editor opens: a page (0 colours, 1 surfaces & shape, 2 elements) and optionally the element to select. */
data class EditorTarget(
    val page: Int = 0,
    val shape: ShapeElement? = null,
    val calendar: CalendarKind? = null,
    val graph: GraphKind? = null
)

private val EditorPages = listOf(
    BarPage("Look", Icons.Default.Palette),
    BarPage("Shape", Icons.Default.Category),
    BarPage("Details", Icons.Default.Extension)
)

/** An element type the editor can change (the scope bar under the top bar; pick one or several, or all for the theme-wide settings). */
internal enum class EditScope(val label: String, val shape: ShapeElement? = null, val colour: ThemeColor? = null) {
    CARD("Cards", ShapeElement.CARD, ThemeColor.CARD),
    HIGHLIGHT("Highlight cards", ShapeElement.HIGHLIGHT, ThemeColor.HIGHLIGHT),
    INNER("Inner cards", ShapeElement.INNER),
    BUTTON("Buttons", ShapeElement.BUTTON, ThemeColor.BUTTON),
    FIELD("Text fields", ShapeElement.FIELD),
    TOP_BAR("Top bar", ShapeElement.TOP_BAR, ThemeColor.TOP_BAR),
    BOTTOM_BAR("Bottom bar", ShapeElement.BOTTOM_BAR, ThemeColor.BOTTOM_BAR),
    DIALOG("Dialogs and menus", ShapeElement.DIALOG),
    CALENDARS("Calendars"),
    GRAPHS("Graphs");

    companion object {
        /** Every element type picked is the theme-wide scope. */
        fun all(): Set<EditScope> = entries.toSet()

        fun of(t: EditorTarget): Set<EditScope> = when {
            t.calendar != null -> setOf(CALENDARS)
            t.graph != null -> setOf(GRAPHS)
            t.shape != null -> setOf(entries.first { it.shape == t.shape })
            else -> all()
        }

        fun parse(text: String): Set<EditScope> = text.split(",").mapNotNull { n -> entries.firstOrNull { it.name == n } }.toSet().ifEmpty { all() }
    }
}

/** True when every element type is picked: the settings then apply to the whole theme, not to each element. */
internal val Set<EditScope>.isAll get() = size == EditScope.entries.size

/** The picked shape elements, null for the whole theme. */
internal val Set<EditScope>.shapeElements: Set<ShapeElement>? get() = if (isAll) null else mapNotNull { it.shape }.toSet()

internal val Set<EditScope>.names: String get() = if (isAll) "All (theme-wide)" else EditScope.entries.filter { it in this }.joinToString(", ") { it.label }

/**
 * The theme editor window (standalone; the decor editor is its own screen): a scope bar (All or one element type), a compact preview of that element and three swipe
 * pages (Look, Shape, Details). Name (tap to rename), Undo and Save are in the top bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeEditorScreen(target: EditorTarget, onClose: () -> Unit, onHome: () -> Unit, onOpenSettings: () -> Unit) {
    val working by ThemeLibrary.working.collectAsState()
    val dirty by ThemeLibrary.dirty.collectAsState()
    val canUndo by ThemeLibrary.canUndo.collectAsState()
    var scopeNames by rememberSaveable { mutableStateOf(EditScope.of(target).joinToString(",") { it.name }) }
    val scope = EditScope.parse(scopeNames)
    val setScope: (Set<EditScope>) -> Unit = { scopeNames = it.joinToString(",") { s -> s.name } }
    val pager = rememberPagerState(initialPage = target.page) { EditorPages.size }
    val bar = rememberSubPageBar(pager, EditorPages)
    var renaming by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { ThemeLibrary.clearHistory() }
    DisposableEffect(Unit) { onDispose { ThemeStore.commitNow() } }

    if (renaming) ThemeNameDialog("Rename theme", working.name, { renaming = false }) { n -> renaming = false; ThemeLibrary.rename(working.id, n) }
    if (leaving) com.ashrdev.aznd.ui.components.AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Save changes to ${working.name}?") },
        confirmButton = { androidx.compose.material3.TextButton({ leaving = false; ThemeLibrary.save(); ThemeStore.commitNow(); onClose() }) { Text("Save") } },
        dismissButton = {
            Row {
                androidx.compose.material3.TextButton({ leaving = false }) { Text("Keep editing") }
                androidx.compose.material3.TextButton({ leaving = false; ThemeLibrary.discard(); ThemeStore.commitNow(); onClose() }) { Text("Discard") }
            }
        }
    )

    val choices = remember(working.colours) { working.colours.slots.mapIndexed { i, s -> com.ashrdev.aznd.ui.common.NamedColour(s.name, ColourRef.slot(i), s.argb) } }
    androidx.compose.runtime.CompositionLocalProvider(com.ashrdev.aznd.ui.common.LocalPaletteChoices provides choices) {
    ScreenScaffold(
        title = working.name,
        onTitleClick = if (working.builtIn) null else ({ renaming = true }),
        onBack = { if (dirty) leaving = true else onClose() },
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        settingsEnabled = false,
        subPages = bar,
        topBarActions = {
            IconButton(onClick = { ThemeLibrary.undo() }, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
            IconButton(onClick = { ThemeLibrary.save(); ThemeStore.commitNow() }, enabled = dirty) { Icon(Icons.Default.Check, contentDescription = "Save") }
        }
    ) { padding ->
        val bottom = padding.calculateBottomPadding()
        val landscape = configuredScreenWidthDp() > configuredScreenHeightDp()
        val pages: @Composable (Modifier) -> Unit = { m ->
            HorizontalPager(pager, m.fillMaxWidth().pagerInput(pager)) { page ->
                when (page) {
                    0 -> EditorLookPage(bottom, scope)
                    1 -> EditorSurfacesPage(bottom, scope.shapeElements, !scope.isAll && scope.shapeElements.isNullOrEmpty())
                    else -> EditorDetailsPage(bottom, scope, target) { setScope(setOf(it)) }
                }
            }
        }
        val scopeBar: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.xs)) {
                MultiChoiceDropdown(
                    "Editing", EditScope.entries, scope, { it.label }, setScope, allText = "All (theme-wide)", soloFromAll = true,
                    info = "Pick one or several element types: every change applies to all the ones you pick. A control whose picked elements differ reads Mixed until you set it."
                )
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(0.42f).fillMaxSize().verticalScroll(rememberScrollState())) { scopeBar(); EditorPreviewStrip(scope) }
            pages(Modifier.weight(0.58f).fillMaxSize())
        } else Column(Modifier.fillMaxSize()) {
            scopeBar()
            EditorPreviewStrip(scope)
            pages(Modifier.weight(1f))
        }
    }
    }
}

/** Details page: the options only one kind of element has. With All it lists the kinds; tapping one switches the scope to it. */
@Composable
private fun EditorDetailsPage(bottomPadding: androidx.compose.ui.unit.Dp, scope: Set<EditScope>, target: EditorTarget, onScope: (EditScope) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        if (scope.isAll) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionTitle("Options by element")
                for (sc in listOf(EditScope.INNER, EditScope.CALENDARS, EditScope.GRAPHS)) {
                    Column(Modifier.fillMaxWidth().clickable { onScope(sc) }.padding(vertical = Space.sm)) {
                        Text(sc.label)
                        com.ashrdev.aznd.ui.common.SupportingText(when (sc) {
                            EditScope.INNER -> "Colour from, overlay, blur, blend"
                            EditScope.CALENDARS -> "Highlight type, colours, opacity"
                            else -> "Line and bar colours, selected point"
                        }, maxLines = 4)
                    }
                }
            }
        } else {
            if (EditScope.CALENDARS in scope) CalendarStyleCard(target.calendar, startOpen = true)
            if (EditScope.GRAPHS in scope) GraphStyleCard(target.graph, startOpen = true)
            if (EditScope.CALENDARS !in scope && EditScope.GRAPHS !in scope) com.ashrdev.aznd.ui.common.SupportingText("${scope.names} have no options beyond Look and Shape.", maxLines = 6)
        }
    }
}

/** A compact preview of the picked element types, in context and outlined; All shows a small mix. Collapsible. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorPreviewStrip(scope: Set<EditScope>) {
    EditorPreviewShell(scope.names, key = "editor-preview") { mark ->
        val all = scope.isAll
        fun on(vararg s: EditScope) = all || s.any { it in scope }
        if (on(EditScope.CARD, EditScope.INNER)) Box(mark(!all)) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Card", style = MaterialTheme.typography.labelLarge)
                    com.ashrdev.aznd.ui.theme.InnerCard(open = true, Modifier.fillMaxWidth()) { Text("Inner card", Modifier.padding(Space.sm)) }
                }
            }
        }
        if (on(EditScope.HIGHLIGHT)) Box(mark(!all)) { Card(Modifier.fillMaxWidth(), highlight = true) { Text("Highlight card", Modifier.padding(Space.md), style = MaterialTheme.typography.labelLarge) } }
        if (on(EditScope.BUTTON)) Row(mark(!all), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Button({}) { Text("Button", maxLines = 1) }; OutlinedButton({}) { Text("Outlined", maxLines = 1) }
        }
        if (on(EditScope.FIELD)) Box(mark(!all)) { OutlinedTextField("Text field", {}, label = { Text("Label") }, modifier = Modifier.fillMaxWidth()) }
        if (!all && EditScope.TOP_BAR in scope) Box(mark(true)) { com.ashrdev.aznd.ui.decor.DecorElementSample(com.ashrdev.aznd.ui.decor.DecorTypes.TOP_BAR) }
        if (!all && EditScope.BOTTOM_BAR in scope) Box(mark(true)) { com.ashrdev.aznd.ui.decor.DecorElementSample(com.ashrdev.aznd.ui.decor.DecorTypes.BOTTOM_BAR) }
        if (!all && EditScope.DIALOG in scope) Box(mark(true)) { Card(Modifier.fillMaxWidth()) { Text("Dialog or menu", Modifier.padding(Space.md)) } }
        if (!all && EditScope.CALENDARS in scope) Box(mark(true)) { CalendarPreview(CalendarKind.MONTH) }
        if (!all && EditScope.GRAPHS in scope) Box(mark(true)) { GraphPreviewStrip() }
    }
}
