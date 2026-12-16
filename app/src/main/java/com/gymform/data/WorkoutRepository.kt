package com.gymform.data

import com.gymform.exercise.FormErrorEvent
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistence boundary for workouts, sets, weights, video paths, and form error statistics.
 */
interface WorkoutRepository {
    fun observeWorkoutsWithDetails(): Flow<List<WorkoutWithExercises>>
    fun observeWeeklyVolume(exerciseId: String): Flow<List<WeeklyVolumeRow>>
    fun observeMaxWeightOverTime(exerciseId: String): Flow<List<MaxWeightPointRow>>
    fun observeTopErrors(limit: Int = 10): Flow<List<TopErrorRow>>

    suspend fun saveCompletedSet(
        exerciseId: String,
        weightKg: Float,
        reps: Int,
        restSeconds: Long,
        videoPath: String?,
        errors: List<FormErrorEvent>,
        timestampMs: Long = System.currentTimeMillis(),
        note: String = ""
    ): Long

    suspend fun updateSetWeight(setLogId: Long, weightKg: Float)
    suspend fun updateSetVideoPath(setLogId: Long, videoPath: String)
    suspend fun deleteWorkout(workoutId: Long)
}

@Singleton
class RoomWorkoutRepository @Inject constructor(
    private val dao: WorkoutDao
) : WorkoutRepository {

    override fun observeWorkoutsWithDetails(): Flow<List<WorkoutWithExercises>> =
        dao.observeWorkoutsWithDetails()

    override fun observeWeeklyVolume(exerciseId: String): Flow<List<WeeklyVolumeRow>> =
        dao.observeWeeklyVolume(exerciseId)

    override fun observeMaxWeightOverTime(exerciseId: String): Flow<List<MaxWeightPointRow>> =
        dao.observeMaxWeightOverTime(exerciseId)

    override fun observeTopErrors(limit: Int): Flow<List<TopErrorRow>> =
        dao.observeTopErrors(limit)

    override suspend fun saveCompletedSet(
        exerciseId: String,
        weightKg: Float,
        reps: Int,
        restSeconds: Long,
        videoPath: String?,
        errors: List<FormErrorEvent>,
        timestampMs: Long,
        note: String
    ): Long {
        val (dayStart, dayEnd) = dayBounds(timestampMs)
        val existingWorkout = dao.findWorkoutInRange(dayStart, dayEnd)
        val workoutId = existingWorkout?.id ?: dao.insertWorkout(
            WorkoutEntity(date = timestampMs, note = note)
        )

        val existingExercise = dao.findExerciseLog(workoutId, exerciseId)
        val exerciseLogId = existingExercise?.id ?: dao.insertExerciseLog(
            ExerciseLogEntity(
                workoutId = workoutId,
                exerciseId = exerciseId,
                weightKg = weightKg
            )
        )

        val nextSetIndex = dao.getMaxSetIndex(exerciseLogId) + 1
        val setLogId = dao.insertSetLog(
            SetLogEntity(
                exerciseLogId = exerciseLogId,
                setIndex = nextSetIndex,
                reps = reps,
                weightKg = weightKg,
                restSeconds = restSeconds,
                videoPath = videoPath
            )
        )

        if (errors.isNotEmpty()) {
            dao.insertFormErrors(
                errors.map { err ->
                    FormErrorEntity(
                        setLogId = setLogId,
                        ruleId = err.ruleId,
                        timestampMs = err.timestampMs,
                        severity = err.severity.name
                    )
                }
            )
        }
        return setLogId
    }

    override suspend fun updateSetWeight(setLogId: Long, weightKg: Float) {
        dao.updateSetWeight(setLogId, weightKg.coerceAtLeast(0f))
    }

    override suspend fun updateSetVideoPath(setLogId: Long, videoPath: String) {
        dao.updateSetVideoPath(setLogId, videoPath)
    }

    override suspend fun deleteWorkout(workoutId: Long) {
        dao.deleteWorkout(workoutId)
    }

    private fun dayBounds(timestampMs: Long): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val end = cal.timeInMillis
        return start to end
    }
}
