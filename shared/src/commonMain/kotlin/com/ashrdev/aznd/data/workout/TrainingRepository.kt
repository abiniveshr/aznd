package com.ashrdev.aznd.data.workout

import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.domain.body.BodyweightProvider
import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.LoggedSetData
import com.ashrdev.aznd.domain.workout.StatsExercise
import com.ashrdev.aznd.domain.body.PlaceholderBodyweightProvider
import com.ashrdev.aznd.domain.workout.SessionHistory
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.SetTree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Everything the builder and logger need from the database.
 *
 * Wire-up:
 *  - AppDatabase lists Exercise, TemplateSet, LoggedSession and LoggedSet and exposes exerciseDao(),
 *    templateDao() and sessionDao().
 *  - Build one: TrainingRepository(db.exerciseDao(), db.templateDao(), db.sessionDao(), legacy = db.workoutDao()).
 *  - Deleting a workout must also call deleteTemplate(workoutId) (workoutId has no foreign key);
 *    WorkoutViewModel.deleteWorkout does that.
 *
 * [legacy] keeps the History / Stats / Dashboard screens working: they read the `exercises`,
 * `exercise_sets`, `sessions` and `logged_sets` tables. Saving a template mirrors its exercises
 * there, and finishing a session writes the matching history row. Pass null to switch it off.
 *
 * [onActiveSessionChanged] runs after anything that can end or change the running session (Finish,
 * Discard, deleting its workout, saving a workout); the app uses it to refresh the workout notification.
 */
class TrainingRepository(
    private val exercises: ExerciseDao,
    private val templates: TemplateDao,
    private val sessions: SessionDao,
    private val bodyweight: BodyweightProvider = PlaceholderBodyweightProvider,
    private val clock: () -> Long = { nowMillis() },
    private val legacy: WorkoutDao? = null,
    private val onActiveSessionChanged: () -> Unit = {}
) {

    /** For code that changes sessions without going through this class (Manage data deleting running sessions). */
    fun notifyActiveSessionChanged() = onActiveSessionChanged()

    // ---- catalog ----

    fun observeExercises(): Flow<List<Exercise>> = exercises.observeAll()

    suspend fun exercise(id: Long): Exercise? = exercises.get(id)

    /** Ids of exercises that have logged data in a finished session (the "Has data" filter). */
    fun observeExerciseIdsWithData(): Flow<Set<Long>> =
        sessions.observeExerciseIdsWithData().map { it.toSet() }

    suspend fun exercisesById(ids: Collection<Long>): Map<Long, Exercise> =
        if (ids.isEmpty()) emptyMap() else exercises.getByIds(ids.distinct()).associateBy { it.id }

    /** Custom exercises are always inserted as custom, with no seed key. */
    suspend fun addCustomExercise(draft: Exercise): Long =
        exercises.insert(draft.copy(id = 0, seedKey = null, isCustom = true))

    /** [exceptId]: the exercise being edited, which may keep its own name. */
    suspend fun exerciseNameTaken(name: String, exceptId: Long? = null): Boolean =
        exercises.findByName(name.trim())?.let { it.id != exceptId } ?: false

    fun observeCustomExercises(): Flow<List<Exercise>> =
        exercises.observeAll().map { list -> list.filter { it.isCustom } }

    /** True when any workout or logged session uses this exercise (its type is then locked). */
    suspend fun exerciseInUse(id: Long): Boolean = exercises.usageCount(id) > 0

    /** Edits a custom exercise in place (same id). Catalog exercises are never touched. */
    suspend fun updateCustomExercise(draft: Exercise) {
        val old = exercises.get(draft.id) ?: return
        if (!old.isCustom) return
        exercises.updateCustom(old, draft.copy(seedKey = old.seedKey, isCustom = true))
    }

    /**
     * Deletes a custom exercise and everything that used it (see ExerciseDao.deleteCustomCascade).
     * Returns the deleted exercise (so the caller can remove its photo file), or null if nothing was deleted.
     */
    suspend fun deleteCustomExercise(id: Long): Exercise? {
        val old = exercises.get(id) ?: return null
        if (!old.isCustom) return null
        exercises.deleteCustomCascade(old)
        return old
    }

    // ---- statistics graphs (muscle stats, workout stats) ----

    suspend fun loggedSetData(): List<LoggedSetData> = sessions.completedSetData()

    /** Every finished set of every session, empty (Freestyle) workouts included. */
    suspend fun loggedSetDataAll(): List<LoggedSetData> = sessions.completedSetDataAll()

    /** One exercise's finished sets from every session, empty workouts included (per-exercise stats). */
    suspend fun loggedSetDataForExercise(exerciseId: Long): List<LoggedSetData> =
        sessions.completedSetDataForExercise(exerciseId)

    suspend fun statsExercises(): Map<Long, StatsExercise> =
        exercises.allOnce().associate {
            it.id to StatsExercise(it.id, it.name, it.type, it.bodyweightShare, it.primaryMuscle, it.secondaryMuscles)
        }

    // ---- templates ----

    /** The workout's template, depth-first. */
    suspend fun templateRows(workoutId: Long): List<SetRow> =
        SetTree.ordered(templates.forWorkout(workoutId).map { it.toRow() })

    suspend fun saveTemplate(workoutId: Long, rows: List<SetRow>) {
        templates.replaceTemplate(workoutId, rows)
        mirrorTemplate(workoutId, rows)
        onActiveSessionChanged()
    }

    /**
     * Removes the template and any session of this workout that is still running (it could never
     * be resumed, and would block starting other workouts). Finished sessions stay: they still
     * feed "Previous:" and suggestions for other workouts.
     */
    suspend fun deleteTemplate(workoutId: Long) {
        templates.deleteForWorkout(workoutId)
        sessions.deleteUnfinishedForWorkout(workoutId)
        onActiveSessionChanged()
    }

    // ---- sessions ----

    suspend fun currentBodyweightKg(): Double = bodyweight.currentKg()

    /** Starts a session from the workout's template. Null if the template has no usable rows. */
    suspend fun startSession(workoutId: Long): Long? =
        if (workoutId == EMPTY_WORKOUT_ID) sessions.startEmptySession(bodyweight.currentKg(), clock())
        else sessions.startSession(workoutId, bodyweight.currentKg(), clock(), templateRows(workoutId))

    fun observeActiveSession(): Flow<LoggedSession?> = sessions.observeActive()

    suspend fun session(id: Long): LoggedSession? = sessions.getSession(id)

    /** The session's rows, depth-first. */
    fun observeSessionRows(sessionId: Long): Flow<List<SetRow>> =
        sessions.observeSets(sessionId).map { list -> SetTree.ordered(list.map { it.toRow() }) }

    suspend fun syncSessionRows(sessionId: Long, rows: List<SetRow>): Map<Long, Long> =
        sessions.syncRows(sessionId, rows)

    suspend fun updateSetValues(id: Long, weightKg: Double?, reps: Int?, durationSec: Int?, rpe: Double?) =
        sessions.updateValues(id, weightKg, reps, durationSec, rpe)

    /**
     * The Finish button: only this makes a session "completed". Finishing twice (double tap) is a
     * no-op the second time, so the history never gets a duplicate. Returns the id of the history
     * row written for it, or null when there is none (nothing to write, already finished).
     */
    suspend fun finishSession(sessionId: Long): Long? {
        val s = sessions.getSession(sessionId) ?: return null
        if (s.finishedAt != null) return null
        // An empty workout in which nothing was logged leaves nothing behind.
        if (s.workoutId == EMPTY_WORKOUT_ID && sessions.setsFor(sessionId).isEmpty()) {
            sessions.deleteSession(sessionId)
            onActiveSessionChanged()
            return null
        }
        val finishedAt = clock()
        sessions.setFinished(sessionId, finishedAt)
        onActiveSessionChanged()
        return mirrorSession(s.copy(finishedAt = finishedAt))
    }

    suspend fun discardSession(sessionId: Long) {
        sessions.deleteSession(sessionId)
        onActiveSessionChanged()
    }

    // ---- set media (photos / videos taken on sets) ----

    fun observeSetMedia(sessionId: Long): Flow<List<SetMedia>> = sessions.observeMedia(sessionId)

    suspend fun setMediaFor(sessionId: Long): List<SetMedia> = sessions.mediaFor(sessionId)

    suspend fun addSetMedia(sessionId: Long, setId: Long, uri: String, isVideo: Boolean): Long =
        sessions.insertMedia(SetMedia(sessionId = sessionId, setId = setId, uri = uri, isVideo = isVideo, createdAt = clock()))

    suspend fun deleteSetMedia(id: Long) = sessions.deleteMedia(id)

    /** The set media of the session behind a history row (the summary screen's pool). */
    suspend fun setMediaOfHistory(historyId: Long): List<SetMedia> =
        sessions.getByLegacySession(historyId)?.let { sessions.mediaFor(it.id) }.orEmpty()

    /** Attaches (or with null removes) the session's photo or video. */
    suspend fun setSessionPhoto(sessionId: Long, uri: String?) = sessions.setPhoto(sessionId, uri)

    suspend fun sessionOfHistory(historyId: Long): LoggedSession? = sessions.getByLegacySession(historyId)

    // ---- notes ----

    /** The note for the whole session (blank clears it). */
    suspend fun setSessionNotes(sessionId: Long, text: String) = sessions.setNotes(sessionId, text.trim().ifEmpty { null })

    /** The note on one exercise of the session (blank deletes it). */
    suspend fun setExerciseNote(sessionId: Long, exerciseId: Long, text: String) {
        if (text.isBlank()) sessions.deleteExerciseNote(sessionId, exerciseId) else sessions.putExerciseNote(sessionId, exerciseId, text)
    }

    /** Exercise id -> note, for one session. */
    suspend fun exerciseNotes(sessionId: Long): Map<Long, String> =
        sessions.exerciseNotesFor(sessionId).associate { it.exerciseId to it.note }

    /** The exercise notes of the session behind a history row, by exercise name (the history rows only know names). */
    suspend fun exerciseNotesOfHistory(historyId: Long): Map<String, String> {
        val notes = sessions.getByLegacySession(historyId)?.let { exerciseNotes(it.id) }.orEmpty()
        if (notes.isEmpty()) return emptyMap()
        val names = exercisesById(notes.keys)
        return notes.mapNotNull { (id, text) -> names[id]?.name?.let { it to text } }.toMap()
    }

    suspend fun setHistoryPhoto(historyId: Long, uri: String?) {
        sessions.setHistoryPhoto(historyId, uri)
        sessions.getByLegacySession(historyId)?.let { sessions.setPhoto(it.id, uri) }
    }

    suspend fun sessionRows(sessionId: Long): List<SetRow> =
        SetTree.ordered(sessions.setsFor(sessionId).map { it.toRow() })

    // ---- history screens ----

    /** The History screens deleted their copy of a session. */
    suspend fun deleteByLegacySession(legacySessionId: Long) = sessions.deleteByLegacySession(legacySessionId)

    /** The History screens cleared one workout's history. */
    suspend fun deleteCompletedForWorkout(workoutId: Long) = sessions.deleteCompletedForWorkout(workoutId)

    // ---- history ----

    /** Rows of the most recent completed session of this workout (for the "Previous:" lines). */
    suspend fun previousSessionRows(workoutId: Long): List<SetRow> {
        if (workoutId == EMPTY_WORKOUT_ID) return emptyList()
        val last = sessions.lastCompletedForWorkout(workoutId) ?: return emptyList()
        return SetTree.ordered(sessions.setsFor(last.id).map { it.toRow() })
    }

    /**
     * Completed sessions containing the exercise (the latest of this workout, then the latest of
     * any workout), with only that exercise's sets. Feed to SuggestionEngine.findSource.
     */
    suspend fun suggestionHistory(exerciseId: Long, workoutId: Long, limitEach: Int = 10): List<SessionHistory> {
        val found = (sessions.completedWithExerciseForWorkout(exerciseId, workoutId, limitEach) +
            sessions.completedWithExercise(exerciseId, limitEach)).distinctBy { it.id }
        if (found.isEmpty()) return emptyList()
        val setsBySession = sessions.setsForExercise(exerciseId, found.map { it.id }).groupBy { it.sessionId }
        return found.mapNotNull { s ->
            val finished = s.finishedAt ?: return@mapNotNull null
            SessionHistory(
                workoutId = s.workoutId,
                finishedAt = finished,
                bodyweightKg = s.bodyweightKgSnapshot,
                sets = setsBySession[s.id].orEmpty().map { it.toRow().toEntry() }
            )
        }
    }

    // ---- legacy mirror ----

    /** One old-style exercise (with one set per row) for every distinct exercise in the template. */
    private suspend fun mirrorTemplate(workoutId: Long, rows: List<SetRow>) {
        val old = legacy ?: return
        if (old.getWorkoutWithExercises(workoutId) == null) return
        val used = SetTree.dropUnsetRows(rows)
        val byId = exercisesById(used.mapNotNull { it.exerciseId })
        old.deleteExercisesForWorkout(workoutId)
        used.groupBy { it.exerciseId }.entries.forEachIndexed { index, (exerciseId, list) ->
            val ex = byId[exerciseId] ?: return@forEachIndexed
            val mode = if (ex.type == ExerciseType.TIME_HELD) SetMode.TIME else SetMode.REPS
            val id = old.insertExercise(ExerciseEntity(workoutId = workoutId, name = ex.name, orderIndex = index))
            old.insertExerciseSets(
                list.mapIndexed { i, _ -> ExerciseSetEntity(exerciseId = id, mode = mode, orderIndex = i) }
            )
        }
    }

    /** Writes the finished session into the history tables and remembers the link; returns the history row id. */
    private suspend fun mirrorSession(session: LoggedSession): Long? {
        val old = legacy ?: return null
        val finishedAt = session.finishedAt ?: return null
        val workoutName = if (session.workoutId == EMPTY_WORKOUT_ID) FREESTYLE_NAME
        else old.getWorkoutWithExercises(session.workoutId)?.workout?.name ?: return null
        val rows = SetTree.ordered(sessions.setsFor(session.id).map { it.toRow() })
        val byId = exercisesById(rows.mapNotNull { it.exerciseId })
        val legacyId = old.insertSession(
            SessionEntity(
                workoutId = session.workoutId,
                workoutName = workoutName,
                startedAt = session.startedAt,
                finishedAt = finishedAt,
                photoUri = session.photoUri,
                notes = session.notes
            )
        )
        val logged = rows
            .filter { it.reps != null || it.durationSec != null }
            .mapNotNull { r ->
                val ex = byId[r.exerciseId] ?: return@mapNotNull null
                val timed = ex.type == ExerciseType.TIME_HELD
                LoggedSetEntity(
                    sessionId = legacyId,
                    exerciseName = ex.name,
                    mode = if (timed) SetMode.TIME else SetMode.REPS,
                    value = (if (timed) r.durationSec else r.reps) ?: 0,
                    weight = r.weightKg ?: 0.0,
                    rpe = r.rpe,
                    orderIndex = 0
                )
            }
            .mapIndexed { i, e -> e.copy(orderIndex = i) }
        if (logged.isNotEmpty()) old.insertLoggedSets(logged)
        sessions.setLegacySessionId(session.id, legacyId)
        return legacyId
    }
}
