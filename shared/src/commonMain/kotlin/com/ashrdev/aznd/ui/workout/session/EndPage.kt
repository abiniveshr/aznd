package com.ashrdev.aznd.ui.workout.session

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.workout.formatWeight
import com.ashrdev.aznd.ui.common.MediaThumb
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.InnerCard
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.workout.formatDuration

/** What the last page needs from the screen. */
class EndPageState(
    val summary: FinishSummary,
    val recap: List<RecapLine>,
    val notes: String,
    val photoUri: String?,
    val onNotes: (String) -> Unit,
    val onAddExercise: () -> Unit,
    val onPhoto: () -> Unit,
    val onFinish: () -> Unit,
    val onDiscard: () -> Unit
)

/**
 * The page after the last exercise: a light "what you did" list (sets and best set per exercise, a few totals), Add
 * exercise, the session note, a blank slot inviting a pump pic, and Finish. Finish opens the full workout summary.
 * On a large device the list is on the left and the note, picture and Finish on the right.
 */
@Composable
internal fun EndPage(state: EndPageState, nav: PageNav, wide: Boolean, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxSize().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        Title(state.summary)
                        RecapList(state.recap)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        SessionNote(state)
                        PictureButton(state)
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    Title(state.summary)
                    RecapList(state.recap)
                    SessionNote(state)
                    PictureButton(state)
                }
            }
            FinishBar(state, nav)
        }
    }
}

@Composable
private fun Title(summary: FinishSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text("Nice work", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            listOf(
                formatDuration(summary.durationSeconds),
                if (summary.sets == 1) "1 set" else "${summary.sets} sets",
                "${formatWeight(summary.volumeKg)} kg"
            ).joinToString("  \u00b7  "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RecapList(lines: List<RecapLine>) {
    InnerCard(open = false, shape = RoundedCornerShape(tileCorner()), modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm)) {
        if (lines.isEmpty()) {
            Text("Nothing logged yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Space.sm))
        }
        lines.forEach { line ->
            val done = line.sets > 0
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(
                    line.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (!done) "-" else listOfNotNull(if (line.sets == 1) "1 set" else "${line.sets} sets", line.best).joinToString("  \u00b7  "),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
            }
        }
    }    }
}

@Composable
private fun SessionNote(state: EndPageState) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("Session notes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        NoteBox(value = state.notes, placeholder = "How did it go?", onChange = state.onNotes, tag = "session_note", minHeight = 88.dp)
    }
}

/** The pump pic: a compact camera button; once there is a photo it is "View & edit picture" with the thumbnail. */
@Composable
private fun PictureButton(state: EndPageState) {
    val uri = state.photoUri
    OutlinedButton(onClick = state.onPhoto, modifier = Modifier.fillMaxWidth()) {
        if (uri == null) {
            Icon(Icons.Default.AddAPhoto, contentDescription = null)
            Spacer(Modifier.width(Space.sm))
            Text("Add a pump pic")
        } else {
            MediaThumb(uri = uri, size = 28.dp, onClick = state.onPhoto)
            Spacer(Modifier.width(Space.sm))
            Text("View & edit picture")
        }
    }
}

/** Add exercise and Finish stay in view at the foot of the page; the way back and Discard sit quietly under them. */
@Composable
private fun FinishBar(state: EndPageState, nav: PageNav) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    Column(Modifier.fillMaxWidth().padding(top = Space.md)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            OutlinedButton(onClick = state.onAddExercise, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(Space.xs))
                Text("Add exercise", maxLines = 1)
            }
            Button(onClick = state.onFinish, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Text("Finish workout", style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            if (nav.onPrevious != null) {
                TextButton(onClick = nav.onPrevious, modifier = Modifier.widthIn(max = 180.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp).offset(x = (-6).dp))
                    Text(nav.previousLabel.orEmpty(), style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = state.onDiscard, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                Text("Discard workout", color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
