package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.SupportingText
import com.ashrdev.aznd.ui.common.isLargeText
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.decor.Decor
import com.ashrdev.aznd.ui.decor.DecorEditorScreen
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.DecorTypes
import com.ashrdev.aznd.ui.settings.EditorModeToggle
import com.ashrdev.aznd.ui.settings.ElementCard
import com.ashrdev.aznd.ui.settings.appShowsDark
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The Flex style pages (Settings -> Flex -> Theme | Preview | Decor), the same model as Appearance: a chooser of the style at the top
 * of Theme and Decor, then one card per element (the poster and each card type, the "modules") with a small sample poster in the
 * style. Theme shows the style without its decor and Decor shows the decor on neutral posters, unless the menu's "Show decor" /
 * "Show theme" is on; Preview shows both, view-only. Edit on a card opens the editor at that element: the style editor
 * (FlexStyleEditor, Theme | Text | Decorations) on its page, or the shared Decor editor on the module's decorations.
 */

/** Where the style editor opens: [style] on [page] with [tile] selected, or on the Decor side at [decorType]. */
internal data class FlexStyleJump(
    val style: FlexPosterStyle,
    val page: Int = STYLE_ED_TEXT,
    val tile: FlexBlockType? = null,
    val decor: Boolean = false,
    val decorType: String? = null
)

/** What the pages need from the screen that hosts them. */
internal class FlexStyleHub(
    val styles: List<FlexPosterStyle>,
    val style: FlexPosterStyle,
    val sample: StyleEdSample?,
    val onSelect: (String) -> Unit,
    val onNew: () -> Unit,
    /** Edit (or Duplicate and edit, for a built-in) on the style, at a page and tile. */
    val onEdit: (page: Int, tile: FlexBlockType?) -> Unit,
    val onSetDecor: (String?) -> Unit,
    /** Opens the Decor editor on the style's decor (a new one when [fresh] or when it has none), at an element type. */
    val onEditDecor: (type: String?, fresh: Boolean) -> Unit
)

/**
 * Opens the decor of [style] for editing and returns the style that names it: a built-in decor is copied (presets are read-only),
 * and a style with none (or [fresh]) gets a new one. A decor already open in the editor is left as it is.
 */
internal fun flexStyleWithDecorToEdit(style: FlexPosterStyle, fresh: Boolean): FlexPosterStyle {
    val own = style.decorId?.takeIf { DecorStore.byId(it) != null }
    if (!fresh && own != null && DecorStore.working.value.id == own) return style
    val d = if (own != null && !fresh) DecorStore.edit(own) else DecorStore.create()
    return if (d.id == style.decorId) style else style.copy(decorId = d.id)
}

@Composable
private fun StylePage(bottom: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = Space.lg, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
        content = content
    )
}

/** Two buttons side by side; at large text each takes a full row so its label is never cut. */
@Composable
private fun ChooserButtons(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (isLargeText()) {
        first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth())
    } else Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
        first(Modifier.weight(1f)); second(Modifier.weight(1f))
    }
}

@Composable
private fun StyleChooser(hub: FlexStyleHub) {
    Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("Style", style = MaterialTheme.typography.titleMedium)
        ChoiceDropdown("Style", hub.styles, hub.style, { it.name + if (it.isShipped) " (built in)" else "" }, { hub.onSelect(it.id) },
            info = "How a poster's text, colours and decorations look: the built-in styles and your own. A built-in style is read-only: editing it makes a copy.")
        ChooserButtons(
            { m -> Button({ hub.onEdit(STYLE_ED_TEXT, null) }, m) { Text(if (hub.style.isShipped) "Duplicate and edit" else "Edit", textAlign = TextAlign.Center) } },
            { m -> OutlinedButton(hub.onNew, m) { Text("New style", textAlign = TextAlign.Center) } }
        )
    }
}

@Composable
private fun DecorChooser(hub: FlexStyleHub) {
    val decors by DecorStore.decors.collectAsState()
    val options = listOf(Decor.None) + decors
    val current = options.firstOrNull { it.id == hub.style.decorId } ?: Decor.None
    Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("Decor", style = MaterialTheme.typography.titleMedium)
        ChoiceDropdown("Decor", options, current, { it.name }, { hub.onSetDecor(it.id.takeIf { id -> id != Decor.None.id }) },
            info = "The shared decor (the app's decorations) that posters of this style wear: the poster and each card type can carry shapes, images and text.")
        ChooserButtons(
            { m ->
                Button({ hub.onEditDecor(null, false) }, m, enabled = current.id != Decor.None.id) {
                    Text(if (current.builtIn) "Duplicate and edit" else "Edit", textAlign = TextAlign.Center)
                }
            },
            { m -> OutlinedButton({ hub.onEditDecor(null, true) }, m) { Text("New decor", textAlign = TextAlign.Center) } }
        )
    }
}

/** A small poster with only the cards of [types] (the whole poster when null): one module as the style draws it. */
@Composable
private fun ModuleSample(hub: FlexStyleHub, types: Set<FlexBlockType>?, decor: Decor?, style: FlexPosterStyle?, dark: Boolean) {
    val sample = hub.sample
    if (sample == null) {
        CircularProgressIndicator(Modifier.padding(Space.md))
        return
    }
    if (types == null) FlexPosterSample(decor, dark, Modifier.widthIn(max = 240.dp), style, sample = sample)
    else FlexPosterSample(decor, dark, Modifier.widthIn(max = 300.dp), style, 480, types, FlexAspect.FREE, sample)
}

private fun FlexPosterStyle.themeSummary(): String = if (theme != null) "Own theme" else "Poster's colours"

/** Theme page: the chooser, then the poster's colours and fills and each module's text styles, drawn without the decor unless [showDecor]. */
@Composable
internal fun FlexStyleThemePage(hub: FlexStyleHub, bottom: Dp, showDecor: Boolean) {
    val dark = appShowsDark()
    val style = hub.style
    val shown = if (showDecor) style else style.copy(decorId = null)
    StylePage(bottom) {
        StyleChooser(hub)
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Text("Elements", style = MaterialTheme.typography.titleMedium)
            ElementCard("Poster colours and fills", { hub.onEdit(STYLE_ED_THEME, null) }) {
                SupportingText(style.themeSummary())
                ModuleSample(hub, null, null, shown, dark)
            }
            ElementCard("Text and font", { hub.onEdit(STYLE_ED_TEXT, null) }) {
                SupportingText((style.font?.label ?: "Poster's font") + " · " + style.roles.size + " text styles")
                ModuleSample(hub, setOf(FlexBlockType.HEADER, FlexBlockType.DAY_NOTE), null, shown, dark)
            }
            for (t in FlexBlockType.entries.filter { it.textRoles().isNotEmpty() }) {
                val own = style.tileRoles[t]?.size ?: 0
                ElementCard(t.label, { hub.onEdit(STYLE_ED_TEXT, t) }) {
                    SupportingText(if (own == 0) "Uses the poster's text styles" else if (own == 1) "1 text style of its own" else "$own text styles of its own")
                    ModuleSample(hub, setOf(t), null, shown, dark)
                }
            }
        }
    }
}

/** Preview page: the whole style, theme and decor together, on a poster of the chosen size and on each module. View-only. */
@Composable
internal fun FlexStylePreviewPage(hub: FlexStyleHub, bottom: Dp) {
    val style = hub.style
    var aspectName by rememberSaveable { mutableStateOf(FlexAspect.PORTRAIT.name) }
    val aspect = FlexAspect.valueOf(aspectName)
    val appDark = appShowsDark()
    var dark by rememberSaveable { mutableStateOf(appDark) }
    StylePage(bottom) {
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(style.name, style = MaterialTheme.typography.titleMedium)
            SupportingText(style.themeSummary() + " · " + (style.font?.label ?: "Poster's font"))
            ChoiceDropdown("Size", FlexAspect.entries, aspect, { it.label }, { aspectName = it.name })
            if (style.theme == null) ChoiceDropdown("Look", listOf(true, false), dark, { if (it) "Dark" else "Light" }, { dark = it },
                info = "The sample poster's colours when the style has no theme of its own.")
            if (hub.sample == null) CircularProgressIndicator(Modifier.padding(Space.md))
            else FlexPosterSample(null, dark, Modifier.widthIn(max = 360.dp), style, 720, aspect = aspect, sample = hub.sample)
        }
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Text("Cards", style = MaterialTheme.typography.titleMedium)
            for (t in FlexBlockType.entries) ElementCard(t.label, null) { ModuleSample(hub, setOf(t), null, style, dark) }
        }
    }
}

/** Decor page: the decor chooser, then the poster and each module with its decorations, on neutral posters unless [showTheme]. */
@Composable
internal fun FlexStyleDecorPage(hub: FlexStyleHub, bottom: Dp, showTheme: Boolean) {
    val dark = appShowsDark()
    val decors by DecorStore.decors.collectAsState()
    val decor = decors.firstOrNull { it.id == hub.style.decorId }
    val look = if (showTheme) hub.style else null
    StylePage(bottom) {
        DecorChooser(hub)
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Text("Elements", style = MaterialTheme.typography.titleMedium)
            val elements = listOf<FlexBlockType?>(null) + FlexBlockType.entries
            for (t in elements) {
                val type = if (t == null) DecorTypes.POSTER else DecorTypes.flexKey(t)
                val count = decor?.decorations?.count { it.enabled && it.type == type } ?: 0
                ElementCard(DecorTypes.byKey(type).label, { hub.onEditDecor(type, false) }) {
                    SupportingText(if (count == 0) "No decorations" else if (count == 1) "1 decoration" else "$count decorations")
                    ModuleSample(hub, t?.let { setOf(it) }, decor, look, dark)
                }
            }
        }
    }
}

/** Rename, delete and reset (built-in) of [style], each after its question. [onChanged] says the stored styles changed. */
@Composable
internal fun FlexStyleDialogs(dialog: FlexStyleDialog?, style: FlexPosterStyle, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { FlexPosterStyleStore(context) }
    when (dialog) {
        FlexStyleDialog.RENAME -> com.ashrdev.aznd.ui.settings.ThemeNameDialog("Rename style", style.name, onDismiss, "Style name") { name ->
            onDismiss()
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { store.save(style.copy(name = name.trim())) } }
                onChanged()
            }
        }
        FlexStyleDialog.DELETE -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete \"${style.name}\"?") },
            text = { Text("The style and its pictures are removed. Posters that use it go back to Plain.") },
            confirmButton = {
                TextButton(onClick = {
                    onDismiss()
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { store.delete(style.id) } }
                        onChanged()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } }
        )
        FlexStyleDialog.RESET -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Reset \"${style.name}\"?") },
            text = { Text("The style goes back to the design it came with. Your changes to it are lost.") },
            confirmButton = {
                TextButton(onClick = {
                    onDismiss()
                    scope.launch {
                        val done = withContext(Dispatchers.IO) { runCatching { store.reset(style.id) }.getOrNull() }
                        onChanged()
                        Toast.makeText(context, if (done != null) "Style reset" else "Couldn't reset the style", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } }
        )
        null -> {}
    }
}

internal enum class FlexStyleDialog { RENAME, DELETE, RESET }

/**
 * The editors of one style behind a Theme | Decor switch: the style editor on the Theme side, the shared Decor editor on the Decor
 * side. The draft of the style editor is kept while the Decor side is open. Leaving the Decor side that the switch went to returns
 * to the Theme side the editor opened on.
 */
@Composable
internal fun FlexStyleEditHost(jump: FlexStyleJump, onClose: () -> Unit, onSaved: () -> Unit, onHome: () -> Unit, onOpenSettings: () -> Unit) {
    var decor by rememberSaveable { mutableStateOf(jump.decor) }
    var draft by remember { mutableStateOf(jump.style) }
    val toggle: @Composable () -> Unit = {
        EditorModeToggle(decor) { on ->
            if (on) draft = flexStyleWithDecorToEdit(draft, false)
            decor = on
        }
    }
    if (decor) {
        DecorEditorScreen(toggle, { if (jump.decor) onClose() else decor = false }, onHome, onOpenSettings, jump.decorType)
    } else {
        FlexStyleEditor(
            initial = draft,
            onClose = onClose,
            onSaved = onSaved,
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            startPage = jump.page,
            startTile = jump.tile,
            baseline = jump.style,
            onDraft = { draft = it },
            modeToggle = toggle
        )
    }
}
