package com.ashrdev.aznd.domain.workout

import kotlin.math.abs

// ---------------------------------------------------------------- completion

/**
 * How far a set's data is entered. There is no "complete" button: a set is COMPLETE once every
 * required field holds a value ([requiredFields]), PARTIAL when some but not all do, EMPTY otherwise.
 */
enum class SetCompletion { EMPTY, PARTIAL, COMPLETE }

/**
 * The fields a set needs before it counts as complete: every field the logger shows for this
 * exercise type ([fieldLayout]), except the optional "+ kg" of bodyweight and timed holds.
 * RPE is required only while "Track RPE" is on (it is not shown otherwise).
 */
fun requiredFields(type: ExerciseType, rpeOn: Boolean): List<LogField> {
    val layout = fieldLayout(type, rpeOn)
    return (listOf(layout.big) + layout.second).filter { it != LogField.EXTRA_KG }
}

fun completionOf(row: SetRow, type: ExerciseType, rpeOn: Boolean): SetCompletion {
    val shown = fieldLayout(type, rpeOn).let { listOf(it.big) + it.second }
    val required = requiredFields(type, rpeOn)
    val filledRequired = required.count { fieldText(row, it).isNotEmpty() }
    val anyFilled = shown.any { fieldText(row, it).isNotEmpty() }
    return when {
        filledRequired == required.size -> SetCompletion.COMPLETE
        anyFilled -> SetCompletion.PARTIAL
        else -> SetCompletion.EMPTY
    }
}

// ---------------------------------------------------------------- which set is open

/**
 * How the running workout shows one set of an exercise card. Exactly one set is OPEN (full size,
 * with its inputs); the others are collapsed to one line: COMPLETED (all data entered), PARTIAL
 * (some data entered) or UPCOMING (nothing entered; shows projected values).
 */
enum class SetDisplay { OPEN, COMPLETED, PARTIAL, UPCOMING }

/**
 * The row shown open in [card]: [focused] (the set the user tapped or typed in last) when it
 * belongs to this card, otherwise the first set that is not complete. Null when every set is
 * complete (all collapsed).
 */
fun openRowId(card: SetCard, focused: Long?, isComplete: (SetRow) -> Boolean): Long? {
    if (focused != null && card.rows.any { it.id == focused }) return focused
    return card.rows.firstOrNull { it.exerciseId != null && !isComplete(it) }?.id
}

fun displayOf(row: SetRow, openId: Long?, completion: SetCompletion): SetDisplay = when {
    row.id == openId -> SetDisplay.OPEN
    completion == SetCompletion.COMPLETE -> SetDisplay.COMPLETED
    completion == SetCompletion.PARTIAL -> SetDisplay.PARTIAL
    else -> SetDisplay.UPCOMING
}

/**
 * Where the open set moves once [rowId] is done: the next set AFTER it in the card (depth-first, the logging order)
 * that is not complete. It never wraps back to earlier sets (one left partly filled, e.g. without RPE, must not pull
 * you back): null after the card's last set, which means the exercise is done and the logger moves on to the next.
 */
fun nextOpenAfter(rows: List<SetRow>, rowId: Long, isComplete: (SetRow) -> Boolean): Long? {
    val at = rows.indexOfFirst { it.id == rowId }
    if (at < 0) return null
    return rows.subList(at + 1, rows.size).firstOrNull { it.exerciseId != null && !isComplete(it) }?.id
}

// ---------------------------------------------------------------- projection

/**
 * What a set is expected to hold, worked out from everything EXCEPT what was typed into it: the
 * weight suggestion (weight only), the row's target (reps or seconds, may be a range), the same
 * set last session, then the closest earlier set of this card with the same exercise and kind
 * that has values. RPE is never projected. This is a pure projection: how it is shown (in an
 * empty box, on a collapsed line) is decided separately ([fieldDisplayText], [collapsedValues]).
 */
data class SetProjection(
    val weightKg: Double? = null,
    val repsMin: Int? = null,
    val repsMax: Int? = null,
    val seconds: Int? = null,
    val secondsMax: Int? = null
) {
    val isEmpty: Boolean get() = weightKg == null && repsMin == null && seconds == null
}

fun projectSet(
    row: SetRow,
    type: ExerciseType,
    previous: SetRow?,
    suggestion: Suggestion?,
    earlier: SetRow?,
    targetsOn: Boolean
): SetProjection {
    val suggested = suggestion?.let { applySuggestionTo(row, type, it.fieldKg).weightKg }
    val weight = suggested ?: previous?.weightKg ?: earlier?.weightKg
    val target = if (targetsOn && row.kind != SetKind.DROP) row.targetMin?.let { it to (row.targetMax ?: it) } else null
    return if (type == ExerciseType.TIME_HELD) {
        if (target != null) SetProjection(weight, seconds = target.first, secondsMax = target.second)
        else SetProjection(weight, seconds = previous?.durationSec ?: earlier?.durationSec)
    } else {
        if (target != null) SetProjection(weight, repsMin = target.first, repsMax = target.second)
        else SetProjection(weight, repsMin = previous?.reps ?: earlier?.reps)
    }
}

/**
 * The closest set before [row] in this card (depth-first) with the same exercise, the same
 * DROP-ness and the same warm-up-ness that holds a value: what a later set carries over from.
 */
fun earlierSetFor(row: SetRow, cardRows: List<SetRow>): SetRow? {
    val at = cardRows.indexOfFirst { it.id == row.id }
    if (at <= 0) return null
    return cardRows.subList(0, at).lastOrNull {
        it.exerciseId == row.exerciseId &&
            (it.kind == SetKind.DROP) == (row.kind == SetKind.DROP) &&
            it.isWarmup == row.isWarmup &&
            (it.weightKg != null || it.reps != null || it.durationSec != null)
    }
}

// ---------------------------------------------------------------- what an empty box shows

/**
 * What an EMPTY input box of the running workout shows, greyed, behind the label on its border.
 * Kept apart from the projection itself so it can become a setting: WorkoutSettings.emptyFieldDisplay.
 */
enum class EmptyFieldDisplay {
    /** The projected value ([projectSet]). */
    PROJECTED,

    /** The value of the same set last session. */
    PREVIOUS,

    /** Nothing. */
    BLANK
}

/**
 * The greyed text of an empty box, or null for none. A box that holds a value shows that value,
 * never this. Shown text only: tapping into the box does not fill it, and it never makes a set complete.
 */
fun fieldDisplayText(
    field: LogField,
    mode: EmptyFieldDisplay,
    projection: SetProjection?,
    previous: SetRow?
): String? = when (mode) {
    EmptyFieldDisplay.BLANK -> null
    EmptyFieldDisplay.PREVIOUS -> previous?.let { fieldText(it, field) }?.takeIf { it.isNotEmpty() }
    EmptyFieldDisplay.PROJECTED -> projection?.let { projectedFieldText(field, it) }
}

/** One field of a projection as box text: "62.5", "8–12", "45". Null when that field is not projected. */
fun projectedFieldText(field: LogField, p: SetProjection): String? {
    fun range(a: Int?, b: Int?) = a?.let { if (b != null && b != it) "$it–$b" else "$it" }
    return when (field) {
        LogField.WEIGHT, LogField.EXTRA_KG -> p.weightKg?.let { formatWeight(it) }
        LogField.ASSIST -> p.weightKg?.let { formatWeight(abs(it)) }
        LogField.REPS -> range(p.repsMin, p.repsMax)
        LogField.SECONDS -> range(p.seconds, p.secondsMax)
        LogField.RPE -> null
    }
}

// ---------------------------------------------------------------- collapsed line text

/**
 * The values a collapsed UPCOMING line shows: whatever was typed, the projection for the rest.
 * (A completed or partial line shows only what was typed: [completedText].)
 */
fun collapsedValues(row: SetRow, type: ExerciseType, p: SetProjection): SetProjection {
    val timed = type == ExerciseType.TIME_HELD
    return SetProjection(
        weightKg = row.weightKg ?: p.weightKg,
        repsMin = if (timed) null else row.reps ?: p.repsMin,
        repsMax = if (timed || row.reps != null) null else p.repsMax,
        seconds = if (timed) row.durationSec ?: p.seconds else null,
        secondsMax = if (!timed || row.durationSec != null) null else p.secondsMax
    )
}

/** "80 kg × 8", "80 kg × 8–12", "+5 kg × 10", "assist 20 kg × 8", "12 reps", "+10 kg · 45 s". Null when empty. */
fun projectionText(type: ExerciseType, p: SetProjection): String? =
    compactSetText(type, p.weightKg, p.repsMin, p.repsMax, p.seconds, p.secondsMax, rpe = null)

/** The glimpse of what was typed into a set: "80 kg × 8 · RPE 8" ([showRpe] off drops the RPE). Null when nothing was. */
fun completedText(type: ExerciseType, row: SetRow, showRpe: Boolean): String? =
    compactSetText(type, row.weightKg, row.reps, null, row.durationSec, null, if (showRpe) row.rpe else null)

private fun compactSetText(
    type: ExerciseType,
    weightKg: Double?,
    reps: Int?,
    repsMax: Int?,
    seconds: Int?,
    secondsMax: Int?,
    rpe: Double?
): String? {
    fun range(a: Int, b: Int?) = if (b != null && b != a) "$a–$b" else "$a"
    val weight = when (type) {
        ExerciseType.WEIGHTED -> weightKg?.takeIf { it != 0.0 }?.let { formatWeightKg(it) }
        ExerciseType.BODYWEIGHT_REPS, ExerciseType.TIME_HELD -> weightKg?.takeIf { it > 0.0 }?.let { "+${formatWeightKg(it)}" }
        ExerciseType.ASSISTED_BODYWEIGHT -> weightKg?.takeIf { it != 0.0 }?.let { "assist ${formatWeightKg(abs(it))}" }
    }
    val core = if (type == ExerciseType.TIME_HELD) {
        val s = seconds?.takeIf { it > 0 }?.let { "${range(it, secondsMax)} s" }
        when {
            weight != null && s != null -> "$weight · $s"
            else -> s ?: weight
        }
    } else {
        val r = reps?.takeIf { it > 0 }
        when {
            weight != null && r != null -> "$weight × ${range(r, repsMax)}"
            r != null -> if (r == 1 && repsMax == null) "1 rep" else "${range(r, repsMax)} reps"
            else -> weight
        }
    }
    val withRpe = if (rpe != null) listOfNotNull(core, "RPE ${formatWeight(rpe)}").joinToString(" · ") else core
    return withRpe?.takeIf { it.isNotEmpty() }
}

// ---------------------------------------------------------------- rest between sets

/**
 * Whether the set at [index] of a card's rows (depth-first) has a rest after it: only the last set of its group does
 * (a set followed by its superset partner or drop set flows straight on), and so does the card's last set.
 */
fun hasRestSlot(rows: List<SetRow>, index: Int): Boolean {
    val next = rows.getOrNull(index + 1) ?: return true
    return next.parentId == null
}

/** The rest after [row] in seconds; 0 = none (deleted). */
fun restSecOf(row: SetRow, defaultSec: Int): Int = (row.restSec ?: defaultSec).coerceAtLeast(0)

/** "1:30", "0:45", "12:00". */
fun formatRest(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
