package com.ashrdev.aznd.ui.workout.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Photo
import com.ashrdev.aznd.ui.components.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.data.workout.SessionWithSets
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphPoint
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.ui.calendar.DayDecoration
import com.ashrdev.aznd.ui.calendar.DayFill
import com.ashrdev.aznd.ui.calendar.ZoomCalendar
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.calendar.formatDayLong
import com.ashrdev.aznd.ui.calendar.monthKeyOf
import com.ashrdev.aznd.ui.calendar.rememberCalendarState
import com.ashrdev.aznd.ui.common.StatsGraph
import com.ashrdev.aznd.ui.common.WidthClass
import com.ashrdev.aznd.ui.common.windowWidthClass
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.StatTile
import com.ashrdev.aznd.ui.workout.formatClock
import com.ashrdev.aznd.ui.workout.formatDuration
import com.ashrdev.aznd.ui.theme.Space

internal val HistorySidePadding: Dp get() = Space.lg

// The stat tiles have a fixed height so the page's total height is known up front: the month
// calendar is then sized to exactly the space left, and nothing needs scrolling.
internal val HistoryTileHeight = 96.dp
internal val HistoryTileGap: Dp get() = Space.lg
internal val HistoryStatsHeight: Dp get() = HistoryTileHeight * 2 + HistoryTileGap

// Gap between the calendar and the tiles.
internal val HistorySectionGap: Dp get() = Space.lg

internal val HistoryCalendarHeaderHeight = 48.dp

/**
 * Centre page: a calendar with every workout day highlighted (touch a day for a tooltip, double
 * tap it for a popup with its sessions) and four stat tiles. Tap "Sessions per week" for a popup
 * graph of workouts per 7 days.
 *
 * The calendar's grid is capped to the space the tiles leave, and keeps that height at every zoom
 * level, so the tiles never move.
 */
@Composable
internal fun HistoryOverviewPage(
    sessions: List<SessionWithSets>,
    bottomPadding: Dp,
    onOpenSession: (Long) -> Unit
) {
    // No day starts selected: the popup, not the page, is where a day's sessions are shown.
    val calendarState = rememberCalendarState(initialSelectedDay = null)
    val sessionsByDay = remember(sessions) {
        sessions.sortedBy { it.session.startedAt }.groupBy { dayKeyOf(it.session.startedAt) }
    }
    val validMonths = remember(sessionsByDay) { sessionsByDay.keys.map { monthKeyOf(it) }.distinct() }
    val stats = remember(sessions) { computeHistoryStats(sessions) }
    var popupDay by rememberSaveable { mutableStateOf<String?>(null) }
    var graphOpen by rememberSaveable { mutableStateOf(false) }

    val calendar: @Composable (Dp) -> Unit = { gridBudget ->
        ZoomCalendar(
            decorate = { dayKey ->
                if (dayKey in sessionsByDay) DayDecoration(fill = DayFill.Highlight) else DayDecoration.None
            },
            validMonths = validMonths,
            state = calendarState,
            // The page swipe is for reaching the list, so the chevrons page the calendar instead.
            swipeNavigation = false,
            maxGridHeight = gridBudget,
            dayTooltip = { dayKey -> daySummary(sessionsByDay[dayKey].orEmpty()) },
            onDayDoubleClick = { popupDay = it }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availHeight = maxHeight
        if ((maxWidth > maxHeight && maxWidth >= 560.dp) || windowWidthClass() == WidthClass.Expanded) {
            // Landscape: the calendar on the left, the stats beside it, each scrolling on its own.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = HistorySidePadding, end = HistorySidePadding, top = Space.lg),
                horizontalArrangement = Arrangement.spacedBy(Space.lg)
            ) {
                Column(Modifier.weight(1.4f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    calendar((availHeight - Space.lg - HistoryCalendarHeaderHeight).coerceAtLeast(240.dp))
                    Spacer(Modifier.height(bottomPadding))
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    StatsGrid(stats, onOpenWeeklyGraph = { graphOpen = true })
                    Spacer(Modifier.height(bottomPadding))
                }
            }
        } else {
            val gridBudget = (availHeight - Space.lg - bottomPadding - HistoryStatsHeight - HistorySectionGap - HistoryCalendarHeaderHeight)
                .coerceAtLeast(160.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = HistorySidePadding, end = HistorySidePadding, top = Space.lg, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(HistorySectionGap)
            ) {
                calendar(gridBudget)
                StatsGrid(stats, onOpenWeeklyGraph = { graphOpen = true })
            }
        }
    }

    if (graphOpen) {
        FrequencyGraphDialog(sessions = sessions, onDismiss = { graphOpen = false })
    }

    popupDay?.let { day ->
        DayPopup(
            dayKey = day,
            sessions = sessionsByDay[day].orEmpty(),
            onOpenSession = { id ->
                popupDay = null
                onOpenSession(id)
            },
            onDismiss = { popupDay = null }
        )
    }
}

private fun daySummary(sessions: List<SessionWithSets>): String {
    val firstName = sessions.firstOrNull()?.session?.workoutName ?: return "No session on this day"
    val more = sessions.size - 1
    return if (more > 0) "$firstName +$more" else firstName
}

@Composable
internal fun DayPopup(
    dayKey: String,
    sessions: List<SessionWithSets>,
    onOpenSession: (Long) -> Unit,
    onDismiss: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDayLong(dayKey), modifier = Modifier.weight(1f))
                if (onToggleFavorite != null) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFavorite) "Unfavourite day" else "Favourite day",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        text = {
            if (sessions.isEmpty()) {
                Text(
                    "No session on this day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Space.lg)
                ) {
                    sessions.forEach { item ->
                        key(item.session.id) {
                            DaySessionCard(item, onClick = { onOpenSession(item.session.id) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun DaySessionCard(item: SessionWithSets, onClick: () -> Unit) {
    val elapsed = ((item.session.finishedAt - item.session.startedAt) / 1000L).toInt()
    val exercises = item.sets.map { it.exerciseName }.distinct()
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Space.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(item.session.workoutName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${formatClock(item.session.startedAt)} · ${item.sets.size} sets · ${formatDuration(elapsed)}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (exercises.isNotEmpty()) {
                    Text(
                        exercises.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (item.session.photoUri != null) {
                Icon(Icons.Default.Photo, contentDescription = "Has photo")
            }
        }
    }
}

@Composable
private fun StatsGrid(stats: HistoryStats, onOpenWeeklyGraph: () -> Unit) {
    HistoryTileGrid(
        topLeft = { tile ->
            StatTile(
                label = "Total sessions",
                value = stats.totalSessions.toString(),
                modifier = tile
            )
        },
        topRight = { tile ->
            StatTile(
                label = "Sessions per week",
                value = GraphWindow.formatValue(stats.sessionsPerWeek),
                modifier = tile.clickable(onClick = onOpenWeeklyGraph)
            )
        },
        bottomLeft = { tile ->
            StatTile(
                label = "Most done workout",
                value = stats.topWorkout?.name ?: "—",
                supporting = stats.topWorkout?.let { "${it.count} sessions" },
                modifier = tile
            )
        },
        bottomRight = { tile ->
            StatTile(
                label = "Most done exercise",
                value = stats.topExercise?.name ?: "—",
                supporting = stats.topExercise?.let { "in ${it.count} sessions" },
                modifier = tile
            )
        }
    )
}

/**
 * The 2x2 grid of stat tiles (at least [HistoryTileHeight] tall, growing with the text, a row's two tiles the same height) shared by the history pages. Each slot receives the
 * modifier that sizes its tile (equal width, [HistoryTileHeight]); apply it to a StatTile.
 */
@Composable
internal fun HistoryTileGrid(
    topLeft: @Composable (Modifier) -> Unit,
    topRight: @Composable (Modifier) -> Unit,
    bottomLeft: @Composable (Modifier) -> Unit,
    bottomRight: @Composable (Modifier) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(HistoryTileGap)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(HistoryTileGap)
        ) {
            topLeft(Modifier.weight(1f).fillMaxHeight().heightIn(min = HistoryTileHeight))
            topRight(Modifier.weight(1f).fillMaxHeight().heightIn(min = HistoryTileHeight))
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(HistoryTileGap)
        ) {
            bottomLeft(Modifier.weight(1f).fillMaxHeight().heightIn(min = HistoryTileHeight))
            bottomRight(Modifier.weight(1f).fillMaxHeight().heightIn(min = HistoryTileHeight))
        }
    }
}

/**
 * Popup around the app's standard [StatsGraph]: one line mode, "workouts in the 7 days up to each
 * day". Its time-range menu is the app-wide graph range, so it behaves like every other graph.
 */
@Composable
internal fun FrequencyGraphDialog(sessions: List<SessionWithSets>, onDismiss: () -> Unit) {
    val mode = remember(sessions) {
        GraphMode(
            id = "workouts_per_7_days",
            label = "Workouts per 7 days",
            unit = "workouts",
            style = GraphStyle.LINE,
            points = rollingWeeklyCounts(sessions).map {
                GraphPoint(
                    timeMs = dayKeyMillis(it.dayKey),
                    value = it.count.toDouble(),
                    detail = "in the 7 days up to this day"
                )
            }
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                StatsGraph(
                    modes = listOf(mode),
                    modifier = Modifier.fillMaxWidth(),
                    title = "Workouts per 7 days",
                    bordered = false
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = Space.sm, bottom = Space.sm),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}
