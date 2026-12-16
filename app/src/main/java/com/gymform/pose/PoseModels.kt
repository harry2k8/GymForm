package com.gymform.pose

import com.gymform.exercise.PoseLandmarkIndices

/**
 * Single normalized 3D pose landmark with confidence [visibility] in [0f, 1f].
 */
data class PosePoint(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val visibility: Float = 1f
)

/**
 * Complete 33-landmark pose output for a single frame in upright normalized [0f, 1f] coordinates.
 */
data class PoseFrame(
    val timestampMs: Long,
    val landmarks: List<PosePoint>,
    val frameWidth: Int,
    val frameHeight: Int
)

/**
 * Standard MediaPipe BlazePose 33-landmark skeleton connections for overlay rendering.
 */
object PoseConnections {
    val bodyConnections: List<Pair<Int, Int>> = listOf(
        // Torso
        PoseLandmarkIndices.LEFT_SHOULDER to PoseLandmarkIndices.RIGHT_SHOULDER,
        PoseLandmarkIndices.LEFT_SHOULDER to PoseLandmarkIndices.LEFT_HIP,
        PoseLandmarkIndices.RIGHT_SHOULDER to PoseLandmarkIndices.RIGHT_HIP,
        PoseLandmarkIndices.LEFT_HIP to PoseLandmarkIndices.RIGHT_HIP,
        // Left arm
        PoseLandmarkIndices.LEFT_SHOULDER to PoseLandmarkIndices.LEFT_ELBOW,
        PoseLandmarkIndices.LEFT_ELBOW to PoseLandmarkIndices.LEFT_WRIST,
        // Right arm
        PoseLandmarkIndices.RIGHT_SHOULDER to PoseLandmarkIndices.RIGHT_ELBOW,
        PoseLandmarkIndices.RIGHT_ELBOW to PoseLandmarkIndices.RIGHT_WRIST,
        // Left leg
        PoseLandmarkIndices.LEFT_HIP to PoseLandmarkIndices.LEFT_KNEE,
        PoseLandmarkIndices.LEFT_KNEE to PoseLandmarkIndices.LEFT_ANKLE,
        PoseLandmarkIndices.LEFT_ANKLE to PoseLandmarkIndices.LEFT_HEEL,
        PoseLandmarkIndices.LEFT_ANKLE to PoseLandmarkIndices.LEFT_FOOT_INDEX,
        PoseLandmarkIndices.LEFT_HEEL to PoseLandmarkIndices.LEFT_FOOT_INDEX,
        // Right leg
        PoseLandmarkIndices.RIGHT_HIP to PoseLandmarkIndices.RIGHT_KNEE,
        PoseLandmarkIndices.RIGHT_KNEE to PoseLandmarkIndices.RIGHT_ANKLE,
        PoseLandmarkIndices.RIGHT_ANKLE to PoseLandmarkIndices.RIGHT_HEEL,
        PoseLandmarkIndices.RIGHT_ANKLE to PoseLandmarkIndices.RIGHT_FOOT_INDEX,
        PoseLandmarkIndices.RIGHT_HEEL to PoseLandmarkIndices.RIGHT_FOOT_INDEX,
        // Head reference
        PoseLandmarkIndices.NOSE to PoseLandmarkIndices.LEFT_EAR,
        PoseLandmarkIndices.NOSE to PoseLandmarkIndices.RIGHT_EAR
    )
}
