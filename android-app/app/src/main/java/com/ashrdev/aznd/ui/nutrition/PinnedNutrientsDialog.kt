package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.theme.Space

/**
 * "Edit" on the Micros grid: every vitamin and mineral, grouped Vitamins / Minerals, with a
 * checkbox. Checked = shown on the grid (this IS the pinned set; each tick is saved at once).
 * The search field and the buttons stay put; only the list scrolls, and the popup shrinks to fit a
 * short list. "Select all" / "Clear" act on what the search currently matches (everything when empty).
 */
@Composable
internal fun PinnedNutrientsDialog(targets: NutritionTargetsStore, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val pinnedIds = targets.pinnedNutrientIds
    // Vitamins and minerals only: the Other nutrients have their own view.
    val micros = NutrientCatalog.all.filter { it.group != NutrientGroup.OTHER }
    val matches = if (q.isEmpty()) micros else micros.filter {
        it.name.contains(q, ignoreCase = true) || it.shortName.contains(q, ignoreCase = true)
    }
    val matchIds = matches.map { it.id }
    // While searching: one flat list; otherwise the two groups under their headings.
    val sections: List<Pair<String?, List<Nutrient>>> = if (q.isNotEmpty()) {
        listOf(null to matches)
    } else {
        listOf(NutrientGroup.VITAMIN, NutrientGroup.MINERAL).map { g -> g.label to matches.filter { it.group == g } }
    }
    AppDialog(
        title = "Nutrients on the grid",
        onDismiss = onDismiss,
        info = "Tick the nutrients the Micros grid shows. They are the same ones the graphs offer first, and they come first in the lists below the grid.",
        actions = {
            TextButton(onClick = { targets.savePinned(pinnedIds + matchIds.filter { it !in pinnedIds }) }) { Text("Select all") }
            TextButton(onClick = { targets.savePinned(pinnedIds.filter { it !in matchIds }) }) { Text("Clear") }
            Button(onClick = onDismiss) { Text("Done") }
        }
    ) {
        Text(
            "${pinnedIds.count { id -> micros.any { it.id == id } }} of ${micros.size} shown",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search nutrients") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (matches.isEmpty()) Text("No nutrient matches.", style = MaterialTheme.typography.bodyMedium)
        LazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth()) {
            sections.filter { it.second.isNotEmpty() }.forEach { (heading, list) ->
                if (heading != null) {
                    item(key = "h-$heading") {
                        Text(
                            heading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = Space.sm)
                        )
                    }
                }
                items(list, key = { "n-${it.id}" }) { nutrient ->
                    val checked = nutrient.id in pinnedIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { targets.setPinned(nutrient.id, !checked) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(Space.sm))
                        Text(
                            nutrient.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(nutrient.unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
