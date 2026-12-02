package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** What the Nutrition screen is showing: one switch, shared by the Log and Stats pages. */
enum class NutritionView(val label: String) {
    CALORIES("Calories"),
    MACROS("Macros"),
    MICROS("Micros");

    companion object {
        fun fromName(name: String?): NutritionView = entries.firstOrNull { it.name == name } ?: CALORIES
    }
}

/** The Calories / Macros / Micros switch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NutritionViewSwitch(view: NutritionView, onChange: (NutritionView) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        NutritionView.entries.forEachIndexed { index, v ->
            SegmentedButton(
                selected = v == view,
                onClick = { onChange(v) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = NutritionView.entries.size)
            ) { Text(v.label) }
        }
    }
}
