package com.ashrdev.aznd.ui.decor

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.AdvancedColorPickerDialog
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.common.EditorPreviewShell
import com.ashrdev.aznd.ui.common.InfoButton
import com.ashrdev.aznd.ui.common.MultiChoiceDropdown
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.ThemedMenu
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.settings.ThemeNameDialog
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

private val Pages = listOf(
    BarPage("Decorations", Icons.Default.AutoAwesome),
    BarPage("Placement", Icons.Default.OpenWith),
    BarPage("Screens", Icons.Default.Visibility)
)

private fun edit(id: String, key: String? = null, f: (Decoration) -> Decoration) =
    DecorStore.update(key?.let { "$it$id" }) { d -> d.copy(decorations = d.decorations.map { if (it.id == id) f(it) else it }) }

private fun scopeSummary(d: Decoration): String =
    DecorTypes.byKey(d.type).label + " · " + when {
        d.screens.isEmpty() -> "all screens"
        d.screens.size == 1 -> DecorScreens.label(d.screens.first())
        else -> "${d.screens.size} screens"
    }

/**
 * The decor editor: Decorations (the list, with each one's settings) · Placement and scope (where it sits, how big, on
 * which screens, dragged on a live element) · Preview (sample elements and a poster with the decor on). It is a standalone editor (no Theme | Decor switch). [type] opens it on one element type's decorations.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DecorEditorScreen(onClose: () -> Unit, onHome: () -> Unit, onOpenSettings: () -> Unit, type: String? = null) {
    LaunchedEffect(Unit) { DecorStore.openActiveOrNew() }
    val working by DecorStore.working.collectAsState()
    val dirty by DecorStore.dirty.collectAsState()
    val canUndo by DecorStore.canUndo.collectAsState()
    val pager = rememberPagerState { Pages.size }
    val bar = rememberSubPageBar(pager, Pages)
    var renaming by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var scopeType by rememberSaveable { mutableStateOf(type) }
    val sel = working.decorations.firstOrNull { it.id == selected } ?: working.decorations.firstOrNull { it.type == scopeType } ?: working.decorations.firstOrNull()

    if (renaming) ThemeNameDialog("Rename decor", working.name, { renaming = false }) { n -> renaming = false; DecorStore.rename(n) }
    if (leaving) com.ashrdev.aznd.ui.components.AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Save changes to ${working.name}?") },
        confirmButton = { TextButton({ leaving = false; DecorStore.save(); onClose() }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton({ leaving = false }) { Text("Keep editing") }
                TextButton({ leaving = false; DecorStore.discard(); onClose() }) { Text("Discard") }
            }
        }
    )

    ScreenScaffold(
        // A short title with the decor's own name under it: a long name stays whole at the largest text size (tap either to rename).
        title = "Decor",
        subtitle = working.name,
        onTitleClick = { renaming = true },
        onBack = { if (dirty) leaving = true else onClose() },
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        settingsEnabled = false,
        subPages = bar,
        topBarActions = {
            IconButton(onClick = { DecorStore.undo() }, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
            IconButton(onClick = { DecorStore.save() }, enabled = dirty) { Icon(Icons.Default.Check, contentDescription = "Save") }
        }
    ) { padding ->
        val bottom = padding.calculateBottomPadding()
        val landscape = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
        val previewType = scopeType ?: sel?.type ?: DecorTypes.CARD
        val scopeBar: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.xs)) {
                ChoiceDropdown("Editing", listOf<String?>(null) + DecorTypes.all.map { it.key }, scopeType, { it?.let { k -> DecorTypes.byKey(k).label } ?: "All elements" }, { scopeType = it }, noneText = "All elements")
            }
        }
        // The same strip as the theme editor's: the picked element type, outlined, in context with its decorations drawn.
        val preview: @Composable () -> Unit = {
            EditorPreviewShell(DecorTypes.byKey(previewType).label, key = "editor-preview") { mark ->
                WithDecor(working, sel?.screens?.firstOrNull() ?: DecorRegistry.screensWith(previewType).firstOrNull() ?: "home") {
                    Box(mark(true)) { DecorElementSample(previewType) }
                }
            }
        }
        val pages: @Composable (Modifier) -> Unit = { m ->
            HorizontalPager(pager, m.fillMaxWidth()) { page ->
                when (page) {
                    0 -> DecorationsPage(working, sel?.id, { selected = it }, bottom, scopeType)
                    1 -> PlacementPage(working, sel, { selected = it }, bottom)
                    else -> DecorPreviewPage(working, bottom)
                }
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(0.42f).fillMaxSize().verticalScroll(rememberScrollState())) { scopeBar(); preview() }
            pages(Modifier.weight(0.58f).fillMaxSize())
        } else Column(Modifier.fillMaxSize()) {
            scopeBar()
            preview()
            pages(Modifier.weight(1f))
        }
    }
}

// ----------------------------------------------------------------------------------------------- page 1

@Composable
private fun DecorationsPage(decor: Decor, selectedId: String?, onSelect: (String) -> Unit, bottom: androidx.compose.ui.unit.Dp, filter: String?) {
    var adding by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { com.ashrdev.aznd.ui.decor.DecorStoreContext.persist(uri) }
            val d = Decoration(kind = DecorKind.IMAGE, content = uri.toString(), type = filter ?: DecorTypes.CARD, w = 0.2f, h = 0.2f)
            DecorStore.update { it.copy(decorations = it.decorations + d) }; onSelect(d.id)
        }
    }
    fun add(d: Decoration) { DecorStore.update { it.copy(decorations = it.decorations + d) }; onSelect(d.id) }
    val shown = decor.decorations.filter { filter == null || it.type == filter }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Box {
            Button({ adding = true }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null); Text("  Add decoration", maxLines = 1)
            }
            ThemedMenu(adding, { adding = false }) {
                DropdownMenuItem({ Text("Shape") }, { adding = false; add(Decoration(kind = DecorKind.SHAPE, content = "star", type = filter ?: DecorTypes.CARD)) })
                DropdownMenuItem({ Text("Text") }, { adding = false; add(Decoration(kind = DecorKind.TEXT, content = "Text", type = filter ?: DecorTypes.CARD, w = 0.3f, h = 0.3f)) })
                DropdownMenuItem({ Text("Image") }, { adding = false; picker.launch(arrayOf("image/*")) })
            }
        }
        if (shown.isEmpty()) Text(
            if (decor.decorations.isEmpty()) "Nothing yet. Add a shape, a text or an image." else "No decorations on this element.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        for (d in shown) DecorationCard(d, d.id == selectedId, onSelect)
    }
}

@Composable
private fun DecorationCard(d: Decoration, selected: Boolean, onSelect: (String) -> Unit) {
    var pickFor by remember { mutableStateOf<Int?>(null) }
    val shape = if (d.kind == DecorKind.SHAPE) DecorShapes.byId(d.content) else null
    val slots = shape?.slots ?: listOf("Colour")
    pickFor?.let { i ->
        AdvancedColorPickerDialog("Colour", 0xFFC62828.toInt(), { pickFor = null }, onPick = { argb: Int ->
            pickFor = null
            edit(d.id) { x -> x.copy(colors = padColors(x.colors, i, slots.size, ColorRef.fixed(argb or (0xFF shl 24)))) }
        })
    }
    CollapsibleCard(d.title() + if (d.enabled) "" else " (off)", scopeSummary(d), key = "decor-${d.id}", startOpen = selected) {
        ChoiceDropdown("Kind", DecorKind.entries, d.kind, { it.label }, { k ->
            edit(d.id) { x -> x.copy(kind = k, content = when (k) { DecorKind.SHAPE -> "star"; DecorKind.TEXT -> "Text"; DecorKind.IMAGE -> x.content }, colors = emptyList()) }
        })
        when (d.kind) {
            DecorKind.SHAPE -> {
                val all = DecorShapes.all
                ChoiceDropdown("Shape", all, shape, { "${it.group} · ${it.label}" }, { s -> edit(d.id) { x -> x.copy(content = s.id, colors = emptyList(), keepRatio = true, h = if (s.aspect == 0f) 0.07f else x.h) } },
                    info = "Built-in vector art, drawn in code so it stays sharp at any size and follows the theme's colours.")
            }
            DecorKind.TEXT -> {
                OutlinedTextField(d.content, { t -> edit(d.id, "t") { it.copy(content = t) } }, label = { Text("Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SwitchLine("Bold", d.bold) { b -> edit(d.id) { it.copy(bold = b) } }
            }
            DecorKind.IMAGE -> Text(d.content.substringAfterLast('/').take(40), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (d.kind != DecorKind.IMAGE) slots.forEachIndexed { i, slotName ->
            val ref = d.colors.getOrNull(i)
            val roles = listOf<DecorRole?>(null) + DecorRole.entries
            val current = ref?.role
            val text = when { ref == null -> "Default"; ref.role != null -> ref.role.label; else -> "Custom" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).background(Color(previewColor(d, i)), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                Box(Modifier.weight(1f).padding(start = Space.sm)) {
                    ChoiceDropdown(if (slots.size > 1) slotName else "Colour", roles, if (ref == null) null else current, { it?.label ?: "Default" }, { r ->
                        edit(d.id) { x -> x.copy(colors = if (r == null) x.colors.take(i) else padColors(x.colors, i, slots.size, ColorRef.of(r))) }
                    }, noneText = text, info = if (i == 0) "Follows the theme's role, so the decoration recolours with the theme. Custom is a fixed colour." else null)
                }
                TextButton({ pickFor = i }) { Text("Custom") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Shown", Modifier.weight(1f)); Switch(d.enabled, { v -> edit(d.id) { it.copy(enabled = v) } })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton({ onSelect(d.id) }) { Text("Select") }
            IconButton({
                val copy = d.copy(id = newDecorId(), name = d.title() + " copy", ox = d.ox + 0.03f, oy = d.oy + 0.03f)
                DecorStore.update { x -> x.copy(decorations = x.decorations + copy) }; onSelect(copy.id)
            }) { Icon(Icons.Default.ContentCopy, "Duplicate") }
            IconButton({ DecorStore.update { x -> x.copy(decorations = x.decorations.filterNot { it.id == d.id }) } }) { Icon(Icons.Default.Delete, "Delete") }
        }
    }
}

/** [cur] with slot [i] set to [v]; slots before it that are unset hold the "default" mark (a fixed, fully transparent colour). */
private fun padColors(cur: List<ColorRef>, i: Int, @Suppress("UNUSED_PARAMETER") n: Int, v: ColorRef): List<ColorRef> {
    val out = ArrayList<ColorRef>(cur)
    while (out.size <= i) out += ColorRef.fixed(0)
    out[i] = v
    return out
}

@Composable
private fun previewColor(d: Decoration, slot: Int): Int {
    val env = rememberDecorEnv()
    return DecorRender.colorsOf(d, env).getOrElse(slot) { 0xFF888888.toInt() }
}

@Composable
private fun SwitchLine(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(v, onChange, Modifier.semantics { contentDescription = label }) }
}

// ----------------------------------------------------------------------------------------------- page 2

@Composable
private fun PlacementPage(decor: Decor, sel: Decoration?, onSelect: (String) -> Unit, bottom: androidx.compose.ui.unit.Dp) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        if (sel == null) { Text("Add a decoration first.", style = MaterialTheme.typography.bodyMedium); return@Column }
        ChoiceDropdown("Decoration", decor.decorations, sel, { it.title() }, { onSelect(it.id) })
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Drag the dashed box on the element", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DragPreview(decor, sel)
            }
        }
        CollapsibleCard("Scope", scopeSummary(sel), key = "decor-scope") {
            ChoiceDropdown("Element", DecorTypes.all, DecorTypes.byKey(sel.type), { "${it.group} · ${it.label}" }, { t -> edit(sel.id) { it.copy(type = t.key, screens = emptySet()) } },
                info = "The kind of element this decoration is attached to. Every card, bar or Flex module of that kind carries it.")
            val known = DecorRegistry.screensWith(sel.type)
            val options = (known + sel.screens).distinct().ifEmpty { listOf("home") }
            MultiChoiceDropdown("Screens", options, if (sel.screens.isEmpty()) options.toSet() else sel.screens.intersect(options.toSet()).ifEmpty { options.toSet() },
                { DecorScreens.label(it) }, { set -> edit(sel.id) { it.copy(screens = if (set.size == options.size) emptySet() else set) } },
                allText = "All screens",
                info = "Where it shows. The list comes from every screen that has this element, including screens added later: the app records each element it draws.")
        }
        CollapsibleCard("Placement", sel.anchor.label, key = "decor-place") {
            ChoiceDropdown("Anchor", DecorAnchor.entries, sel.anchor, { it.label }, { a -> edit(sel.id) { it.copy(anchor = a) } },
                info = "Which edge, corner or the centre of the element the decoration is pinned to. Offset moves it from there.")
            if (sel.pxX) Px("Offset across", sel.ox, -1080f..1080f) { v -> edit(sel.id, "ox") { it.copy(ox = v) } }
            else Pct("Offset across", sel.ox, -1f..1f, "dec-ox") { v -> edit(sel.id, "ox") { it.copy(ox = v) } }
            if (sel.pxY) Px("Offset down", sel.oy, -1920f..1920f) { v -> edit(sel.id, "oy") { it.copy(oy = v) } }
            else Pct("Offset down", sel.oy, -1f..1f, "dec-oy") { v -> edit(sel.id, "oy") { it.copy(oy = v) } }
            if (sel.pxX) Px("Width", sel.w, 1f..1080f) { v -> edit(sel.id, "w") { it.copy(w = v) } }
            else Pct("Width", sel.w, 0.02f..1.5f, "dec-w") { v -> edit(sel.id, "w") { it.copy(w = v) } }
            val stretch = sel.kind == DecorKind.SHAPE && (DecorShapes.byId(sel.content)?.aspect ?: 1f) == 0f
            if (sel.pxY) Px("Height", sel.h, 1f..1920f) { v -> edit(sel.id, "h") { it.copy(h = v) } }
            else if (!sel.keepRatio || stretch) Pct(if (stretch && sel.keepRatio) "Thickness" else "Height", sel.h, 0.02f..1.5f, "dec-h") { v -> edit(sel.id, "h") { it.copy(h = v) } }
            SwitchLine("Keep proportions", sel.keepRatio) { v -> edit(sel.id) { it.copy(keepRatio = v) } }
            Deg("Rotation", sel.rotation) { v -> edit(sel.id, "rot") { it.copy(rotation = v) } }
            Pct("Opacity", sel.opacity, 0f..1f, "dec-o") { v -> edit(sel.id, "op") { it.copy(opacity = v) } }
            ChoiceDropdown("Layer", DecorLayer.entries, sel.layer, { it.label }, { l -> edit(sel.id) { it.copy(layer = l) } },
                info = "Behind content draws over the element's fill but under its text; in front draws over everything.")
            SwitchLine("Clip to the element", sel.clip) { v -> edit(sel.id) { it.copy(clip = v) } }
            SwitchLine("Mirror", sel.flip) { v -> edit(sel.id) { it.copy(flip = v) } }
        }
    }
}

@Composable
private fun Pct(label: String, value: Float, range: ClosedFloatingPointRange<Float>, @Suppress("UNUSED_PARAMETER") key: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.widthIn(min = 92.dp, max = 120.dp), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
        Slider(value.coerceIn(range), { onChange((it * 100).roundToInt() / 100f) }, Modifier.weight(1f).semantics { contentDescription = label }, valueRange = range)
        Text("${(value * 100).roundToInt()}%", Modifier.widthIn(min = 44.dp), style = MaterialTheme.typography.bodySmall)
    }
}

/** A size or offset in card pixels (decorations made from a Flex style's old elements keep their pixel numbers). */
@Composable
private fun Px(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.widthIn(min = 92.dp, max = 120.dp), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
        Slider(value.coerceIn(range), { onChange(it.roundToInt().toFloat()) }, Modifier.weight(1f).semantics { contentDescription = label }, valueRange = range)
        Text("${value.roundToInt()} px", Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Deg(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.widthIn(min = 92.dp, max = 120.dp), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
        Slider(value.coerceIn(-180f, 180f), { onChange(it.roundToInt().toFloat()) }, Modifier.weight(1f).semantics { contentDescription = label }, valueRange = -180f..180f)
        Text("${value.roundToInt()}°", Modifier.widthIn(min = 44.dp), style = MaterialTheme.typography.bodySmall)
    }
}

/** The element the decoration is on, with a dashed outline round the decoration; dragging moves it. */
@Composable
private fun DragPreview(decor: Decor, sel: Decoration) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val env = rememberDecorEnv()
    val screen = sel.screens.firstOrNull() ?: DecorRegistry.screensWith(sel.type).firstOrNull() ?: "home"
    val outline = MaterialTheme.colorScheme.tertiary
    WithDecor(decor, screen) {
        Box(
            Modifier.fillMaxWidth().onSizeChanged { size = it }
                .pointerInput(sel.id) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        if (size.width > 0 && size.height > 0) edit(sel.id, "drag") {
                            // A pixel axis moves by card pixels (a Flex poster is 1080 wide), the others by shares of the element.
                            it.copy(
                                ox = it.ox + if (it.pxX) drag.x / size.width * 1080f else drag.x / size.width,
                                oy = it.oy + if (it.pxY) drag.y / size.width * 1080f else drag.y / size.height
                            )
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    val b = DecorRender.boxOf(sel, env, size.width.toFloat(), size.height.toFloat())
                    drawRect(outline, Offset(b[0], b[1]), Size(b[2], b[3]), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                }
        ) { DecorElementSample(sel.type, Modifier.padding(bottom = Space.lg)) }
    }
}

// ----------------------------------------------------------------------------------------------- page 3

@Composable
private fun DecorPreviewPage(decor: Decor, bottom: androidx.compose.ui.unit.Dp) {
    val screens = DecorRegistry.screens()
    var screen by rememberSaveable { mutableStateOf("home") }
    val dark = com.ashrdev.aznd.ui.settings.appShowsDark()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        ChoiceDropdown("Screen", screens, screen, { DecorScreens.label(it) }, { screen = it },
            info = "How the decor looks on each screen. Only the decorations scoped to that screen are drawn.")
        if (screen == DecorScreens.FLEX_POSTER) {
            com.ashrdev.aznd.ui.common.share.FlexPosterSample(decor, dark)
        } else WithDecor(decor, screen) {
            val types = DecorRegistry.typesOf(screen)
            val order = DecorTypes.app.map { it.key }.filter { it in types }
            if (DecorTypes.TOP_BAR in order) DecorElementSample(DecorTypes.TOP_BAR, Modifier.padding(bottom = Space.lg))
            for (t in order) if (t != DecorTypes.TOP_BAR && t != DecorTypes.BOTTOM_BAR && t != DecorTypes.SCREEN) DecorElementSample(t)
            if (DecorTypes.BOTTOM_BAR in order) DecorElementSample(DecorTypes.BOTTOM_BAR)
            if (DecorTypes.SCREEN in order) DecorElementSample(DecorTypes.SCREEN, Modifier.widthIn(max = 220.dp))
        }
    }
}
