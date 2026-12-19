@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.platform.formatLocal
import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.padding

/*
 * The colour rule editor of the style editor (see FlexStyleEditor.kt): one row that shows what a rule picks on a dark
 * and on a light poster, and opens into the controls of the rule's kind (Theme, Fixed, Pick between two, Pick in a range).
 */

/**
 * What a colour rule row needs to show the colour a rule picks: the two looks the preview can take ([dark] and [light]),
 * the poster's size (for gradients) and which of the two the preview shows now ([showDark]).
 */
internal class StyleEdRulePreview(
    val dark: FlexStyle,
    val light: FlexStyle,
    val cardW: Float,
    val cardH: Float,
    val showDark: Boolean
) {
    private fun styleOf(onDark: Boolean): FlexStyle = if (onDark) dark else light

    /** The background behind the sample point on the dark or light look (opaque). */
    fun backdrop(onDark: Boolean): Int = flexBackdropColor(styleOf(onDark), cardW, cardH, cardW * 0.5f, cardH * 0.3f)

    /** [rule] resolved on the dark or light look (may carry alpha). */
    fun picked(rule: FlexColorRule, onDark: Boolean): Int {
        val st = styleOf(onDark)
        return rule.resolve(FlexThemeColors(st), backdrop(onDark))
    }

    /** The WCAG contrast of what [rule] picks against its background, on the dark or light look. */
    fun contrast(rule: FlexColorRule, onDark: Boolean): Float {
        val bg = backdrop(onDark)
        return flexContrast(FlexColors.over(picked(rule, onDark), bg), bg)
    }
}

private enum class RuleMode(val label: String) {
    NONE("Default"), THEME("Theme"), FIXED("Fixed"), TWO("Pick between two"), RANGE("Pick in a range")
}

private fun modeOf(rule: FlexColorRule?): RuleMode = when (rule) {
    null -> RuleMode.NONE
    is FlexColorRule.Theme -> RuleMode.THEME
    is FlexColorRule.Fixed -> RuleMode.FIXED
    is FlexColorRule.PickTwo -> RuleMode.TWO
    is FlexColorRule.Range -> RuleMode.RANGE
}

private fun ruleFor(mode: RuleMode, from: FlexColorRule?, preview: StyleEdRulePreview): FlexColorRule? = when (mode) {
    RuleMode.NONE -> null
    RuleMode.THEME -> FlexColorRule.Theme(FlexThemeColor.TEXT)
    RuleMode.FIXED -> FlexColorRule.Fixed(if (from != null) preview.picked(from, preview.showDark) else 0xFFFFFFFF.toInt())
    RuleMode.TWO -> (from as? FlexColorRule.PickTwo) ?: FlexColorRule.PickTwo(0xFF8DB4FF.toInt(), 0xFF1D4ED8.toInt())
    RuleMode.RANGE -> (from as? FlexColorRule.Range) ?: FlexColorRule.Range(210f, 0.7f, 0.3f, 0.7f)
}

private fun hexOf(argb: Int): String = formatUs("#%06X", argb and 0xFFFFFF)

private fun withAlpha(argb: Int, alpha: Float): Int =
    (argb and 0xFFFFFF) or ((alpha * 255f).roundToInt().coerceIn(0, 255) shl 24)

private fun percent(v: Float): String = "${(v * 100f).roundToInt()}%"

/**
 * A colour rule: the label, what the rule picks on a dark and on a light poster, and (tapped open) its controls.
 * [noneLabel] non-null lets the rule be cleared (null rule); it is what the row says then.
 */
@Composable
internal fun StyleEdColorRuleField(
    label: String,
    rule: FlexColorRule?,
    preview: StyleEdRulePreview,
    noneLabel: String? = null,
    onChange: (FlexColorRule?) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    rule?.summary() ?: noneLabel.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (rule != null) {
                RuleSwatch(rule, preview, onDark = true)
                RuleSwatch(rule, preview, onDark = false)
            }
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (open) "Close $label" else "Edit $label",
                modifier = Modifier.rotate(rememberChevronRotation(open))
            )
        }
        ExpandableContent(expanded = open) {
            Box(modifier = Modifier.padding(top = Space.sm)) { RuleEditor(rule, preview, noneLabel, onChange) }
        }
    }
}

/** What a rule picks on one look: the look's background with a dot of the picked colour on it, and "dark" / "light" under it. */
@Composable
private fun RuleSwatch(rule: FlexColorRule, preview: StyleEdRulePreview, onDark: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 28.dp)
                .clip(shape)
                .background(Color(preview.backdrop(onDark)))
                .border(1.dp, MaterialTheme.colorScheme.outline, shape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(preview.picked(rule, onDark)))
            )
        }
        Text(
            if (onDark) "on dark" else "on light",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RuleEditor(
    rule: FlexColorRule?,
    preview: StyleEdRulePreview,
    noneLabel: String?,
    onChange: (FlexColorRule?) -> Unit
) {
    // 0 = no dialog, 1 = the Fixed colour, 2 = colour A, 3 = colour B.
    var picking by remember { mutableIntStateOf(0) }
    val modes = remember(noneLabel) { RuleMode.entries.filter { it != RuleMode.NONE || noneLabel != null } }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        DropdownField(
            label = "Colour from",
            options = modes,
            selected = modeOf(rule),
            optionLabel = { if (it == RuleMode.NONE) noneLabel.orEmpty().ifBlank { it.label } else it.label },
            info = "Theme: one of the poster's own colours.\nFixed: a colour you pick.\n" +
                "Pick between two: whichever of two colours is easier to read on the background behind it.\n" +
                "Pick in a range: the lightness in a range that reads best on the background."
        ) { picked -> if (picked != modeOf(rule)) onChange(ruleFor(picked, rule, preview)) }

        when (rule) {
            null -> Unit
            is FlexColorRule.Theme -> {
                FlexSegmented(FlexThemeColor.entries, rule.which, { it.label }) { which -> onChange(rule.copy(which = which)) }
                LabeledSlider("Opacity", percent(rule.alpha), rule.alpha, 0f..1f, default = 1f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v -> onChange(rule.copy(alpha = v)) }
            }
            is FlexColorRule.Fixed -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    ColorButton(rule.argb, "Pick the colour") { picking = 1 }
                    Text(hexOf(rule.argb), style = MaterialTheme.typography.bodyMedium)
                }
                val alpha = (rule.argb ushr 24) / 255f
                LabeledSlider("Opacity", percent(alpha), alpha, 0f..1f, default = 1f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v -> onChange(rule.copy(argb = withAlpha(rule.argb, v))) }
            }
            is FlexColorRule.PickTwo -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    ColorButton(rule.a, "Pick colour A") { picking = 2 }
                    Text("A " + hexOf(rule.a), style = MaterialTheme.typography.bodyMedium)
                    ColorButton(rule.b, "Pick colour B") { picking = 3 }
                    Text("B " + hexOf(rule.b), style = MaterialTheme.typography.bodyMedium)
                }
            }
            is FlexColorRule.Range -> {
                LabeledSlider("Hue", "${rule.hue.roundToInt()}°", rule.hue, 0f..360f) { v -> onChange(rule.copy(hue = v)) }
                LabeledSlider("Saturation", percent(rule.sat), rule.sat, 0f..1f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v -> onChange(rule.copy(sat = v)) }
                LabeledSlider("Darkest lightness", percent(rule.lightMin), rule.lightMin, 0f..1f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                    onChange(rule.copy(lightMin = v, lightMax = maxOf(rule.lightMax, v)))
                }
                LabeledSlider("Lightest lightness", percent(rule.lightMax), rule.lightMax, 0f..1f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                    onChange(rule.copy(lightMax = v, lightMin = minOf(rule.lightMin, v)))
                }
            }
        }

        if (rule != null) {
            val onDark = preview.showDark
            val ratio = preview.contrast(rule, onDark)
            val good = ratio >= 4.5f
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Icon(
                    if (good) Icons.Default.Check else Icons.Default.Warning,
                    contentDescription = if (good) "Readable" else "Hard to read",
                    tint = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Text(
                    "Contrast ${formatLocal("%.1f", ratio)}:1 on the ${if (onDark) "dark" else "light"} background",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (good) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (picking != 0 && rule != null) {
        val start = when {
            picking == 1 && rule is FlexColorRule.Fixed -> rule.argb
            picking == 2 && rule is FlexColorRule.PickTwo -> rule.a
            picking == 3 && rule is FlexColorRule.PickTwo -> rule.b
            else -> 0xFFFFFFFF.toInt()
        }
        ColorPickerDialog(initial = start, onDismiss = { picking = 0 }) { argb ->
            val which = picking
            picking = 0
            when {
                which == 1 && rule is FlexColorRule.Fixed -> onChange(rule.copy(argb = withAlpha(argb, (rule.argb ushr 24) / 255f)))
                which == 2 && rule is FlexColorRule.PickTwo -> onChange(rule.copy(a = argb))
                which == 3 && rule is FlexColorRule.PickTwo -> onChange(rule.copy(b = argb))
            }
        }
    }
}

/** A round colour button, at least 48 dp to touch. */
@Composable
private fun ColorButton(argb: Int, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(argb))
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}
