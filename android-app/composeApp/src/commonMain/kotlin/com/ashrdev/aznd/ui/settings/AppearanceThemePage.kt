package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import com.ashrdev.aznd.ui.common.horizontalEdgeFade
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.AdvancedColorPickerDialog
import com.ashrdev.aznd.ui.common.InfoButton
import com.ashrdev.aznd.ui.common.share.DropdownField
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.theme.ContrastShade
import com.ashrdev.aznd.ui.theme.HighContrast
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeKind
import com.ashrdev.aznd.ui.theme.ThemeDef
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.ThemeMode
import com.ashrdev.aznd.ui.theme.ThemeStore
import com.ashrdev.aznd.ui.theme.dynamicColorSupported
import com.ashrdev.aznd.ui.theme.toHexString

private const val NEW_THEME_TARGET = "+new"

/**
 * Appearance, left page: the theme chooser, then every element with the theme's colours, patterns and gradients (decor hidden
 * unless [showDecor]). [onEdit] opens the theme editor, at an element when given one.
 */
@Composable
fun AppearanceThemePage(bottomPadding: Dp, showDecor: Boolean, onEdit: (EditorTarget) -> Unit) {
    val themes by ThemeLibrary.themes.collectAsState()
    val working by ThemeLibrary.working.collectAsState()
    val dirty by ThemeLibrary.dirty.collectAsState()
    val settings by ThemeStore.draft.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var duplicateFor by remember { mutableStateOf<EditorTarget?>(null) }
    var askBefore by remember { mutableStateOf<String?>(null) }
    var heldBase by remember { mutableStateOf<Int?>(null) }
    var pickBaseFor by remember { mutableStateOf<String?>(null) }
    var pickActive by remember { mutableStateOf(false) }

    fun choose(id: String) {
        ThemeLibrary.select(id)
        ThemeStore.commitNow()
    }

    fun proceed(target: String) {
        val color = heldBase
        heldBase = null
        when {
            target == NEW_THEME_TARGET -> creating = true
            color != null -> {
                ThemeLibrary.setBaseFor(target, color)
                ThemeStore.commitNow()
            }
            else -> choose(target)
        }
    }

    val wheelSupported = dynamicColorSupported
    val followsBase = working.kind == ThemeKind.MONO || (working.kind == ThemeKind.TEMPLATE && working.variable)
    val base = remember(working.id, settings.baseColor) { opaque(ThemeLibrary.baseOf(working.id)) }
    val shade = remember(working.id, settings.shade) { ThemeLibrary.shadeOf(working.id) }

    if (creating) NewThemeDialog(themes.filter { it.kind != ThemeKind.WALLPAPER }, working.id, onDismiss = { creating = false }) { presetId, name ->
        creating = false
        ThemeLibrary.select(presetId)
        ThemeLibrary.saveAsNew(name)
        ThemeStore.commitNow()
        onEdit(EditorTarget())
    }
    duplicateFor?.let { at ->
        ThemeNameDialog("Duplicate and edit", "${working.name} copy", { duplicateFor = null }) { name ->
            duplicateFor = null
            ThemeLibrary.saveAsNew(name)
            ThemeStore.commitNow()
            onEdit(at)
        }
    }
    // A preset is read-only: editing it first makes a named copy.
    fun edit(at: EditorTarget) { if (working.builtIn) duplicateFor = at else onEdit(at) }

    askBefore?.let { target ->
        AlertDialog(
            onDismissRequest = {
                askBefore = null
                heldBase = null
            },
            title = { Text("Save changes to ${working.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    ThemeLibrary.save()
                    askBefore = null
                    proceed(target)
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        askBefore = null
                        heldBase = null
                    }) { Text("Cancel") }
                    TextButton(onClick = {
                        askBefore = null
                        proceed(target)
                    }) { Text("Discard") }
                }
            }
        )
    }

    pickBaseFor?.let { id ->
        AdvancedColorPickerDialog(
            title = "Base colour",
            initial = opaque(ThemeLibrary.baseOf(id)),
            onDismiss = { pickBaseFor = null },
            onPick = { picked ->
                if (id != working.id && dirty) {
                    heldBase = picked
                    askBefore = id
                } else {
                    ThemeLibrary.setBaseFor(id, picked)
                    ThemeStore.commitNow()
                }
                pickBaseFor = null
            }
        )
    }

    if (pickActive) {
        AdvancedColorPickerDialog(
            title = "Base colour",
            initial = base,
            onDismiss = { pickActive = false },
            onPick = { picked ->
                ThemeLibrary.setBase(picked)
                pickActive = false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        Box(modifier = Modifier.padding(horizontal = Space.lg)) { SectionTitle("Themes") }
        val themeRow = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyRow(
            state = themeRow,
            modifier = Modifier.horizontalEdgeFade(themeRow),
            contentPadding = PaddingValues(horizontal = Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            items(themes, key = { it.id }) { listed ->
                val def = if (listed.id == working.id) working else listed
                val tileFollowsBase = def.kind == ThemeKind.MONO || (def.kind == ThemeKind.TEMPLATE && def.variable)
                val enabled = def.kind != ThemeKind.WALLPAPER || wheelSupported
                ThemeTile(
                    def = def,
                    selected = def.id == working.id,
                    enabled = enabled,
                    onClick = {
                        if (def.id != working.id) {
                            if (dirty) askBefore = def.id else choose(def.id)
                        }
                    },
                    onPickBase = if (tileFollowsBase && enabled) ({ pickBaseFor = def.id }) else null
                )
            }
            item(key = "add") { AddThemeTile(onClick = {
                if (dirty) askBefore = NEW_THEME_TARGET else creating = true
            }) }
        }

        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(working.name, style = MaterialTheme.typography.titleMedium)
            if (working.kind == ThemeKind.WALLPAPER) {
                Text("Colours come from your wallpaper. Each element below can still be edited (shape, border, details): Edit makes a copy first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                com.ashrdev.aznd.ui.components.Button(
                    onClick = { edit(EditorTarget()) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (working.builtIn) "Duplicate and edit" else "Edit") }
            }
        }
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            SectionTitle("Elements")
            ThemeElementPreviews(showDecor, onEdit = { edit(it) })
        }
    }
}

/** New theme: pick the preset it starts from and name it. */
@Composable
private fun NewThemeDialog(presets: List<ThemeDef>, current: String, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var from by remember { mutableStateOf(presets.firstOrNull { it.id == current } ?: presets.first()) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New theme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                com.ashrdev.aznd.ui.common.ChoiceDropdown("Start from", presets, from, { it.name }, { from = it; if (name.isBlank()) name = "" },
                    info = "The new theme begins as a copy of this one; edit it freely afterwards.")
                com.ashrdev.aznd.ui.components.OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton({ onConfirm(from.id, name.ifBlank { "${from.name} copy" }) }) { Text("Create") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}
