package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.body3d.BodyPartInfo
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyStyle
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.settings.BodyModelMode
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.ui.theme.Space

/**
 * The body model card every body screen goes through. With the Performance setting on 3D it shows a [BodyView]
 * (drawn in [style], shaped by [shape]; a tap on a part reports it through [onPick]) above [title] and [detail];
 * with 2D it shows the flat figure beside them. [height] is the model's height (320dp in 3D, 150dp in 2D by default).
 * [fillHeight] makes the 3D view take all the height the card is given, for a side pane, and [allowPitch] lets it tilt
 * up and down: leave it off inside a scrolling list, where a vertical drag has to scroll.
 */
@Composable
fun BodyModelPlaceholder(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    height: Dp = Dp.Unspecified,
    style: BodyStyle? = null,
    shape: BodyShape = BodyShapeStore.shape,
    onPick: ((BodyPartInfo?) -> Unit)? = null,
    fillHeight: Boolean = false,
    allowPitch: Boolean = false
) {
    if (PerformanceStore.bodyModel == BodyModelMode.THREE_D) {
        val resolvedStyle = style ?: BodyStyles.groups(rememberBodyColors())
        Card(modifier = modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().then(if (fillHeight) Modifier.fillMaxHeight() else Modifier).padding(Space.lg),
                verticalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                BodyView(
                    style = resolvedStyle,
                    shape = shape,
                    allowPitch = allowPitch,
                    onPick = onPick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (fillHeight) Modifier.weight(1f)
                            else Modifier.height(if (height == Dp.Unspecified) 320.dp else height)
                        )
                )
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        return
    }
    val figure = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Space.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            BodyFigure(
                modifier = Modifier
                    .height(if (height == Dp.Unspecified) 150.dp else height)
                    .aspectRatio(0.5f),
                color = figure
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun BodyFigure(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) {
    val figure = color
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        // head
        drawCircle(figure, radius = w * 0.14f, center = Offset(cx, h * 0.08f))
        // torso
        drawLine(figure, Offset(cx, h * 0.22f), Offset(cx, h * 0.52f), strokeWidth = w * 0.4f, cap = StrokeCap.Round)
        // arms
        drawLine(figure, Offset(w * 0.17f, h * 0.24f), Offset(w * 0.07f, h * 0.55f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
        drawLine(figure, Offset(w * 0.83f, h * 0.24f), Offset(w * 0.93f, h * 0.55f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
        // legs
        drawLine(figure, Offset(w * 0.4f, h * 0.58f), Offset(w * 0.38f, h * 0.93f), strokeWidth = w * 0.17f, cap = StrokeCap.Round)
        drawLine(figure, Offset(w * 0.6f, h * 0.58f), Offset(w * 0.62f, h * 0.93f), strokeWidth = w * 0.17f, cap = StrokeCap.Round)
    }
}
