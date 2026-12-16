package com.gymform.pose

import org.junit.Assert.assertEquals
import org.junit.Test

class SmootherTest {

    @Test
    fun smooth_appliesEmaAndHandlesOcclusionAndReset() {
        val smoother = Smoother(alpha = 0.5f, minVisibility = 0.5f)

        val f1 = PoseFrame(
            timestampMs = 0L,
            landmarks = listOf(PosePoint(0.2f, 0.2f, 0f, visibility = 0.9f)),
            frameWidth = 480,
            frameHeight = 640
        )
        val out1 = smoother.smooth(f1)
        assertEquals(0.2f, out1.landmarks[0].x, 0.001f)

        val f2 = f1.copy(
            timestampMs = 33L,
            landmarks = listOf(PosePoint(0.6f, 0.4f, 0f, visibility = 0.9f))
        )
        val out2 = smoother.smooth(f2)
        // 0.5 * 0.6 + 0.5 * 0.2 = 0.4
        assertEquals(0.4f, out2.landmarks[0].x, 0.001f)
        assertEquals(0.3f, out2.landmarks[0].y, 0.001f)

        // Low visibility should hold previous coordinates
        val f3 = f1.copy(
            timestampMs = 66L,
            landmarks = listOf(PosePoint(0.99f, 0.99f, 0f, visibility = 0.2f))
        )
        val out3 = smoother.smooth(f3)
        assertEquals(0.4f, out3.landmarks[0].x, 0.001f)
        assertEquals(0.2f, out3.landmarks[0].visibility, 0.001f)

        // Re-acquire after occlusion should snap to new coordinate cleanly
        val f4 = f1.copy(
            timestampMs = 99L,
            landmarks = listOf(PosePoint(0.8f, 0.8f, 0f, visibility = 0.95f))
        )
        val out4 = smoother.smooth(f4)
        assertEquals(0.8f, out4.landmarks[0].x, 0.001f)

        // Reset clears history
        smoother.reset()
        val f5 = f1.copy(
            timestampMs = 132L,
            landmarks = listOf(PosePoint(0.1f, 0.1f, 0f, visibility = 0.9f))
        )
        assertEquals(0.1f, smoother.smooth(f5).landmarks[0].x, 0.001f)
    }
}
