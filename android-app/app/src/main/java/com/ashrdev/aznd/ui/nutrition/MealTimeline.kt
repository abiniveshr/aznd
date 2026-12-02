package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Wed 3 Dec 2026". */
internal fun dayLabel(day: Long): String = SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault()).format(Date(day))

/** "08:30". */
internal fun timeLabel(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

/**
 * The day's meals as a compact timeline in one card: header (day, total kcal), then one row per entry
 * in time order. A row is time, name with "P 30 · C 45 · F 12 g" under it, and kcal on the right;
 * supplement doses ([doses]: entry id -> "5 g") show a "supplement" pill and the dose instead.
 * Tap opens the entry, long-press offers Log again / Delete.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MealTimeline(
    title: String,
    meals: List<FoodEntry>,
    doses: Map<Long, String>,
    onOpen: (FoodEntry) -> Unit,
    onLogAgain: (FoodEntry) -> Unit,
    onDelete: (FoodEntry) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sorted = remember(meals) { meals.sortedWith(compareBy({ it.eatenAt }, { it.id })) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (sorted.isNotEmpty()) {
                Text(
                    "${n(sorted.sumOf { it.calories })} kcal",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = cs.onSurfaceVariant
                )
            }
        }
        if (sorted.isEmpty()) {
            Text(
                "No meals yet — tap Log meal",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.md)
            )
        }
        sorted.forEach { e ->
            HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))
            var menu by remember(e.id) { mutableStateOf(false) }
            val dose = doses[e.id]
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onOpen(e) }, onLongClick = { menu = true })
                        .padding(horizontal = Space.lg, vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    Text(
                        timeLabel(e.eatenAt),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.width(40.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (dose != null) {
                            Text(
                                "supplement",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSecondaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cs.secondaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        } else {
                            Text(
                                "P ${n(e.proteinG)}  ·  C ${n(e.carbsG)}  ·  F ${n(e.fatG)} g",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        dose ?: "${n(e.calories)} kcal",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        textAlign = TextAlign.End,
                        maxLines = 1
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Log again") }, onClick = { menu = false; onLogAgain(e) })
                    DropdownMenuItem(
                        text = { Text("Delete", color = cs.error) },
                        onClick = { menu = false; onDelete(e) }
                    )
                }
            }
        }
    }
}
