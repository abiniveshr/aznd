package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space

/** The headings the Edit menu is grouped under, in display order. */
internal enum class EditGroup(val title: String) {
    GOALS("Goals"),
    YOU("You"),
    FOODS("Foods"),
    SOON("Coming soon")
}

/** Everything the Edit page can open: its menu row (icon, title) and the header description. */
internal enum class EditSection(val title: String, val icon: ImageVector, val group: EditGroup, val description: String) {
    GOAL("Calorie goal", Icons.Default.Flag, EditGroup.GOALS, "Your daily calorie target, macro split and goal body fat."),
    TARGETS("Nutrient targets", Icons.Default.Tune, EditGroup.GOALS, "Defaults from your profile. Type a number to use your own, star the ones to show first."),
    PROFILE("Profile", Icons.Default.Person, EditGroup.YOU, "Sex, birth year and diet. Default nutrient targets are worked out from them."),
    INGREDIENTS("Ingredients", Icons.Default.Fastfood, EditGroup.FOODS, "Foods you use often, with values per 100 g, to build meals from."),
    MEALS("Meals", Icons.Default.Restaurant, EditGroup.FOODS, "Ready-made and custom meals."),
    SUPPLEMENTS("Supplements", Icons.Default.Medication, EditGroup.FOODS, "Products you take, what is in a dose, and one-tap dose logging."),
    TUNING("Picture to Calories", Icons.Default.PhotoCamera, EditGroup.SOON, "Estimate a meal from a photo.")
}

/** One menu row's content; a disabled row looks muted and does nothing. */
internal class EditMenuRow(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val enabled: Boolean,
    val onClick: () -> Unit
)

/**
 * A group heading (labelLarge, primary) over one card of standard list rows: a 24 dp icon in a 40 dp tonal
 * circle, title and supporting text, a trailing chevron; each row is 72 dp, so every one is a full touch target.
 */
@Composable
internal fun EditMenuGroup(title: String, rows: List<EditMenuRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Space.xs)
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(modifier = Modifier.padding(start = Space.lg + 40.dp + Space.lg))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .then(if (r.enabled) Modifier.clickable(onClick = r.onClick) else Modifier.alpha(0.5f))
                        .padding(horizontal = Space.lg, vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            r.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(Space.lg))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            r.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (r.enabled) Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

/** The header every open section shares: title and a one-line description under it (back is the top-left arrow / system back). */
@Composable
internal fun EditSectionHeader(title: String, description: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
