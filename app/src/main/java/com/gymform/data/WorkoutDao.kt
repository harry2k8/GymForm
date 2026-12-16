package com.gymform.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {

    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Insert
    suspend fun insertExerciseLog(exerciseLog: ExerciseLogEntity): Long

    @Insert
    suspend fun insertSetLog(setLog: SetLogEntity): Long

    @Insert
    suspend fun insertFormErrors(errors: List<FormErrorEntity>)

    @Query("SELECT * FROM workouts WHERE date >= :startOfDayMs AND date <= :endOfDayMs ORDER BY date DESC LIMIT 1")
    suspend fun findWorkoutInRange(startOfDayMs: Long, endOfDayMs: Long): WorkoutEntity?

    @Query("SELECT * FROM exercise_logs WHERE workoutId = :workoutId AND exerciseId = :exerciseId LIMIT 1")
    suspend fun findExerciseLog(workoutId: Long, exerciseId: String): ExerciseLogEntity?

    @Query("SELECT COALESCE(MAX(setIndex), 0) FROM set_logs WHERE exerciseLogId = :exerciseLogId")
    suspend fun getMaxSetIndex(exerciseLogId: Long): Int

    @Query("UPDATE set_logs SET weightKg = :weightKg WHERE id = :setLogId")
    suspend fun updateSetWeight(setLogId: Long, weightKg: Float)

    @Query("UPDATE set_logs SET videoPath = :videoPath WHERE id = :setLogId")
    suspend fun updateSetVideoPath(setLogId: Long, videoPath: String)

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    suspend fun deleteWorkout(workoutId: Long)

    @Transaction
    @Query("SELECT * FROM workouts ORDER BY date DESC")
    fun observeWorkoutsWithDetails(): Flow<List<WorkoutWithExercises>>

    @Query(
        """
        SELECT strftime('%Y-W%W', w.date / 1000, 'unixepoch', 'localtime') AS weekLabel,
               COALESCE(SUM(s.reps * s.weightKg), 0.0) AS totalVolumeKg,
               COALESCE(SUM(s.reps), 0) AS totalReps
        FROM set_logs s
        INNER JOIN exercise_logs e ON s.exerciseLogId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseId = :exerciseId
        GROUP BY weekLabel
        ORDER BY weekLabel DESC
        LIMIT 8
        """
    )
    fun observeWeeklyVolume(exerciseId: String): Flow<List<WeeklyVolumeRow>>

    @Query(
        """
        SELECT w.date AS workoutDate,
               MAX(s.weightKg) AS maxWeightKg
        FROM set_logs s
        INNER JOIN exercise_logs e ON s.exerciseLogId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseId = :exerciseId
        GROUP BY w.id
        ORDER BY w.date ASC
        """
    )
    fun observeMaxWeightOverTime(exerciseId: String): Flow<List<MaxWeightPointRow>>

    @Query(
        """
        SELECT ruleId AS ruleId,
               severity AS severity,
               COUNT(*) AS occurrenceCount
        FROM form_errors
        GROUP BY ruleId
        ORDER BY occurrenceCount DESC
        LIMIT :limit
        """
    )
    fun observeTopErrors(limit: Int = 10): Flow<List<TopErrorRow>>
}
