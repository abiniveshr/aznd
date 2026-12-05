package com.ashrdev.aznd.ui.nutrition

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.data.nutrition.SupplementNutrient
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.AppDialogSize
import com.ashrdev.aznd.ui.common.DialogSection
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space

private val SUPPLEMENT_UNITS = listOf("g", "mg", "µg", "IU", "capsule")

/** The supplement list with an add button; edit, delete and "Log dose" per product. */
fun LazyListScope.supplementsSection(
    supplements: List<Supplement>,
    nutrients: Map<Long, List<SupplementNutrient>>,
    day: Long,
    onSave: (Supplement, Map<String, Double>) -> Unit,
    onDelete: (Supplement) -> Unit,
    onLogDose: (Supplement, Long) -> Unit
) {
    item(key = "sup-add") { AddSupplementButton(onSave) }
    if (supplements.isEmpty()) {
        item(key = "sup-empty") {
            Text("No supplements yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    items(supplements, key = { "s${it.id}" }) { s ->
        SupplementCard(s, nutrients[s.id].orEmpty(), day, onSave, onDelete, onLogDose)
    }
}

@Composable
private fun AddSupplementButton(onSave: (Supplement, Map<String, Double>) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Add supplement") }
    if (adding) SupplementDialog(null, emptyList(), onDismiss = { adding = false }, onSave = onSave)
}

@Composable
private fun SupplementCard(
    s: Supplement,
    contents: List<SupplementNutrient>,
    day: Long,
    onSave: (Supplement, Map<String, Double>) -> Unit,
    onDelete: (Supplement) -> Unit,
    onLogDose: (Supplement, Long) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val contentsText = contents.mapNotNull { c -> NutrientCatalog.byId(c.nutrientId)?.let { "${it.shortName} ${n(c.amountPerDose)} ${it.unit}" } }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Dose ${n(s.doseAmount)} ${s.unit}" + (s.targetPerDay?.let { " · target ${n(it)} ${s.unit}/day" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (contentsText.isNotEmpty()) {
                        Text(
                            "Per dose: " + contentsText.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, contentDescription = "Edit ${s.name}") }
                if (!s.builtIn) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete ${s.name}", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Button(onClick = {
                onLogDose(s, day)
                Toast.makeText(context, "Logged ${n(s.doseAmount)} ${s.unit} of ${s.name}", Toast.LENGTH_SHORT).show()
            }) { Text("Log dose") }
        }
    }
    if (editing) SupplementDialog(s, contents, onDismiss = { editing = false }, onSave = onSave)
    if (confirmDelete) {
        AppDialog(
            title = "Delete ${s.name}?",
            onDismiss = { confirmDelete = false },
            size = AppDialogSize.COMPACT,
            actions = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                TextButton(onClick = { confirmDelete = false; onDelete(s) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        ) {
            Text("Doses you already logged stay in your history.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Add ([existing] null) or edit a supplement: name, dose unit and amount, optional daily target, per-dose nutrients. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupplementDialog(
    existing: Supplement?,
    contents: List<SupplementNutrient>,
    onDismiss: () -> Unit,
    onSave: (Supplement, Map<String, Double>) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var unit by remember { mutableStateOf(existing?.unit ?: SUPPLEMENT_UNITS.first()) }
    var dose by remember { mutableStateOf(existing?.doseAmount?.let { plain(it) } ?: "") }
    var target by remember { mutableStateOf(existing?.targetPerDay?.let { plain(it) } ?: "") }
    val amounts = remember { mutableStateMapOf<String, String>().also { m -> contents.forEach { m[it.nutrientId] = plain(it.amountPerDose) } } }
    var error by remember { mutableStateOf<String?>(null) }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    // A stored unit that is not in the standard list (e.g. an older "capsules") stays selectable.
    val units = if (unit in SUPPLEMENT_UNITS) SUPPLEMENT_UNITS else SUPPLEMENT_UNITS + unit

    AppDialog(
        title = if (existing == null) "Add supplement" else "Edit supplement",
        onDismiss = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Button(onClick = {
                val d = parseNumber(dose)
                val t = parseNumber(target)
                when {
                    name.isBlank() -> error = "Give the supplement a name"
                    d == null || d <= 0.0 -> error = "Enter the amount in one dose"
                    target.isNotBlank() && (t == null || t <= 0.0) -> error = "Daily target must be a number, or empty"
                    hasBadAmount(amounts) -> error = "Nutrient amounts must be numbers"
                    else -> {
                        val saved = (existing ?: Supplement(name = "", unit = unit, doseAmount = d))
                            .copy(name = name.trim(), unit = unit, doseAmount = d, targetPerDay = t)
                        onSave(saved, filledAmounts(amounts))
                        onDismiss()
                    }
                }
            }) { Text("Save") }
        }
    ) {
        // The body scrolls as one region; the header, the error line and the buttons stay put.
        Column(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            DialogSection("Product") {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null }, label = { Text("Name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("Dose unit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    units.forEach { u -> FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = dose, onValueChange = { dose = it; error = null }, label = { Text("One dose ($unit)", maxLines = 1) },
                        singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = target, onValueChange = { target = it; error = null }, label = { Text("Daily target ($unit)", maxLines = 1) },
                        singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                    )
                }
            }
            DialogSection(
                "Per dose",
                info = "The nutrients one dose contains (optional). Logging a dose adds these amounts to your day."
            ) {
                NutrientAmountsEditor(amounts, pickerLabel = "Add a nutrient")
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
