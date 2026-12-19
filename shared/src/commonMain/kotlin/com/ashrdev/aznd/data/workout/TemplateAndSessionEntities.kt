package com.ashrdev.aznd.data.workout

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ashrdev.aznd.domain.workout.SetKind
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.SetTag

/** One row of a workout's template (what the builder edits). One flat table, no per-exercise table. */
@Entity(tableName = "template_set", indices = [Index("workoutId"), Index("exerciseId")])
data class TemplateSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ID of the associated workout record. */
    val workoutId: Long,
    /** Order among siblings with the same parent. */
    val position: Int,
    /** Null = no exercise chosen yet; such rows are dropped on save. */
    val exerciseId: Long?,
    val kind: SetKind,
    val parentSetId: Long?,
    val targetMin: Int?,
    val targetMax: Int?,
    /** Warm-up / top-set flag; null = ordinary set. Added in version 24. */
    val tag: SetTag? = null
)

/**
 * workoutId of a session started from "Empty workout" (no template). Real workouts start at 1.
 * Such sessions are written to the history as [FREESTYLE_NAME] but feed no workout or muscle stats.
 */
const val EMPTY_WORKOUT_ID = 0L

/** The name a freestyle session carries in the history. */
const val FREESTYLE_NAME = "Freestyle"

@Entity(tableName = "logged_session", indices = [Index("workoutId"), Index("finishedAt"), Index("legacySessionId")])
data class LoggedSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ID of the associated workout record. */
    val workoutId: Long,
    val startedAt: Long,
    /** Set only by the Finish button; null means unfinished. */
    val finishedAt: Long? = null,
    /** Taken from BodyweightProvider when the session starts. */
    val bodyweightKgSnapshot: Double,
    /**
     * Id of the matching row in the history tables (`sessions`) that the History / Stats / Dashboard
     * screens read. Set when the session is finished; deleting that history row deletes this one too.
     */
    val legacySessionId: Long? = null,
    /** content:// URI of the photo attached from the live workout screen, if any. */
    val photoUri: String? = null,
    /** The note for the whole session, written on the live workout's last page. */
    val notes: String? = null
)

/**
 * The note on one exercise of a session (the "Note" chip on the exercise's page). One row per exercise and session;
 * deleting the session deletes its notes.
 */
@Entity(
    tableName = "session_exercise_note",
    foreignKeys = [
        ForeignKey(
            entity = LoggedSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId", "exerciseId"], unique = true)]
)
data class SessionExerciseNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val note: String
)

/** One row of a session. Assisted rows store NEGATIVE weightKg. */
@Entity(
    tableName = "session_set",
    foreignKeys = [
        ForeignKey(
            entity = LoggedSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("exerciseId")]
)
data class LoggedSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val position: Int,
    val exerciseId: Long,
    val kind: SetKind,
    val parentSetId: Long?,
    val targetMin: Int?,
    val targetMax: Int?,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
    val rpe: Double? = null,
    /** Copied from the template row when the session starts; can be changed while logging. */
    val tag: SetTag? = null,
    /**
     * Unused since version 25: a set now counts as completed once all its data is entered (see
     * completionOf). The column stays so the table needn't be rebuilt; always written false.
     */
    @ColumnInfo(defaultValue = "0") val done: Boolean = false,
    /** Rest after this set in seconds: null = the default rest, 0 = deleted. Added in version 26. */
    val restSec: Int? = null
)

fun TemplateSet.toRow(): SetRow = SetRow(
    id = id, position = position, exerciseId = exerciseId, kind = kind, parentId = parentSetId,
    targetMin = targetMin, targetMax = targetMax, tag = tag
)

fun LoggedSet.toRow(): SetRow = SetRow(
    id = id, position = position, exerciseId = exerciseId, kind = kind, parentId = parentSetId,
    targetMin = targetMin, targetMax = targetMax,
    weightKg = weightKg, reps = reps, durationSec = durationSec, rpe = rpe, tag = tag, restSec = restSec
)

internal fun SetRow.toLoggedSet(sessionId: Long, exerciseId: Long, parentSetId: Long?, id: Long = 0): LoggedSet =
    LoggedSet(
        id = id, sessionId = sessionId, position = position, exerciseId = exerciseId, kind = kind,
        parentSetId = parentSetId, targetMin = targetMin, targetMax = targetMax,
        weightKg = weightKg, reps = reps, durationSec = durationSec, rpe = rpe,
        tag = tag.takeIf { kind != SetKind.DROP },
        restSec = restSec
    )
