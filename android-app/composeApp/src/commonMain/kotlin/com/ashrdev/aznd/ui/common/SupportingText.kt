package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space

/**
 * The app's one style for supporting text under a title or beside a value: bodySmall (a step under the body text) in
 * onSurfaceVariant. One line with an ellipsis by default; pass [maxLines] where the whole text matters.
 */
@Composable
fun SupportingText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Text(text, modifier, color = color, style = MaterialTheme.typography.bodySmall, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/**
 * A meta line made of a few short [parts] ("Linear · Multiply", "100%"). The parts stay whole and, when they do not fit side by
 * side, move to the next line as units, so a word is never torn off its neighbour and nothing is cut.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaLine(vararg parts: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        for (p in parts) if (p.isNotEmpty()) Text(p, color = color, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A value that must stay whole ("9600 kg", "1,250 kcal"): one line at [style]; if it does not fit it drops to [smaller], and
 * only then ends in an ellipsis (or, with [wrapLines] above 1, wraps). Stops a number and its unit being torn onto two lines.
 */
@Composable
fun FitValueText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    smaller: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    wrapLines: Int = 1
) {
    var small by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    // A name (not a number) may take [wrapLines] lines once the smaller style still does not fit, before it ends in an ellipsis.
    var wrap by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    Text(
        text, modifier, color = color, textAlign = textAlign, style = if (small) smaller else style,
        maxLines = if (wrap) wrapLines else 1, softWrap = wrap, overflow = TextOverflow.Ellipsis,
        onTextLayout = {
            if (it.hasVisualOverflow) { if (!small) small = true else if (wrapLines > 1 && !wrap) wrap = true }
        }
    )
}
