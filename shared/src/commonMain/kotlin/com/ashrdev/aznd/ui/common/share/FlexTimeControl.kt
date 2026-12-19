package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.ashrdev.aznd.ui.components.OutlinedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import com.ashrdev.aznd.domain.streaks.todayEpochDay
import com.ashrdev.aznd.ui.calendar.CalendarView
import com.ashrdev.aznd.ui.calendar.MonthKey
import com.ashrdev.aznd.ui.calendar.step
import com.ashrdev.aznd.ui.calendar.title
import com.ashrdev.aznd.ui.theme.Space
import androidx.compose.ui.unit.dp

/*
 * The time controls of a card (see FlexTime.kt for what they edit):
 *  - FlexTimeEdit     the preset editor: how long the window is, and whether an earlier window is compared;
 *  - FlexTimeUse      the Use screen: move the window with the arrows, and for a comparison link or unlink the two windows;
 *  - FlexThenUse      the same for the Then session of a Then vs now pair;
 *  - FlexCompareDates the Dates of a Before / after container: its two sides, the gap between them, how long each covers;
 *  - FlexCalendarStepper  a Calendar card's period, one step at a time.
 * Each is plain content that takes the current value and hands back a changed copy.
 */

/** Today as an epoch day: the anchor of a poster that is about nothing dated. */
fun flexToday(): Int = todayEpochDay()

@Composable
private fun TimeHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** An arrow on each side of a line of text: the left one goes earlier, the right one later (off when [canForward] is false). */
@Composable
internal fun FlexStepper(text: String, canForward: Boolean, onBack: () -> Unit, onForward: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Earlier")
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onForward, enabled = canForward) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Later")
        }
    }
}

/**
 * The preset editor's window: its length (Past 3 months, This year, All time ...) and, unless that is all time, whether the window is
 * compared with the same one earlier. [allowCompare] is false for a card that cannot show one.
 */
@Composable
internal fun FlexTimeEdit(time: FlexTime, allowCompare: Boolean, onChange: (FlexTime) -> Unit) {
    val spans = if (time.span in FLEX_SPANS) FLEX_SPANS else FLEX_SPANS + time.span
    val gaps = listOf<FlexGap?>(null) + FLEX_GAPS
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        DropdownField("Time window", spans, time.span, { it.label() }) { span ->
            onChange(time.copy(span = span, back = 0, compare = if (span.isAll) null else time.compare))
        }
        if (allowCompare && !time.span.isAll) {
            DropdownField("Compare with", gaps, time.compare?.gap, { it?.label() ?: "Nothing" }) { gap ->
                onChange(time.copy(compare = gap?.let { FlexCompare(it) }))
            }
        }
    }
}

/**
 * The Use screen's window: "Past 3 months · ending 12 Nov" with an arrow each way (a step is one window long; the later arrow stops at
 * the date the poster is about, [anchor]). With a comparison the earlier window is named under it and a switch says whether both move
 * together; unlinked, the earlier window gets arrows of its own.
 */
@Composable
internal fun FlexTimeUse(time: FlexTime, anchor: Int, onChange: (FlexTime) -> Unit) {
    val compare = time.compare
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (time.span.isAll) {
            TimeHint("All time")
        } else {
            FlexStepper(
                text = time.mainText(anchor),
                canForward = time.canForward(FlexWindow.MAIN, anchor),
                onBack = { onChange(time.moved(FlexWindow.MAIN, 1, anchor)) },
                onForward = { onChange(time.moved(FlexWindow.MAIN, -1, anchor)) }
            )
            if (compare != null) {
                if (compare.linked) {
                    TimeHint("Compared with " + time.earlierText(anchor))
                } else {
                    FlexStepper(
                        text = time.earlierText(anchor),
                        canForward = time.canForward(FlexWindow.EARLIER, anchor),
                        onBack = { onChange(time.moved(FlexWindow.EARLIER, 1, anchor)) },
                        onForward = { onChange(time.moved(FlexWindow.EARLIER, -1, anchor)) }
                    )
                }
                SwitchRow("Move both together", compare.linked) { on -> onChange(time.withLinked(on)) }
            }
        }
    }
}

/**
 * The Then session of a Then vs now pair: "3 months earlier" with an arrow each way (one more or one fewer gap back from the Now session)
 * and a switch: linked, picking another Now session picks the Then one again; unlinked, Then stays where it is.
 */
@Composable
internal fun FlexThenUse(then: FlexCompare, onChange: (FlexCompare) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        val gaps = then.back + 1
        FlexStepper(
            text = if (gaps == 1) then.gap.label() + " than Now" else "${then.gap.label()} than Now, ${gaps}x",
            canForward = then.back > 0,
            onBack = { onChange(then.copy(back = then.back + 1)) },
            onForward = { onChange(then.copy(back = (then.back - 1).coerceAtLeast(0))) }
        )
        SwitchRow("Follow the Now session", then.linked) { on -> onChange(then.copy(linked = on)) }
    }
}

/**
 * A Calendar card's period with an arrow each way. A card on the screen's own month moves by [FlexCalendarSpec.back]; a picked period steps
 * to the next one that has days ([first] to [last] are the months that can be picked).
 */
@Composable
internal fun FlexCalendarStepper(
    cal: FlexCalendarSpec,
    view: CalendarView,
    first: MonthKey,
    last: MonthKey,
    onChange: (FlexCalendarSpec) -> Unit
) {
    fun picked(month: MonthKey?): FlexCalendarSpec {
        if (month == null) return cal
        val target = CalendarView.of(view.zoom, month)
        return cal.copy(year = target.year, index = target.index)
    }
    FlexStepper(
        text = view.title(),
        canForward = if (cal.year <= 0) cal.back > 0 else view.step(1, first, last) != null,
        onBack = { onChange(if (cal.year <= 0) cal.copy(back = cal.back + 1) else picked(view.step(-1, first, last))) },
        onForward = { onChange(if (cal.year <= 0) cal.copy(back = (cal.back - 1).coerceAtLeast(0)) else picked(view.step(1, first, last))) }
    )
}

/**
 * The Dates of a Before / after container as a timeline: BEFORE [its dates] <-> gap <-> AFTER [its dates]. Tap a side to pick it, then
 * its arrows move it by one span (with the sides linked both move). Under the timeline: the gap as quick choices (1 week to 1 year,
 * or Custom), how long each side covers, "Move both together" and, when [onSwap] is given, "Swap sides". [beforeLabel] and [afterLabel]
 * name the sides; [beforeNote] and [afterNote] add a line under a side's dates (the session picked for it). [sessions] adds the session
 * choice of the Use screen under all this. Hands back the changed [FlexTime].
 *
 * A timeline ([points] more than two, see [FlexPair.points]) shows a chip for each point, oldest first, named by [labels] (oldest first; [beforeLabel] and
 * [afterLabel] stand for the last two when it is null); the gap is shared, so the points are evenly spaced, and only the two newest can be picked (arrows,
 * sessions). With [onPoints] the control starts with a "Points" choice (2, 3 or 4).
 */
@Composable
internal fun FlexCompareDates(
    time: FlexTime,
    anchor: Int,
    beforeLabel: String,
    afterLabel: String,
    onChange: (FlexTime) -> Unit,
    sessions: (@Composable () -> Unit)? = null,
    beforeNote: String? = null,
    afterNote: String? = null,
    onSwap: (() -> Unit)? = null,
    points: Int = FLEX_POINTS_MIN,
    onPoints: ((Int) -> Unit)? = null,
    labels: List<String>? = null
) {
    val t = time.forPair()
    // The names of the points, oldest first; the last two are the before and the after side.
    val names = labels?.takeIf { it.size == points } ?: List(points) { i -> if (i == points - 1) afterLabel else if (i == points - 2) beforeLabel else "" }
    val compare = t.compare ?: FLEX_HOUSING_GAP
    val gapName = { g: FlexGap -> g.unit.count(g.length) }
    var custom by remember { mutableStateOf(false) }
    // The side whose arrows are shown: the After side to begin with.
    var editing by remember { mutableStateOf(FlexWindow.MAIN) }
    val spans = FLEX_SPANS.filter { !it.isAll }.let { if (t.span in it) it else it + t.span }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (onPoints != null) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                FlexFieldLabel("Points")
                FlexSegmented((FLEX_POINTS_MIN..FLEX_POINTS_MAX).toList(), points, { n: Int -> n.toString() }) { n -> onPoints(n) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Oldest first: point k counts back from the newest (0).
            for (i in 0 until points) {
                val k = points - 1 - i
                TimelineSide(
                    label = names[i],
                    dates = t.sideText(t.pointEnd(k, anchor), anchor),
                    note = if (k == 1) beforeNote else if (k == 0) afterNote else null,
                    selected = (k == 1 && editing == FlexWindow.EARLIER) || (k == 0 && editing == FlexWindow.MAIN),
                    modifier = Modifier.weight(1f)
                ) { if (k == 1) editing = FlexWindow.EARLIER else if (k == 0) editing = FlexWindow.MAIN }
                if (i < points - 1) {
                    Column(
                        modifier = Modifier.padding(horizontal = Space.xs),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        // Three or more points have no room to name the gap between each pair; it is the one below.
                        if (points == FLEX_POINTS_MIN) {
                            Text(
                                gapName(compare.gap),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        FlexStepper(
            text = if (editing == FlexWindow.MAIN) names.last() else names[names.size - 2],
            canForward = t.canForward(editing, anchor),
            onBack = { onChange(t.moved(editing, 1, anchor)) },
            onForward = { onChange(t.moved(editing, -1, anchor)) }
        )
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlexFieldLabel("Gap between the sides")
            val showCustom = custom || compare.gap !in FLEX_GAPS
            ChipChoice(FLEX_GAPS.map(gapName) + "Custom", if (showCustom) "Custom" else gapName(compare.gap), { it }) { picked ->
                val gap = FLEX_GAPS.firstOrNull { gapName(it) == picked }
                if (gap == null) {
                    custom = true
                } else {
                    custom = false
                    onChange(t.copy(compare = compare.copy(gap = gap, back = 0)))
                }
            }
            if (showCustom) {
                val gap = compare.gap
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onChange(t.copy(compare = compare.copy(gap = gap.copy(length = (gap.length - 1).coerceAtLeast(1)), back = 0))) }) {
                        Icon(Icons.Default.Remove, contentDescription = "Shorter gap")
                    }
                    Text(gap.length.toString(), style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { onChange(t.copy(compare = compare.copy(gap = gap.copy(length = (gap.length + 1).coerceAtMost(60)), back = 0))) }) {
                        Icon(Icons.Default.Add, contentDescription = "Longer gap")
                    }
                    FlexSegmented(FlexTimeUnit.entries.toList(), gap.unit, { u: FlexTimeUnit -> u.label.replaceFirstChar { it.uppercase() } }) { u ->
                        onChange(t.copy(compare = compare.copy(gap = gap.copy(unit = u), back = 0)))
                    }
                }
            }
        }
        DropdownField("Each side covers", spans, t.span, { it.label() }) { span ->
            onChange(t.copy(span = span, back = 0, compare = compare.copy(back = 0)))
        }
        SwitchRow("Move both together", compare.linked) { on -> onChange(t.withLinked(on)) }
        if (onSwap != null) {
            OutlinedButton(onClick = onSwap, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(Space.sm))
                Text("Swap sides")
            }
        }
        if (sessions != null) {
            HorizontalDivider()
            sessions()
        }
    }
}

/** One end of the Dates timeline: the side's label over its dates (and the session picked for it), tap to pick it for the arrows. */
@Composable
private fun TimelineSide(label: String, dates: String, note: String?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(dates, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
