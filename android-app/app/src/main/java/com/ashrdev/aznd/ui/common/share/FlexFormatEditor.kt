@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * The format editor (see FlexFormat.kt): edits one format on a sample poster. This file is the screen: the top bar
 * (Discard, Save), the state (the draft, undo, selection, the rendered preview), and the layout of preview and panel.
 *
 *  - FlexFormatEditorPreview.kt  the sample, the off-thread render, the preview canvas with its gestures
 *  - FlexFormatEditorPanels.kt   the panel's sections (text styles, decorations, the selected decoration, name, space)
 *  - FlexFormatEditorColor.kt    the colour rule editor
 *
 * The draft is an ordinary FlexFormat held in state; every change goes through [edit], which pushes the old one on the
 * undo stack. The preview is a bitmap made off the main thread from the draft (debounced), so the screen never waits on
 * the painter. A PNG imported while editing lives in the format's folder from the moment it is picked, and the store only
 * prunes unreferenced files when the format is saved (or [FlexFormatStore.discardUnsaved] on leaving), so it survives until Save.
 */

private enum class PanelMode(val level: Float) { COLLAPSED(0f), HALF(1f), FULL(2f) }

private const val PANEL_MS = 220
private const val EDITOR_PREFS = "flex_format_editor"
private const val HINT_SEEN = "hint_seen"

/** The height of the panel's handle and header row when it is closed up. */
private val HANDLE_HEIGHT = 24.dp
private val HEADER_HEIGHT = 52.dp

private fun aspectLabel(a: FlexAspect): String = when (a) {
    FlexAspect.SQUARE -> "1:1"
    FlexAspect.PORTRAIT -> "4:5"
    FlexAspect.STORY -> "9:16"
    FlexAspect.WIDE -> "16:9"
    FlexAspect.FREE -> "Free"
}

private fun FlexFormat.withElement(el: FlexElement): FlexFormat =
    copy(elements = elements.map { if (it.id == el.id) el else it })

/**
 * The full-screen editor of one format. [onClose] leaves without saving (the editor has already asked about unsaved
 * changes); [onSaved] says the format was stored (the caller then closes the editor).
 */
@Composable
internal fun FlexFormatEditor(
    initial: FlexFormat,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    remember(context) { FlexFonts.attach(context) }
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences(EDITOR_PREFS, Context.MODE_PRIVATE) }

    var draft by remember { mutableStateOf(initial) }
    val history = remember { UndoStack<FlexFormat>() }
    /** How long the preview waits after a change before it is drawn again (a longer wait while typing). */
    val renderDelay = remember { longArrayOf(120L) }

    var selTile by remember { mutableStateOf<FlexBlockType?>(null) }
    var selElementId by remember { mutableStateOf<String?>(null) }
    var selBlockId by remember { mutableStateOf<Int?>(null) }
    var panel by remember { mutableStateOf(PanelMode.COLLAPSED) }
    var aspect by remember { mutableStateOf(FlexAspect.PORTRAIT) }
    var dark by remember { mutableStateOf(true) }
    var exportSize by remember { mutableStateOf(false) }
    var typeOverride by remember { mutableStateOf<Set<FlexBlockType>?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf(!prefs.getBoolean(HINT_SEEN, false)) }

    fun edit(next: FlexFormat, continuous: Boolean, slow: Boolean) {
        val now = draft
        if (next == now) return
        history.push(now, continuous)
        renderDelay[0] = if (slow) 250L else 120L
        draft = next
    }

    fun undo() {
        history.undo(draft)?.let {
            renderDelay[0] = 120L
            draft = it
        }
    }

    fun redo() {
        history.redo(draft)?.let {
            renderDelay[0] = 120L
            draft = it
        }
    }

    // Selection: one thing at a time, a tile type or a decoration.
    val selElement = selElementId?.let { id -> draft.elements.firstOrNull { it.id == id } }
    val hasSel = selTile != null || selElement != null
    val selectionGone = selElementId != null && selElement == null
    LaunchedEffect(selectionGone) {
        if (selectionGone) {
            selElementId = null
            selBlockId = null
        }
    }
    fun clearSelection() {
        selTile = null
        selElementId = null
        selBlockId = null
    }
    fun pickTile(t: FlexBlockType?) {
        selElementId = null
        selBlockId = null
        selTile = t
    }
    fun pickElement(id: String, block: Int?) {
        selTile = null
        selElementId = id
        selBlockId = block
    }

    // The panel opens with a selection and closes up without one.
    LaunchedEffect(hasSel) {
        if (hasSel) {
            if (panel == PanelMode.COLLAPSED) panel = PanelMode.HALF
        } else if (panel == PanelMode.HALF) {
            panel = PanelMode.COLLAPSED
        }
    }

    // The sample poster: content and pictures once, the tiling per size and set of tile types, the picture per draft.
    val sample by produceState<FmtEdSample?>(null) {
        value = runCatching { fmtEdLoadSample(context) }.getOrNull()
    }
    val types = typeOverride ?: fmtEdDefaultTypes(aspect)
    // What of the draft changes the tiling: wrappers lengthen text, the font changes its width, insets take room. Decorations
    // do not, so moving one never refits.
    val fitKey = remember(draft) { draft.copy(name = "", elements = emptyList(), updatedAt = 0L) }
    val fitted by produceState<FlexSpec?>(null, sample, aspect, types, fitKey) {
        val s = sample ?: return@produceState
        // After the first fit, wait for the typing to pause before fitting again.
        if (value != null) delay(350L)
        val format = draft
        value = withContext(Dispatchers.Default) {
            val spec = FlexSpec(flexStyleOf(FlexPalettes.Midnight, aspect), fmtEdBlocks(s.content, types))
            fittedTo(FlexFormats.preview(spec, format), s.content, s.assets)
        }
    }
    var frame by remember { mutableStateOf<FmtEdFrame?>(null) }
    val renderLock = remember { Mutex() }
    LaunchedEffect(sample, fitted, dark, draft, exportSize, dragging) {
        val s = sample ?: return@LaunchedEffect
        val f = fitted ?: return@LaunchedEffect
        // A finger is down on a decoration: the outline follows it, the picture is made again when it lifts.
        if (dragging) return@LaunchedEffect
        if (frame != null) delay(renderDelay[0])
        val look = fmtEdLook(f, dark)
        val format = draft
        val width = fmtEdBitmapWidth(f.style.aspect, exportSize)
        val made = renderLock.withLock {
            withContext(Dispatchers.Default) { runCatching { fmtEdRender(look, format, s, width) }.getOrNull() }
        }
        if (made != null) frame = made
    }

    val dirty = remember(draft) { !draft.sameDesign(initial) }
    val nameOk = draft.name.isNotBlank()
    val canSave = dirty && nameOk && !saving
    val reason = when {
        !nameOk -> "A format needs a name"
        !dirty -> "Nothing changed yet"
        else -> null
    }

    fun leave() {
        val id = initial.id
        CoroutineScope(Dispatchers.IO).launch { runCatching { FlexFormatStore(appContext).discardUnsaved(id) } }
        onClose()
    }

    fun requestClose() {
        if (dirty) askDiscard = true else leave()
    }

    fun save() {
        if (!canSave) return
        saving = true
        val toSave = draft.copy(name = draft.name.trim())
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { FlexFormatStore(appContext).save(toSave) }.isSuccess }
            saving = false
            if (ok) {
                Toast.makeText(context, "Format saved", Toast.LENGTH_SHORT).show()
                onSaved()
            } else {
                Toast.makeText(context, "Couldn't save the format", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Back: out of the selection first, then the full panel back to half, then out of the editor.
    BackHandler { requestClose() }
    BackHandler(enabled = panel == PanelMode.FULL) { panel = PanelMode.HALF }
    BackHandler(enabled = hasSel) { clearSelection() }

    // The panel's height is read in layout, so the animation moves no composition.
    val level = remember { Animatable(0f) }
    var posterOn by remember { mutableStateOf(true) }
    var bodyOn by remember { mutableStateOf(false) }
    LaunchedEffect(panel) {
        if (panel != PanelMode.FULL) posterOn = true
        if (panel != PanelMode.COLLAPSED) bodyOn = true
        level.animateTo(panel.level, tween(PANEL_MS))
        if (panel == PanelMode.FULL) posterOn = false
        if (panel == PanelMode.COLLAPSED) bodyOn = false
    }

    val planNow = frame?.plan
    val rulePreview = remember(aspect, dark, planNow) {
        FmtEdRulePreview(
            dark = fmtEdLookStyle(aspect, true),
            light = fmtEdLookStyle(aspect, false),
            cardW = planNow?.width ?: aspect.width.toFloat(),
            cardH = planNow?.height ?: (if (aspect.height > 0) aspect.height.toFloat() else 1350f),
            showDark = dark
        )
    }
    val ctx = FmtEdCtx(
        draft = draft,
        latest = { draft },
        selTile = selTile,
        selElement = selElement,
        frame = frame,
        selBlockId = selBlockId,
        preview = rulePreview,
        edit = { next, continuous, slow -> edit(next, continuous, slow) },
        selectElement = { id -> pickElement(id, null) },
        selectTile = { t -> pickTile(t) }
    )

    ScreenScaffold(
        title = draft.name.ifBlank { "New format" },
        subtitle = "Format",
        onBack = { requestClose() },
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        topBarActions = {
            IconButton(onClick = { requestClose() }) { Icon(Icons.Default.Close, contentDescription = "Discard") }
            IconButton(enabled = canSave, onClick = { save() }) { Icon(Icons.Default.Check, contentDescription = "Save") }
        }
    ) { padding ->
        val bottom = padding.calculateBottomPadding()
        val bottomPx = with(LocalDensity.current) { bottom.roundToPx() }
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier
                .weight(1f)
                .fillMaxWidth()) {
                if (posterOn) {
                    EditorPreviewArea(
                        frame = frame,
                        aspect = aspect,
                        onAspect = {
                            aspect = it
                            typeOverride = null
                        },
                        dark = dark,
                        onDark = { dark = it },
                        exportSize = exportSize,
                        onExportSize = { exportSize = !exportSize },
                        types = types,
                        onTypes = { typeOverride = it },
                        banner = banner,
                        onBannerDismiss = {
                            banner = false
                            prefs.edit().putBoolean(HINT_SEEN, true).apply()
                        },
                        selTile = selTile,
                        selElement = selElement,
                        selBlockId = selBlockId,
                        dragging = dragging,
                        onDragging = { dragging = it },
                        onSelectTile = { pickTile(it) },
                        onSelectElement = { id, block -> pickElement(id, block) },
                        onClear = { clearSelection() },
                        onEditElement = { el -> edit(draft.withElement(el), true, false) },
                        onNudge = { dx, dy, centre ->
                            val el = selElement
                            val fr = frame
                            if (el != null && fr != null) {
                                val step = fr.plan.width * 0.01f
                                fmtEdNudge(el, fr, selBlockId, dx * step, dy * step, centre)?.let { edit(draft.withElement(it), true, false) }
                            }
                        },
                        canUndo = history.canUndo,
                        canRedo = history.canRedo,
                        onUndo = { undo() },
                        onRedo = { redo() },
                        note = reason
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val total = (constraints.maxHeight - bottomPx).coerceAtLeast(0)
                        val collapsed = minOf((HANDLE_HEIGHT + HEADER_HEIGHT).roundToPx(), total)
                        val half = max(collapsed, total / 2)
                        val l = level.value
                        val h = if (l <= 1f) collapsed + ((half - collapsed) * l).roundToInt()
                        else half + ((total - half) * (l - 1f)).roundToInt()
                        val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
            ) {
                PanelHeader(
                    title = when {
                        selElement != null -> "Decoration: " + fmtEdTitle(selElement)
                        selTile != null -> "Tile: ${selTile?.label.orEmpty()}"
                        else -> "Format settings"
                    },
                    hasSelection = hasSel,
                    panel = panel,
                    onPanel = { panel = it },
                    onDeselect = { clearSelection() }
                )
                if (bodyOn) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        FmtEdPanelBody(ctx)
                        Spacer(modifier = Modifier.height(Space.xl))
                    }
                }
            }
            Spacer(modifier = Modifier.height(bottom))
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your changes to this format have not been saved.") },
            confirmButton = {
                TextButton(onClick = {
                    askDiscard = false
                    leave()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep editing") } }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Preview area
// ---------------------------------------------------------------------------------------------

@Composable
private fun EditorPreviewArea(
    frame: FmtEdFrame?,
    aspect: FlexAspect,
    onAspect: (FlexAspect) -> Unit,
    dark: Boolean,
    onDark: (Boolean) -> Unit,
    exportSize: Boolean,
    onExportSize: () -> Unit,
    types: Set<FlexBlockType>,
    onTypes: (Set<FlexBlockType>) -> Unit,
    banner: Boolean,
    onBannerDismiss: () -> Unit,
    selTile: FlexBlockType?,
    selElement: FlexElement?,
    selBlockId: Int?,
    dragging: Boolean,
    onDragging: (Boolean) -> Unit,
    onSelectTile: (FlexBlockType) -> Unit,
    onSelectElement: (String, Int?) -> Unit,
    onClear: () -> Unit,
    onEditElement: (FlexElement) -> Unit,
    onNudge: (dx: Float, dy: Float, centre: Boolean) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    note: String?
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Space.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(FlexAspect.entries) { a ->
                    FilterChip(selected = a == aspect, onClick = { onAspect(a) }, label = { Text(aspectLabel(a)) })
                }
            }
            IconButton(onClick = onExportSize) {
                Icon(
                    if (exportSize) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                    contentDescription = if (exportSize) "Fit to screen" else "Export size (pinch to zoom)"
                )
            }
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(selected = dark, onClick = { onDark(true) }, label = { Text("Dark") })
            }
            item {
                FilterChip(selected = !dark, onClick = { onDark(false) }, label = { Text("Light") })
            }
            item { Text("Tiles:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = Space.sm)) }
            items(FlexBlockType.entries) { t ->
                FilterChip(
                    selected = t in types,
                    onClick = {
                        if (t in types) {
                            if (types.size > 1) onTypes(types - t)
                        } else {
                            onTypes(types + t)
                        }
                    },
                    label = { Text(t.label) }
                )
            }
        }
        if (banner) {
            Card(modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.lg, vertical = Space.xs)) {
                Row(
                    modifier = Modifier.padding(start = Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Text(
                        "Tap a tile or a decoration on the poster to edit it. Everything you can drag also has sliders below.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onBannerDismiss) { Icon(Icons.Default.Close, contentDescription = "Dismiss the tip") }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = Space.lg)
        ) {
            if (frame == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val ratio = frame.plan.width / frame.plan.height
                val w = minOf(maxWidth, maxHeight * ratio)
                val h = w / ratio
                FlexPinchBox(enabled = exportSize, modifier = Modifier.fillMaxSize()) {
                    FmtEdPreview(
                        frame = frame,
                        selTile = selTile,
                        selElement = selElement,
                        selBlockId = selBlockId,
                        twoFinger = !exportSize,
                        width = w,
                        height = h,
                        onSelectTile = onSelectTile,
                        onSelectElement = onSelectElement,
                        onClear = onClear,
                        onEdit = onEditElement,
                        onDragging = onDragging
                    )
                }
                val hasSel = selTile != null || selElement != null
                FlexFloatingMenu(
                    actions = listOfNotNull(
                        FlexMenuAction(Icons.AutoMirrored.Filled.Undo, "Undo", canUndo) { onUndo() },
                        FlexMenuAction(Icons.AutoMirrored.Filled.Redo, "Redo", canRedo) { onRedo() },
                        if (hasSel) FlexMenuAction(Icons.Default.Close, "Deselect", true) { onClear() } else null
                    ),
                    hidden = dragging,
                    modifier = Modifier
                        .matchParentSize()
                        .padding(Space.xs)
                )
            }
        }

        if (selElement != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = { onNudge(-1f, 0f, false) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Nudge left") }
                IconButton(onClick = { onNudge(0f, -1f, false) }) { Icon(Icons.Default.ArrowUpward, contentDescription = "Nudge up") }
                IconButton(onClick = { onNudge(0f, 1f, false) }) { Icon(Icons.Default.ArrowDownward, contentDescription = "Nudge down") }
                IconButton(onClick = { onNudge(1f, 0f, false) }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Nudge right") }
                TextButton(onClick = { onNudge(0f, 0f, true) }) { Text("Centre") }
            }
        }

        val caption = buildString {
            if (frame != null) {
                append("Preview ${frame.plan.width.roundToInt()} x ${frame.plan.height.roundToInt()}")
                if (frame.plan.hidden.isNotEmpty()) append(" · ${frame.plan.hidden.size} tiles don't fit this size")
            }
            if (note != null) {
                if (isNotEmpty()) append(" · ")
                append(note)
            }
        }
        if (caption.isNotEmpty()) {
            Text(
                caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.lg, vertical = Space.xs)
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Panel header
// ---------------------------------------------------------------------------------------------

/** The panel's drag handle (drag up for more, down for less, tap to switch half / full) and its header row. */
@Composable
private fun PanelHeader(
    title: String,
    hasSelection: Boolean,
    panel: PanelMode,
    onPanel: (PanelMode) -> Unit,
    onDeselect: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(HANDLE_HEIGHT)
            .pointerInput(panel) {
                val reach = 24.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -reach) {
                            onPanel(if (panel == PanelMode.COLLAPSED) PanelMode.HALF else PanelMode.FULL)
                        } else if (total > reach) {
                            onPanel(if (panel == PanelMode.FULL) PanelMode.HALF else PanelMode.COLLAPSED)
                        }
                    },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        total += amount
                    }
                )
            }
            .pointerInput(panel) {
                detectTapGestures {
                    onPanel(
                        when (panel) {
                            PanelMode.COLLAPSED -> PanelMode.HALF
                            PanelMode.HALF -> PanelMode.FULL
                            PanelMode.FULL -> PanelMode.HALF
                        }
                    )
                }
            }
            .semantics { contentDescription = "Resize the settings panel" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HEADER_HEIGHT),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable { onPanel(if (panel == PanelMode.COLLAPSED) PanelMode.HALF else PanelMode.COLLAPSED) },
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Space.lg)
            )
        }
        if (hasSelection) {
            IconButton(onClick = onDeselect) { Icon(Icons.Default.Close, contentDescription = "Deselect") }
        }
        IconButton(onClick = { onPanel(if (panel == PanelMode.FULL) PanelMode.HALF else PanelMode.FULL) }) {
            Icon(
                if (panel == PanelMode.FULL) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                contentDescription = if (panel == PanelMode.FULL) "Show the poster" else "Full screen"
            )
        }
        IconButton(onClick = { onPanel(if (panel == PanelMode.COLLAPSED) PanelMode.HALF else PanelMode.COLLAPSED) }) {
            Icon(
                if (panel == PanelMode.COLLAPSED) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (panel == PanelMode.COLLAPSED) "Open settings" else "Close up settings"
            )
        }
    }
}
