package com.gymform.pose

/**
 * Exponential Moving Average (EMA) smoother for 33-landmark pose sequences.
 * Reduces high-frequency jitter while preserving joint movement responsiveness.
 */
class Smoother(
    private val alpha: Float = DEFAULT_ALPHA,
    private val minVisibility: Float = DEFAULT_MIN_VISIBILITY
) {
    companion object {
        const val DEFAULT_ALPHA = 0.45f
        const val DEFAULT_MIN_VISIBILITY = 0.5f
    }

    init {
        require(alpha in 0.01f..1.0f) { "alpha must be in (0, 1]" }
    }

    private var previousLandmarks: MutableList<PosePoint>? = null

    fun smooth(frame: PoseFrame): PoseFrame {
        val prev = previousLandmarks
        if (prev == null || prev.size != frame.landmarks.size) {
            previousLandmarks = frame.landmarks.toMutableList()
            return frame
        }

        val smoothed = frame.landmarks.mapIndexed { index, current ->
            val last = prev[index]
            val result = if (current.visibility < minVisibility) {
                // Keep coordinates uncorrupted when confidence is low, updating visibility directly
                last.copy(visibility = current.visibility)
            } else if (last.visibility < minVisibility) {
                // Re-acquire immediately after occlusion without dragging from stale location
                current
            } else {
                PosePoint(
                    x = alpha * current.x + (1f - alpha) * last.x,
                    y = alpha * current.y + (1f - alpha) * last.y,
                    z = alpha * current.z + (1f - alpha) * last.z,
                    visibility = current.visibility
                )
            }
            prev[index] = result
            result
        }

        return frame.copy(landmarks = smoothed)
    }

    fun reset() {
        previousLandmarks = null
    }
}
