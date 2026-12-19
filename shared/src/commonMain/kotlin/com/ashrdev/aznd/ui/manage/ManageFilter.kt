package com.ashrdev.aznd.ui.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.ashrdev.aznd.platform.localDateTimeOf
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.shiftDaysMillis
import com.ashrdev.aznd.platform.shiftMonthsMillis
import com.ashrdev.aznd.ui.components.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextOverflow
import com.ashrdev.aznd.ui.components.Card
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.ui.common.configuredScreenHeightDp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.data.manage.DataApp
import com.ashrdev.aznd.data.manage.isAll
import com.ashrdev.aznd.ui.calendar.dayKeyOf
import com.ashrdev.aznd.ui.calendar.todayDayKey
import com.ashrdev.aznd.ui.common.BlurBehindDialog
import com.ashrdev.aznd.ui.common.CustomRangeRow
import com.ashrdev.aznd.ui.common.DateRangeKind
import com.ashrdev.aznd.ui.common.DateRangeState
import com.ashrdev.aznd.ui.common.DayRange
import com.ashrdev.aznd.ui.common.DropdownField
import com.ashrdev.aznd.ui.common.describe
import com.ashrdev.aznd.ui.common.rememberDateRangeState
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.common.ExpandableContent
import com.ashrdev.aznd.ui.common.rememberChevronRotation
import androidx.compose.ui.draw.rotate

// The Manage data filter (top-bar icon). It adds no date logic of its own: every date it produces
// is a universal DayRange from a universal DateRangeState (ui.common), except the "Custom amount"
// option, which only turns "N days/weeks/months/years" into the same kind of DayRange.

enum class SinceUnit(val label: String) {
    DAYS("Days"),
    WEEKS("Weeks"),
    MONTHS("Months"),
    YEARS("Years");

    /** "day" / "days" etc. for sentences. */
    fun noun(n: Int): String = label.lowercase().let { if (n == 1) it.dropLast(1) else it }
}

/**
 * The "Data since" dropdown: the universal presets ([kind] is the DateRangeKind they resolve
 * through) plus Custom, which has no kind because it is typed as an amount and a unit.
 */
enum class SinceChoice(val label: String, val kind: DateRangeKind?) {
    ALL("All time", DateRangeKind.ALL),
    DAYS_7("Last 7 days", DateRangeKind.DAYS_7),
    DAYS_30("Last 30 days", DateRangeKind.DAYS_30),
    DAYS_90("Last 90 days", DateRangeKind.DAYS_90),
    YEAR_1("Last year", DateRangeKind.YEAR_1),
    CUSTOM("Custom", null)
}

/**
 * Everything the filter controls. One instance is shared by the Delete, Export and Import pages.
 *
 *  - [apps]: which data categories are shown. Empty means every category.
 *  - dates (Delete / Export only), either:
 *      "Data since": a preset ([sinceDates]) or, when [sinceCustom], [customAmount] + [customUnit];
 *      or, when [useRange] is ticked, exact From / To days ([rangeDates], CUSTOM kind).
 *
 * Get one with [rememberManageFilterState].
 */
@Stable
class ManageFilterState(
    val sinceDates: DateRangeState,
    val rangeDates: DateRangeState,
    apps: Set<DataApp> = emptySet(),
    useRange: Boolean = false,
    sinceCustom: Boolean = false,
    customAmount: String = "30",
    customUnit: SinceUnit = SinceUnit.DAYS
) {
    var apps by mutableStateOf(apps)
    var useRange by mutableStateOf(useRange)
    var sinceCustom by mutableStateOf(sinceCustom)
    var customAmount by mutableStateOf(customAmount)
    var customUnit by mutableStateOf(customUnit)

    /** What the "Data since" dropdown currently shows. */
    val sinceChoice: SinceChoice
        get() = if (sinceCustom) SinceChoice.CUSTOM
        else SinceChoice.entries.firstOrNull { it.kind == sinceDates.kind } ?: SinceChoice.ALL

    fun chooseSince(choice: SinceChoice) {
        val kind = choice.kind
        if (kind == null) {
            sinceCustom = true
        } else {
            sinceCustom = false
            sinceDates.kind = kind
        }
    }

    private val customSince: Pair<Int, SinceUnit>?
        get() = customAmount.toIntOrNull()?.takeIf { it > 0 }?.let { it to customUnit }

    /** True while Custom is picked but no valid number has been typed. */
    val incomplete: Boolean get() = !useRange && sinceCustom && customSince == null

    /** The date range to apply, or null while the filter is [incomplete]. */
    val range: DayRange?
        get() = when {
            useRange -> rangeDates.range
            sinceCustom -> customSince?.let { (n, unit) -> DayRange(sinceKey(n, unit), todayDayKey()) }
            else -> sinceDates.range
        }

    /** True when anything narrows what the pages show (drives the dot on the top-bar icon). */
    val isActive: Boolean get() = apps.isNotEmpty() || range?.isAll != true

    fun reset() {
        apps = emptySet()
        useRange = false
        sinceCustom = false
        sinceDates.kind = DateRangeKind.ALL
        customAmount = "30"
        customUnit = SinceUnit.DAYS
    }

    /** Short period text: "All time", "Last 30 days", "1 Sep 2026 – 17 Oct 2026". */
    fun periodLabel(): String = when {
        incomplete -> "Enter an amount"
        useRange -> rangeDates.describe()
        sinceCustom -> customSince!!.let { (n, unit) -> "Last $n ${unit.noun(n)}" }
        else -> sinceChoice.label
    }

    /** Period text for confirmations: a "since" choice also spells out the days it covers. */
    fun describePeriod(): String {
        val r = range ?: return periodLabel()
        return if (useRange || r.isAll) r.describe() else "${periodLabel()} (${r.describe()})"
    }

    /** One-line summary for the top-bar subtitle, or null when nothing is filtered. */
    fun summary(includeDates: Boolean): String? {
        val parts = buildList {
            if (apps.isNotEmpty()) add(apps.sortedBy { it.ordinal }.joinToString(", ") { it.label })
            if (includeDates && (incomplete || range?.isAll != true)) add(periodLabel())
        }
        return parts.joinToString(" · ").ifEmpty { null }
    }

    companion object {
        fun saver(sinceDates: DateRangeState, rangeDates: DateRangeState): Saver<ManageFilterState, Any> =
            listSaver<ManageFilterState, Any>(
                save = { s ->
                    listOf(
                        s.apps.joinToString(",") { it.id },
                        s.useRange,
                        s.sinceCustom,
                        s.customAmount,
                        s.customUnit.name
                    )
                },
                restore = { v ->
                    ManageFilterState(
                        sinceDates = sinceDates,
                        rangeDates = rangeDates,
                        apps = (v[0] as String).split(",").mapNotNull { DataApp.fromId(it) }.toSet(),
                        useRange = v[1] as Boolean,
                        sinceCustom = v[2] as Boolean,
                        customAmount = v[3] as String,
                        customUnit = SinceUnit.entries.firstOrNull { u -> u.name == v[4] as String } ?: SinceUnit.DAYS
                    )
                }
            )
    }
}

/** Survives rotation and navigating away. Starts on [initialApp]'s category, if there is one. */
@Composable
fun rememberManageFilterState(initialApp: DataApp?): ManageFilterState {
    val sinceDates = rememberDateRangeState(DateRangeKind.ALL)
    val rangeDates = rememberDateRangeState(DateRangeKind.CUSTOM)
    return rememberSaveable(sinceDates, rangeDates, saver = ManageFilterState.saver(sinceDates, rangeDates)) {
        ManageFilterState(sinceDates, rangeDates, apps = setOfNotNull(initialApp))
    }
}

/** First day of "the last [amount] [unit]s", counted the way the presets are (today included). */
private fun sinceKey(amount: Int, unit: SinceUnit): String {
    var ms = nowMillis()
    ms = when (unit) {
        SinceUnit.DAYS -> shiftDaysMillis(ms, -amount)
        SinceUnit.WEEKS -> shiftDaysMillis(ms, -7 * amount)
        SinceUnit.MONTHS -> shiftMonthsMillis(ms, -amount)
        SinceUnit.YEARS -> shiftMonthsMillis(ms, -12 * amount)
    }
    ms = shiftDaysMillis(ms, 1)
    // Typing 999 years must not run off the calendar.
    return if (localDateTimeOf(ms).year < 1900) "1900-01-01" else dayKeyOf(ms)
}

// ---------------------------------------------------------------------------------------------
// UI
// ---------------------------------------------------------------------------------------------

// Every control in the date section shares this height, so the dropdowns, the number box and the
// From / To buttons line up.
private val ControlHeight = 56.dp

/**
 * The panel opened by the top-bar filter icon. Changes apply live to the page behind it.
 * [page] decides whether the date section shows (Import has none: the file decides what comes in).
 *
 * The body is a fixed height and scrolls, so the dialog never jumps in size when options appear
 * or disappear; the page behind it is blurred (see [BlurBehindDialog]).
 */
@Composable
fun ManageFilterDialog(
    state: ManageFilterState,
    apps: List<DataApp>,
    page: ManagePage,
    onDismiss: () -> Unit
) {
    val bodyHeight = (configuredScreenHeightDp() * 0.55f).coerceAtMost(440f).dp
    var categoriesOpen by rememberSaveable { mutableStateOf(false) }
    var dateOpen by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(0.94f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text("Filter") },
        text = {
            BlurBehindDialog()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bodyHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.lg)
            ) {
                FilterSection(
                    title = "Data categories",
                    summary = if (state.apps.isEmpty()) "All categories"
                    else state.apps.sortedBy { it.ordinal }.joinToString(", ") { it.label },
                    expanded = categoriesOpen,
                    onToggle = { categoriesOpen = !categoriesOpen }
                ) { CategorySection(state, apps) }
                if (page == ManagePage.IMPORT) {
                    Hint("Dates don't apply to Import: the file decides what comes in.")
                } else {
                    FilterSection(
                        title = "Date",
                        summary = state.periodLabel(),
                        expanded = dateOpen,
                        onToggle = { dateOpen = !dateOpen }
                    ) { DateSection(state, page) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = state::reset, enabled = state.isActive) { Text("Reset") } }
    )
}

/**
 * A collapsible block: a tappable header (title, the current choice while closed, an arrow) that
 * opens [content] underneath.
 */
@Composable
private fun FilterSection(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onToggle)
                    .padding(horizontal = Space.lg, vertical = Space.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    ExpandableContent(expanded = !expanded) {
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.rotate(rememberChevronRotation(expanded))
                )
            }
            ExpandableContent(expanded = expanded) {
                Column(modifier = Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.lg)) { content() }
            }
        }
    }
}

@Composable
private fun CategorySection(state: ManageFilterState, apps: List<DataApp>) {
    Column {
        CheckRow(
            label = "All categories",
            checked = state.apps.isEmpty(),
            onToggle = { state.apps = emptySet() }
        )
        apps.forEach { app ->
            CheckRow(
                label = app.label,
                checked = app in state.apps,
                onToggle = { state.apps = if (app in state.apps) state.apps - app else state.apps + app }
            )
        }
    }
}

@Composable
private fun DateSection(state: ManageFilterState, page: ManagePage) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (state.useRange) {
            CustomRangeRow(state.rangeDates, buttonModifier = Modifier.height(ControlHeight), stacked = true)
        } else {
            // Custom splits the line in half: the option on the left, its unit on the right.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                DropdownField(
                    label = "",
                    valueText = state.sinceChoice.label,
                    options = SinceChoice.entries,
                    optionText = { it.label },
                    onSelect = state::chooseSince,
                    modifier = Modifier.weight(1f),
                    buttonModifier = Modifier.height(ControlHeight)
                )
                if (state.sinceCustom) {
                    DropdownField(
                        label = "",
                        valueText = state.customUnit.label,
                        options = SinceUnit.entries,
                        optionText = { it.label },
                        onSelect = { state.customUnit = it },
                        modifier = Modifier.weight(1f),
                        buttonModifier = Modifier.height(ControlHeight)
                    )
                }
            }
            if (state.sinceCustom) {
                OutlinedTextField(
                    value = state.customAmount,
                    onValueChange = { state.customAmount = it.filter(Char::isDigit).take(3) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().height(ControlHeight)
                )
            }
        }

        if (state.incomplete) {
            Text("Enter a number above 0", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        } else {
            state.range?.let {
                // With no label on the number box, "Last 30 days (...)" tells what the number means.
                val caption = if (state.sinceCustom) state.describePeriod() else it.describe()
                Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        CheckRow(
            label = "Time range",
            supporting = "Pick exact From and To dates instead",
            checked = state.useRange,
            onToggle = { state.useRange = !state.useRange }
        )

        Hint(
            if (page == ManagePage.DELETE) "Data without dates is switched off while a date filter is on."
            else "Data without dates is always exported in full."
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun CheckRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    supporting: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(Space.md))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) Hint(supporting)
        }
    }
}
