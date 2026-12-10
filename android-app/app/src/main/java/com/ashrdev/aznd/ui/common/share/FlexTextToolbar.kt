package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.FontPicker
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/**
 * The row docked above the keyboard while a Title or Text card's text field has the focus: the font (a carousel), the text colour (swatches),
 * the size of that kind of text ([type], the Text tool's slider) and Done. Font and colour are the poster's, as in the Look page; [onStyle]
 * hands over a style change (one undo step) and [onSize] a size.
 */
@Composable
internal fun FlexTextToolbar(
    st: FlexStyle,
    type: FlexTextType,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    onSize: (FlexTextType, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = LocalFocusManager.current
    // The colours on offer: the poster's own first, then white and black, then each palette's text colour.
    val colours = remember(st.textColor, st.accent) {
        (listOf(st.textColor, st.accent, 0xFFFFFFFF.toInt(), 0xFF111111.toInt()) + FlexPalettes.all.map { it.text }).distinct()
    }
    val shape = flexSheetShape()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .flexSurfaceFill(shape)
            .padding(horizontal = Space.lg, vertical = Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        FontPicker("", st.font, { picked -> if (picked != null) onStyle { it.copy(font = picked) } }, carousel = true)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
            items(colours) { c ->
                val picked = c == st.textColor
                Box(
                    modifier = Modifier
                        .size(FlexChrome.Touch)
                        .clickable { onStyle { it.copy(textColor = c) } }
                        .semantics { contentDescription = "Text colour" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (picked) 32.dp else 28.dp)
                            .background(Color(c), CircleShape)
                            .border(if (picked) 2.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val value = st.text.of(type)
            Text("Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = value,
                onValueChange = { v -> onSize(type, v) },
                valueRange = FLEX_TEXT_MIN..FLEX_TEXT_MAX,
                modifier = Modifier.weight(1f).padding(horizontal = Space.sm)
            )
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(40.dp))
            TextButton(onClick = { focus.clearFocus() }) { Text("Done") }
        }
    }
}
