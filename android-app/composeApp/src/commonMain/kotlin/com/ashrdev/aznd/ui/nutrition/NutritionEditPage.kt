package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.data.nutrition.Ingredient
import com.ashrdev.aznd.data.nutrition.IngredientNutrient
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.data.nutrition.SupplementNutrient
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.BodyInputs
import com.ashrdev.aznd.domain.body.BodyStats
import com.ashrdev.aznd.domain.nutrition.CalorieGoal
import com.ashrdev.aznd.domain.nutrition.CalorieTarget
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientGroup
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.domain.body.PLACEHOLDER_BODYWEIGHT_KG
import com.ashrdev.aznd.ui.common.BackStep
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import kotlin.math.abs
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.theme.Space

/**
 * The right page of the Nutrition screen: a grouped settings list of everything you can set up.
 * Tapping a row opens that section in place; Back (system gesture or the in-page arrow) closes it
 * again, through the same [close] action.
 */
@Composable
fun NutritionEditPage(
    targets: NutritionTargetsStore,
    body: BodyInputs?,
    ingredients: List<Ingredient>,
    ingredientNutrients: Map<Long, List<IngredientNutrient>>,
    supplements: List<Supplement>,
    supplementNutrients: Map<Long, List<SupplementNutrient>>,
    day: Long,
    onAddIngredient: (Ingredient, Map<String, Double>) -> Unit,
    onDeleteIngredient: (Ingredient) -> Unit,
    onSaveSupplement: (Supplement, Map<String, Double>) -> Unit,
    onDeleteSupplement: (Supplement) -> Unit,
    onLogSupplementDose: (Supplement, Long) -> Unit,
    onLogMeal: () -> Unit,
    bottomPadding: Dp,
    // Opens this section when set (e.g. "Edit pins" on the Food log opens Nutrient targets).
    openSection: String? = null,
    onSectionOpened: () -> Unit = {}
) {
    var sectionName by rememberSaveable { mutableStateOf<String?>(null) }
    var targetQuery by rememberSaveable { mutableStateOf("") }
    val section = EditSection.entries.firstOrNull { it.name == sectionName }
    // The one way a section closes: system back, the header arrow and a save all come here.
    val close = { sectionName = null; targetQuery = "" }
    BackStep(active = section != null, undo = close)
    LaunchedEffect(openSection) {
        if (openSection != null && EditSection.entries.any { it.name == openSection }) sectionName = openSection
        if (openSection != null) onSectionOpened()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        if (section == null) {
            EditGroup.entries.forEach { g ->
                val rows = EditSection.entries.filter { it.group == g }
                item(key = "group-${g.name}") {
                    EditMenuGroup(
                        title = g.title,
                        rows = rows.map { s ->
                            EditMenuRow(
                                icon = s.icon,
                                title = s.title,
                                summary = summaryFor(s, targets, ingredients, supplements),
                                enabled = s.group != EditGroup.SOON,
                                onClick = { sectionName = s.name }
                            )
                        }
                    )
                }
            }
        } else {
            item(key = "header") { EditSectionHeader(section.title, section.description) }
            when (section) {
                EditSection.GOAL -> item(key = "goal") { GoalSection(targets, body, onSaved = close) }
                EditSection.PROFILE -> item(key = "profile") { ProfileSection(targets, onSaved = close) }
                EditSection.TARGETS -> targetsSection(targets, targetQuery, onQueryChange = { targetQuery = it })
                EditSection.SUPPLEMENTS -> supplementsSection(
                    supplements, supplementNutrients, day,
                    onSave = onSaveSupplement, onDelete = onDeleteSupplement, onLogDose = onLogSupplementDose
                )
                EditSection.MEALS -> item(key = "meals") { MealsSection(onLogMeal) }
                EditSection.INGREDIENTS -> ingredientsSection(ingredients, ingredientNutrients, onAddIngredient, onDeleteIngredient)
                EditSection.TUNING -> item(key = "tuning") {
                    PlaceholderCard("Picture to Calories", "Tuning for the photo-to-calories system is coming soon.")
                }
            }
        }
    }
}

/** The one-line current value shown under a section's title in the menu. */
private fun summaryFor(
    s: EditSection,
    targets: NutritionTargetsStore,
    ingredients: List<Ingredient>,
    supplements: List<Supplement>
): String = when (s) {
    EditSection.GOAL -> "${targets.goal.label} · ${CalorieTarget.offsetLabel(CalorieTarget.offset(targets.goal, targets.advancedOffset))} kcal"
    EditSection.PROFILE -> targets.profile.let { p ->
        listOfNotNull(
            p.sex?.let { if (it == Sex.MALE) "Male" else "Female" },
            p.birthYear?.let { "born $it" },
            if (p.vegetarian) "vegetarian" else null
        ).joinToString(" · ").ifEmpty { "Sex, age and diet set your targets" }
    }
    EditSection.TARGETS -> "${targets.pinnedNutrientIds.count { NutrientCatalog.byId(it)?.group.let { g -> g != null && g != NutrientGroup.OTHER } }} pinned · ${targets.targetOverrides.size} custom"
    EditSection.SUPPLEMENTS -> if (supplements.isEmpty()) "Add your supplements" else "${supplements.size} saved"
    EditSection.MEALS -> "Presets and custom meals"
    EditSection.INGREDIENTS -> if (ingredients.isEmpty()) "Add your own ingredients" else "${ingredients.size} saved"
    EditSection.TUNING -> "Coming soon"
}

// ---- Goal ----

@Composable
private fun GoalSection(targets: NutritionTargetsStore, body: BodyInputs?, onSaved: () -> Unit) {
    fun show(v: Int) = if (v > 0) v.toString() else ""
    var goal by remember { mutableStateOf(targets.goal) }
    var custom by remember { mutableStateOf(if (targets.advancedOffset == 0) "" else targets.advancedOffset.toString()) }
    var protein by remember { mutableStateOf(show(targets.proteinG)) }
    var carbs by remember { mutableStateOf(show(targets.carbsG)) }
    var fat by remember { mutableStateOf(show(targets.fatG)) }
    var goalFat by remember { mutableStateOf(targets.goalBodyFat?.let { plain(it) } ?: "") }
    val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)

    val weightKg = body?.weightKg
    val bodyFat = body?.bodyFatPercent
    val customValue = custom.toIntOrNull() ?: 0
    val preview = CalorieTarget.target(weightKg ?: PLACEHOLDER_BODYWEIGHT_KG, bodyFat, goal, customValue)
    val goalFatValue = parseNumber(goalFat)
    val goalWeight = if (weightKg != null && bodyFat != null && goalFatValue != null) {
        BodyStats.goalWeightKg(weightKg, bodyFat, goalFatValue)
    } else null

    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                CalorieGoal.entries.forEach { g ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().selectable(selected = goal == g, onClick = { goal = g }, role = Role.RadioButton)
                    ) {
                        RadioButton(selected = goal == g, onClick = null)
                        Text(
                            if (g.offsetKcal != null) "${g.label} (${CalorieTarget.offsetLabel(g.offsetKcal)})" else g.label,
                            modifier = Modifier.padding(start = Space.sm, top = Space.sm, bottom = Space.sm)
                        )
                    }
                }
                if (goal == CalorieGoal.ADVANCED) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { v -> custom = v.filterIndexed { i, c -> c.isDigit() || (i == 0 && (c == '-' || c == '+')) } },
                        label = { Text("Surplus or deficit (kcal), e.g. +500 or -300") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Daily target ${n(preview.roundToInt().toDouble())} kcal", style = MaterialTheme.typography.titleMedium)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Macro targets", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    com.ashrdev.aznd.ui.common.InfoButton("Leave all three empty for a 30 / 40 / 30 split of your target.", title = "Macro targets", modifier = Modifier.size(48.dp))
                }
                OutlinedTextField(value = protein, onValueChange = { protein = it.filter(Char::isDigit) }, label = { Text("Protein (g)") }, singleLine = true, keyboardOptions = numbers, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = carbs, onValueChange = { carbs = it.filter(Char::isDigit) }, label = { Text("Carbs (g)") }, singleLine = true, keyboardOptions = numbers, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = fat, onValueChange = { fat = it.filter(Char::isDigit) }, label = { Text("Fat (g)") }, singleLine = true, keyboardOptions = numbers, modifier = Modifier.fillMaxWidth())
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Goal bodyweight", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (weightKg == null || bodyFat == null) com.ashrdev.aznd.ui.common.InfoButton(
                        "Log your bodyweight and body fat % on Body > Composition and the goal weight is estimated here.",
                        title = "Goal bodyweight", modifier = Modifier.size(48.dp)
                    )
                }
                if (weightKg != null && bodyFat != null) {
                    Text(
                        "Now: ${n(weightKg)} kg at ${n(bodyFat)}% body fat, lean mass ${n(BodyStats.leanMassKg(weightKg, bodyFat))} kg.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                OutlinedTextField(
                    value = goalFat,
                    onValueChange = { goalFat = it },
                    label = { Text("Goal body fat (%)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (goalWeight != null && weightKg != null) {
                    val diff = goalWeight - weightKg
                    Text("Estimated goal weight ${n(goalWeight)} kg", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${if (abs(diff) < 0.05) "No change" else BodyStats.signed(diff) + " kg"} from now, keeping your lean mass.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (goalFat.isNotBlank() && goalFatValue == null) {
                    Text("Enter a number", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Button(
            onClick = {
                fun v(s: String) = s.toIntOrNull()?.coerceAtMost(20_000) ?: 0
                targets.save(goal, customValue, v(protein), v(carbs), v(fat))
                val gf = goalFatValue
                targets.saveGoalBodyFat(
                    if (gf != null && gf >= BodyStats.MIN_BODY_FAT && gf <= BodyStats.MAX_BODY_FAT) gf else null
                )
                onSaved()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save goal") }
    }
}

// ---- Meals ----

@Composable
private fun MealsSection(onLogMeal: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        PlaceholderCard("Presets", "Ready-made meals you can log in one tap. Coming soon.")
        PlaceholderCard("Custom meal", "Build and save your own meals from ingredients. Coming soon.")
        OutlinedButton(onClick = onLogMeal, modifier = Modifier.fillMaxWidth()) { Text("Log a meal now") }
    }
}

@Composable
private fun PlaceholderCard(title: String, text: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---- Ingredients ----

private fun androidx.compose.foundation.lazy.LazyListScope.ingredientsSection(
    ingredients: List<Ingredient>,
    micros: Map<Long, List<IngredientNutrient>>,
    onAdd: (Ingredient, Map<String, Double>) -> Unit,
    onDelete: (Ingredient) -> Unit
) {
    item(key = "ing-form") { AddIngredientCard(onAdd) }
    if (ingredients.isEmpty()) {
        item(key = "ing-empty") {
            Text("No ingredients yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        items(ingredients, key = { "i${it.id}" }) { ing ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = Space.lg, top = Space.xs, bottom = Space.xs, end = Space.xs)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ing.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "per 100 g: ${n(ing.caloriesPer100)} kcal · P ${n(ing.proteinPer100)} C ${n(ing.carbsPer100)} F ${n(ing.fatPer100)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val serving = ing.servingG?.let { "serving ${n(it)} g" }
                        val microCount = micros[ing.id]?.count { NutrientCatalog.byId(it.nutrientId) != null } ?: 0
                        val extra = listOfNotNull(serving, if (microCount > 0) "$microCount micronutrient${if (microCount == 1) "" else "s"}" else null)
                        if (extra.isNotEmpty()) {
                            Text(
                                extra.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onDelete(ing) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete ${ing.name}", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddIngredientCard(onAdd: (Ingredient, Map<String, Double>) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var serving by remember { mutableStateOf("") }
    val micros = remember { mutableStateMapOf<String, String>() }
    var error by remember { mutableStateOf<String?>(null) }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text("Add ingredient (values per 100 g)", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = name, onValueChange = { name = it; error = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(value = kcal, onValueChange = { kcal = it; error = null }, label = { Text("kcal") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                OutlinedTextField(value = protein, onValueChange = { protein = it; error = null }, label = { Text("Protein g") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(value = carbs, onValueChange = { carbs = it; error = null }, label = { Text("Carbs g") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                OutlinedTextField(value = fat, onValueChange = { fat = it; error = null }, label = { Text("Fat g") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(
                value = serving, onValueChange = { serving = it; error = null }, label = { Text("Serving size g (optional)") },
                singleLine = true, keyboardOptions = decimal, modifier = Modifier.fillMaxWidth()
            )
            CollapsibleArea("Add micronutrients", summary = filledAmounts(micros).size.takeIf { it > 0 }?.let { "$it filled" } ?: "") {
                com.ashrdev.aznd.ui.common.SupportingText("Per 100 g; blanks stay unknown.")
                NutrientAmountsEditor(micros)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = {
                val inputs = listOf(kcal, protein, carbs, fat)
                val parsed = inputs.map { parseNumber(it) }
                val bad = inputs.indices.any { inputs[it].isNotBlank() && parsed[it] == null }
                val p = parsed[1] ?: 0.0
                val c = parsed[2] ?: 0.0
                val f = parsed[3] ?: 0.0
                val k = parsed[0] ?: MacroStats.kcalFromMacros(p, c, f)
                val servingG = parseNumber(serving)
                when {
                    name.isBlank() -> error = "Give the ingredient a name"
                    bad || hasBadAmount(micros) -> error = "Enter numbers only"
                    serving.isNotBlank() && (servingG == null || servingG <= 0.0) -> error = "Serving size must be a number of grams, or empty"
                    k <= 0.0 && p <= 0.0 && c <= 0.0 && f <= 0.0 -> error = "Enter calories or at least one macro"
                    k > 1_000 || p > 100 || c > 100 || f > 100 -> error = "Values are per 100 g, so that looks too large"
                    else -> {
                        onAdd(
                            Ingredient(name = name.trim(), caloriesPer100 = k, proteinPer100 = p, carbsPer100 = c, fatPer100 = f, servingG = servingG),
                            filledAmounts(micros)
                        )
                        name = ""; kcal = ""; protein = ""; carbs = ""; fat = ""; serving = ""
                        micros.clear()
                        error = null
                    }
                }
            }) { Text("Add ingredient") }
        }
    }
}
