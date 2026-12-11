package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.ashrdev.aznd.ui.common.share.ColorRow
import com.ashrdev.aznd.ui.common.share.LabeledSlider
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.FillAnchor
import com.ashrdev.aznd.ui.theme.FillBase
import com.ashrdev.aznd.ui.theme.FillBlend
import com.ashrdev.aznd.ui.theme.FillItem
import com.ashrdev.aznd.ui.theme.FillStyle
import com.ashrdev.aznd.ui.theme.GradientKind
import com.ashrdev.aznd.ui.theme.GradientLayer
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.GradientStop
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.ResolvedFill
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.theme.mixArgb
import com.ashrdev.aznd.ui.theme.themedFill
import com.ashrdev.aznd.ui.theme.ThemeColor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The Edit gradients screen: a fill's gradient layers (and its patterns, which sit in the same stack) as a list you can
 * reorder, hide, duplicate and delete, a large live preview whose handles for the selected layer are dragged directly, and
 * collapsible settings for the selected layer. Like FillEditor it holds no state of its own: every change goes out through
 * [onChange] at once and the caller hands the new fill back.
 */

const val GradientPreviewTag = "gradient-preview"

private const val InfoPlacement =
    "Spans the screen: one continuous fill behind everything; each element is a window onto it. " +
        "Per element: every element gets its own copy, starting at its own corner."

private const val InfoShape =
    "Linear runs along a line: drag its two ends in the preview. Radial spreads from a centre out to a radius. " +
        "Sweep turns around a centre, starting at an angle."

private const val InfoBlend =
    "How this layer mixes with what is under it. Multiply darkens, Screen lightens, Overlay and Soft light add contrast " +
        "while keeping the colours underneath."

/** The editor as its own full-screen window. */
@Composable
fun GradientEditorDialog(
    title: String,
    baseColor: Int,
    fill: FillStyle,
    onChange: (baseColor: Int, fill: FillStyle) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).themedFill(ThemeColor.BACKGROUND)) {
            GradientEditorScreen(title, baseColor, fill, onChange, onDismiss, Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
        }
    }
}

private enum class Handle { START, END, CENTER, RADIUS, ANGLE }

@Composable
fun GradientEditorScreen(
    title: String,
    baseColor: Int,
    fill: FillStyle,
    onChange: (baseColor: Int, fill: FillStyle) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialSelected: Int = -1
) {
    // -1 is the base; otherwise an index into fill.stack().
    var selected by rememberSaveable { mutableIntStateOf(initialSelected) }
    val stack = fill.stack()
    if (selected >= stack.size) selected = -1
    val latestFill by rememberUpdatedState(fill)
    val latestColor by rememberUpdatedState(baseColor)

    fun emit(f: FillStyle, c: Int = latestColor) = onChange(c, f)
    fun replaceStack(items: List<FillItem>, select: Int = selected) {
        emit(latestFill.withStack(items))
        selected = select
    }
    fun updateItem(index: Int, change: (FillItem) -> FillItem) {
        val items = latestFill.stack().toMutableList()
        if (index in items.indices) {
            items[index] = change(items[index])
            replaceStack(items)
        }
    }
    fun updateGradient(change: (GradientSpec) -> GradientSpec) {
        if (selected < 0) {
            emit(latestFill.copy(gradient = change(latestFill.gradient)))
        } else {
            updateItem(selected) { if (it is FillItem.Grad) FillItem.Grad(it.layer.copy(gradient = change(it.layer.gradient)), it.index) else it }
        }
    }
    fun addLayer(layer: GradientLayer) {
        val items = latestFill.stack() + FillItem.Grad(layer, 0)
        replaceStack(items, items.size - 1)
    }

    val shape = RoundedCornerShape(16.dp)
    val selectedItem = stack.getOrNull(selected)
    val editingGradient: GradientSpec? = when {
        selected < 0 -> if (fill.base == FillBase.GRADIENT) fill.gradient else null
        selectedItem is FillItem.Grad -> selectedItem.layer.gradient
        else -> null
    }

    val previewBox: @Composable (Modifier) -> Unit = { m ->
        GradientPreview(
            baseColor = baseColor,
            fill = fill,
            shape = shape,
            gradient = editingGradient,
            onGradient = { g -> updateGradient { g } },
            modifier = m
        )
    }
    val controls: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.md), modifier = Modifier.fillMaxWidth()) {
            LayerList(
                fill = fill,
                baseColor = baseColor,
                selected = selected,
                onSelect = { selected = it },
                onStack = { items, sel -> replaceStack(items, sel) },
                onAdd = { addLayer(it) }
            )
            PlacementCard(fill) { emit(it) }
            LayerSettings(
                fill = fill,
                baseColor = baseColor,
                selected = selected,
                onFill = { emit(it) },
                onBaseColor = { c -> emit(latestFill, c) },
                onGradient = { change -> updateGradient(change) },
                onItem = { index, change -> updateItem(index, change) }
            )
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides LocalAzndStyle.current.onBackground
    ) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                CappedFont(1.15f) {
                    Text("Edit gradients", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SupportingText(title)
                }
            }
            TextButton(onClick = onBack) { CappedFont(1.15f) { Text("Done", maxLines = 1) } }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth > maxHeight && maxWidth >= 520.dp
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                    previewBox(Modifier.weight(1f).fillMaxHeight().padding(bottom = Space.lg))
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = Space.lg)) { controls() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    previewBox(Modifier.fillMaxWidth().height((this@BoxWithConstraints.maxHeight * 0.36f).coerceIn(150.dp, 360.dp)))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = Space.lg)) { controls() }
                }
            }
        }
    }    }
}

// ---------------------------------------------------------------------------------------------
// Preview with handles
// ---------------------------------------------------------------------------------------------

@Composable
private fun GradientPreview(
    baseColor: Int,
    fill: FillStyle,
    shape: RoundedCornerShape,
    gradient: GradientSpec?,
    onGradient: (GradientSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    // The preview is one element: it shows the fill as if it spanned just this box.
    val shown = ResolvedFill(Color(baseColor), fill.copy(gradientAnchor = FillAnchor.ELEMENT, patternAnchor = FillAnchor.ELEMENT))
    var size by remember { mutableStateOf(IntSize.Zero) }
    var active by remember { mutableStateOf<Handle?>(null) }
    val latestGradient by rememberUpdatedState(gradient)
    val latestOnGradient by rememberUpdatedState(onGradient)
    val density = LocalDensity.current
    val grab = with(density) { 36.dp.toPx() }
    val ring = MaterialTheme.colorScheme.primary
    val dragState = remember { floatArrayOf(0f, 0f) }

    Box(
        modifier
            .clip(shape)
            .azndFill(shown, shape, preview = true)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .onSizeChanged { size = it }
            .testTag(GradientPreviewTag)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { at ->
                        val g = latestGradient
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        active = if (g == null) null else handlesOf(g, w, h).minByOrNull { (it.second - at).getDistance() }
                            ?.takeIf { (it.second - at).getDistance() <= grab }?.first
                        val c = if (g == null) null else Offset(g.centerX * w, g.centerY * h)
                        if (active == Handle.RADIUS && c != null) {
                            dragState[0] = (at - c).getDistance()
                            dragState[1] = g!!.radius
                        }
                    },
                    onDrag = { change, _ ->
                        val g = latestGradient ?: return@detectDragGestures
                        val handle = active ?: return@detectDragGestures
                        val w = max(size.width.toFloat(), 1f)
                        val h = max(size.height.toFloat(), 1f)
                        val p = change.position
                        change.consume()
                        latestOnGradient(
                            when (handle) {
                                Handle.START, Handle.END -> {
                                    val e = g.linearEnds(w, h)
                                    val fx = (p.x / w).coerceIn(-0.5f, 1.5f)
                                    val fy = (p.y / h).coerceIn(-0.5f, 1.5f)
                                    val moved = if (handle == Handle.START) floatArrayOf(fx, fy, e[2], e[3]) else floatArrayOf(e[0], e[1], fx, fy)
                                    val ang = Math.toDegrees(atan2(((moved[3] - moved[1]) * h).toDouble(), ((moved[2] - moved[0]) * w).toDouble())).roundToInt()
                                    g.copy(startX = moved[0], startY = moved[1], endX = moved[2], endY = moved[3], angle = ((ang % 360) + 360) % 360)
                                }

                                Handle.CENTER -> g.copy(centerX = (p.x / w).coerceIn(-0.5f, 1.5f), centerY = (p.y / h).coerceIn(-0.5f, 1.5f))
                                Handle.RADIUS -> {
                                    val c = Offset(g.centerX * w, g.centerY * h)
                                    val unit = hypot(w, h) / 2f
                                    val r = dragState[1] + ((p - c).getDistance() - dragState[0]) / unit
                                    g.copy(radius = r.coerceIn(0.1f, 3f))
                                }

                                Handle.ANGLE -> {
                                    val c = Offset(g.centerX * w, g.centerY * h)
                                    val a = Math.toDegrees(atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble())).roundToInt()
                                    g.copy(angle = ((a % 360) + 360) % 360)
                                }
                            }
                        )
                    },
                    onDragEnd = { active = null },
                    onDragCancel = { active = null }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val g = gradient ?: return@Canvas
            val w = this.size.width
            val h = this.size.height
            val hs = handlesOf(g, w, h)
            val line = Stroke(width = 1.5.dp.toPx())
            val halo = Color.Black.copy(alpha = 0.45f)
            fun connect(a: Offset, b: Offset) {
                drawLine(halo, a, b, strokeWidth = 4.dp.toPx())
                drawLine(Color.White, a, b, strokeWidth = 1.5.dp.toPx())
            }
            val byKind = hs.toMap()
            when (g.kind) {
                GradientKind.LINEAR -> connect(byKind.getValue(Handle.START), byKind.getValue(Handle.END))
                GradientKind.RADIAL -> {
                    val c = byKind.getValue(Handle.CENTER)
                    val r = (byKind.getValue(Handle.RADIUS) - c).getDistance()
                    drawCircle(halo, r, c, style = Stroke(4.dp.toPx()))
                    drawCircle(Color.White, r, c, style = line)
                }

                GradientKind.SWEEP -> connect(byKind.getValue(Handle.CENTER), byKind.getValue(Handle.ANGLE))
            }
            for ((kind, at) in hs) {
                val on = kind == active
                val r = if (on) 13.dp.toPx() else 9.dp.toPx()
                drawCircle(halo, r + 2.dp.toPx(), at)
                drawCircle(Color.White, r, at)
                drawCircle(if (on) ring else Color(0xFF444444), r - 3.dp.toPx(), at)
            }
        }
    }
}

private fun handlesOf(g: GradientSpec, w: Float, h: Float): List<Pair<Handle, Offset>> = when (g.kind) {
    GradientKind.LINEAR -> {
        val e = g.linearEnds(w, h)
        listOf(Handle.START to Offset(e[0] * w, e[1] * h), Handle.END to Offset(e[2] * w, e[3] * h))
    }

    GradientKind.RADIAL -> {
        val c = Offset(g.centerX * w, g.centerY * h)
        val r = g.radius * hypot(w, h) / 2f
        // The radius handle sits on the circle toward the middle of the surface, so it stays in view where it can.
        val toward = Offset(w / 2f, h / 2f) - c
        val len = max(toward.getDistance(), 1f)
        val dir = if (toward.getDistance() < 4f) Offset(1f, 0f) else Offset(toward.x / len, toward.y / len)
        val at = c + dir * r
        listOf(Handle.CENTER to c, Handle.RADIUS to Offset(at.x.coerceIn(8f, max(w - 8f, 8f)), at.y.coerceIn(8f, max(h - 8f, 8f))))
    }

    GradientKind.SWEEP -> {
        val c = Offset(g.centerX * w, g.centerY * h)
        val len = min(w, h) * 0.32f
        val rad = Math.toRadians(g.angle.toDouble())
        listOf(Handle.CENTER to c, Handle.ANGLE to Offset(c.x + len * cos(rad).toFloat(), c.y + len * sin(rad).toFloat()))
    }
}

// ---------------------------------------------------------------------------------------------
// Layer list
// ---------------------------------------------------------------------------------------------

private class StarterLayer(val name: String, val layer: GradientLayer)

private val Starters: List<StarterLayer> = listOf(
    StarterLayer(
        "Soft sheen",
        GradientLayer(
            GradientSpec.of(GradientKind.LINEAR, 62, 0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF).copy(stops = listOf(GradientStop(0.15f, 0x00FFFFFF), GradientStop(0.42f, 0x66FFFFFF), GradientStop(0.7f, 0x00FFFFFF))),
            0.8f, FillBlend.SOFT_LIGHT
        )
    ),
    StarterLayer("Top light", GradientLayer(GradientSpec.of(GradientKind.LINEAR, 90, 0x40FFFFFF, 0x00FFFFFF), 1f, FillBlend.SCREEN)),
    StarterLayer("Vignette", GradientLayer(GradientSpec.radial(0x00000000, 0x99000000.toInt(), centerX = 0.5f, centerY = 0.5f, radius = 1.1f), 1f, FillBlend.MULTIPLY)),
    StarterLayer("Two tone", GradientLayer(GradientSpec.of(GradientKind.LINEAR, 45, 0xFF2D6BFF.toInt(), 0xFFFF4D8D.toInt()), 0.5f, FillBlend.OVERLAY))
)

private fun FillStyle.layerTitle(item: FillItem.Grad): String {
    if (item.layer.name.isNotBlank()) return item.layer.name
    val n = layers.indexOf(item.layer).let { if (it < 0) item.index else it } + 1
    return "Gradient $n"
}

@Composable
private fun LayerList(
    fill: FillStyle,
    baseColor: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    onStack: (List<FillItem>, Int) -> Unit,
    onAdd: (GradientLayer) -> Unit
) {
    val stack = fill.stack()
    var addOpen by remember { mutableStateOf(false) }
    var rowHeight by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    // Rows run top layer first: display row d is stack index (size - 1 - d).
    val n = stack.size
    val target = if (dragging < 0 || rowHeight <= 0f) -1 else (dragging + (dragDy / rowHeight).roundToInt()).coerceIn(0, n - 1)

    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Layers", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                OutlinedButton(onClick = { addOpen = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    // Long label shortens at large text so the title and the button never crowd each other.
                    CappedFont(1.0f) { Text(if (isLargeText()) "Add" else "Add gradient", maxLines = 1) }
                }
                ThemedMenu(expanded = addOpen, onDismissRequest = { addOpen = false }) {
                    Starters.forEach { s ->
                        DropdownMenuItem(text = { Text(s.name) }, onClick = {
                            addOpen = false
                            onAdd(s.layer)
                        })
                    }
                }
            }
        }
        for (d in 0 until n) {
            val si = n - 1 - d
            val item = stack[si]
            val shift = when {
                dragging < 0 || target < 0 -> 0f
                d == dragging -> dragDy
                dragging < target && d in (dragging + 1)..target -> -rowHeight
                dragging > target && d in target until dragging -> rowHeight
                else -> 0f
            }
            val rowModifier = Modifier
                .zIndex(if (d == dragging) 1f else 0f)
                .graphicsLayer { translationY = shift }
                .let { if (d == 0) it.onSizeChanged { s -> rowHeight = s.height.toFloat() + 0f } else it }
            LayerRow(
                fill = fill,
                baseColor = baseColor,
                item = item,
                selected = selected == si,
                modifier = rowModifier,
                onSelect = { onSelect(si) },
                onToggle = {
                    val items = stack.toMutableList()
                    items[si] = when (item) {
                        is FillItem.Grad -> FillItem.Grad(item.layer.copy(visible = !item.layer.visible), item.index)
                        is FillItem.Pat -> FillItem.Pat(item.spec.copy(enabled = !item.spec.enabled), item.index)
                    }
                    onStack(items, selected)
                },
                onDuplicate = {
                    val items = stack.toMutableList()
                    items.add(si + 1, item)
                    onStack(items, si + 1)
                },
                onDelete = {
                    val items = stack.toMutableList()
                    items.removeAt(si)
                    onStack(items, -1)
                },
                onDragStart = { dragging = d; dragDy = 0f },
                onDrag = { dragDy += it },
                onDragEnd = {
                    val to = target
                    if (to >= 0 && to != d) {
                        // Display d -> to means stack index si -> (n - 1 - to).
                        val items = stack.toMutableList()
                        val moved = items.removeAt(si)
                        val dest = n - 1 - to
                        items.add(dest, moved)
                        val follow = when {
                            selected == si -> dest
                            selected < 0 -> selected
                            si < dest && selected in (si + 1)..dest -> selected - 1
                            si > dest && selected in dest until si -> selected + 1
                            else -> selected
                        }
                        onStack(items, follow)
                    }
                    dragging = -1
                    dragDy = 0f
                }
            )
        }
        BaseRow(fill, baseColor, selected == -1) { onSelect(-1) }
    }
}

@Composable
private fun LayerRow(
    fill: FillStyle,
    baseColor: Int,
    item: FillItem,
    selected: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val tight = isTight()
    val on = when (item) {
        is FillItem.Grad -> item.layer.visible
        is FillItem.Pat -> item.spec.enabled
    }
    val title = when (item) {
        is FillItem.Grad -> fill.layerTitle(item)
        is FillItem.Pat -> item.spec.kind.label
    }
    val subtitle = when (item) {
        is FillItem.Grad -> listOf("${item.layer.gradient.kind.label} · ${item.layer.blend.label}", "${(item.layer.opacity * 100).roundToInt()}%")
        is FillItem.Pat -> listOf("Pattern · ${(item.spec.intensity * 100).roundToInt()}%")
    }
    val shape = RoundedCornerShape(12.dp)
    val latestStart by rememberUpdatedState(onDragStart)
    val latestDrag by rememberUpdatedState(onDrag)
    val latestEnd by rememberUpdatedState(onDragEnd)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape)
            .clickable(onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(if (tight) 36.dp else 48.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { latestStart() },
                        onDrag = { change, amount -> change.consume(); latestDrag(amount.y) },
                        onDragEnd = { latestEnd() },
                        onDragCancel = { latestEnd() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.DragHandle, contentDescription = "Drag to reorder $title", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LayerThumb(baseColor, item)
        Column(Modifier.weight(1f).padding(horizontal = Space.sm)) {
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MetaLine(*subtitle.toTypedArray())
        }
        // Tight: the eye moves into the menu, so the name and its meta line are not squeezed to a sliver by two icon buttons.
        if (!tight) IconButton(onClick = onToggle) {
            Icon(if (on) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = if (on) "Hide $title" else "Show $title")
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More for $title") }
            ThemedMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (tight) DropdownMenuItem(
                    text = { Text(if (on) "Hide" else "Show") },
                    leadingIcon = { Icon(if (on) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) },
                    onClick = { menu = false; onToggle() }
                )
                DropdownMenuItem(
                    text = { Text("Duplicate") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                    onClick = { menu = false; onDuplicate() }
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                    onClick = { menu = false; onDelete() }
                )
            }
        }
    }
}

/** A small look at one layer on its own over a light and dark split, so transparent layers read. */
@Composable
private fun LayerThumb(baseColor: Int, item: FillItem) {
    val shape = RoundedCornerShape(8.dp)
    val thumb = when (item) {
        is FillItem.Grad -> FillStyle(
            base = FillBase.GRADIENT,
            gradient = item.layer.gradient,
            gradientAnchor = FillAnchor.ELEMENT
        )

        is FillItem.Pat -> FillStyle(patterns = listOf(item.spec), patternAnchor = FillAnchor.ELEMENT)
    }
    Box(Modifier.size(36.dp).clip(shape).background(Color(mixArgb(baseColor or (0xFF shl 24), 0xFF808080.toInt(), 0.5f))).border(1.dp, MaterialTheme.colorScheme.outline, shape)) {
        Box(Modifier.fillMaxSize().azndFill(ResolvedFill(Color(baseColor), thumb), shape, preview = true))
    }
}

@Composable
private fun BaseRow(fill: FillStyle, baseColor: Int, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val base = FillStyle(base = fill.base, gradient = fill.gradient, gradientAnchor = FillAnchor.ELEMENT)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape)
            .clickable(onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(if (isTight()) 36.dp else 48.dp))
        Box(Modifier.size(36.dp).clip(shape).azndFill(ResolvedFill(Color(baseColor), base), shape, preview = true).border(1.dp, MaterialTheme.colorScheme.outline, shape))
        Column(Modifier.weight(1f).padding(horizontal = Space.sm)) {
            Text("Base", style = MaterialTheme.typography.labelLarge)
            Text(
                if (fill.base == FillBase.GRADIENT) "${fill.gradient.kind.label} gradient" else "Solid colour",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------------------------

@Composable
private fun PlacementCard(fill: FillStyle, onFill: (FillStyle) -> Unit) {
    CollapsibleCard("Placement", "${fill.gradientAnchor.label}", "grad-placement", startOpen = false) {
        ChoiceDropdown("Gradients", FillAnchor.entries, fill.gradientAnchor, { it.label }, { onFill(fill.copy(gradientAnchor = it)) }, info = InfoPlacement)
        if (fill.patterns.isNotEmpty()) {
            ChoiceDropdown("Patterns", FillAnchor.entries, fill.patternAnchor, { it.label }, { onFill(fill.copy(patternAnchor = it)) }, info = InfoPlacement)
        }
    }
}

@Composable
private fun LayerSettings(
    fill: FillStyle,
    baseColor: Int,
    selected: Int,
    onFill: (FillStyle) -> Unit,
    onBaseColor: (Int) -> Unit,
    onGradient: ((GradientSpec) -> GradientSpec) -> Unit,
    onItem: (Int, (FillItem) -> FillItem) -> Unit
) {
    val item = fill.stack().getOrNull(selected)
    val tag = "grad-$selected"
    when {
        selected < 0 -> {
            CollapsibleCard("Base", if (fill.base == FillBase.GRADIENT) "Gradient" else "Solid colour", "$tag-base") {
                ChoiceDropdown(
                    "Base", FillBase.entries, fill.base, { if (it == FillBase.SOLID) "Solid colour" else "Gradient" },
                    {
                        onFill(
                            if (it == FillBase.GRADIENT && fill.gradient == GradientSpec()) {
                                fill.copy(base = it, gradient = GradientSpec.of(GradientKind.LINEAR, 90, baseColor, mixArgb(baseColor, 0xFF000000.toInt(), 0.55f)))
                            } else fill.copy(base = it)
                        )
                    }
                )
                if (fill.base == FillBase.SOLID) ColorRow("Colour", baseColor, onBaseColor)
            }
            if (fill.base == FillBase.GRADIENT) GradientSettings(fill.gradient, tag, onGradient)
        }

        item is FillItem.Grad -> {
            GradientSettings(item.layer.gradient, tag, onGradient)
            CollapsibleCard("Blend", "${item.layer.blend.label}, ${(item.layer.opacity * 100).roundToInt()}%", "$tag-blend") {
                ChoiceDropdown("Blend mode", FillBlend.entries, item.layer.blend, { it.label }, { b ->
                    onItem(selected) { if (it is FillItem.Grad) FillItem.Grad(it.layer.copy(blend = b), it.index) else it }
                }, info = InfoBlend)
                LabeledSlider("Opacity", "${(item.layer.opacity * 100).roundToInt()}%", item.layer.opacity, 0f..1f) { v ->
                    onItem(selected) { if (it is FillItem.Grad) FillItem.Grad(it.layer.copy(opacity = v), it.index) else it }
                }
            }
        }

        item is FillItem.Pat -> {
            CollapsibleCard(item.spec.kind.label, "Pattern, ${(item.spec.intensity * 100).roundToInt()}%", "$tag-pattern") {
                LabeledSlider("Intensity", "${(item.spec.intensity * 100).roundToInt()}%", item.spec.intensity, 0f..1f) { v ->
                    onItem(selected) { if (it is FillItem.Pat) FillItem.Pat(it.spec.copy(intensity = v), it.index) else it }
                }
                LabeledSlider("Scale", "${(item.spec.scale * 100).roundToInt()}%", item.spec.scale, 0.25f..4f) { v ->
                    onItem(selected) { if (it is FillItem.Pat) FillItem.Pat(it.spec.copy(scale = v), it.index) else it }
                }
            }
        }
    }
}

@Composable
private fun GradientSettings(g: GradientSpec, tag: String, onGradient: ((GradientSpec) -> GradientSpec) -> Unit) {
    CollapsibleCard("Shape", "${g.kind.label}${if (g.kind == GradientKind.LINEAR) ", ${g.angle}°" else ""}", "$tag-shape") {
        ChoiceDropdown("Type", GradientKind.entries, g.kind, { it.label }, { k -> onGradient { it.copy(kind = k) } }, info = InfoShape)
        if (g.kind != GradientKind.RADIAL) {
            LabeledSlider(if (g.kind == GradientKind.LINEAR) "Direction" else "Start angle", "${g.angle}°", g.angle.toFloat(), 0f..360f) { v ->
                // Turning the line by number replaces any dragged end points.
                onGradient { it.copy(angle = v.roundToInt(), startX = null, startY = null, endX = null, endY = null) }
            }
        }
        if (g.kind != GradientKind.LINEAR) {
            LabeledSlider("Centre across", "${(g.centerX * 100).roundToInt()}%", g.centerX, -0.5f..1.5f) { v -> onGradient { it.copy(centerX = v) } }
            LabeledSlider("Centre down", "${(g.centerY * 100).roundToInt()}%", g.centerY, -0.5f..1.5f) { v -> onGradient { it.copy(centerY = v) } }
        }
        if (g.kind == GradientKind.RADIAL) {
            LabeledSlider("Reach", "${(g.radius * 100).roundToInt()}%", g.radius, 0.1f..3f) { v -> onGradient { it.copy(radius = v) } }
        }
    }
    CollapsibleCard("Colours", "${g.stops.size} colours", "$tag-colours", startOpen = false) {
        StopsEditor(g, onGradient)
    }
}

private class Role(val label: String, val color: Int)

@Composable
private fun StopsEditor(g: GradientSpec, onGradient: ((GradientSpec) -> GradientSpec) -> Unit) {
    val style = LocalAzndStyle.current
    val roles = remember(style) {
        listOf(
            Role("Background", style.background.toArgbInt()),
            Role("Card", style.card.toArgbInt()),
            Role("Top bar", style.topBar.toArgbInt()),
            Role("Text", style.text.toArgbInt()),
            Role("Button", style.button.toArgbInt()),
            Role("Highlight", style.highlight.toArgbInt()),
            Role("Outline", style.outline.toArgbInt()),
            Role("White", 0xFFFFFFFF.toInt()),
            Role("Black", 0xFF000000.toInt())
        )
    }
    val custom = Role("Custom", 0)
    var picking by remember { mutableStateOf<Int?>(null) }
    val sorted = g.stops
    picking?.let { index ->
        val stop = sorted.getOrNull(index)
        if (stop != null) {
            AdvancedColorPickerDialog(
                title = "Gradient colour ${index + 1}",
                initial = stop.color or (0xFF shl 24),
                swatches = roles.map { it.color },
                onDismiss = { picking = null },
                onPick = { picked ->
                    onGradient { cur -> cur.copy(stops = cur.stops.mapIndexed { i, s -> if (i == index) s.copy(color = (picked and 0xFFFFFF) or (s.color and (0xFF shl 24))) else s }) }
                    picking = null
                }
            )
        } else picking = null
    }
    sorted.forEachIndexed { index, stop ->
        val rgb = stop.color and 0xFFFFFF
        val match = roles.firstOrNull { (it.color and 0xFFFFFF) == rgb } ?: custom
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF808080.toInt()))
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { picking = index }
                ) {
                    Box(Modifier.fillMaxSize().background(Color(stop.color)))
                }
                ChoiceDropdown(
                    "Colour", listOf(custom) + roles, match, { it.label },
                    { r -> if (r !== custom) onGradient { cur -> cur.copy(stops = cur.stops.mapIndexed { i, s -> if (i == index) s.copy(color = (r.color and 0xFFFFFF) or (s.color and (0xFF shl 24))) else s }) } else picking = index },
                    modifier = Modifier.weight(1f),
                    info = "Pick a colour of the theme (it is copied in, so it stays as it is if the theme changes) or a custom one."
                )
                if (sorted.size > 2) {
                    IconButton(onClick = { onGradient { cur -> cur.copy(stops = cur.stops.filterIndexed { i, _ -> i != index }) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove colour ${index + 1}")
                    }
                }
            }
            LabeledSlider("Position", "${(stop.position * 100).roundToInt()}%", stop.position, 0f..1f) { v ->
                onGradient { cur -> cur.copy(stops = cur.stops.mapIndexed { i, s -> if (i == index) s.copy(position = v) else s }) }
            }
            val a = (stop.color ushr 24) / 255f
            LabeledSlider("Opacity", "${(a * 100).roundToInt()}%", a, 0f..1f) { v ->
                onGradient { cur -> cur.copy(stops = cur.stops.mapIndexed { i, s -> if (i == index) s.copy(color = ((v * 255).roundToInt() shl 24) or (s.color and 0xFFFFFF)) else s }) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        OutlinedButton(onClick = {
            onGradient { cur ->
                val clean = cur.cleanStops()
                val last = clean.last()
                val prev = clean[clean.size - 2]
                val at = (last.position + prev.position) / 2f
                cur.copy(stops = (clean + GradientStop(at, mixArgb(prev.color, last.color, 0.5f))).sortedBy { it.position })
            }
        }) { Text("Add colour") }
        OutlinedButton(onClick = { onGradient { it.reversed() } }) { Text("Reverse") }
    }
}

private fun Color.toArgbInt(): Int = this.toArgb()
