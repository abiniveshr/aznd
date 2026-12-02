package com.ashrdev.aznd.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.navigation.Destination
import com.ashrdev.aznd.ui.theme.Space

private data class ModuleEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String
)

// To add a module (nutrition, runs, sleep ...), add one line here.
private val modules = listOf(
    ModuleEntry("Workouts", "Workouts and sessions", Icons.Default.FitnessCenter, Destination.Workouts.route),
    ModuleEntry("Routines", "Routines, streaks and check-ins", Icons.Default.LocalFireDepartment, Destination.Routines.route),
    ModuleEntry("Nutrition", "Calories, macros and micros", Icons.Default.Restaurant, Destination.Nutrition.route),
    ModuleEntry("Body", "Strength, tape, composition", Icons.Default.Straighten, Destination.Body.route)
)

@Composable
fun AppsPage(
    onNavigate: (String) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        items(modules) { module ->
            ModuleCard(module = module, onClick = { onNavigate(module.route) })
        }
    }
}

@Composable
private fun ModuleCard(module: ModuleEntry, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Space.lg),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                module.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(module.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    module.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
