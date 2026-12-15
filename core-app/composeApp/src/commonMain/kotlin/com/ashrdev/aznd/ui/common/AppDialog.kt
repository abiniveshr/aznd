package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.ui.theme.Space

/*
 * The app's ONE popup frame. Restyle every popup that uses it (size, borders, header, footer) by
 * editing this file. Rules it keeps: wide rather than tall (94% of the screen, at most 560 dp),
 * header and actions always visible, and only the content region the CALLER chooses scrolls.
 * Height wraps the content, up to 88% of the screen.
 */

/** How tall an [AppDialog] may be: [LARGE] wraps its content up to ~88% of the screen, then its scroll region scrolls; [COMPACT] never scrolls (confirmations). */
enum class AppDialogSize { LARGE, COMPACT }

private val DialogMaxWidth = 560.dp

/**
 * A popup: header (title, optional ⓘ, close X), divider, [content], divider, right-aligned [actions].
 *
 * [content] is a [ColumnScope] with Space.md padding and NO scrolling of its own: give the one
 * region that should scroll `Modifier.weight(1f, fill = false)` (a LazyColumn, or a Column with
 * verticalScroll): short content makes a short popup, long content stops at the maximum height and
 * only that region scrolls. In [AppDialogSize.COMPACT] the content simply wraps. [actions] sit in a Row, usually a Cancel
 * TextButton then a filled Button. Back dismisses (one step), like the system dialog does.
 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    info: String? = null,
    actions: @Composable RowScope.() -> Unit,
    size: AppDialogSize = AppDialogSize.LARGE,
    content: @Composable ColumnScope.() -> Unit
) {
    val large = size == AppDialogSize.LARGE
    val line = MaterialTheme.colorScheme.outlineVariant
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // imePadding: the popup shrinks above the keyboard instead of being covered by it.
        BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.Center) {
            val maxHeight88 = maxHeight * 0.88f
            Surface(
                modifier = modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = DialogMaxWidth)
                    .then(if (large) Modifier.heightIn(max = maxHeight88) else Modifier),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, line)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs, top = Space.xs, bottom = Space.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (info != null) InfoButton(info, title = title)
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    HorizontalDivider(color = line)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(Space.md),
                        verticalArrangement = Arrangement.spacedBy(Space.md),
                        content = content
                    )
                    HorizontalDivider(color = line)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                }
            }
        }
    }
}

/**
 * A bordered card that groups related fields inside a popup: a 1 dp outline, a faint tinted
 * background, a small header ([title], optional ⓘ, [trailing] at the end) and the [content].
 * Pass `Modifier.weight(1f)` to let it fill the rest of the popup (its content can then weight too).
 */
@Composable
fun DialogSection(
    title: String?,
    modifier: Modifier = Modifier,
    info: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        if (title != null || info != null || trailing != null) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                trailing?.invoke()
                if (info != null) InfoButton(info, modifier = Modifier.size(32.dp), title = title)
            }
        }
        content()
    }
}
