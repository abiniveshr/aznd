package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.settings.ThemeNameDialog

/** The shapes kept under a name, in a dialog: a tap puts one on, the rest is in its menu. */
@Composable
internal fun SavedShapesDialog(onClose: () -> Unit) {
    val store = BodyShapeStore
    val toaster = currentAppServices().toaster
    var toDelete by remember { mutableStateOf<SavedShape?>(null) }
    var toRename by remember { mutableStateOf<SavedShape?>(null) }
    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete ${s.name}?") },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { store.delete(s); toDelete = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
    toRename?.let { s ->
        ThemeNameDialog(title = "Rename shape", initial = s.name, label = "Shape name", onDismiss = { toRename = null }) { name ->
            if (name != s.name && store.saved.any { it.name == name }) toaster.show("There is a shape called $name already") else { store.rename(s, name); toRename = null }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Saved shapes") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                if (store.saved.isEmpty()) Text("None yet. The button with the disk in the top bar saves the one you see.")
                store.saved.forEach { s ->
                    var open by remember(s) { mutableStateOf(false) }
                    val on = store.custom.sameAs(s.custom)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Use this shape", enabled = !on) {
                            store.load(s, nowMillis())
                            toaster.show("${s.name} is on")
                        onClose()
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Default.Check, contentDescription = "On now", tint = MaterialTheme.colorScheme.primary)
                        Box {
                            IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More for ${s.name}") }
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                DropdownMenuItem(text = { Text("Rename…") }, onClick = { open = false; toRename = s })
                                DropdownMenuItem(text = { Text("Delete…") }, onClick = { open = false; toDelete = s })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
