package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.ui.theme.Space

/**
 * Quick add: a row of chips for the latest distinct foods (tap = log the same meal again, macros and
 * micros) and, under it, a row for supplements ("Creatine 5 g", tap = log one dose; a check shows
 * once [takenToday] reaches the daily target). Draws nothing when both lists are empty.
 */
@Composable
internal fun QuickAddShelf(
    recents: List<FoodEntry>,
    supplements: List<Supplement>,
    takenToday: (Supplement) -> Double,
    onLogRecent: (FoodEntry) -> Unit,
    onLogSupplement: (Supplement) -> Unit
) {
    if (recents.isEmpty() && supplements.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (recents.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(recents, key = { it.id }) { e ->
                    AssistChip(
                        onClick = { onLogRecent(e) },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                        label = {
                            Text(
                                "${e.name}  ·  ${n(e.calories)} kcal",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 200.dp)
                            )
                        }
                    )
                }
            }
        }
        if (supplements.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(supplements, key = { it.id }) { s ->
                    val met = s.targetPerDay != null && s.targetPerDay > 0.0 && takenToday(s) >= s.targetPerDay
                    AssistChip(
                        onClick = { onLogSupplement(s) },
                        leadingIcon = {
                            Icon(
                                if (met) Icons.Default.Check else Icons.Default.Add,
                                contentDescription = if (met) "Target met" else null,
                                tint = if (met) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(AssistChipDefaults.IconSize)
                            )
                        },
                        label = {
                            Text(
                                "${s.name} ${formatAmount(s.doseAmount)} ${s.unit}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 200.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}
