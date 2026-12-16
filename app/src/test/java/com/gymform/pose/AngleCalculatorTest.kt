package com.gymform.pose

import com.gymform.exercise.LandmarkTriplet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AngleCalculatorTest {

    @Test
    fun angleDegrees_calculatesRightStraightAndZeroAngles() {
        val right = AngleCalculator.angleDegrees(
            a = PosePoint(0f, 1f),
            b = PosePoint(0f, 0f),
            c = PosePoint(1f, 0f)
        )
        assertEquals(90f, right, 0.01f)

        val straight = AngleCalculator.angleDegrees(
            a = PosePoint(0f, 0f),
            b = PosePoint(0f, 0.5f),
            c = PosePoint(0f, 1f)
        )
        assertEquals(180f, straight, 0.01f)

        val folded = AngleCalculator.angleDegrees(
            a = PosePoint(1f, 0f),
            b = PosePoint(0f, 0f),
            c = PosePoint(1f, 0f)
        )
        assertEquals(0f, folded, 0.01f)
    }

    @Test
    fun angleDegreesOrNull_returnsNullForDegenerateSegments() {
        val samePoint = PosePoint(0.5f, 0.5f)
        assertNull(AngleCalculator.angleDegreesOrNull(samePoint, samePoint, PosePoint(1f, 0.5f)))
    }

    @Test
    fun verticalDeviationDegrees_measuresTorsoForwardLean() {
        // Upright: shoulder above hip (smaller y)
        val upright = AngleCalculator.verticalDeviationDegrees(
            top = PosePoint(0.5f, 0.2f),
            bottom = PosePoint(0.5f, 0.6f)
        )
        assertEquals(0f, upright, 0.01f)

        // 45° forward lean
        val lean45 = AngleCalculator.verticalDeviationDegrees(
            top = PosePoint(0.7f, 0.4f),
            bottom = PosePoint(0.5f, 0.6f)
        )
        assertEquals(45f, lean45, 0.1f)

        // Horizontal torso (90°)
        val horizontal = AngleCalculator.verticalDeviationDegrees(
            top = PosePoint(0.8f, 0.6f),
            bottom = PosePoint(0.5f, 0.6f)
        )
        assertEquals(90f, horizontal, 0.01f)
    }

    @Test
    fun selectBestTripletAngle_respectsVisibilityThresholdAndPicksVisibleSide() {
        val landmarks = MutableList(33) { PosePoint(0f, 0f, visibility = 0f) }
        // Left knee occluded (visibility = 0.2)
        landmarks[23] = PosePoint(0.5f, 0.5f, visibility = 0.9f)
        landmarks[25] = PosePoint(0.5f, 0.7f, visibility = 0.2f)
        landmarks[27] = PosePoint(0.5f, 0.9f, visibility = 0.9f)
        // Right knee visible at 90 degrees
        landmarks[24] = PosePoint(0.5f, 0.5f, visibility = 0.85f)
        landmarks[26] = PosePoint(0.7f, 0.5f, visibility = 0.85f)
        landmarks[28] = PosePoint(0.7f, 0.7f, visibility = 0.85f)

        val left = LandmarkTriplet(23, 25, 27)
        val right = LandmarkTriplet(24, 26, 28)

        assertNull(AngleCalculator.tripletAngleOrNull(landmarks, left))
        val angle = AngleCalculator.selectBestTripletAngle(landmarks, left, right)
        assertNotNull(angle)
        assertEquals(90f, angle!!, 0.01f)
    }
}
