package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.Ingredient
import com.ashrdev.aznd.data.nutrition.IngredientNutrient
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.NutrientAmount
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.DialogSection
import com.ashrdev.aznd.ui.common.DropdownField
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space

/**
 * "Log meal": type a meal in (calories optional, worked out from the macros when empty), tap a
 * recent one to reuse it, or build it from your custom ingredients by grams. Ingredient micronutrients
 * (per 100 g) scale with the grams and ride along as FOOD amounts; "More nutrients" takes typed ones.
 * A recent pick brings no micronutrients (they are not looked up).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogMealDialog(
    recents: List<FoodEntry>,
    ingredients: List<Ingredient>,
    ingredientNutrients: Map<Long, List<IngredientNutrient>>,
    dayNote: String?,
    initialName: String = "",
    onDismiss: () -> Unit,
    onLog: (name: String, kcal: Double, protein: Double, carbs: Double, fat: Double, nutrients: List<NutrientAmount>) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Ingredient?>(null) }
    var grams by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    // Micros from picked ingredients (nutrient id -> amount so far) and typed ones (id -> text).
    val fromIngredients = remember { mutableStateMapOf<String, Double>() }
    val typed = remember { mutableStateMapOf<String, String>() }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    fun addIngredient() {
        val ing = picked
        val g = parseNumber(grams)
        if (ing == null || g == null || g <= 0.0) {
            error = "Pick an ingredient and enter its grams"
            return
        }
        val f = g / 100.0
        kcal = plain((parseNumber(kcal) ?: 0.0) + ing.caloriesPer100 * f)
        protein = plain((parseNumber(protein) ?: 0.0) + ing.proteinPer100 * f)
        carbs = plain((parseNumber(carbs) ?: 0.0) + ing.carbsPer100 * f)
        fat = plain((parseNumber(fat) ?: 0.0) + ing.fatPer100 * f)
        name = if (name.isBlank()) ing.name else "$name + ${ing.name}"
        ingredientNutrients[ing.id].orEmpty().forEach { m ->
            fromIngredients[m.nutrientId] = (fromIngredients[m.nutrientId] ?: 0.0) + m.amountPer100 * f
        }
        grams = ""
        error = null
    }

    AppDialog(
        title = "Log meal",
        onDismiss = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Button(onClick = {
                val inputs = listOf(kcal, protein, carbs, fat)
                val parsed = inputs.map { parseNumber(it) }
                val bad = inputs.indices.any { inputs[it].isNotBlank() && parsed[it] == null }
                val p = parsed[1] ?: 0.0
                val c = parsed[2] ?: 0.0
                val f = parsed[3] ?: 0.0
                val k = parsed[0] ?: MacroStats.kcalFromMacros(p, c, f)
                when {
                    bad || hasBadAmount(typed) -> error = "Enter numbers only"
                    k <= 0.0 && p <= 0.0 && c <= 0.0 && f <= 0.0 -> error = "Enter calories or at least one macro"
                    k > 10_000 || p > 2_000 || c > 2_000 || f > 2_000 -> error = "That looks too large for one entry"
                    else -> {
                        val micros = HashMap<String, Double>(fromIngredients)
                        filledAmounts(typed).forEach { (id, v) -> micros[id] = (micros[id] ?: 0.0) + v }
                        onLog(
                            name.trim().ifEmpty { "Meal" }, k, p, c, f,
                            micros.map { (id, v) -> NutrientAmount(id, v, NutrientSource.FOOD) }
                        )
                        onDismiss()
                    }
                }
            }) { Text("Log") }
        }
    ) {
        // The body scrolls as one region; the header, the error line and the buttons stay put.
        Column(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            if (dayNote != null) Text(dayNote, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DialogSection("Food") {
                if (recents.isNotEmpty()) {
                    Text("Recent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        recents.forEach { r ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    name = r.name
                                    kcal = plain(r.calories)
                                    protein = plain(r.proteinG)
                                    carbs = plain(r.carbsG)
                                    fat = plain(r.fatG)
                                    fromIngredients.clear()
                                    typed.clear()
                                    error = null
                                },
                                label = { Text(r.name, maxLines = 1) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Meal (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (ingredients.isNotEmpty()) {
                    Text("Add from ingredients", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    DropdownField(
                        label = "Ingredient",
                        valueText = picked?.name ?: "choose",
                        options = ingredients,
                        optionText = { it.name },
                        onSelect = { picked = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = grams, onValueChange = { grams = it; error = null },
                            label = { Text("Grams") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { addIngredient() }) { Text("Add") }
                    }
                }
            }
            DialogSection("Macros") {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = kcal, onValueChange = { kcal = it; error = null },
                        label = { Text("kcal", maxLines = 1) }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = protein, onValueChange = { protein = it; error = null },
                        label = { Text("Protein g", maxLines = 1) }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = carbs, onValueChange = { carbs = it; error = null },
                        label = { Text("Carbs g", maxLines = 1) }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fat, onValueChange = { fat = it; error = null },
                        label = { Text("Fat g", maxLines = 1) }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "Empty kcal is worked out from the macros (4 / 4 / 9 per g).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DialogSection(null) {
                CollapsibleArea(
                    "More nutrients",
                    summary = (fromIngredients.keys + filledAmounts(typed).keys).size.takeIf { it > 0 }?.let { "$it set" } ?: ""
                ) {
                    if (fromIngredients.isNotEmpty()) {
                        Text(
                            "${fromIngredients.size} from your ingredients. Anything you type below is added on top.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    NutrientAmountsEditor(typed)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
