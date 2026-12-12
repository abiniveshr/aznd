package com.ashrdev.aznd.ui.components

import com.ashrdev.aznd.ui.decor.decorated
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.ashrdev.aznd.ui.theme.Space

/**
 * A small label + value tile, shared by Streaks, Body, Nutrition and the workout stats / history screens.
 * Label is labelMedium in onSurfaceVariant, value is titleLarge, both on one line. The optional
 * [supporting] line sits under the value. Content is centred vertically so a caller that fixes the
 * tile height (history grid) keeps it balanced. With [container] off only the text column is drawn,
 * for figures that already sit inside another card. Callers add clicks and heights through [modifier].
 */
@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified,
    supporting: String? = null,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    container: Boolean = true
) {
    // One item for screen readers: "label, value, supporting".
    val merged = modifier.semantics(mergeDescendants = true) {}.decorated(com.ashrdev.aznd.ui.decor.DecorTypes.STAT_TILE)
    val align = if (horizontalAlignment == Alignment.CenterHorizontally) TextAlign.Center else TextAlign.Start
    val content: @Composable (Modifier) -> Unit = { inner ->
        Column(
            modifier = inner,
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = align,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            // The value stays whole ("9600 kg" never splits): one step smaller if it does not fit, then an ellipsis.
            com.ashrdev.aznd.ui.common.FitValueText(
                value,
                style = MaterialTheme.typography.titleLarge,
                smaller = MaterialTheme.typography.titleMedium,
                color = valueColor,
                textAlign = align,
                wrapLines = if (value.firstOrNull()?.isLetter() == true) 2 else 1
            )
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = align,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    if (container) {
        Card(modifier = merged) {
            content(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = Space.lg, vertical = if (com.ashrdev.aznd.ui.common.isLargeText()) Space.md else Space.lg))
        }
    } else {
        content(merged)
    }
}
