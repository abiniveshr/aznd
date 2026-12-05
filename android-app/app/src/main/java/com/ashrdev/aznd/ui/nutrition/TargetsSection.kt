package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.NutrientTargets
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space

/**
 * Every catalog nutrient by group, filtered by [query] (name, short name or id): a compact row each with
 * its default, a field for your own target and a pin star. Blank field = default.
 */
fun LazyListScope.targetsSection(targets: NutritionTargetsStore, query: String, onQueryChange: (String) -> Unit) {
    item(key = "tg-search") {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search nutrients") },
            singleLine = true,
            trailingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    val q = query.trim()
    val matches = NutrientCatalog.all.filter {
        q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.shortName.contains(q, ignoreCase = true) || it.id.contains(q, ignoreCase = true)
    }
    if (matches.isEmpty()) {
        item(key = "tg-none") {
            Text("No nutrient matches \"$q\".", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    NutrientGroup.entries.forEach { group ->
        val inGroup = matches.filter { it.group == group }
        if (inGroup.isEmpty()) return@forEach
        item(key = "tg-h-${group.name}") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(group.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                val custom = inGroup.count { it.id in targets.targetOverrides }
                val pinned = if (group == NutrientGroup.OTHER) 0 else inGroup.count { it.id in targets.pinnedNutrientIds }
                val summary = listOfNotNull(
                    if (pinned > 0) "$pinned pinned" else null,
                    if (custom > 0) "$custom custom" else null
                ).ifEmpty { listOf("${inGroup.size}") }.joinToString(" · ")
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(inGroup, key = { "tg-${it.id}" }) { n ->
            TargetRow(n, targets)
            HorizontalDivider()
        }
    }
}

/** One nutrient: name and default (plus UL) on the left, your own target and the pin star on the right. */
@Composable
private fun TargetRow(n: Nutrient, targets: NutritionTargetsStore) {
    val default = NutrientTargets.defaultTarget(n, targets.profile)
    val upper = NutrientTargets.upperLimit(n, targets.profile)
    val override = targets.targetOverrides[n.id]
    val pinned = n.id in targets.pinnedNutrientIds
    // Typed text is local so a half-typed number is not rewritten under the cursor.
    var text by remember(n.id) { mutableStateOf(override?.let { plain(it) } ?: "") }
    val kindWord = when {
        n.kind == TargetKind.SHOW_ONLY -> "no target"
        n.kind == TargetKind.STAY_UNDER -> "limit"
        n.isAdequateIntake -> "AI"
        else -> "RDA"
    }
    val defaultText = if (default == null) "No default target" else "Default ${n(default)} ${n.unit} ($kindWord)"
    val ulText = upper?.let { "UL ${n(it)}" + if (n.ulSupplementOnly) " (supplements only)" else "" }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Column(Modifier.weight(1f)) {
            Text(n.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(
                listOfNotNull(defaultText, ulText).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                text = v
                val parsed = parseNumber(v)
                // Blank goes back to the default; junk is ignored until it is a number.
                if (v.isBlank()) targets.setTargetOverride(n.id, null)
                else if (parsed != null) targets.setTargetOverride(n.id, parsed)
            },
            label = { Text(n.unit, maxLines = 1) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            displayWhenEmpty = default?.let { n(it) },
            modifier = Modifier.width(112.dp)
        )
        // Pins pick the Micros grid; Other nutrients have no grid to pin to, so no star (the space stays).
        if (n.group == NutrientGroup.OTHER) {
            Spacer(Modifier.size(48.dp))
        } else {
            IconButton(onClick = { targets.setPinned(n.id, !pinned) }) {
                Icon(
                    if (pinned) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (pinned) "Unpin ${n.name}" else "Pin ${n.name}",
                    tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
