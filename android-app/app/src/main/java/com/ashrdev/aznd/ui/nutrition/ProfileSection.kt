package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.NutrientTargets
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space

private const val MIN_BIRTH_YEAR = 1900

/** Sex, birth year and vegetarian: what the default nutrient targets are worked out from. */
@Composable
fun ProfileSection(targets: NutritionTargetsStore, onSaved: () -> Unit) {
    val saved = targets.profile
    var sex by remember { mutableStateOf(saved.sex) }
    var year by remember { mutableStateOf(saved.birthYear?.toString() ?: "") }
    var vegetarian by remember { mutableStateOf(saved.vegetarian) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("Sex", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FilterChip(selected = sex == Sex.MALE, onClick = { sex = Sex.MALE }, label = { Text("Male") })
                    FilterChip(selected = sex == Sex.FEMALE, onClick = { sex = Sex.FEMALE }, label = { Text("Female") })
                    FilterChip(selected = sex == null, onClick = { sex = null }, label = { Text("Not set") })
                }
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter(Char::isDigit).take(4); error = null },
                    label = { Text("Birth year") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Vegetarian", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Raises the iron target by 80% and zinc by 50%.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = vegetarian, onCheckedChange = { vegetarian = it })
                }
                Text(
                    "Targets follow the US / Canada DRI for your sex and age. With no sex set, the higher of the two values is used.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Button(
            onClick = {
                val y = year.toIntOrNull()
                when {
                    year.isNotBlank() && (y == null || y < MIN_BIRTH_YEAR || y > NutrientTargets.currentYear()) ->
                        error = "Enter a birth year between $MIN_BIRTH_YEAR and ${NutrientTargets.currentYear()}"
                    else -> {
                        // Keep the stored life stage as it is; it is not editable yet.
                        targets.saveProfile(saved.copy(sex = sex, birthYear = y, vegetarian = vegetarian))
                        onSaved()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save profile") }
    }
}
