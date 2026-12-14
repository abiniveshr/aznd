@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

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

// The plain controls of the Flex editor (no Android): moved here from FlexControls.kt so common screens can use them.

/**
 * How [FlexFoldSection]s are drawn below it: null folds them (the default); set, each section is flat, its controls laid
 * out one after the other with no card and no fold, the editor's tool panels. [FlexFlat.titles] says whether a flat
 * section still has its title as a small heading (a panel of several sections) or not (the panel's own header names it).
 */
internal val LocalFlexFlat = compositionLocalOf<FlexFlat?> { null }

/** See [LocalFlexFlat]. */
internal class FlexFlat(val titles: Boolean)

/**
 * A titled card of controls that folds: tap its header to open or close it. Closed, the header shows [summary] (what
 * the section is set to now) so the page reads at a glance. Whether it is open is kept by [title]. Under
 * [LocalFlexFlat] it is not a card at all: just its controls (with the title as a heading when asked).
 */
@Composable
fun FlexFoldSection(
    title: String,
    summary: String = "",
    initiallyOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val flat = LocalFlexFlat.current
    if (flat != null) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (flat.titles) Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
        return
    }
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    val turn = rememberChevronRotation(open)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { open = !open }
                    .padding(horizontal = Space.lg, vertical = Space.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    ExpandableContent(expanded = !open && summary.isNotBlank()) {
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = if (open) "Close $title" else "Open $title",
                    modifier = Modifier.rotate(turn)
                )
            }
            ExpandableContent(expanded = open) {
                Column(
                    modifier = Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.md)
                ) { content() }
            }
        }
    }
}

/** Pick one of [options] with chips. */
@Composable
fun <T> ChipChoice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) = ChipChoice(options, selected, label, { true }, onSelect)

/** Pick one of [options] with chips; a chip for which [enabled] is false cannot be picked (it is dimmed). */
@Composable
fun <T> ChipChoice(options: List<T>, selected: T, label: (T) -> String, enabled: (T) -> Boolean, onSelect: (T) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        options.forEach { option ->
            FlexChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = label(option),
                enabled = enabled(option)
            )
        }
    }
}

/** How often a slider hands its value on while it is dragged (each value re-lays out the poster, so not every tick). */
private const val SLIDER_STEP_MS = 40L

/** A number as a slider field shows it: whole numbers without a decimal point, otherwise at most two decimals. */
internal fun flexPlainField(v: Float): String {
    val r = (v * 100f).roundToInt() / 100f
    return if (r == r.roundToInt().toFloat()) r.roundToInt().toString() else r.toString()
}

/** What was typed into a slider's value field as a number (a comma counts as the decimal point); null when it is not one. */
internal fun flexPlainFromField(s: String): Float? = s.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() }

/** A 0..1 value as whole percent in a slider's value field ("45"); pass with [flexPercentFromField]. */
internal fun flexPercentToField(v: Float): String = (v * 100f).roundToInt().toString()

/** Whole percent typed into a slider's value field as the 0..1 value; null when it is not a number. */
internal fun flexPercentFromField(s: String): Float? = flexPlainFromField(s)?.div(100f)

/**
 * A labelled slider. While it is dragged the thumb follows the finger at once, but the value is handed to [onChange] at
 * most every [SLIDER_STEP_MS] (the last value always follows), so a slider that re-lays out the poster does it a few times
 * a second, not on every touch event. A bubble with the value text floats above the thumb while it is dragged.
 *
 * A double tap on the label and value line puts the slider back to [default] (or runs [onDoubleTap], which wins when both are
 * given: a dial's "back to 0"). A tap on the value opens a small dialog to type an exact number: [toField] writes the value
 * as it is typed (a plain number by default, no unit) and [fromField] reads it back (null = not a number); what is typed is
 * kept inside [range] and, with [steps], put on the nearest step.
 */
@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onDoubleTap: (() -> Unit)? = null,
    default: Float? = null,
    toField: (Float) -> String = ::flexPlainField,
    fromField: (String) -> Float? = ::flexPlainFromField,
    /** The most the poster can take now: a small mark on the track there (the caller keeps [value] at or under it; the thumb is not moved by the mark). */
    mark: Float? = null,
    onChange: (Float) -> Unit
) {
    var local by remember { mutableStateOf<Float?>(null) }
    val lastAt = remember { LongArray(1) }
    val latest by rememberUpdatedState(onChange)
    LaunchedEffect(local) {
        val v = local ?: return@LaunchedEffect
        val wait = lastAt[0] + SLIDER_STEP_MS - nowMillis()
        if (wait > 0L) delay(wait)
        lastAt[0] = nowMillis()
        latest(v)
        if (local == v) local = null
    }
    // A value still waiting when the slider leaves the screen is delivered, not dropped.
    val pending by rememberUpdatedState(local)
    DisposableEffect(Unit) {
        onDispose { pending?.let { latest(it) } }
    }
    val doubleTapNow by rememberUpdatedState(onDoubleTap)
    val defaultNow by rememberUpdatedState(default)
    val canReset = onDoubleTap != null || default != null
    /** A double tap on the label line: the caller's own action, else back to [default]. */
    val resetNow: () -> Unit = {
        val own = doubleTapNow
        val d = defaultNow
        if (own != null) {
            own()
        } else if (d != null) {
            local = null
            lastAt[0] = nowMillis()
            latest(d)
        }
    }
    var typing by remember { mutableStateOf(false) }
    var valueWidth by remember { mutableStateOf(0) }
    var trackWidth by remember { mutableStateOf(0) }
    val drag = remember { MutableInteractionSource() }
    val dragging by drag.collectIsDraggedAsState()
    val shown = (local ?: value).coerceIn(range.start, range.endInclusive)
    val density = LocalDensity.current
    val markColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(canReset) {
                        detectTapGestures(
                            onDoubleTap = if (canReset) ({ _: Offset -> resetNow() }) else null,
                            // Only a tap on the value (the right-hand end of the line) opens the number field.
                            onTap = { at -> if (at.x >= size.width - valueWidth) typing = true }
                        )
                    },
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    valueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.onSizeChanged { valueWidth = it.width }
                )
            }
            Slider(
                value = shown,
                onValueChange = { local = it },
                // Letting go delivers the last value at once.
                onValueChangeFinished = {
                    local?.let { v ->
                        lastAt[0] = nowMillis()
                        latest(v)
                        local = null
                    }
                },
                valueRange = range,
                steps = steps,
                interactionSource = drag,
                modifier = Modifier
                    .onSizeChanged { trackWidth = it.width }
                    .drawWithContent {
                        drawContent()
                        val at = mark
                        if (at != null && at > range.start && at < range.endInclusive) {
                            val pad = SLIDER_THUMB_PAD.toPx()
                            val x = pad + (at - range.start) / (range.endInclusive - range.start) * (size.width - 2f * pad)
                            val half = 6.dp.toPx()
                            drawLine(markColor, Offset(x, size.height / 2f - half), Offset(x, size.height / 2f + half), strokeWidth = 2.dp.toPx())
                        }
                    }
            )
        }
        if (dragging && trackWidth > 0) {
            // The bubble sits over the label line (not in the column), centred on the thumb and kept inside the slider.
            val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
            val fraction = ((shown - range.start) / span).coerceIn(0f, 1f)
            val thumbPad = with(density) { SLIDER_THUMB_PAD.toPx() }
            val thumbX = thumbPad + fraction * (trackWidth - 2f * thumbPad)
            var bubbleWidth by remember { mutableStateOf(0) }
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .onSizeChanged { bubbleWidth = it.width }
                    .offset {
                        val x = (thumbX - bubbleWidth / 2f).roundToInt().coerceIn(0, (trackWidth - bubbleWidth).coerceAtLeast(0))
                        IntOffset(x, 0)
                    }
                    .flexPopIn(TransformOrigin(0.5f, 1f)),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 2.dp
            ) {
                Text(
                    valueText,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xs)
                )
            }
        }
    }
    if (typing) {
        SliderValueDialog(
            label = label,
            initial = toField(shown),
            hint = "${toField(range.start)} to ${toField(range.endInclusive)}",
            parse = { text ->
                fromField(text)?.let { snapSliderValue(it, range, steps) }
            },
            onDismiss = { typing = false },
            onDone = { v ->
                typing = false
                local = null
                lastAt[0] = nowMillis()
                latest(v)
            }
        )
    }
}

/** Half the width of a slider thumb's reach: the thumb's centre travels this far in from each end of the track. */
private val SLIDER_THUMB_PAD = 10.dp

/** [v] kept inside [range] and, when the slider has [steps] stops, put on the nearest one. */
private fun snapSliderValue(v: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val kept = v.coerceIn(range.start, range.endInclusive)
    if (steps <= 0) return kept
    val width = (range.endInclusive - range.start) / (steps + 1)
    if (width <= 0f) return kept
    return (range.start + ((kept - range.start) / width).roundToInt() * width).coerceIn(range.start, range.endInclusive)
}

/** The little dialog behind a slider's value: type an exact number. [parse] gives the value to apply, or null when the text is no number. */
@Composable
private fun SliderValueDialog(
    label: String,
    initial: String,
    hint: String,
    parse: (String) -> Float?,
    onDismiss: () -> Unit,
    onDone: (Float) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val parsed = parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(hint) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { parsed?.let(onDone) }),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onDone) }, enabled = parsed != null) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * A label and a switch. [info] adds an ⓘ next to the label (an explanation that is needed to use the switch); a switch
 * that is not [enabled] is dimmed and ignores taps.
 */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    info: String? = null,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FlexChrome.Touch)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
            if (info != null) com.ashrdev.aznd.ui.common.InfoButton(info, title = label)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun Swatch(color: Int, selected: Boolean, size: Dp = 32.dp, onClick: () -> Unit) {
    // The circle is drawn at [size]; the touch target around it is at least 48 dp.
    Box(
        modifier = Modifier
            .size(maxOf(size, 48.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Colour" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(color))
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                )
        )
    }
}

private val QuickColors = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFF4F1EA.toInt(), 0xFFFF5A5F.toInt(),
    0xFFFF8A4C.toInt(), 0xFFFFD166.toInt(), 0xFF5CE0A0.toInt(), 0xFF3DD6D0.toInt(),
    0xFF7C9CFF.toInt(), 0xFFC58CFF.toInt(), 0xFFFF7EB6.toInt(), 0xFF9AA0A6.toInt()
)

/**
 * Colours the editor offers next to the quick swatches of every [ColorRow]: those [poster] already uses (background ends,
 * text, accent, panel and border colours) and the dominant colours of the poster's [photo]. An empty list hides its row.
 */
internal data class FlexColourSources(val poster: List<Int> = emptyList(), val photo: List<Int> = emptyList())

/** Set once by the editor around its content; every [ColorRow] below it shows these. Empty outside the editor. */
internal val LocalFlexColourSources = compositionLocalOf { FlexColourSources() }

/** A captioned row of swatches that put their colour on the colour being edited. */
@Composable
private fun ColourSourceRow(caption: String, colours: List<Int>, current: Int, onChange: (Int) -> Unit) {
    Column {
        Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            items(colours) { c -> Swatch(c, selected = c == current) { onChange(c) } }
        }
    }
}

/**
 * A colour with a row of quick swatches and a "Custom" button that opens the colour picker. Above the quick swatches, when
 * the editor has them (see [LocalFlexColourSources]), come the colours already on the poster and those of its photo.
 */
@Composable
fun ColorRow(label: String, color: Int, onChange: (Int) -> Unit) {
    var dialog by remember { mutableStateOf(false) }
    val sources = LocalFlexColourSources.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Swatch(color, selected = false, size = 28.dp) { dialog = true }
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { dialog = true }) { Text("Custom") }
        }
        if (sources.poster.isNotEmpty()) ColourSourceRow("On this poster", sources.poster, color, onChange)
        if (sources.photo.isNotEmpty()) ColourSourceRow("From your photo", sources.photo, color, onChange)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            items(QuickColors) { c -> Swatch(c, selected = c == color) { onChange(c) } }
        }
    }
    if (dialog) {
        ColorPickerDialog(initial = color, onDismiss = { dialog = false }) {
            onChange(it)
            dialog = false
        }
    }
}

/** The app-wide colour picker (square, hue bar, RGB, hex, swatches). Returns an opaque ARGB colour. */
@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    com.ashrdev.aznd.ui.common.AdvancedColorPickerDialog(
        title = "Pick a colour",
        initial = initial,
        onDismiss = onDismiss,
        onPick = onPick
    )
}

/** The closed look of a dropdown: the current value and an arrow, outlined. [hint] draws the text dimmed (a "pick one" prompt). */
@Composable
internal fun DropdownBox(text: String, enabled: Boolean = true, hint: Boolean = false, expanded: Boolean = false, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val style = LocalAzndStyle.current
    val turn by animateFloatAsState(if (expanded) 180f else 0f, tween(FlexChrome.FADE_MS), label = "dropdownTurn")
    val ink = if (enabled && !hint) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .border(if (style.fieldBorder > 0.dp) style.fieldBorder else 1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = FlexChrome.Touch)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.graphicsLayer { rotationZ = turn })
    }
}

/** Pick one of [options] from a dropdown. [info] puts an ⓘ next to the label. */
@Composable
fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    info: String? = null,
    /** An option that suits better than the selected one: it gets a small dot (no banner, no popup). */
    suggested: T? = null,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (suggested != null) Box(
                modifier = Modifier
                    .padding(start = Space.sm)
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .semantics { contentDescription = "A poster size fits this poster better" }
            )
            if (info != null) com.ashrdev.aznd.ui.common.InfoButton(info, title = label)
        }
        Box {
            DropdownBox(optionLabel(selected)) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        trailingIcon = if (option == selected) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else if (suggested != null && option == suggested) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                        .semantics { contentDescription = "Fits this poster better" }
                                )
                            }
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
