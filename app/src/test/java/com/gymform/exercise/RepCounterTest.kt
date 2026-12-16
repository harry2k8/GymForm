package com.gymform.exercise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepCounterTest {

    private val repo = DefaultExerciseRepository()
    private val squat = repo.getExerciseById("squat")!!
    private val bench = repo.getExerciseById("bench_press")!!
    private val deadlift = repo.getExerciseById("deadlift")!!

    @Test
    fun squatCleanReps_countsExactRepsWithZeroError() {
        val counter = RepCounter(squat)
        var t = 0L

        repeat(5) {
            val sequence = listOf(172f, 150f, 125f, 105f, 90f, 108f, 140f, 166f)
            sequence.forEach { angle ->
                counter.onAngleSample(angle, t)
                t += 200L
            }
        }

        assertEquals(5, counter.currentRepsCount)
        assertEquals(90f, counter.currentReps.first().minAngleDeg, 0.01f)
    }

    @Test
    fun jitterAroundThresholds_doesNotOvercount() {
        val counter = RepCounter(squat)
        var t = 0L

        // Jitter around upThreshold (160°) -> must stay IDLE with 0 reps
        listOf(158f, 163f, 156f, 162f, 159f, 164f).forEach { angle ->
            counter.onAngleSample(angle, t)
            t += 150L
        }
        assertEquals(0, counter.currentRepsCount)

        // Jitter around downThreshold (110°) during one actual rep -> must count exactly 1 rep
        listOf(150f, 112f, 108f, 113f, 107f, 114f, 109f, 130f, 165f).forEach { angle ->
            counter.onAngleSample(angle, t)
            t += 200L
        }
        assertEquals(1, counter.currentRepsCount)
    }

    @Test
    fun tooFastRep_isDiscardedByMinRepDuration() {
        val counter = RepCounter(squat) // minRepDurationMs = 800
        counter.onAngleSample(170f, 0L)
        counter.onAngleSample(150f, 100L)
        counter.onAngleSample(100f, 200L)
        val event = counter.onAngleSample(168f, 450L)

        assertTrue(event is RepCounterEvent.RepDiscardedTooFast)
        assertEquals(0, counter.currentRepsCount)
    }

    @Test
    fun midRepStopAndPersonLeavingFrame_abandonsPartialRepAndCompletesSet() {
        val counter = RepCounter(squat, setInactivityTimeoutMs = 5_000L)
        // Complete 2 clean reps
        var t = 0L
        repeat(2) {
            listOf(170f, 140f, 100f, 140f, 165f).forEach { angle ->
                counter.onAngleSample(angle, t)
                t += 300L
            }
        }
        assertEquals(2, counter.currentRepsCount)

        // Start a 3rd rep, pause mid-rep at 105° and hold motionless, then leave frame (null)
        counter.onAngleSample(140f, t)
        counter.onAngleSample(105f, t + 300L)
        counter.onAngleSample(105f, t + 2_000L)
        val timeoutEvent = counter.onAngleSample(null, t + 6_000L)

        assertTrue(timeoutEvent is RepCounterEvent.SetCompleted)
        val completedSet = (timeoutEvent as RepCounterEvent.SetCompleted).set
        assertEquals(2, completedSet.reps.size)
        assertEquals(0, counter.currentRepsCount)
        assertEquals(RepPhaseState.IDLE, counter.state)
    }

    @Test
    fun multipleSets_calculatesRestTimeBetweenSets() {
        val counter = RepCounter(squat)
        // Set 1: 1 rep ending at 10_000ms
        counter.onAngleSample(150f, 8_500L)
        counter.onAngleSample(95f, 9_200L)
        counter.onAngleSample(168f, 10_000L)
        val set1 = counter.endCurrentSet(endedAtMs = 10_000L)!!
        assertEquals(0L, set1.restSecondsBeforeSet)

        // 35s rest -> Set 2 first rep begins at 45_000ms
        counter.onAngleSample(150f, 45_000L)
        counter.onAngleSample(98f, 45_700L)
        counter.onAngleSample(167f, 46_500L)
        val set2 = counter.endCurrentSet(endedAtMs = 46_500L)!!
        assertEquals(35L, set2.restSecondsBeforeSet)
    }

    @Test
    fun benchPressAndDeadliftConfigs_countRepsDrivenPurelyByConfig() {
        val benchCounter = RepCounter(bench) // down < 90, up > 155
        var t = 0L
        repeat(3) {
            listOf(165f, 130f, 85f, 125f, 160f).forEach { angle ->
                benchCounter.onAngleSample(angle, t)
                t += 250L
            }
        }
        assertEquals(3, benchCounter.currentRepsCount)

        val deadliftCounter = RepCounter(deadlift) // down < 110, up > 165
        t = 0L
        repeat(4) {
            listOf(172f, 140f, 100f, 140f, 169f).forEach { angle ->
                deadliftCounter.onAngleSample(angle, t)
                t += 300L
            }
        }
        assertEquals(4, deadliftCounter.currentRepsCount)
    }
}
