package com.ashrdev.aznd.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.FillEditDialog
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.InnerCard
import com.ashrdev.aznd.ui.theme.InnerCardBlend
import com.ashrdev.aznd.ui.theme.InnerCardColorMode
import com.ashrdev.aznd.ui.theme.InnerCardStyle
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.MAX_BORDER_DP
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.theme.cornerFor
import com.ashrdev.aznd.ui.theme.toHexString
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation

/**
 * Appearance → Colours → "Inner cards": the look of cards inside cards (the workout's set tiles), as a row like the
 * other colours. Its editor is the regular colour / gradient / pattern editor plus the overlay settings (where the
 * colour comes from, opacity, brightness, blur, blend mode, corner, border).
 */
@Composable
internal fun InnerCardBlock(open: Boolean, onToggle: () -> Unit) {
    val working by ThemeLibrary.working.collectAsState()
    val ic = working.look.innerCard
    fun edit(t: (InnerCardStyle) -> InnerCardStyle) = ThemeLibrary.editLook { it.copy(innerCard = t(it.innerCard)) }
    var editing by remember { mutableStateOf(false) }

    if (editing) {
        FillEditDialog(
            title = "Inner cards",
            baseColor = ic.color,
            fill = ic.fill,
            // Picking a colour or fill means the cards use it (not the text-colour tint).
            onChange = { c, f -> edit { it.copy(colorMode = InnerCardColorMode.OWN, color = c, fill = f) } },
            onDismiss = { editing = false },
            preview = { _ -> InnerCardPreview(ic) },
            colourExtra = { InnerCardOverlayControls(ic) { t -> edit(t) } }
        )
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Inner cards")
                Text(
                    summaryOf(ic),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                if (ic.colorMode == InnerCardColorMode.TINT) "Tint" else Color(ic.color).toHexString(),
                style = MaterialTheme.typography.bodySmall
            )
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (open) "Close Inner cards preview" else "Show Inner cards preview",
                modifier = Modifier
                    .padding(start = Space.sm)
                    .rotate(rememberChevronRotation(open))
            )
        }
        ExpandableContent(expanded = open) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                Box(modifier = Modifier.weight(1f)) { InnerCardPreview(ic) }
                OutlinedButton(onClick = { editing = true }) { Text("Edit") }
            }
        }
    }
}

/** One line for the row: where the colour comes from, its strength and any overlay in use. */
private fun summaryOf(ic: InnerCardStyle): String {
    val colour = if (ic.colorMode == InnerCardColorMode.TINT) "Text-colour tint" else ic.fill.summary()
    val parts = mutableListOf(colour, "${(ic.opacity * 100).roundToInt()}%")
    if (ic.blend != InnerCardBlend.NORMAL) parts += ic.blend.label.substringBefore(" (").lowercase()
    if (ic.blurDp > 0f) parts += "blur"
    if (ic.brightness != 0f) parts += if (ic.brightness > 0f) "lighter" else "darker"
    return parts.joinToString(" · ")
}

/** The overlay settings, under the colour in the inner card editor. */
@Composable
private fun InnerCardOverlayControls(ic: InnerCardStyle, edit: ((InnerCardStyle) -> InnerCardStyle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text("Colour from", style = MaterialTheme.typography.titleSmall)
        SegmentedChoice(
            options = InnerCardColorMode.entries.map { it.label },
            selected = ic.colorMode.ordinal,
            onSelect = { i -> edit { it.copy(colorMode = InnerCardColorMode.entries[i]) } }
        )
        Text("Overlay", style = MaterialTheme.typography.titleSmall)
        PercentSlider("Opacity", ic.opacity, 0f..1f) { v -> edit { it.copy(opacity = v) } }
        PercentSlider("Special extra", ic.activeBoost, 0f..0.5f) { v -> edit { it.copy(activeBoost = v) } }
        PercentSlider("Brightness", ic.brightness, -1f..1f, signed = true) { v -> edit { it.copy(brightness = v) } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SliderRow("Blur", ic.blurDp.roundToInt(), 0..InnerCardStyle.MAX_BLUR_DP.toInt()) { v ->
                edit { it.copy(blurDp = (v / 4 * 4).toFloat()) }
            }
        }
        BlendPicker(ic.blend) { b -> edit { it.copy(blend = b) } }
        Text("Shape", style = MaterialTheme.typography.titleSmall)
        SliderRow(
            "Corner",
            if (ic.cornerDp < 0) -4 else ic.cornerDp,
            -4..32,
            unit = if (ic.cornerDp < 0) " (auto)" else " dp"
        ) { v -> edit { it.copy(cornerDp = if (v < 0) InnerCardStyle.AUTO_CORNER else v / 4 * 4) } }
        BorderDpSlider(ic.borderDp) { v -> edit { it.copy(borderDp = v) } }
        TextButton(onClick = { edit { InnerCardStyle() } }) { Text("Reset inner cards") }
    }
}

/** A card in the current theme holding an idle and an open inner card in [style]. */
@Composable
private fun InnerCardPreview(style: InnerCardStyle) {
    val az = LocalAzndStyle.current
    val outer = RoundedCornerShape(az.cardCorner.dp)
    val inner = RoundedCornerShape(style.cornerFor(az.cardCorner))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .azndFill(az.fill(ThemeColor.CARD), outer)
            .padding(Space.lg)
    ) {
        CompositionLocalProvider(LocalContentColor provides az.onCard) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                InnerCard(open = false, style = style, shape = inner, modifier = Modifier.fillMaxWidth()) {
                    Text("Set 1 · 60 kg × 8", modifier = Modifier.padding(horizontal = Space.md, vertical = Space.sm))
                }
                InnerCard(open = true, style = style, shape = inner, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(Space.md)) {
                        Text("Set 2 · open", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(Space.sm))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(az.buttonCorner.dp))
                        )
                    }
                }
            }
        }
    }
}

/** A slider for a fraction, shown as a percentage ([signed]: with + or −), snapped to whole percents. */
@Composable
private fun PercentSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    signed: Boolean = false,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            val pct = (value * 100f).roundToInt()
            val shown = if (signed && pct > 0) "+$pct%" else if (pct < 0) "−${-pct}%" else "$pct%"
            Text(shown, style = MaterialTheme.typography.bodySmall)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { v -> onChange(((v * 100f).roundToInt() / 100f).coerceIn(range.start, range.endInclusive)) },
            valueRange = range
        )
    }
}

/** The inner card's border width, 0 to [MAX_BORDER_DP] in 0.5 dp steps (0 = none), in the outline colour. */
@Composable
private fun BorderDpSlider(value: Float, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Border")
            Text(if (value <= 0f) "Off" else "${"%.1f".format(value)} dp", style = MaterialTheme.typography.bodySmall)
        }
        Slider(
            value = value.coerceIn(0f, MAX_BORDER_DP),
            onValueChange = { v -> onChange(((v * 2f).roundToInt() / 2f).coerceIn(0f, MAX_BORDER_DP)) },
            valueRange = 0f..MAX_BORDER_DP
        )
    }
}

/** Picks the inner card's blend mode; modes that need Android 10 are left out below it. */
@Composable
private fun BlendPicker(selected: InnerCardBlend, onSelect: (InnerCardBlend) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val usable = InnerCardBlend.entries.filter { !it.needsQ || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Blend", modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { open = true }) { Text(selected.label) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                usable.forEach { b ->
                    DropdownMenuItem(text = { Text(b.label) }, onClick = { onSelect(b); open = false })
                }
            }
        }
    }
}
