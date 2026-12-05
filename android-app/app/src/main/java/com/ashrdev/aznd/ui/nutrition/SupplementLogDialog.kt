package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import com.ashrdev.aznd.ui.components.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.AppDialogSize
import com.ashrdev.aznd.ui.theme.Space

/**
 * "Supplement" on the Logged meals card: one row per supplement (name, one dose, what was taken
 * today against the daily target) with a Log button that logs one dose on the shown day. With no
 * supplements it says so and offers [onAddSupplement] (Edit > Supplements). Sizes to its content;
 * a long list scrolls inside.
 */
@Composable
internal fun SupplementLogDialog(
    supplements: List<Supplement>,
    today: Map<String, DayAmount>,
    onLog: (Supplement) -> Unit,
    onAddSupplement: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        title = "Log a supplement",
        onDismiss = onDismiss,
        size = AppDialogSize.COMPACT,
        actions = { TextButton(onClick = onDismiss) { Text("Close") } }
    ) {
        if (supplements.isEmpty()) {
            Text(
                "You have no supplements yet. Add the products you take, then log a dose here with one tap.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onAddSupplement, modifier = Modifier.fillMaxWidth()) { Text("Add a supplement") }
        } else {
            Column(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                supplements.forEach { s ->
                    val taken = today[SupplementIds.nutrientId(s.id)]?.total ?: 0.0
                    val target = s.targetPerDay?.takeIf { it > 0.0 }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatAmount(s.doseAmount)} ${s.unit}" +
                                    if (target != null) "  ·  today ${formatAmount(taken)} / ${formatAmount(target)} ${s.unit}" else "",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(onClick = { onLog(s) }) { Text("Log") }
                    }
                }
            }
        }
    }
}
