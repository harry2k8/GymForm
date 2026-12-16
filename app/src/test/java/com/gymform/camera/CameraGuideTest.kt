package com.gymform.camera

import com.gymform.exercise.DefaultExerciseRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraGuideTest {

    private val guide = DefaultCameraGuide()
    private val squatConfig = DefaultExerciseRepository().getExerciseById("squat")!!

    @Test
    fun computeAverageLuminance_handlesEmptyUnsignedAndPartialSlices() {
        assertEquals(0f, LuminanceAndTiltCalculator.computeAverageLuminance(ByteArray(0)), 0.01f)

        // Byte 200.toByte() is negative if treated as signed; must be unsigned 200
        val brightBytes = ByteArray(16) { 200.toByte() }
        assertEquals(200f, LuminanceAndTiltCalculator.computeAverageLuminance(brightBytes, sampleStep = 1), 0.01f)

        val mixed = ByteArray(10) { i -> if (i < 4) 100.toByte() else 250.toByte() }
        assertEquals(
            100f,
            LuminanceAndTiltCalculator.computeAverageLuminance(mixed, activeLength = 4, sampleStep = 1),
            0.01f
        )
    }

    @Test
    fun computeUprightTiltDegrees_detectsUprightAndTiltedOrientations() {
        assertEquals(0f, LuminanceAndTiltCalculator.computeUprightTiltDegrees(0f, 9.81f, 0f), 0.1f)
        assertEquals(45f, LuminanceAndTiltCalculator.computeUprightTiltDegrees(7f, 7f, 0f), 0.5f)
        assertEquals(0f, LuminanceAndTiltCalculator.computeUprightTiltDegrees(0f, 0f, 0f), 0.01f)
    }

    @Test
    fun evaluate_flagsLowLightGlareAndTiltAndPassesOptimalConditions() {
        val dark = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(averageLuminance = 25f, deviceTiltDegrees = 2f)
        )
        assertFalse(dark.ok)
        assertTrue(dark.messages.any { it.contains("Ánh sáng yếu") })

        val glare = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(averageLuminance = 250f, deviceTiltDegrees = 2f)
        )
        assertFalse(glare.ok)
        assertTrue(glare.messages.any { it.contains("quá chói") })

        val tilted = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(averageLuminance = 130f, deviceTiltDegrees = 30f)
        )
        assertFalse(tilted.ok)
        assertTrue(tilted.messages.any { it.contains("nghiêng") })

        val optimal = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(averageLuminance = 130f, deviceTiltDegrees = 5f)
        )
        assertTrue(optimal.ok)
        assertTrue(optimal.messages.isEmpty())
    }
}
