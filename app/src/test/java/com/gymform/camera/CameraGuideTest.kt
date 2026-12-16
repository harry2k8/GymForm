package com.gymform.camera

import com.gymform.exercise.DefaultExerciseRepository
import com.gymform.exercise.PoseLandmarkIndices
import com.gymform.exercise.ViewingAngle
import com.gymform.pose.PoseFrame
import com.gymform.pose.PosePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraGuideTest {

    private val guide = DefaultCameraGuide()
    private val repo = DefaultExerciseRepository()
    private val squatConfig = repo.getExerciseById("squat")!!
    private val benchConfig = repo.getExerciseById("bench_press")!!

    @Test
    fun computeAverageLuminance_handlesEmptyUnsignedAndPartialSlices() {
        assertEquals(0f, LuminanceAndTiltCalculator.computeAverageLuminance(ByteArray(0)), 0.01f)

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

    @Test
    fun evaluate_poseChecksValidateVisibilityFramingAndViewingAngle() {
        // Missing pose when requirePose = true
        val noPose = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(averageLuminance = 130f, deviceTiltDegrees = 3f, poseFrame = null, requirePose = true)
        )
        assertFalse(noPose.ok)
        assertTrue(noPose.messages.any { it.contains("Chưa thấy người") })

        // Valid side/diagonal squat pose
        val goodPose = buildFullSidePose()
        val goodResult = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(averageLuminance = 130f, deviceTiltDegrees = 3f, poseFrame = goodPose, requirePose = true)
        )
        assertTrue(goodResult.ok)
        assertEquals(ViewingAngle.SIDE, goodResult.estimatedViewingAngle)

        // Landmark too close to frame edge
        val edgeLandmarks = goodPose.landmarks.toMutableList()
        edgeLandmarks[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.5f, 0.98f, visibility = 0.9f)
        val edgeResult = guide.evaluate(
            squatConfig,
            CameraFrameEvaluationInput(
                averageLuminance = 130f,
                deviceTiltDegrees = 3f,
                poseFrame = goodPose.copy(landmarks = edgeLandmarks),
                requirePose = true
            )
        )
        assertFalse(edgeResult.ok)
        assertTrue(edgeResult.messages.any { it.contains("sát mép") })

        // Wrong viewing angle for Bench Press (expects SIDE, given FRONT wide shoulders)
        val frontPose = buildFrontPose()
        val angleMismatch = guide.evaluate(
            benchConfig,
            CameraFrameEvaluationInput(averageLuminance = 130f, deviceTiltDegrees = 3f, poseFrame = frontPose, requirePose = true)
        )
        assertFalse(angleMismatch.ok)
        assertEquals(ViewingAngle.FRONT, angleMismatch.estimatedViewingAngle)
        assertTrue(angleMismatch.messages.any { it.contains("Góc quay chưa phù hợp") })
    }

    private fun buildFullSidePose(): PoseFrame {
        val pts = MutableList(33) { PosePoint(0.5f, 0.5f, visibility = 0.9f) }
        pts[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.49f, 0.25f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.52f, 0.25f, visibility = 0.85f)
        pts[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.49f, 0.52f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.52f, 0.52f, visibility = 0.85f)
        pts[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.50f, 0.70f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.52f, 0.70f, visibility = 0.85f)
        pts[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.50f, 0.88f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.52f, 0.88f, visibility = 0.85f)
        return PoseFrame(0L, pts, 480, 640)
    }

    private fun buildFrontPose(): PoseFrame {
        val pts = MutableList(33) { PosePoint(0.5f, 0.5f, visibility = 0.9f) }
        pts[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.35f, 0.25f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.65f, 0.25f, visibility = 0.95f)
        pts[PoseLandmarkIndices.LEFT_ELBOW] = PosePoint(0.30f, 0.40f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_ELBOW] = PosePoint(0.70f, 0.40f, visibility = 0.95f)
        pts[PoseLandmarkIndices.LEFT_WRIST] = PosePoint(0.32f, 0.55f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_WRIST] = PosePoint(0.68f, 0.55f, visibility = 0.95f)
        pts[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.52f, visibility = 0.95f)
        pts[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.60f, 0.52f, visibility = 0.95f)
        return PoseFrame(0L, pts, 480, 640)
    }
}
