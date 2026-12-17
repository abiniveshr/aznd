package com.ashrdev.aznd.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber

private const val SWIPE_THRESHOLD_PX = 120f
private const val ZOOM_ANIM_MS = 220
private const val WHEEL_ZOOM_COOLDOWN_MS = 300L

// Wide (desktop) windows: controls go under the grid, and the whole calendar is padded and fitted to the window.
private val WideWindowWidth = 840.dp
private val MinFittedGridHeight = 360.dp
private val CalendarPadding = 24.dp
private val HeaderHeight = 48.dp
private val ScreenBottomPadding = 16.dp

@Composable
fun ZoomCalendar(
    decorate: (String) -> DayDecoration,
    validMonths: Collection<MonthKey>,
    modifier: Modifier = Modifier,
    state: CalendarState = rememberCalendarState(),
    selectable: Boolean = true,
    firstDayOfWeek: Int = DayOfWeek.SUNDAY.isoDayNumber % 7 + 1, // Calendar.SUNDAY
    swipeNavigation: Boolean = true,
    maxGridHeight: Dp = Dp.Unspecified,
    dayTooltip: ((String) -> String)? = null,
    onDayDoubleClick: ((String) -> Unit)? = null,
    pickableDays: ((String) -> Boolean)? = null,
    chosenDay: String? = null,
    onDayClick: (String) -> Unit = {}
) {
    val thisMonth = remember { monthKeyOf(todayDayKey()) }
    val allowed = remember(validMonths, thisMonth) {
        (validMonths + thisMonth).distinct().sorted()
    }
    val first = allowed.first()
    val last = allowed.last()
    val month = state.visibleMonth.coerceIn(first, last)
    val view = CalendarView.of(state.zoom, month)
    var pickerOpen by remember { mutableStateOf(false) }

    if (pickerOpen) {
        MonthYearPickerDialog(
            months = allowed,
            selected = month,
            onPick = {
                state.visibleMonth = it
                state.zoom = CalendarZoom.MONTH
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false }
        )
    }

    val chooser = pickableDays != null
    val previous = if (chooser) allowed.lastOrNull { it < view.firstMonth() } else view.step(-1, first, last)
    val next = if (chooser) allowed.firstOrNull { it > view.lastMonth() } else view.step(1, first, last)
    val goPrevious: () -> Unit = { if (previous != null) state.visibleMonth = previous }
    val goNext: () -> Unit = { if (next != null) state.visibleMonth = next }

    // The day peek is drawn over the whole calendar (header included), so it has room above the first row.
    val hover = remember { DayHoverState() }
    val openDay = onDayDoubleClick ?: onDayClick
    Box(modifier = modifier.onGloballyPositioned { hover.hostRoot = it.positionInRoot() }) {
    val windowSize = LocalWindowInfo.current.containerSize
    val wide = with(LocalDensity.current) { windowSize.width.toDp() } >= WideWindowWidth
    val header: @Composable () -> Unit = {
            CalendarHeader(
                title = view.title(),
                shortTitle = if (view.zoom == CalendarZoom.MONTH) "${view.firstMonth().shortName()} ${view.year}" else view.title(),
                canGoPrevious = previous != null,
                canGoNext = next != null,
                onPrevious = goPrevious,
                onNext = goNext,
                onTitleClick = { pickerOpen = true },
                onZoomIn = if (state.zoom != CalendarZoom.MONTH) {
                    { state.zoom = state.zoom.zoomedIn() }
                } else null,
                onZoomOut = if (state.zoom != CalendarZoom.YEAR) {
                    { state.zoom = state.zoom.zoomedOut() }
                } else null
            )
    }
    Column(modifier = Modifier.padding(vertical = if (wide) CalendarPadding else 0.dp)) {
        if (!wide) header()

        // The lowest position seen is the unscrolled one, so scrolling the page does not resize the grid.
        var gridTop by remember { mutableStateOf(0f) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { gridTop = maxOf(gridTop, it.positionInRoot().y) }
                .pointerInput(Unit) {
                    // Desktop: Ctrl + wheel zooms (up = in, down = out). A plain wheel is left for scrolling the page.
                    var lastWheelZoom = 0L
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Scroll || !event.keyboardModifiers.isCtrlPressed) continue
                            val change = event.changes.firstOrNull() ?: continue
                            val dy = change.scrollDelta.y
                            if (dy == 0f) continue
                            change.consume()
                            val now = change.uptimeMillis
                            if (now - lastWheelZoom < WHEEL_ZOOM_COOLDOWN_MS) continue
                            lastWheelZoom = now
                            if (dy < 0f) {
                                if (state.zoom != CalendarZoom.MONTH) state.zoom = state.zoom.zoomedIn()
                            } else if (state.zoom != CalendarZoom.YEAR) state.zoom = state.zoom.zoomedOut()
                        }
                    }
                }
                .then(
                    if (swipeNavigation) {
                        Modifier.pointerInput(previous, next) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onDragEnd = {
                                    if (total > SWIPE_THRESHOLD_PX) goPrevious()
                                    else if (total < -SWIPE_THRESHOLD_PX) goNext()
                                    total = 0f
                                },
                                onHorizontalDrag = { _, amount -> total += amount }
                            )
                        }
                    } else Modifier
                )
        ) {
            val natural = naturalCalendarGridHeight(maxWidth)
            val limited = if (maxGridHeight.isSpecified) minOf(natural, maxGridHeight) else natural
            val room = with(LocalDensity.current) { (windowSize.height - gridTop).toDp() } -
                HeaderHeight - CalendarPadding - ScreenBottomPadding
            val gridHeight = if (wide && gridTop > 0f) {
                minOf(limited, maxOf(room, MinFittedGridHeight))
            } else limited

            AnimatedContent(
                targetState = view,
                transitionSpec = {
                    val inward = targetState.zoom.ordinal - initialState.zoom.ordinal
                    when {
                        inward > 0 ->
                            (fadeIn(tween(ZOOM_ANIM_MS)) + scaleIn(tween(ZOOM_ANIM_MS), initialScale = 0.8f)) togetherWith
                                (fadeOut(tween(ZOOM_ANIM_MS)) + scaleOut(tween(ZOOM_ANIM_MS), targetScale = 1.2f))
                        inward < 0 ->
                            (fadeIn(tween(ZOOM_ANIM_MS)) + scaleIn(tween(ZOOM_ANIM_MS), initialScale = 1.2f)) togetherWith
                                (fadeOut(tween(ZOOM_ANIM_MS)) + scaleOut(tween(ZOOM_ANIM_MS), targetScale = 0.8f))
                        else -> {
                            val forward = targetState.firstMonth() > initialState.firstMonth()
                            val sign = if (forward) 1 else -1
                            (fadeIn(tween(ZOOM_ANIM_MS)) + slideInHorizontally(tween(ZOOM_ANIM_MS)) { sign * it / 4 }) togetherWith
                                (fadeOut(tween(ZOOM_ANIM_MS)) + slideOutHorizontally(tween(ZOOM_ANIM_MS)) { -sign * it / 4 })
                        }
                    }
                },
                label = "calendarZoom"
            ) { shown ->
                CalendarGridHost(
                    view = shown,
                    first = first,
                    last = last,
                    selectedDay = state.selectedDay,
                    selectable = selectable,
                    firstDayOfWeek = firstDayOfWeek,
                    decorate = decorate,
                    gridHeight = gridHeight,
                    dayTooltip = dayTooltip,
                    hover = hover,
                    peekOnTap = onDayDoubleClick != null,
                    onDayOpen = openDay,
                    pickableDays = pickableDays,
                    chosenDay = chosenDay,
                    onDayTap = { dayKey ->
                        if (chooser) {
                            val zoomedIn = state.zoom == CalendarZoom.MONTH
                            state.visibleMonth = monthKeyOf(dayKey)
                            if (zoomedIn) onDayClick(dayKey) else state.zoom = CalendarZoom.MONTH
                        } else {
                            if (selectable) state.selectedDay = dayKey
                            state.visibleMonth = monthKeyOf(dayKey)
                            onDayClick(dayKey)
                        }
                    },
                    onDayDoubleTap = onDayDoubleClick,
                    onPinch = { zoomIn, near ->
                        if (zoomIn) {
                            if (state.zoom != CalendarZoom.MONTH) {
                                state.visibleMonth = near
                                state.zoom = state.zoom.zoomedIn()
                            }
                        } else if (state.zoom != CalendarZoom.YEAR) {
                            state.zoom = state.zoom.zoomedOut()
                        }
                    }
                )
            }
        }

        if (wide) header()
    }
    if (dayTooltip != null) DayPeek(hover, dayTooltip, openDay, Modifier.matchParentSize())
    }
}

internal fun CalendarZoom.zoomedIn(): CalendarZoom = when (this) {
    CalendarZoom.YEAR -> CalendarZoom.QUADRANT
    CalendarZoom.QUADRANT, CalendarZoom.MONTH -> CalendarZoom.MONTH
}

internal fun CalendarZoom.zoomedOut(): CalendarZoom = when (this) {
    CalendarZoom.MONTH -> CalendarZoom.QUADRANT
    CalendarZoom.QUADRANT, CalendarZoom.YEAR -> CalendarZoom.YEAR
}

@Composable
private fun CalendarHeader(
    title: String,
    shortTitle: String,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTitleClick: () -> Unit,
    onZoomIn: (() -> Unit)?,
    onZoomOut: (() -> Unit)?
) {
    val measurer = rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.titleMedium

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // The room for the title's text when the header has all four 48dp slots.
        val room = constraints.maxWidth - with(LocalDensity.current) { 48.dp.roundToPx() * 4 + Space.md.roundToPx() * 2 }
        fun fits(text: String): Boolean =
            measurer.measure(text, titleStyle, softWrap = false, maxLines = 1).size.width <= room

        val shown = if (fits(title)) title else shortTitle
        // The empty slot on the left only centres the title, so it is given up when even the short title needs it.
        val balanced = fits(shown)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (balanced) {
                if (onZoomIn != null) {
                    IconButton(onClick = onZoomIn) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }
            IconButton(onClick = onPrevious, enabled = canGoPrevious) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous")
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    shown,
                    style = titleStyle,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onTitleClick)
                        .padding(horizontal = Space.md, vertical = Space.sm)
                )
            }
            IconButton(onClick = onNext, enabled = canGoNext) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next")
            }
            if (onZoomOut != null) {
                IconButton(onClick = onZoomOut) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }
    }
}
