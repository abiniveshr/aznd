package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space

/**
 * The preview strip both editors (theme and decor) show under their scope bar: a collapsible "Preview" card holding the picked element
 * types, stacked, in context. [content] gets [previewMark], which outlines one picked element when the strip shows more than the pick.
 */
@Composable
fun EditorPreviewShell(summary: String, key: String, startOpen: Boolean = true, content: @Composable (mark: (Boolean) -> Modifier) -> Unit) {
    val outline = previewMark()
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.xs)) {
        CollapsibleCard("Preview", summary, key = key, startOpen = startOpen) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                PreviewCap { content { on -> if (on) outline else Modifier } }
            }
        }
    }
}

/** The outline that marks the element being edited inside a preview. */
@Composable
fun previewMark(): Modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.tertiary, RoundedCornerShape(4.dp)).padding(2.dp)

/** The widest a preview of a phone-sized element is drawn: wider windows (desktop, tablets) keep it regular sized and centred. */
val PreviewMaxWidth = 460.dp

/** Caps [content] to [PreviewMaxWidth] and centres it; on phones (narrower than the cap) it changes nothing. */
@Composable
fun PreviewCap(modifier: Modifier = Modifier, maxWidth: androidx.compose.ui.unit.Dp = PreviewMaxWidth, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm), content = content)
    }
}
