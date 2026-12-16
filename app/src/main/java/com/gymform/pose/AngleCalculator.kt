package com.gymform.pose

import com.gymform.exercise.LandmarkTriplet
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Pure geometric utilities for computing joint angles, segment inclinations, and distances
 * from normalized pose landmarks.
 */
object AngleCalculator {

    const val DEFAULT_MIN_VISIBILITY = 0.5f

    /**
     * Returns the interior angle at vertex [b] formed by segments (b->a) and (b->c) in [0f, 180f].
     * Returns null if either vector has near-zero length.
     */
    fun angleDegreesOrNull(a: PosePoint, b: PosePoint, c: PosePoint): Float? {
        val v1x = a.x - b.x
        val v1y = a.y - b.y
        val v2x = c.x - b.x
        val v2y = c.y - b.y

        val mag1 = sqrt(v1x * v1x + v1y * v1y)
        val mag2 = sqrt(v2x * v2x + v2y * v2y)
        if (mag1 < 1e-5f || mag2 < 1e-5f) return null

        val cosTheta = ((v1x * v2x + v1y * v2y) / (mag1 * mag2)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cosTheta.toDouble())).toFloat()
    }

    /**
     * Convenience wrapper returning 0f when geometry is degenerate.
     */
    fun angleDegrees(a: PosePoint, b: PosePoint, c: PosePoint): Float =
        angleDegreesOrNull(a, b, c) ?: 0f

    /**
     * Computes angle in degrees between segment (bottom -> top) and upright vertical (0, -1).
     * 0° means strictly upright; 90° means horizontal.
     */
    fun verticalDeviationDegrees(top: PosePoint, bottom: PosePoint): Float {
        val dx = top.x - bottom.x
        val dy = top.y - bottom.y
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 1e-5f) return 0f
        // Upright vector in image coordinates (y increases downward) is (0, -1)
        val cosTheta = ((-dy) / len).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cosTheta.toDouble())).toFloat()
    }

    fun horizontalDistance(a: PosePoint, b: PosePoint): Float = abs(a.x - b.x)

    fun euclideanDistance(a: PosePoint, b: PosePoint): Float =
        hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    /**
     * Evaluates a triplet angle from [landmarks] if all 3 landmarks satisfy [minVisibility].
     */
    fun tripletAngleOrNull(
        landmarks: List<PosePoint>,
        triplet: LandmarkTriplet,
        minVisibility: Float = DEFAULT_MIN_VISIBILITY
    ): Float? {
        val a = landmarks.getOrNull(triplet.a) ?: return null
        val b = landmarks.getOrNull(triplet.b) ?: return null
        val c = landmarks.getOrNull(triplet.c) ?: return null
        if (a.visibility < minVisibility || b.visibility < minVisibility || c.visibility < minVisibility) {
            return null
        }
        return angleDegreesOrNull(a, b, c)
    }

    /**
     * Picks the side (primary or secondary) whose landmarks are visible with higher minimum confidence.
     */
    fun selectBestTripletAngle(
        landmarks: List<PosePoint>,
        primary: LandmarkTriplet,
        secondary: LandmarkTriplet? = null,
        minVisibility: Float = DEFAULT_MIN_VISIBILITY
    ): Float? {
        val pMinVis = minTripletVisibility(landmarks, primary)
        val sMinVis = secondary?.let { minTripletVisibility(landmarks, it) } ?: -1f

        val chosen = when {
            pMinVis >= minVisibility && sMinVis >= minVisibility ->
                if (pMinVis >= sMinVis) primary else secondary!!
            pMinVis >= minVisibility -> primary
            sMinVis >= minVisibility && secondary != null -> secondary
            else -> return null
        }
        return tripletAngleOrNull(landmarks, chosen, minVisibility)
    }

    /**
     * Selects the landmark with higher visibility between [primaryIndex] and [altIndex].
     */
    fun selectBestPoint(
        landmarks: List<PosePoint>,
        primaryIndex: Int,
        altIndex: Int? = null,
        minVisibility: Float = DEFAULT_MIN_VISIBILITY
    ): PosePoint? {
        val p = landmarks.getOrNull(primaryIndex)?.takeIf { it.visibility >= minVisibility }
        val s = altIndex?.let { landmarks.getOrNull(it)?.takeIf { pt -> pt.visibility >= minVisibility } }
        return when {
            p != null && s != null -> if (p.visibility >= s.visibility) p else s
            p != null -> p
            else -> s
        }
    }

    private fun minTripletVisibility(landmarks: List<PosePoint>, triplet: LandmarkTriplet): Float {
        val a = landmarks.getOrNull(triplet.a) ?: return -1f
        val b = landmarks.getOrNull(triplet.b) ?: return -1f
        val c = landmarks.getOrNull(triplet.c) ?: return -1f
        return minOf(a.visibility, b.visibility, c.visibility)
    }
}
