package com.ashrdev.aznd.ui.workout.session

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.domain.workout.formatRest
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.Space

/**
 * The rest after an exercise's last set, over the whole screen. The middle of the screen holds a small "Rest"
 * eyebrow, a 240 dp ring (thin 8 dp round-capped arc on a surfaceVariant track) with the big countdown and the
 * total rest ("of 1:30") inside it, and what comes next ([nextName], the exercise the pager has swiped to). The
 * controls sit together at the bottom, within thumb reach: −15s / +15s side by side, a tall full-width "Skip rest",
 * and Hide (back does the same: the rest keeps running on the small strip under the set). Closes by itself when
 * the rest is over.
 */
@Composable
fun RestFullscreen(
    timer: RestTimer,
    nextName: String?,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
    onHide: () -> Unit
) {
    val left = rememberRestLeft(timer)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Dialog(
        onDismissRequest = onHide,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        BackHandler { onHide() }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Space.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Equal weights above and below keep the ring group optically centred in the space over the controls.
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "Rest",
                    style = MaterialTheme.typography.titleMedium,
                    color = muted
                )
                Spacer(modifier = Modifier.height(Space.lg))
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(240.dp)) {
                    CircularProgressIndicator(
                        progress = { (left.toFloat() / timer.totalSec.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 8.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            formatRest(left),
                            // Tabular figures: the digits do not shift sideways every second.
                            style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        Text(
                            "of ${formatRest(timer.totalSec)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = muted
                        )
                    }
                }
                if (nextName != null) {
                    Spacer(modifier = Modifier.height(Space.xl))
                    Text("Next", style = MaterialTheme.typography.labelLarge, color = muted)
                    Spacer(modifier = Modifier.height(Space.xs))
                    Text(
                        nextName,
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        OutlinedButton(
                            onClick = { onAdjust(-15) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("−15s") }
                        OutlinedButton(
                            onClick = { onAdjust(15) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("+15s") }
                    }
                    Button(
                        onClick = onSkip,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) { Text("Skip rest", style = MaterialTheme.typography.titleMedium) }
                    TextButton(
                        onClick = onHide,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Hide") }
                }
            }
        }
    }
}
