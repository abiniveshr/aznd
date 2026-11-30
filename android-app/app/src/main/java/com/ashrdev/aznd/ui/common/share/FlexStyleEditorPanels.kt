@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.FontPicker
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/*
 * The Text and Decorations pages of the style editor's bottom panel (see FlexStyleEditor.kt): Text styles (per role, and per
 * card type), Name and font, Space (the insets); the decorations and the selected decoration's properties.
 */

/** Everything the panel's sections read and change, handed over by the editor. */
internal class StyleEdCtx(
    val draft: FlexPosterStyle,
    /** The draft as it is right now (read inside callbacks, so quick edits never act on a stale copy). */
    val latest: () -> FlexPosterStyle,
    val selTile: FlexBlockType?,
    val selElement: FlexElement?,
    val frame: StyleEdFrame?,
    val selBlockId: Int?,
    val preview: StyleEdRulePreview,
    /** Replaces the draft: (next, continuous, slow). Continuous edits (sliders, typing) merge into one undo step; slow ones wait longer before the preview redraws. */
    val edit: (FlexPosterStyle, Boolean, Boolean) -> Unit,
    val selectElement: (String) -> Unit,
    val selectTile: (FlexBlockType?) -> Unit
)

/** The standard padding and spacing of a page's content. */
@Composable
internal fun StyleEdPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
        content = content
    )
}

/** The Text page (the middle one): the text styles, the name and font, the space. */
@Composable
internal fun StyleEdTextPage(c: StyleEdCtx) {
    StyleEdPage {
        key(c.selTile) {
            FlexFoldSection(
                "Text styles",
                if (c.selTile != null) "For ${c.selTile.label} tiles" else "${c.draft.roles.size} styled",
                initiallyOpen = true
            ) { TextStylesSection(c) }
        }
        FlexFoldSection("Name and font", c.draft.name.ifBlank { "No name" } + " · " + (c.draft.font?.label ?: "Poster's font")) {
            NameFontSection(c)
        }
        FlexFoldSection("Space", "Top ${c.draft.insetTop} px, bottom ${c.draft.insetBottom} px") { SpaceSection(c) }
    }
}

/** The Decorations page (the right one): the selected decoration's properties, then the list and the add buttons. */
@Composable
internal fun StyleEdDecorationsPage(c: StyleEdCtx) {
    val el = c.selElement
    StyleEdPage {
        if (el != null) {
            key(el.id) {
                FlexFoldSection("Selected decoration", styleEdTitle(el), initiallyOpen = true) { ElementProps(c, el) }
            }
        }
        key(el != null) {
            FlexFoldSection("Decorations", "${c.draft.elements.size} of $FLEX_POSTER_STYLE_MAX_ELEMENTS", initiallyOpen = true) {
                ElementsSection(c)
            }
        }
        if (el == null) {
            Text(
                "Tap a decoration on the poster to move, scale or turn it. Everything you can drag also has sliders here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Name and font, Space
// ---------------------------------------------------------------------------------------------

@Composable
private fun NameFontSection(c: StyleEdCtx) {
    OutlinedTextField(
        value = c.draft.name,
        onValueChange = { v -> c.edit(c.latest().copy(name = v), true, true) },
        label = { Text("Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (c.draft.name.isBlank()) {
        Text("A style needs a name", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    FontPicker(
        label = "Font",
        selected = c.draft.font,
        onSelect = { f -> c.edit(c.latest().copy(font = f), false, false) },
        systemDefaultLabel = "Poster's font"
    )
    Text(
        "The font replaces the poster's font for all text, unless a text style picks its own.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SpaceSection(c: StyleEdCtx) {
    LabeledSlider("Reserve top", "${c.draft.insetTop} px", c.draft.insetTop.toFloat(), 0f..FLEX_POSTER_STYLE_MAX_INSET.toFloat()) { v ->
        c.edit(c.latest().copy(insetTop = v.roundToInt()), true, false)
    }
    LabeledSlider("Reserve bottom", "${c.draft.insetBottom} px", c.draft.insetBottom.toFloat(), 0f..FLEX_POSTER_STYLE_MAX_INSET.toFloat()) { v ->
        c.edit(c.latest().copy(insetBottom = v.roundToInt()), true, false)
    }
    Text(
        "Room for decorations such as a window bar. Tiles don't move otherwise.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// ---------------------------------------------------------------------------------------------
// Text styles
// ---------------------------------------------------------------------------------------------

/** What a role's template touches, for the roles where it is not obvious. */
private fun roleNote(role: FlexTextRole): String? = when (role) {
    FlexTextRole.STAT_VALUE -> "Big hero numbers (streak days, 1RM, top set) only take the font."
    FlexTextRole.CHART_LABEL -> "Series titles and the legend. Axis numbers and dates only take the font."
    FlexTextRole.CALENDAR_LABEL -> "Source name and period title. Month names and weekday letters only take case, colour and font; day numbers only the font."
    FlexTextRole.WATERMARK -> "The poster's watermark, on the whole poster rather than on a tile."
    else -> null
}

/** [f] with [role] (of [tile]'s own styles when [tile] is not null) set to [style]; null removes it. */
internal fun styleEdWithRole(f: FlexPosterStyle, tile: FlexBlockType?, role: FlexTextRole, style: FlexRoleStyle?): FlexPosterStyle {
    if (tile == null) {
        return f.copy(roles = if (style == null) f.roles - role else f.roles + (role to style))
    }
    val inner = f.tileRoles[tile].orEmpty()
    val nextInner = if (style == null) inner - role else inner + (role to style)
    return f.copy(tileRoles = if (nextInner.isEmpty()) f.tileRoles - tile else f.tileRoles + (tile to nextInner))
}

@Composable
private fun TextStylesSection(c: StyleEdCtx) {
    val tile = c.selTile
    val roles = remember(tile) { if (tile != null) tile.textRoles() else FlexTextRole.entries.toList() }
    var picked by remember(tile) { mutableStateOf<FlexTextRole?>(null) }
    val tileOptions = remember { listOf<FlexBlockType?>(null) + FlexBlockType.entries.filter { it.textRoles().isNotEmpty() } }
    DropdownField(
        label = "Applies to",
        options = tileOptions,
        selected = tile,
        optionLabel = { it?.let { t -> "Only ${t.label} tiles" } ?: "All tiles" },
        onSelect = { t -> c.selectTile(t) }
    )
    if (roles.isEmpty()) {
        Text(
            "${tile?.label.orEmpty()} tiles have no text. Use Decorations to add a frame or a picture to them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val role = picked?.takeIf { it in roles } ?: roles.first()
    DropdownField(
        label = "Text",
        options = roles,
        selected = role,
        optionLabel = { if (it.label.contains(it.example, ignoreCase = true)) it.label else "${it.label} · ${it.example}" },
        onSelect = { picked = it }
    )
    roleNote(role)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val base = c.draft
    val overriding = tile != null && base.tileRoles[tile]?.containsKey(role) == true
    val effective = (if (tile != null) base.roleStyle(role, tile) else base.roles[role])
    val style = effective ?: FlexRoleStyle()

    /** Changes the style being edited: the tile's own when it has one, else the poster style-wide one. */
    fun write(continuous: Boolean, slow: Boolean, change: (FlexRoleStyle) -> FlexRoleStyle) {
        val b = c.latest()
        val own = tile != null && b.tileRoles[tile]?.containsKey(role) == true
        val cur = (if (tile != null) b.roleStyle(role, tile) else b.roles[role]) ?: FlexRoleStyle()
        c.edit(styleEdWithRole(b, if (own) tile else null, role, change(cur)), continuous, slow)
    }

    if (tile != null) {
        SwitchRow("Only for ${tile.label} tiles", overriding) { on ->
            val b = c.latest()
            if (on) {
                val now = b.roleStyle(role, tile) ?: FlexRoleStyle()
                c.edit(styleEdWithRole(b, tile, role, now), false, false)
            } else {
                c.edit(styleEdWithRole(b, tile, role, null), false, false)
            }
        }
        Text(
            if (overriding) "This style belongs to ${tile.label} tiles; the style's own text style is left alone."
            else "Off: changes here apply to every tile that draws ${role.label.lowercase()}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    var field by remember(role, tile, overriding) { mutableStateOf(TextFieldValue(style.template)) }
    LaunchedEffect(style.template) {
        if (field.text != style.template) field = TextFieldValue(style.template)
    }
    androidx.compose.material3.OutlinedTextField(
        value = field,
        onValueChange = { v ->
            field = v
            if (v.text != style.template) write(true, true) { it.copy(template = v.text) }
        },
        label = { Text("Template") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        AssistChip(
            onClick = {
                val sel = field.selection
                val inserted = field.text.replaceRange(sel.min, sel.max, FLEX_TEXT_TOKEN)
                field = TextFieldValue(inserted, TextRange(sel.min + FLEX_TEXT_TOKEN.length))
                write(false, false) { it.copy(template = inserted) }
            },
            label = { Text(FLEX_TEXT_TOKEN) }
        )
    }
    Text(
        "$FLEX_TEXT_TOKEN is the original text. Everything else is drawn in the tag colour.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (!style.template.contains(FLEX_TEXT_TOKEN)) {
        Text(
            "Template has no $FLEX_TEXT_TOKEN; the real text won't show.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    Text("Case", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChipChoice(FlexCase.entries, style.case, { it.label }) { picked2 -> write(false, false) { it.copy(case = picked2) } }

    DropdownField(
        label = "Font",
        options = listOf<FlexFont?>(null) + FlexFont.entries,
        selected = style.font,
        optionLabel = { it?.label ?: "Style font" },
        onSelect = { f -> write(false, false) { it.copy(font = f) } }
    )
    StyleEdColorRuleField("Text colour", style.textColor, c.preview, noneLabel = "The tile's own colour") { r ->
        write(true, false) { it.copy(textColor = r) }
    }
    StyleEdColorRuleField("Tag colour", style.tagColor, c.preview, noneLabel = "The text colour, dimmed") { r ->
        write(true, false) { it.copy(tagColor = r) }
    }
    Text("Tag placement", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChipChoice(FlexTagPlacement.entries, style.tagPlacement, { it.label }) { placed ->
        // Corners with tags as big as the text would be pointless, so the first time they get a small size.
        write(false, false) { it.copy(tagPlacement = placed, tagSize = if (placed == FlexTagPlacement.CORNERS && it.tagSize >= 1f) 0.35f else it.tagSize) }
    }
    Text(
        "Corners puts the part before $FLEX_TEXT_TOKEN above the text (left) and the part after it below (right); it suits text that wraps, such as titles and notes.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val sizes = listOf(1f, 0.7f, 0.35f)
    Text("Tag size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChipChoice(sizes, sizes.minByOrNull { kotlin.math.abs(it - style.tagSize) } ?: 1f, { "${(it * 100).toInt()}%" }) { size ->
        write(false, false) { it.copy(tagSize = size) }
    }
    TextButton(
        onClick = {
            val b = c.latest()
            val own = tile != null && b.tileRoles[tile]?.containsKey(role) == true
            c.edit(styleEdWithRole(b, if (own) tile else null, role, null), false, false)
        },
        enabled = effective != null
    ) { Text("Reset this style") }
}

// ---------------------------------------------------------------------------------------------
// Decorations (elements)
// ---------------------------------------------------------------------------------------------

private fun FlexElement.layerLabel(): String = layer.label

/** A short name for the decoration in lists. */
internal fun styleEdTitle(e: FlexElement): String = when (e) {
    is FlexElement.Image -> "PNG: ${e.path}"
    is FlexElement.Text -> "Text: " + e.text.take(24)
    is FlexElement.Shape -> e.kind.label
}

private fun anchorLabel(a: FlexAnchor): String = when (a) {
    FlexAnchor.Poster -> "Whole poster"
    is FlexAnchor.Tile -> "Every ${a.type.label} tile"
}

private fun styleEdCopyOf(e: FlexElement): FlexElement = when (e) {
    is FlexElement.Image -> e.copy(id = newFlexElementId(), x = e.x + 0.03f, y = e.y + 0.03f)
    is FlexElement.Text -> e.copy(id = newFlexElementId(), x = e.x + 0.03f, y = e.y + 0.03f)
    is FlexElement.Shape -> e.copy(id = newFlexElementId(), x = e.x + 0.03f, y = e.y + 0.03f)
}

@Composable
private fun ElementsSection(c: StyleEdCtx) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val elements = c.draft.elements
    val full = elements.size >= FLEX_POSTER_STYLE_MAX_ELEMENTS
    var askDelete by remember { mutableStateOf<String?>(null) }
    var shapeMenu by remember { mutableStateOf(false) }

    /** Where a new decoration goes: on the selected tile type, else on the poster. */
    fun newAnchor(): FlexAnchor = c.selTile?.let { FlexAnchor.Tile(it) } ?: FlexAnchor.Poster

    fun add(el: FlexElement) {
        val b = c.latest()
        if (b.elements.size >= FLEX_POSTER_STYLE_MAX_ELEMENTS) return
        c.edit(b.copy(elements = b.elements + el), false, false)
        c.selectElement(el.id)
    }

    fun move(id: String, delta: Int) {
        val b = c.latest()
        val from = b.elements.indexOfFirst { it.id == id }
        val to = from + delta
        if (from >= 0 && to in b.elements.indices) {
            val list = b.elements.toMutableList()
            list.add(to, list.removeAt(from))
            c.edit(b.copy(elements = list), false, false)
        }
    }

    fun importPng(uri: Uri) {
        scope.launch {
            val made = withContext(Dispatchers.IO) {
                val id = c.latest().id
                val name = FlexPosterStyleFiles.importPng(context, id, uri)
                if (name == null) null else {
                    val bmp = FlexPosterStyleFiles.bitmap(id, name)
                    val ratio = if (bmp != null && bmp.width > 0) bmp.height.toFloat() / bmp.width else 1f
                    name to ratio
                }
            }
            if (made == null) {
                Toast.makeText(context, "Couldn't read that picture", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val cardRatio = c.frame?.let { it.plan.width / it.plan.height } ?: 0.8f
            val w = 0.4f
            val h = (w * made.second * cardRatio).coerceIn(0.02f, 1f)
            add(FlexElement.Image(id = newFlexElementId(), path = made.first, anchor = newAnchor(), x = 0.3f, y = (1f - h) / 2f, w = w, h = h))
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importPng(uri)
    }

    if (elements.isEmpty()) {
        Text(
            "No decorations yet. Add a PNG, text or shape.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            "Listed in drawing order: the first is drawn first, the last on top of its layer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    elements.forEachIndexed { i, e ->
        key(e.id) {
            ElementRow(
                posterStyleId = c.draft.id,
                e = e,
                selected = c.selElement?.id == e.id,
                canUp = i > 0,
                canDown = i < elements.lastIndex,
                onSelect = { c.selectElement(e.id) },
                onUp = { move(e.id, -1) },
                onDown = { move(e.id, 1) },
                onDuplicate = {
                    val b = c.latest()
                    val at = b.elements.indexOfFirst { it.id == e.id }
                    if (at >= 0 && b.elements.size < FLEX_POSTER_STYLE_MAX_ELEMENTS) {
                        val copy = styleEdCopyOf(b.elements[at])
                        val list = b.elements.toMutableList()
                        list.add(at + 1, copy)
                        c.edit(b.copy(elements = list), false, false)
                        c.selectElement(copy.id)
                    }
                },
                onDelete = {
                    if (e is FlexElement.Image) {
                        askDelete = e.id
                    } else {
                        val b = c.latest()
                        c.edit(b.copy(elements = b.elements.filter { it.id != e.id }), false, false)
                    }
                }
            )
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Button(onClick = { launcher.launch("image/*") }, enabled = !full) { Text("Add PNG") }
        OutlinedButton(
            onClick = { add(FlexElement.Text(id = newFlexElementId(), text = "Text", anchor = newAnchor())) },
            enabled = !full
        ) { Text("Add text") }
        Box {
            OutlinedButton(onClick = { shapeMenu = true }, enabled = !full) { Text("Add shape") }
            DropdownMenu(expanded = shapeMenu, onDismissRequest = { shapeMenu = false }) {
                listOf(FlexShapeKind.RECT, FlexShapeKind.ROUND_RECT, FlexShapeKind.CIRCLE, FlexShapeKind.LINE).forEach { kind ->
                    DropdownMenuItem(
                        text = { Text(kind.label) },
                        onClick = {
                            shapeMenu = false
                            add(newShape(kind, newAnchor()))
                        }
                    )
                }
            }
        }
    }
    Text(
        if (full) "Up to $FLEX_POSTER_STYLE_MAX_ELEMENTS decorations per style."
        else if (c.selTile != null) "New decorations are attached to ${c.selTile.label} tiles. Change it under Place on."
        else "PNGs keep their transparency.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val pending = askDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { askDelete = null },
            title = { Text("Delete this PNG?") },
            text = { Text("The picture is removed from this style. Undo brings it back until you save.") },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = null
                    val b = c.latest()
                    c.edit(b.copy(elements = b.elements.filter { it.id != pending }), false, false)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text("Keep") } }
        )
    }
}

private fun newShape(kind: FlexShapeKind, anchor: FlexAnchor): FlexElement.Shape = when (kind) {
    FlexShapeKind.LINE -> FlexElement.Shape(
        id = newFlexElementId(), kind = kind, fill = null, stroke = FlexColorRule.Theme(FlexThemeColor.TEXT, 0.8f),
        anchor = anchor, x = 0.2f, y = 0.48f, w = 0.6f, h = 0.04f
    )
    FlexShapeKind.CIRCLE -> FlexElement.Shape(id = newFlexElementId(), kind = kind, anchor = anchor, x = 0.4f, y = 0.4f, w = 0.2f, h = 0.2f)
    else -> FlexElement.Shape(id = newFlexElementId(), kind = kind, anchor = anchor)
}

@Composable
private fun ElementRow(
    posterStyleId: String,
    e: FlexElement,
    selected: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    onSelect: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onSelect)
            .padding(start = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        ElementThumb(posterStyleId, e)
        Column(modifier = Modifier.weight(1f)) {
            Text(styleEdTitle(e), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                e.layerLabel() + " · " + anchorLabel(e.anchor),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // Reordering is two visible buttons (a drag does not work inside the scrolling panel).
        IconButton(onClick = onUp, enabled = canUp) {
            Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${styleEdTitle(e)} earlier (drawn lower)")
        }
        IconButton(onClick = onDown, enabled = canDown) {
            Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${styleEdTitle(e)} later (drawn on top)")
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More for ${styleEdTitle(e)}") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Duplicate") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    onClick = {
                        menu = false
                        onDuplicate()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun ElementThumb(posterStyleId: String, e: FlexElement) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when (e) {
            is FlexElement.Image -> {
                val bmp by produceState<ImageBitmap?>(null, posterStyleId, e.path) {
                    value = withContext(Dispatchers.IO) { FlexPosterStyleFiles.bitmap(posterStyleId, e.path)?.asImageBitmap() }
                }
                val shown = bmp
                if (shown != null) Image(bitmap = shown, contentDescription = null, modifier = Modifier.size(36.dp))
                else Icon(Icons.Default.Image, contentDescription = null)
            }
            is FlexElement.Text -> Icon(Icons.Default.TextFields, contentDescription = null)
            is FlexElement.Shape -> Icon(
                when (e.kind) {
                    FlexShapeKind.CIRCLE -> Icons.Default.RadioButtonUnchecked
                    FlexShapeKind.LINE -> Icons.Default.Remove
                    else -> Icons.Default.CropSquare
                },
                contentDescription = null
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// The selected decoration
// ---------------------------------------------------------------------------------------------

private fun amount(v: Float, fraction: Boolean): String = if (fraction) "${(v * 100f).roundToInt()}%" else "${v.roundToInt()} px"

@Composable
private fun ElementProps(c: StyleEdCtx, e: FlexElement) {
    val id = e.id

    /** Changes this decoration (as it is now, not as it was when the panel was drawn). */
    fun change(continuous: Boolean = true, slow: Boolean = false, f: (FlexElement) -> FlexElement) {
        val b = c.latest()
        val cur = b.elements.firstOrNull { it.id == id } ?: return
        c.edit(b.copy(elements = b.elements.map { if (it.id == id) f(cur) else it }), continuous, slow)
    }

    DropdownField(
        label = "Place on",
        options = listOf<FlexAnchor>(FlexAnchor.Poster) + FlexBlockType.entries.map { FlexAnchor.Tile(it) },
        selected = e.anchor,
        optionLabel = { anchorLabel(it) },
        onSelect = { a -> change(false) { it.withBase(anchor = a) } }
    )
    Text("Layer", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlexSegmented(FlexLayer.entries, e.layer, { it.label }) { l -> change(false) { it.withBase(layer = l) } }

    val fx = e.xUnit == FlexUnit.FRACTION
    val fy = e.yUnit == FlexUnit.FRACTION
    LabeledSlider("X", amount(e.x, fx), e.x, if (fx) -0.5f..1.5f else -300f..2200f) { v -> change { it.withBase(x = v) } }
    LabeledSlider(
        if (e.pinBottom) "Y (up from the bottom)" else "Y", amount(e.y, fy), e.y, if (fy) -0.5f..1.5f else -300f..2200f
    ) { v -> change { it.withBase(y = v) } }
    LabeledSlider("Width", amount(e.w, fx), e.w, if (fx) 0.02f..1.5f else 4f..2200f) { v -> change { it.withBase(w = v) } }
    LabeledSlider("Height", amount(e.h, fy), e.h, if (fy) 0.01f..1.5f else 4f..2200f) { v -> change { it.withBase(h = v) } }
    if (!fx || !fy || e.pinBottom) {
        TextButton(onClick = {
            val f = c.frame ?: return@TextButton
            val b = c.latest().elements.firstOrNull { it.id == id } ?: return@TextButton
            val anc = RectF()
            if (!styleEdAnchorRect(b, f.plan, f.spec.blocks, c.selBlockId, anc)) return@TextButton
            val box = RectF()
            flexElementRect(b, anc.left, anc.top, anc.width(), anc.height(), box)
            val aw = anc.width()
            val ah = anc.height()
            if (aw <= 0f || ah <= 0f) return@TextButton
            change(false) {
                it.withBase(
                    x = (box.left - anc.left) / aw, y = (box.top - anc.top) / ah,
                    w = box.width() / aw, h = box.height() / ah,
                    xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.FRACTION, pinBottom = false
                )
            }
        }) { Text("Use percent of the box") }
        Text(
            "This decoration is placed in pixels (or from the bottom), so it keeps its size on every poster.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    LabeledSlider("Rotation", "${e.rotation.roundToInt()}°", e.rotation, -180f..180f) { v -> change { it.withBase(rotation = v) } }
    AssistChip(onClick = { change(false) { it.withBase(rotation = 0f) } }, label = { Text("Reset rotation to 0°") })
    LabeledSlider("Opacity", "${(e.opacity * 100f).roundToInt()}%", e.opacity, 0f..1f) { v -> change { it.withBase(opacity = v) } }
    SwitchRow("Flip horizontally", e.flipH) { on -> change(false) { it.withBase(flipH = on) } }

    when (e) {
        is FlexElement.Image -> Text(
            "File: ${e.path}. A PNG is drawn whole, centred and fitted inside its box.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        is FlexElement.Text -> TextProps(c, e) { cont, slow, f -> change(cont, slow, f) }
        is FlexElement.Shape -> ShapeProps(c, e) { cont, slow, f -> change(cont, slow, f) }
    }
}

@Composable
private fun TextProps(c: StyleEdCtx, e: FlexElement.Text, change: (Boolean, Boolean, (FlexElement) -> FlexElement) -> Unit) {
    fun text(f: (FlexElement.Text) -> FlexElement.Text): (FlexElement) -> FlexElement = { cur -> if (cur is FlexElement.Text) f(cur) else cur }
    OutlinedTextField(
        value = e.text,
        onValueChange = { v -> change(true, true, text { it.copy(text = v) }) },
        label = { Text("Text") },
        modifier = Modifier.fillMaxWidth()
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        listOf("{title}", "{date}", "{watermark}").forEach { token ->
            AssistChip(onClick = { change(false, false, text { it.copy(text = it.text + token) }) }, label = { Text(token) })
        }
    }
    Text(
        "Tokens are replaced by the tile's own title and date, or the poster's watermark.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    LabeledSlider("Size", "${e.sizePx.roundToInt()} px", e.sizePx, 8f..240f) { v -> change(true, false, text { it.copy(sizePx = v) }) }
    SwitchRow("Bold", e.bold) { on -> change(false, false, text { it.copy(bold = on) }) }
    Text("Align", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChipChoice(FlexAlign.entries, e.align, { it.label }) { a -> change(false, false, text { it.copy(align = a) }) }
    LabeledSlider("Letter spacing", "${"%.2f".format(e.letterSpacing)} em", e.letterSpacing, -0.1f..0.6f) { v ->
        change(true, false, text { it.copy(letterSpacing = v) })
    }
    DropdownField(
        label = "Font",
        options = listOf<FlexFont?>(null) + FlexFont.entries,
        selected = e.font,
        optionLabel = { it?.label ?: "Style font" },
        onSelect = { f -> change(false, false, text { it.copy(font = f) }) }
    )
    StyleEdColorRuleField("Colour", e.color, c.preview) { r ->
        if (r != null) change(true, false, text { it.copy(color = r) })
    }
}

@Composable
private fun ShapeProps(c: StyleEdCtx, e: FlexElement.Shape, change: (Boolean, Boolean, (FlexElement) -> FlexElement) -> Unit) {
    fun shape(f: (FlexElement.Shape) -> FlexElement.Shape): (FlexElement) -> FlexElement = { cur -> if (cur is FlexElement.Shape) f(cur) else cur }
    Text("Shape", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChipChoice(FlexShapeKind.entries, e.kind, { it.label }) { k -> change(false, false, shape { it.copy(kind = k) }) }
    StyleEdColorRuleField("Fill", e.fill, c.preview, noneLabel = "No fill") { r -> change(true, false, shape { it.copy(fill = r) }) }
    StyleEdColorRuleField("Outline", e.stroke, c.preview, noneLabel = "No outline") { r -> change(true, false, shape { it.copy(stroke = r) }) }
    LabeledSlider("Outline width", "${e.strokeWidth.roundToInt()} px", e.strokeWidth, 0f..40f) { v ->
        change(true, false, shape { it.copy(strokeWidth = v) })
    }
    if (e.kind == FlexShapeKind.ROUND_RECT) {
        LabeledSlider("Corner", "${e.corner.roundToInt()} px", e.corner, 0f..200f) { v -> change(true, false, shape { it.copy(corner = v) }) }
    }
    if (e.kind == FlexShapeKind.LINE) {
        Text(
            "A line runs through the middle of its box, as wide as the box.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
