package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.ui.theme.Space

/**
 * Page layout for the screens built around the body model. On a large device in landscape the [model] sits in a
 * left pane (45% of the width, full height) and [content] fills the right one; otherwise [content] gets the whole
 * page and has to show the model itself as its first list item. [model] is told whether it is in the side pane,
 * [content] whether the model is already shown there.
 */
@Composable
fun BodyModelSplit(
    bottomPadding: Dp,
    model: @Composable (inSidePane: Boolean) -> Unit,
    content: @Composable (modelShown: Boolean) -> Unit
) {
    val large = isLargeDevice()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (large && maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                        .padding(start = Space.lg, top = Space.lg, bottom = maxOf(bottomPadding, Space.lg))
                ) { model(true) }
                Box(Modifier.weight(0.55f).fillMaxHeight()) { content(true) }
            }
        } else {
            content(false)
        }
    }
}
