@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.argbPixels
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.shape.CircleShape
import com.ashrdev.aznd.platform.formatLocal
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.components.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedTextField
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.theme.BorderKind
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation


/** One sub-section of a panel (see [FlexParts]): its chip shows [label] and, where it has one, its current [value]. */
internal class FlexPart(val label: String, val value: String? = null, val content: @Composable ColumnScope.() -> Unit)

/**
 * A panel's sub-sections as a row of chips (it scrolls sideways), only the picked one drawn below: the most used controls stay in view
 * and the rest are a tap away, instead of one long scroll. The pick is kept per [key] (and survives rotation).
 */
@Composable
internal fun FlexParts(key: String, parts: List<FlexPart>) {
    if (parts.isEmpty()) return
    var at by rememberSaveable(key) { mutableStateOf(0) }
    val chosen = at.coerceIn(0, parts.lastIndex)
    if (parts.size > 1) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            parts.forEachIndexed { i, p ->
                FlexChip(selected = i == chosen, onClick = { at = i }, label = if (p.value != null) "${p.label} · ${p.value}" else p.label)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { parts[chosen].content(this) }
}







/**
 * A text field for text that re-lays out the poster: what is typed shows at once, but [onCommit] gets it only [delayMs]
 * after the last key (and when the field leaves the screen with a change still waiting). A change of [value] from outside
 * (Undo) replaces the text.
 */
@Composable
fun FlexTextField(
    value: String,
    onCommit: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    delayMs: Long = 250L,
    /** Told when the field gains or loses the focus (the editor docks its text toolbar above the keyboard while it has it). */
    onFocus: (Boolean) -> Unit = {}
) {
    var text by remember { mutableStateOf(value) }
    var committed by remember { mutableStateOf(value) }
    val latest by rememberUpdatedState(onCommit)
    val textNow by rememberUpdatedState(text)
    val focusNow by rememberUpdatedState(onFocus)
    LaunchedEffect(value) {
        if (value != committed) {
            committed = value
            text = value
        }
    }
    LaunchedEffect(text) {
        if (text != committed) {
            delay(delayMs)
            committed = text
            latest(text)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (textNow != committed) latest(textNow)
            focusNow(false)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        modifier = modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) }
    )
}



/**
 * The "Free placement" row of a card's Layout tool: an icon in a round chip, the title with its one-line description under it, and the switch.
 * On (the card floats, see [FlexBlock.placement]) the row is tinted in the primary container colour.
 */
@Composable
fun FlexFloatRow(
    floating: Boolean,
    onChange: (Boolean) -> Unit,
    /** False: the row is dimmed and does nothing; [note] then says why. */
    enabled: Boolean = true,
    note: String = "Move anywhere; other cards make room"
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (floating) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!floating) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(Space.xxl)
                    .clip(CircleShape)
                    .background(if (floating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.OpenWith,
                    contentDescription = null,
                    tint = if (floating) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Space.xl)
                )
            }
            Spacer(modifier = Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text("Free placement", style = MaterialTheme.typography.titleSmall)
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (floating) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = floating, onCheckedChange = onChange, enabled = enabled)
        }
    }
}

/**
 * The "Dashed lines" switch and, while it is on, the dash length (4 to 32 px in steps of 4; the gap is as long as the
 * dash). [dash] 0 is off (solid lines); switching on starts at 8.
 */
@Composable
fun FlexDashControls(dash: Int, onChange: (Int) -> Unit) {
    SwitchRow("Dashed lines", dash > 0) { on -> onChange(if (on) 8 else 0) }
    if (dash > 0) {
        LabeledSlider("Dash length", "$dash px", dash.toFloat(), 4f..32f, steps = 6, default = 8f) { v ->
            onChange(((v / 4f).roundToInt() * 4).coerceIn(4, 32))
        }
    }
}

/** Straighten can tilt a picture this far each way. */
internal const val FLEX_STRAIGHTEN_MAX = 45f

/** A tilt as the person reads it: whole degrees, or one decimal at half a degree ("0°", "-12°", "3.5°"). */
internal fun flexDegreesText(deg: Float): String {
    val r = (deg * 2f).roundToInt() / 2f
    return if (r == r.toInt().toFloat()) "${r.toInt()}°" else formatLocal("%.1f°", r)
}

/** A tilt snapped to half degrees, and to 0 within one degree of it, so level is easy to hit with a thumb. */
internal fun flexSnapStraighten(deg: Float): Float {
    val r = (deg * 2f).roundToInt() / 2f
    return if (abs(r) <= 1f) 0f else r.coerceIn(-FLEX_STRAIGHTEN_MAX, FLEX_STRAIGHTEN_MAX)
}

/**
 * The turn controls of a picture: a row of rotate left 90°, rotate right 90°, flip and reset, and under it a straighten
 * dial from -45° to 45° that snaps to 0 within 1° and goes back to 0 on a double tap. [turns] is the quarter turns the
 * picture has now (it only decides whether Reset has anything to undo); [onTurns] gets -1 for left and +1 for right; the
 * dial reports through [onStraighten] as a continuous change. With [showFlip] false the flip button is left out.
 */
@Composable
fun FlexRotateBar(
    turns: Int,
    straighten: Float,
    flipH: Boolean,
    onTurns: (Int) -> Unit,
    onStraighten: (Float) -> Unit,
    onFlip: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    showFlip: Boolean = true
) {
    val untouched = turns == 0 && straighten == 0f && !flipH
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            IconButton(onClick = { onTurns(-1) }) { Icon(Icons.Default.RotateLeft, contentDescription = "Turn left 90°") }
            IconButton(onClick = { onTurns(1) }) { Icon(Icons.Default.RotateRight, contentDescription = "Turn right 90°") }
            if (showFlip) {
                IconButton(onClick = onFlip) {
                    Icon(
                        Icons.Default.Flip,
                        contentDescription = "Flip left to right",
                        tint = if (flipH) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onReset, enabled = !untouched) { Icon(Icons.Default.RestartAlt, contentDescription = "Reset turn and tilt") }
        }
        LabeledSlider(
            label = "Straighten",
            valueText = flexDegreesText(straighten),
            value = straighten,
            range = -FLEX_STRAIGHTEN_MAX..FLEX_STRAIGHTEN_MAX,
            onDoubleTap = { onStraighten(0f) }
        ) { v -> onStraighten(flexSnapStraighten(v)) }
    }
}




/** At most this many colours in "On this poster". */
private const val POSTER_COLOURS_MAX = 8

/**
 * The distinct colours [style] is drawn with, opaque and without repeats, at most [POSTER_COLOURS_MAX]: the background
 * (its gradient stops, or its one colour; none for a photo background), text, accent, panels and the borders that are on.
 */
internal fun flexPosterColours(style: FlexStyle): List<Int> {
    val s = style.shown()
    val out = LinkedHashSet<Int>()
    fun add(c: Int) { out += c or 0xFF000000.toInt() }
    when (s.bgMode) {
        FlexBgMode.PHOTO -> Unit
        FlexBgMode.SOLID -> add(s.bgA)
        else -> (s.bgGradient?.cleanStops()?.map { it.color } ?: listOf(s.bgA, s.bgB)).forEach(::add)
    }
    add(s.textColor)
    add(s.accent)
    if (s.panel != FlexPanel.NONE) add(s.panelColor)
    if (s.panelBorderWidth > 0 || s.panelBorderKind == BorderKind.LINE) add(s.panelBorderColor)
    if (s.borderWidth > 0) add(s.borderColor)
    return out.take(POSTER_COLOURS_MAX)
}

/** How many dominant colours of a photo are offered. */
private const val PHOTO_COLOURS_MAX = 6

/**
 * The dominant colours of [bitmap] (at most [PHOTO_COLOURS_MAX], most common first, opaque): the picture is sampled on a
 * grid of about 64 x 64 points and each point goes in a box of the colour cube (3 bits a channel); the fullest boxes give
 * their average colour, skipping one too close to a colour already taken. Call off the main thread.
 */
internal fun flexDominantColours(bitmap: ImageBitmap): List<Int> {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return emptyList()
    val stepX = max(1, w / 64)
    val stepY = max(1, h / 64)
    val pixels = bitmap.argbPixels()
    val count = IntArray(512)
    val sumR = LongArray(512)
    val sumG = LongArray(512)
    val sumB = LongArray(512)
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = pixels[y * w + x]
            if ((px ushr 24) >= 128) {
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val box = ((r shr 5) shl 6) or ((g shr 5) shl 3) or (b shr 5)
                count[box]++
                sumR[box] += r.toLong()
                sumG[box] += g.toLong()
                sumB[box] += b.toLong()
            }
            x += stepX
        }
        y += stepY
    }
    val out = ArrayList<Int>()
    for (box in count.indices.filter { count[it] > 0 }.sortedByDescending { count[it] }) {
        val n = count[box]
        val r = (sumR[box] / n).toInt()
        val g = (sumG[box] / n).toInt()
        val b = (sumB[box] / n).toInt()
        val tooClose = out.any { c ->
            val dr = ((c shr 16) and 0xFF) - r
            val dg = ((c shr 8) and 0xFF) - g
            val db = (c and 0xFF) - b
            dr * dr + dg * dg + db * db < 40 * 40
        }
        if (tooClose) continue
        out += 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
        if (out.size >= PHOTO_COLOURS_MAX) break
    }
    return out
}




// ---------------------------------------------------------------------------------------------
// Dropdowns
// ---------------------------------------------------------------------------------------------


/**
 * Pick one of [options] from a dropdown that may have nothing picked yet: [valueText] is what the closed box says (a
 * prompt such as "Pick a variable" when [placeholder]), [isSelected] ticks the current option. With [group] the menu
 * lists the options under a heading per group, in the order the groups first appear (a blank group has no heading).
 * [info] puts an ⓘ next to the label.
 */
@Composable
fun <T> FlexPickField(
    label: String,
    valueText: String,
    options: List<T>,
    optionLabel: (T) -> String,
    isSelected: (T) -> Boolean,
    placeholder: Boolean = false,
    group: ((T) -> String)? = null,
    enabled: Boolean = true,
    info: String? = null,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (info != null) com.ashrdev.aznd.ui.common.InfoButton(info, title = label)
        }
        Box {
            DropdownBox(valueText, enabled = enabled, hint = placeholder, expanded = open) { open = true }
            DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
                val sections: List<Pair<String, List<T>>> =
                    if (group == null) listOf("" to options) else options.groupBy(group).toList()
                if (options.isEmpty()) {
                    DropdownMenuItem(text = { Text("Nothing to pick here") }, onClick = { open = false }, enabled = false)
                }
                sections.forEach { (heading, items) ->
                    if (heading.isNotBlank()) {
                        Text(
                            heading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = Space.md, end = Space.md, top = Space.md, bottom = Space.xs)
                        )
                    }
                    items.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(optionLabel(option), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = if (isSelected(option)) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                open = false
                                onSelect(option)
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Pick one of a few short [options] with a segmented row (for two to four choices; use a dropdown for more). */
@Composable
fun <T> FlexSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                icon = {}
            ) { Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The caption over a control that has no label of its own (a segmented row, a pad): the one field caption style of Flex, with an ⓘ when [info] is given. */
@Composable
fun FlexFieldLabel(text: String, modifier: Modifier = Modifier, info: String? = null) {
    if (info == null) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
    } else {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.ashrdev.aznd.ui.common.InfoButton(info, title = text)
        }
    }
}

/**
 * Tabs for the settings of one thing (a card's Content / Style / Layout): equal-width 48 dp labels, the open one in the
 * accent colour with a bar under it, a hairline under the row. Use [FlexSegmented] for a choice of a value; this is for
 * switching between groups of controls.
 */
@Composable
fun <T> FlexTabs(
    options: List<T>,
    current: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val on = option == current
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable(role = Role.Tab) { onSelect(option) }
                        .semantics { selected = on },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label(option),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (on) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.6f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * Where a card's content sits in its tile, as a 3 × 3 pad: the rows are top / middle / bottom, the columns left /
 * centre / right, and the picked spot is filled. One tap sets both [FlexAlign] and [FlexVAlign].
 */
@Composable
fun FlexAlignPad(
    h: FlexAlign,
    v: FlexVAlign,
    modifier: Modifier = Modifier,
    onChange: (FlexAlign, FlexVAlign) -> Unit
) {
    val shape = MaterialTheme.shapes.small
    val primary = MaterialTheme.colorScheme.primary
    val picked = MaterialTheme.colorScheme.primaryContainer
    val idle = MaterialTheme.colorScheme.outline
    Column(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        FlexVAlign.entries.forEach { vv ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                FlexAlign.entries.forEach { hh ->
                    val on = hh == h && vv == v
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(shape)
                            .background(if (on) picked else Color.Transparent)
                            .clickable { onChange(hh, vv) }
                            .semantics {
                                contentDescription = "Align ${vv.label.lowercase()} ${hh.label.lowercase()}"
                                selected = on
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (on) 12.dp else 4.dp)
                                .clip(CircleShape)
                                .background(if (on) primary else idle)
                        )
                    }
                }
            }
        }
    }
}

/**
 * The poster size that fits [spec]'s content better than the one it has (see [FlexPainter.suggestedAspect]), null until it is worked out. The work
 * (a few plans) runs on a background thread and starts again when the card, its content or its size changes; composition never waits for it.
 */
@Composable
internal fun rememberSuggestedAspect(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexAspect? =
    produceState<FlexAspect?>(null, spec, content, assets) {
        value = null
        value = withContext(Dispatchers.Default) { FlexPainter.suggestedAspect(spec, content, assets) }
    }.value


/**
 * Pick which items a block shows: "Auto" (the first few) or any number of [choices] as (key, label).
 * [keys] null = Auto. The menu stays open while ticking so several can be picked in one go.
 */
@Composable
fun MultiSelectDropdown(
    label: String,
    choices: List<Pair<String, String>>,
    keys: List<String>?,
    onChange: (List<String>?) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val summary = when {
        keys == null -> "Auto"
        keys.size <= 2 -> choices.filter { it.first in keys }.joinToString(", ") { it.second }.ifBlank { "Auto" }
        else -> "${keys.size} selected"
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            DropdownBox(summary) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("Auto") },
                    leadingIcon = { Checkbox(checked = keys == null, onCheckedChange = null) },
                    onClick = { onChange(null) }
                )
                choices.forEach { (key, name) ->
                    val on = keys?.contains(key) == true
                    DropdownMenuItem(
                        text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
                        onClick = {
                            val current = keys ?: emptyList()
                            val next = if (on) current - key else current + key
                            onChange(next.ifEmpty { null })
                        }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Crowding warning
// ---------------------------------------------------------------------------------------------

internal const val FLEX_NO_ROOM = "That arrangement doesn't fit this poster"

/** What is wrong with how full the poster is, in plain words. Empty when it is fine. */
fun flexWarnings(spec: FlexSpec, plan: FlexPlan): List<String> {
    val out = ArrayList<String>()
    if (plan.hidden.isNotEmpty()) {
        val names = spec.blocks.filter { it.id in plan.hidden }.joinToString(", ") { it.type.label }
        out += "This poster cannot fit any more cards. Not shown: $names."
    }
    if (plan.clipped) {
        out += "Some content is too big for its tile and is cut off at the tile's edge. Give that tile more room, show fewer items, or use Free size."
    } else if (plan.crowded) {
        out += "Crowded: some content was shrunk to ${(plan.minScale * 100).toInt()}% to fit its tile. Give it more room, show fewer items or use a taller size."
    }
    if (plan.tooTall) {
        out += "This poster is very tall (${plan.height.toInt()} px). Some apps crop or reject images this long."
    }
    return out
}

/**
 * What the editor says when a change would take the poster past its content budget (see FlexPainter.refuses): the
 * change is not made. Nothing else about the budget is ever shown.
 */
@Composable
internal fun FlexFullDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text("This poster cannot fit any more cards") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

@Composable
fun FlexWarning(spec: FlexSpec, plan: FlexPlan, modifier: Modifier = Modifier) {
    val messages = flexWarnings(spec, plan)
    if (messages.isEmpty()) return
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(Space.lg),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Default.Warning,
            contentDescription = "Warning",
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(Space.md))
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            messages.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
    }
}

/**
 * A short list whose rows are reordered by dragging: each row gets a [handle] modifier to put on its drag handle (drag at once, no
 * hold needed). The row being dragged follows the finger, lifted a little; once it has passed the middle of its neighbour,
 * [onMove] is asked to swap them (one step at a time, `from` to `to` are neighbours) and the list shows the new order.
 * A plain column, for lists inside a scrolling panel (the Cards list is a lazy list with its own reordering).
 */
@Composable
internal fun <T> FlexDragColumn(
    items: List<T>,
    keyOf: (T) -> Int,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = Space.sm,
    row: @Composable (item: T, index: Int, handle: Modifier, held: Boolean) -> Unit
) {
    val heights = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    var heldKey by remember { mutableStateOf<Int?>(null) }
    var pull by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { spacing.toPx() }
    val itemsNow by rememberUpdatedState(items)
    val moveNow by rememberUpdatedState(onMove)
    val keyNow by rememberUpdatedState(keyOf)
    // The list a swap was asked on: no second swap until the list has shown the first.
    val waiting = remember { arrayOfNulls<Any>(1) }

    fun step(k: Int) {
        val list = itemsNow
        if (waiting[0] === list) return
        val at = list.indexOfFirst { keyNow(it) == k }
        if (at < 0) return
        val to = when {
            pull > 0f && at < list.lastIndex -> at + 1
            pull < 0f && at > 0 -> at - 1
            else -> return
        }
        val room = (heights[keyNow(list[to])] ?: 0) + gapPx
        if (kotlin.math.abs(pull) <= room / 2f) return
        pull += if (to > at) -room else room
        waiting[0] = list
        moveNow(at, to)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) {
        items.forEachIndexed { index, item ->
            val k = keyOf(item)
            androidx.compose.runtime.key(k) {
                val held = heldKey == k
                val handle = Modifier.pointerInput(k) {
                    detectDragGestures(
                        onDragStart = {
                            heldKey = k
                            pull = 0f
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            pull += amount.y
                            step(k)
                        },
                        onDragEnd = {
                            heldKey = null
                            pull = 0f
                        },
                        onDragCancel = {
                            heldKey = null
                            pull = 0f
                        }
                    )
                }
                Box(
                    modifier = Modifier
                        .onSizeChanged { heights[k] = it.height }
                        .zIndex(if (held) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (held) pull else 0f
                            val grow = if (held) 1.02f else 1f
                            scaleX = grow
                            scaleY = grow
                            shadowElevation = if (held) 12f else 0f
                        }
                ) { row(item, index, handle, held) }
            }
        }
    }
}
