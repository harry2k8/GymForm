package com.gymform.exercise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseRepositoryTest {

    private val repository: ExerciseRepository = DefaultExerciseRepository()

    @Test
    fun getExercises_returnsSquatBenchDeadliftWithCompleteDataDrivenSpecs() {
        val exercises = repository.getExercises()
        assertEquals(3, exercises.size)
        assertEquals(listOf("squat", "bench_press", "deadlift"), exercises.map { it.id })

        exercises.forEach { config ->
            assertTrue("${config.id} name blank", config.name.isNotBlank())
            assertTrue("${config.id} requiredLandmarks empty", config.cameraAngle.requiredLandmarks.isNotEmpty())
            assertTrue(
                "${config.id} invalid rep hysteresis",
                config.repSignal.downThresholdDeg < config.repSignal.upThresholdDeg
            )
            assertTrue("${config.id} minRepDurationMs <= 0", config.repSignal.minRepDurationMs > 0L)
            assertTrue("${config.id} rules empty", config.rules.isNotEmpty())
            config.rules.forEach { rule ->
                assertTrue("${rule.id} fixTip blank", rule.fixTip.isNotBlank())
                assertTrue("${rule.id} drills empty", rule.drills.isNotEmpty())
            }
        }
    }

    @Test
    fun getExerciseById_returnsMatchingConfigOrNull() {
        val squat = repository.getExerciseById("squat")
        assertNotNull(squat)
        assertEquals(5, squat!!.rules.size)
        assertEquals(110f, squat.repSignal.downThresholdDeg)
        assertEquals(160f, squat.repSignal.upThresholdDeg)

        val bench = repository.getExerciseById("bench_press")
        assertNotNull(bench)
        assertEquals(4, bench!!.rules.size)

        val deadlift = repository.getExerciseById("deadlift")
        assertNotNull(deadlift)
        assertEquals(4, deadlift!!.rules.size)

        assertNull(repository.getExerciseById("unknown_exercise"))
    }

    @Test
    fun highSeveritySafetyRulesArePresent() {
        val squatHigh = repository.getExerciseById("squat")!!.rules
            .filter { it.severity == Severity.HIGH }
            .map { it.id }
        assertTrue(squatHigh.contains("squat_knee_valgus"))

        val benchHigh = repository.getExerciseById("bench_press")!!.rules
            .filter { it.severity == Severity.HIGH }
            .map { it.id }
        assertTrue(benchHigh.contains("bench_elbow_flare"))

        val deadliftHigh = repository.getExerciseById("deadlift")!!.rules
            .filter { it.severity == Severity.HIGH }
            .map { it.id }
        assertTrue(deadliftHigh.contains("deadlift_rounded_back"))
    }
}
