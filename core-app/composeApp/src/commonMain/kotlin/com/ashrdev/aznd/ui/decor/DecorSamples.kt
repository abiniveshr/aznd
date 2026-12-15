package com.ashrdev.aznd.ui.decor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.StatTile
import com.ashrdev.aznd.ui.theme.InnerCard
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.themedFill

/** Runs [content] with [decor] standing in for the active decor and [screen] as the screen: live previews. */
@Composable
fun WithDecor(decor: Decor?, screen: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDecorOverride provides decor, LocalScreenId provides screen, content = content)
}

/** A stand-in for one element type, built from the real shared components, so the decor draws on it exactly as in the app. */
@Composable
fun DecorElementSample(type: String, modifier: Modifier = Modifier) {
    // Samples are phone-sized stand-ins: on wide windows they stay regular sized (and centred) instead of stretching.
    com.ashrdev.aznd.ui.common.PreviewCap(modifier) { DecorElementSampleBody(type, Modifier) }
}

@Composable
private fun DecorElementSampleBody(type: String, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    when (type) {
        DecorTypes.CARD -> Card(modifier.fillMaxWidth()) { SampleText("Card", "Workout summary") }
        DecorTypes.HIGHLIGHT -> Card(modifier.fillMaxWidth(), highlight = true) { SampleText("Highlight card", "Today's focus") }
        // The card around the inner card wears no decor (that would be the Card element's), only the inner card itself does.
        DecorTypes.INNER -> {
            val page = LocalDecorOverride.current
            CompositionLocalProvider(LocalDecorOverride provides Decor.None) {
                Card(modifier.fillMaxWidth()) {
                    Box(Modifier.padding(Space.lg)) {
                        CompositionLocalProvider(LocalDecorOverride provides page) {
                            InnerCard(open = true, Modifier.fillMaxWidth()) { Box(Modifier.padding(Space.lg)) { Text("Inner card") } }
                        }
                    }
                }
            }
        }
        DecorTypes.BUTTON -> Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Button({}, Modifier.weight(1f)) { Text("Start", maxLines = 1) }
            OutlinedButton({}, Modifier.weight(1f)) { Text("Later", maxLines = 1) }
        }
        DecorTypes.TOP_BAR -> Box(modifier.fillMaxWidth().height(56.dp).themedFill(ThemeColor.TOP_BAR).decorated(DecorTypes.TOP_BAR), Alignment.CenterStart) {
            Text("Workouts", Modifier.padding(horizontal = Space.lg), style = MaterialTheme.typography.titleLarge, color = com.ashrdev.aznd.ui.theme.LocalAzndStyle.current.onTopBar)
        }
        DecorTypes.BOTTOM_BAR -> Box(modifier.fillMaxWidth().height(64.dp).themedFill(ThemeColor.BOTTOM_BAR).decorated(DecorTypes.BOTTOM_BAR), Alignment.Center) {
            Box(Modifier.size(width = 36.dp, height = 4.dp).themedFill(ThemeColor.OUTLINE))
        }
        DecorTypes.CALENDAR -> Card(modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().padding(Space.lg).aspectRatio(1.9f).decorated(DecorTypes.CALENDAR)) {
                val dot = cs.primary; val dim = cs.outline.copy(alpha = 0.35f)
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.9f)) {
                    val cols = 14; val rows = 5; val s = size.width / cols
                    for (r in 0 until rows) for (c in 0 until cols) drawCircle(if ((r * 7 + c * 3) % 5 < 2) dot else dim, s * 0.28f, Offset(s * (c + 0.5f), s * (r + 0.5f)))
                }
            }
        }
        DecorTypes.GRAPH -> Card(modifier.fillMaxWidth().decorated(DecorTypes.GRAPH)) {
            val line = cs.primary
            Canvas(Modifier.fillMaxWidth().padding(Space.lg).aspectRatio(2.2f)) {
                val pts = listOf(.7f, .55f, .62f, .4f, .46f, .25f, .3f)
                val p = Path()
                pts.forEachIndexed { i, y -> val x = size.width * i / (pts.size - 1); if (i == 0) p.moveTo(x, size.height * y) else p.lineTo(x, size.height * y) }
                drawPath(p, line, style = Stroke(width = 3.dp.toPx()))
            }
        }
        DecorTypes.STAT_TILE -> StatTile("Volume", "12,400 kg", modifier.fillMaxWidth())
        DecorTypes.SCREEN -> Box(modifier.fillMaxWidth().aspectRatio(0.62f).themedFill(ThemeColor.BACKGROUND).decorated(DecorTypes.SCREEN, behind = true).decorated(DecorTypes.SCREEN)) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Card(Modifier.fillMaxWidth()) { SampleText("Card", "On the screen") }
                Card(Modifier.fillMaxWidth()) { SampleText("Card", "Another card") }
            }
        }
        else -> FlexTileSample(type, modifier)
    }
}

/** A Flex poster module: a tile in the card colours (the real poster is in the Preview page). */
@Composable
private fun FlexTileSample(type: String, modifier: Modifier) {
    val label = DecorTypes.byKey(type).label
    Box(modifier.fillMaxWidth().aspectRatio(DecorTypes.byKey(type).aspect.coerceIn(0.8f, 3f)).decorated(type)) {
        Card(Modifier.fillMaxWidth()) { SampleText(label, "Flex module") }
    }
}

@Composable
private fun SampleText(title: String, line: String) {
    Column(Modifier.fillMaxWidth().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
