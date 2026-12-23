package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space

/** What the app knows about the user: sex at birth (the same value the nutrition profile uses) and the body. */
@Composable
fun MeScreen(
    targets: NutritionTargetsStore,
    onOpenBody: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ScreenScaffold(title = "Me", onBack = onBack, onHome = onHome, onOpenSettings = onOpenSettings) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .readableWidth()
                .padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text("Born", style = MaterialTheme.typography.titleMedium)
                    ChoiceRow(
                        options = listOf("Male", "Female"),
                        selected = when (targets.profile.sex) { Sex.MALE -> 0; Sex.FEMALE -> 1; else -> -1 },
                        onSelect = { targets.saveProfile(targets.profile.copy(sex = if (it == 1) Sex.FEMALE else Sex.MALE)) }
                    )
                    Text(
                        "Used for the body model and the nutrient targets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            SettingsRow(
                icon = Icons.Default.AccessibilityNew,
                title = "Body",
                subtitle = "Muscle size, insertions, bones, saved shapes",
                onClick = onOpenBody
            )
        }
    }
}
