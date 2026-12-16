package com.gymform.data

import com.gymform.exercise.FormErrorEvent
import com.gymform.exercise.Severity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomWorkoutRepositoryTest {

    private val dao: WorkoutDao = mockk(relaxed = true)
    private val repository = RoomWorkoutRepository(dao)

    @Test
    fun saveCompletedSet_createsWorkoutAndExerciseLogWhenNoneExistForDay() = runTest {
        coEvery { dao.findWorkoutInRange(any(), any()) } returns null
        coEvery { dao.insertWorkout(any()) } returns 10L
        coEvery { dao.findExerciseLog(10L, "squat") } returns null
        coEvery { dao.insertExerciseLog(any()) } returns 20L
        coEvery { dao.getMaxSetIndex(20L) } returns 0
        coEvery { dao.insertSetLog(any()) } returns 30L

        val errors = listOf(
            FormErrorEvent(
                ruleId = "squat_knee_valgus",
                ruleName = "Gối chụm vào trong",
                severity = Severity.HIGH,
                timestampMs = 1500L,
                repIndex = 1,
                fixTip = "Đẩy gối ra ngoài",
                drills = listOf("Banded Squat")
            )
        )

        val setId = repository.saveCompletedSet(
            exerciseId = "squat",
            weightKg = 80f,
            reps = 5,
            restSeconds = 90L,
            videoPath = "/data/user/0/com.gymform/files/videos/squat.mp4",
            errors = errors,
            timestampMs = 1_700_000_000_000L
        )

        assertEquals(30L, setId)
        val setSlot = slot<SetLogEntity>()
        coVerify { dao.insertSetLog(capture(setSlot)) }
        assertEquals(1, setSlot.captured.setIndex)
        assertEquals(5, setSlot.captured.reps)
        assertEquals(80f, setSlot.captured.weightKg, 0.01f)
        assertEquals(90L, setSlot.captured.restSeconds)

        val errSlot = slot<List<FormErrorEntity>>()
        coVerify { dao.insertFormErrors(capture(errSlot)) }
        assertEquals(1, errSlot.captured.size)
        assertEquals("squat_knee_valgus", errSlot.captured.first().ruleId)
        assertEquals("HIGH", errSlot.captured.first().severity)
    }

    @Test
    fun saveCompletedSet_reusesExistingSameDayWorkoutAndIncrementsSetIndex() = runTest {
        coEvery { dao.findWorkoutInRange(any(), any()) } returns WorkoutEntity(id = 5L, date = 1_700_000_000_000L)
        coEvery { dao.findExerciseLog(5L, "bench_press") } returns ExerciseLogEntity(id = 12L, workoutId = 5L, exerciseId = "bench_press", weightKg = 60f)
        coEvery { dao.getMaxSetIndex(12L) } returns 2
        coEvery { dao.insertSetLog(any()) } returns 44L

        val setId = repository.saveCompletedSet(
            exerciseId = "bench_press",
            weightKg = 65f,
            reps = 8,
            restSeconds = 60L,
            videoPath = null,
            errors = emptyList(),
            timestampMs = 1_700_000_100_000L
        )

        assertEquals(44L, setId)
        coVerify(exactly = 0) { dao.insertWorkout(any()) }
        coVerify(exactly = 0) { dao.insertExerciseLog(any()) }
        val setSlot = slot<SetLogEntity>()
        coVerify { dao.insertSetLog(capture(setSlot)) }
        assertEquals(3, setSlot.captured.setIndex)
    }

    @Test
    fun updateSetWeight_clampsNegativeValuesToZero() = runTest {
        repository.updateSetWeight(7L, -10f)
        coVerify { dao.updateSetWeight(7L, 0f) }

        repository.updateSetWeight(7L, 100f)
        coVerify { dao.updateSetWeight(7L, 100f) }
    }
}
