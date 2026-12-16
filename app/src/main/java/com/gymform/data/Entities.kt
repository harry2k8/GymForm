package com.gymform.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: Long,
    val note: String = ""
)

@Entity(
    tableName = "exercise_logs",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workoutId"), Index("exerciseId")]
)
data class ExerciseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val workoutId: Long,
    val exerciseId: String,
    val weightKg: Float
)

@Entity(
    tableName = "set_logs",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseLogEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseLogId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("exerciseLogId")]
)
data class SetLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val exerciseLogId: Long,
    val setIndex: Int,
    val reps: Int,
    val weightKg: Float,
    val restSeconds: Long,
    val videoPath: String? = null
)

@Entity(
    tableName = "form_errors",
    foreignKeys = [
        ForeignKey(
            entity = SetLogEntity::class,
            parentColumns = ["id"],
            childColumns = ["setLogId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("setLogId"), Index("ruleId")]
)
data class FormErrorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val setLogId: Long,
    val ruleId: String,
    val timestampMs: Long,
    val severity: String
)

data class SetLogWithErrors(
    @Embedded val setLog: SetLogEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "setLogId"
    )
    val errors: List<FormErrorEntity>
)

data class ExerciseLogWithSets(
    @Embedded val exerciseLog: ExerciseLogEntity,
    @Relation(
        entity = SetLogEntity::class,
        parentColumn = "id",
        entityColumn = "exerciseLogId"
    )
    val sets: List<SetLogWithErrors>
)

data class WorkoutWithExercises(
    @Embedded val workout: WorkoutEntity,
    @Relation(
        entity = ExerciseLogEntity::class,
        parentColumn = "id",
        entityColumn = "workoutId"
    )
    val exercises: List<ExerciseLogWithSets>
)

data class WeeklyVolumeRow(
    val weekLabel: String,
    val totalVolumeKg: Float,
    val totalReps: Int
)

data class MaxWeightPointRow(
    val workoutDate: Long,
    val maxWeightKg: Float
)

data class TopErrorRow(
    val ruleId: String,
    val severity: String,
    val occurrenceCount: Int
)
