package com.ashrdev.aznd.ui.decor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.isLargeText
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.Space

/**
 * Appearance, Decor page: the decor is chosen here and applied together with the theme (any theme wears any decor).
 * [onEdit] opens the editor on the Decor side after the decor to edit has been made the working one.
 */
@Composable
fun DecorChooser(onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val decors by DecorStore.decors.collectAsState()
    val activeId by DecorStore.activeId.collectAsState()
    val options = listOf(Decor.None) + decors
    val current = options.firstOrNull { it.id == activeId } ?: Decor.None
    Column(modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("Decor", style = MaterialTheme.typography.titleMedium)
        ChoiceDropdown("Decor", options, current, { it.name }, { DecorStore.select(it.id) },
            info = "Decorations (shapes, images, text) attached to cards, bars and Flex posters. Chosen with the theme, applied together: any theme can wear any decor.")
        // Two buttons side by side; at large text each takes a full row so its label is never cut.
        val tight = isLargeText()
        val edit: @Composable (Modifier) -> Unit = { m ->
            Button(
                onClick = { if (current.id != Decor.None.id) { DecorStore.edit(current.id); onEdit() } },
                modifier = m, enabled = current.id != Decor.None.id
            ) { Text(if (current.builtIn) "Duplicate and edit" else "Edit", textAlign = TextAlign.Center) }
        }
        val create: @Composable (Modifier) -> Unit = { m ->
            OutlinedButton({ DecorStore.create(); onEdit() }, m) { Text("New decor", textAlign = TextAlign.Center) }
        }
        if (tight) {
            edit(Modifier.fillMaxWidth()); create(Modifier.fillMaxWidth())
        } else Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
            edit(Modifier.weight(1f)); create(Modifier.weight(1f))
        }
    }
}
