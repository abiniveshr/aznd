package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.common.InfoButton
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.MAX_BORDER_DP
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeDef
import com.ashrdev.aznd.ui.theme.ThemeMode
import com.ashrdev.aznd.ui.theme.ThemeStore
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation

@Composable
internal fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

/**
 * A true segmented control for up to 3 short options that fit one row; anything else is one compact dropdown with the
 * [label] and an optional (i) [info] beside it (never a wrapping row of uneven chips).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SegmentedChoice(options: List<String>, selected: Int, label: String? = null, info: String? = null, onSelect: (Int) -> Unit) {
    val fits = options.size <= 3 && options.sumOf { it.length } <= 22 && !com.ashrdev.aznd.ui.common.isLargeText()
    if (!fits) {
        com.ashrdev.aznd.ui.common.ChoiceDropdown(
            label = label ?: "Option",
            options = options.indices.toList(),
            selected = selected.takeIf { it in options.indices },
            optionText = { options[it] },
            onSelect = onSelect,
            info = info
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (label != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (info != null) com.ashrdev.aznd.ui.common.InfoButton(info, title = label, modifier = Modifier.size(48.dp))
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, text ->
                SegmentedButton(
                    selected = selected == i,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size)
                ) { Text(text, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}

/**
 * The one slider of every theme setting: [label] with the value shown beside it. The slider is named [label] (for screen readers and
 * the harness), changes apply while dragging, and a whole drag is one undo step.
 */
@Composable
internal fun LabeledValueSlider(
    label: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, info: String? = null,
    mixed: Boolean = false, onReset: (() -> Unit)? = null, onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            if (info != null) InfoButton(info, title = label)
            Text(if (mixed) "Mixed" else shown, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
            if (onReset != null) ResetIcon(label, onReset)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { v -> ThemeLibrary.coalescing("slider:$label") { onChange(v.coerceIn(range.start, range.endInclusive)) } },
            modifier = Modifier.semantics { contentDescription = label },
            valueRange = range
        )
    }
}

/** The small reset icon beside a control that differs from the theme-wide value; it puts the control back to what it inherits. */
@Composable
internal fun ResetIcon(label: String, onReset: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) {
        Icon(androidx.compose.material.icons.Icons.Default.Refresh, contentDescription = "Reset $label", modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun SliderRow(
    label: String, value: Int, range: IntRange, unit: String = " dp", info: String? = null,
    mixed: Boolean = false, onReset: (() -> Unit)? = null, onChange: (Int) -> Unit
) = LabeledValueSlider(label, "$value$unit", value.toFloat(), range.first.toFloat()..range.last.toFloat(), info, mixed, onReset) { onChange(it.roundToInt()) }

/** A fraction shown as a whole percent ([signed]: with + or -), snapped to whole percents. */
@Composable
internal fun PercentSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, signed: Boolean = false,
    mixed: Boolean = false, onReset: (() -> Unit)? = null, onChange: (Float) -> Unit
) {
    val pct = (value * 100f).roundToInt()
    LabeledValueSlider(label, if (signed && pct > 0) "+$pct%" else "$pct%", value, range, null, mixed, onReset) { v -> onChange(((v * 100f).roundToInt() / 100f).coerceIn(range.start, range.endInclusive)) }
}

/** A border width, 0 (off) to [MAX_BORDER_DP] in 0.5 dp steps, with the "Line only" chip. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BorderSlider(
    label: String, value: Float, line: Boolean?, onLine: (Boolean) -> Unit,
    mixed: Boolean = false, onReset: (() -> Unit)? = null, onChange: (Float) -> Unit
) {
    Column {
        if (line != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            FilterChip(selected = line, onClick = { onLine(!line) }, label = { Text("Line only") })
        }
        LabeledValueSlider(label, if (value <= 0f) "Off" else formatUs("%.1f dp", value), value, 0f..MAX_BORDER_DP, null, mixed, onReset) { onChange((it * 2f).roundToInt() / 2f) }
    }
}

@Composable
internal fun appShowsDark(): Boolean {
    val committed by ThemeStore.settings.collectAsState()
    return when (committed.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

internal fun opaque(argb: Int): Int = if (com.ashrdev.aznd.ui.theme.ColourRef.isRef(argb)) argb else argb or (0xFF shl 24)

@Composable
internal fun ThemeNameDialog(title: String, initial: String, onDismiss: () -> Unit, label: String = "Theme name", onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
