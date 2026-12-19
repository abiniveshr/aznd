package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphPoint
import com.ashrdev.aznd.domain.GraphSeries
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.streaks.addDaysKey
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.calendar.*
import com.ashrdev.aznd.ui.common.StatsGraph
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.nutrition.GaugeArc
import com.ashrdev.aznd.ui.nutrition.GaugeSegment
import com.ashrdev.aznd.ui.nutrition.RingGauge
import com.ashrdev.aznd.ui.streaks.StreakCalendar
import com.ashrdev.aznd.ui.theme.*

import com.ashrdev.aznd.ui.decor.Decor
import com.ashrdev.aznd.ui.decor.DecorElementSample
import com.ashrdev.aznd.ui.decor.DecorTypes
import com.ashrdev.aznd.ui.decor.LocalDecorOverride
import com.ashrdev.aznd.ui.decor.ProvideScreenId
import androidx.compose.runtime.CompositionLocalProvider
/**
 * One element on an Appearance page: a card with its title and, when [onEdit] is given, an Edit button that opens the editor there.
 * The card itself wears no decor (the element inside is the one being judged); the content gets back the decor setting of the page.
 */
@Composable
internal fun ElementCard(title: String, onEdit: (() -> Unit)?, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val page = LocalDecorOverride.current
    CompositionLocalProvider(LocalDecorOverride provides Decor.None) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = Space.lg, vertical = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (onEdit != null) TextButton(onClick = onEdit) { Text("Edit", maxLines = 1) }
                }
                CompositionLocalProvider(LocalDecorOverride provides page) { com.ashrdev.aznd.ui.common.PreviewCap { content() } }
            }
        }
    }
}

private val DAY = 86_400_000L

/** The screen the element previews pretend to be on, so decorations scoped to it show. */
internal const val PREVIEW_SCREEN = "home"

/**
 * Every themable element with made-up data, read-only. [showDecor] draws the active decor on them (the Preview page) or hides it
 * (the Theme page, so the colours, patterns and gradients show alone). With [onEdit] each card gets an Edit button that opens the
 * theme editor on that element; without it the list is view-only.
 */
@Composable
internal fun ThemeElementPreviews(showDecor: Boolean, onEdit: ((EditorTarget) -> Unit)?) {
    val now = remember { nowMillis() }
    val today = remember { todayDayKey() }
    fun pts(n: Int, f: (Int) -> Double) = (0 until n).map { GraphPoint(now - (n - it) * DAY, f(it)) }
    fun series(id: String, k: Int) = GraphSeries(id, id, null, pts(30) { 20 + 12 * kotlin.math.sin(it / 4.0 + k) + k * 9 })
    fun edit(t: EditorTarget): (() -> Unit)? = onEdit?.let { f -> { f(t) } }
    val cs = MaterialTheme.colorScheme

    CompositionLocalProvider(LocalDecorOverride provides if (showDecor) null else Decor.None) {
        ProvideScreenId(PREVIEW_SCREEN) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                ElementCard("Cards", edit(EditorTarget(1, ShapeElement.CARD))) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            Text("Card title", style = MaterialTheme.typography.titleMedium)
                            Text("Body text with some supporting copy.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                ElementCard("Inner cards", edit(EditorTarget(1, ShapeElement.INNER))) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            InnerCard(open = false, Modifier.fillMaxWidth()) { Text("Inner card", Modifier.padding(Space.sm)) }
                            InnerCard(open = true, Modifier.fillMaxWidth()) { Text("Inner card (open)", Modifier.padding(Space.sm)) }
                        }
                    }
                }
                ElementCard("Highlight cards", edit(EditorTarget(1, ShapeElement.HIGHLIGHT))) {
                    Card(Modifier.fillMaxWidth(), highlight = true) { Text("Highlight card", Modifier.padding(Space.md)) }
                }
                ElementCard("Buttons and chips", edit(EditorTarget(1, ShapeElement.BUTTON))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                        Button({}) { Text("Filled") }; OutlinedButton({}) { Text("Outlined") }
                        FloatingActionButton({}, Modifier.size(44.dp)) { Icon(Icons.Default.Add, null) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        FilterChip(true, {}, { Text("Selected") }); FilterChip(false, {}, { Text("Chip") }); AssistChip({}, { Text("Assist") })
                    }
                }
                ElementCard("Text fields and controls", edit(EditorTarget(1, ShapeElement.FIELD))) {
                    OutlinedTextField("Text field", {}, label = { Text("Label") }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        Switch(true, {}); Switch(false, {}); Checkbox(true, {}); Icon(Icons.Default.Favorite, null, tint = cs.primary)
                    }
                    Slider(0.6f, {}); LinearProgressIndicator(progress = { 0.6f }, Modifier.fillMaxWidth())
                }
                ElementCard("Top bar and bottom bar", edit(EditorTarget(1, ShapeElement.TOP_BAR))) {
                    DecorElementSample(DecorTypes.TOP_BAR)
                    DecorElementSample(DecorTypes.BOTTOM_BAR)
                }
                ElementCard("Dialogs and menus", edit(EditorTarget(1, ShapeElement.DIALOG))) {
                    Text("Dialog title", style = MaterialTheme.typography.titleMedium)
                    Text("Dialogs and menus take the card fill and the Dialogs corner.", style = MaterialTheme.typography.bodySmall)
                }
                ElementCard("Calendar", edit(EditorTarget(2, calendar = CalendarKind.MONTH))) {
                    ZoomCalendar(
                        decorate = { d ->
                            val n = d.takeLast(2).toInt()
                            DayDecoration(outline = n % 7 == 0, fill = when { n % 3 == 0 -> DayFill.Highlight; n % 5 == 1 -> DayFill.Intensity((n % 10) / 10f); else -> DayFill.None })
                        },
                        validMonths = listOf(currentMonth()), state = rememberCalendarState(initialZoom = CalendarZoom.MONTH)
                    )
                }
                ElementCard("Streak calendar", edit(EditorTarget(2, calendar = CalendarKind.STREAK))) {
                    StreakCalendar(addDaysKey(today, -20), setOf(addDaysKey(today, -9)), setOf(addDaysKey(today, -4)), mapOf(addDaysKey(today, -13) to 7),
                        mapOf(addDaysKey(today, 8) to 30), rememberCalendarState(initialZoom = CalendarZoom.MONTH), {})
                }
                ElementCard("Line graph", edit(EditorTarget(2, graph = GraphKind.LINE))) {
                    StatsGraph(listOf(GraphMode("l", "Weight", "kg", GraphStyle.LINE, pts(40) { 60 + 12 * kotlin.math.sin(it / 5.0) + it * 0.3 })), title = null, nowMs = now, bordered = false)
                }
                ElementCard("Stacked graph", edit(EditorTarget(2, graph = GraphKind.STACKED))) {
                    StatsGraph(listOf(GraphMode("s", "Macros", "g", GraphStyle.STACKED, emptyList(), series = listOf(series("Protein", 0), series("Carbs", 1), series("Fat", 2)))), title = null, nowMs = now, bordered = false)
                }
                ElementCard("Gauges", edit(EditorTarget(2, graph = GraphKind.GAUGE))) {
                    GaugeArc(listOf(GaugeSegment(0.4f, 0.8f, cs.primary), GaugeSegment(0.35f, 0.5f, cs.tertiary), GaugeSegment(0.25f, 0.9f, cs.secondary)), Modifier.align(Alignment.CenterHorizontally)) {
                        Text("1850", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.Center))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RingGauge(0.3f, cs.primary, Modifier.size(52.dp), 5.dp) { Text("30", style = MaterialTheme.typography.labelMedium) }
                        RingGauge(0.8f, cs.tertiary, Modifier.size(52.dp), 5.dp) { Text("80", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
    }
}

/** Appearance, middle page: the whole look, theme and decor together, view-only (no edit buttons). */
@Composable
fun AppearancePreviewPage(bottomPadding: Dp) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding)
    ) { ThemeElementPreviews(showDecor = true, onEdit = null) }
}
