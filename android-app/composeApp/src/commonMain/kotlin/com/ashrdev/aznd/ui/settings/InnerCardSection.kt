package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.common.FillEditDialog
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.InnerCard
import com.ashrdev.aznd.ui.theme.InnerCardBlend
import com.ashrdev.aznd.ui.theme.InnerCardColorMode
import com.ashrdev.aznd.ui.theme.InnerCardStyle
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.advancedBlendSupported
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.theme.cornerFor
import com.ashrdev.aznd.ui.theme.layerBlurSupported
import com.ashrdev.aznd.ui.theme.toHexString
import kotlin.math.roundToInt

/**
 * The inner-card part of the shape editor, under the shared corner / border / opacity / text controls (those are the same controls
 * as every other element's, see [EditorSurfacesPage]): where an inner card's colour comes from, its colour, gradient and patterns,
 * and the overlay (special extra, brightness, blur, blend).
 */
@Composable
internal fun InnerCardColourCard() {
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
            preview = { _ -> InnerCardPreview(ic) }
        )
    }

    CollapsibleCard("Colour and overlay", summaryOf(ic), key = "surf-inner-colour") {
        InnerCardPreview(ic)
        SegmentedChoice(
            label = "Colour from",
            options = InnerCardColorMode.entries.map { it.label },
            selected = ic.colorMode.ordinal,
            onSelect = { i -> edit { it.copy(colorMode = InnerCardColorMode.entries[i]) } }
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Colour")
                Text(
                    if (ic.colorMode == InnerCardColorMode.TINT) "Text-colour tint" else Color(ic.color).toHexString(),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = { editing = true }) { Text("Edit") }
        }
        PercentSlider("Special extra", ic.activeBoost, 0f..0.5f) { v -> edit { it.copy(activeBoost = v) } }
        PercentSlider("Brightness", ic.brightness, -1f..1f, signed = true) { v -> edit { it.copy(brightness = v) } }
        if (layerBlurSupported) {
            SliderRow("Blur", ic.blurDp.roundToInt(), 0..InnerCardStyle.MAX_BLUR_DP.toInt()) { v -> edit { it.copy(blurDp = v.toFloat()) } }
        }
        val usable = InnerCardBlend.entries.filter { !it.needsQ || advancedBlendSupported }
        ChoiceDropdown("Blend", usable, ic.blend, { it.label }, { b -> edit { it.copy(blend = b) } })
        TextButton(onClick = { edit { InnerCardStyle() } }) { Text("Reset inner cards") }
    }
}

/** One line for the card's summary: where the colour comes from, its strength and any overlay in use. */
private fun summaryOf(ic: InnerCardStyle): String {
    val colour = if (ic.colorMode == InnerCardColorMode.TINT) "Text-colour tint" else ic.fill.summary()
    val parts = mutableListOf(colour, "${(ic.opacity * 100).roundToInt()}%")
    if (ic.blend != InnerCardBlend.NORMAL) parts += ic.blend.label.substringBefore(" (").lowercase()
    if (ic.blurDp > 0f) parts += "blur"
    if (ic.brightness != 0f) parts += if (ic.brightness > 0f) "lighter" else "darker"
    return parts.joinToString(" · ")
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
