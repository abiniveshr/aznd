package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.ashrdev.aznd.domain.streaks.todayEpochDay
import com.ashrdev.aznd.ui.calendar.CalendarView
import com.ashrdev.aznd.ui.calendar.MonthKey
import com.ashrdev.aznd.ui.calendar.step
import com.ashrdev.aznd.ui.calendar.title
import com.ashrdev.aznd.ui.theme.Space

/*
 * The time controls of a card (see FlexTime.kt for what they edit):
 *  - FlexTimeEdit     the preset editor: how long the window is, and whether an earlier window is compared;
 *  - FlexTimeUse      the Use screen: move the window with the arrows, and for a comparison link or unlink the two windows;
 *  - FlexThenUse      the same for the Then session of a Then vs now pair;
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
