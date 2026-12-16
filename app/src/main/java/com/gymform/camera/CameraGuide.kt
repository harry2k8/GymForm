package com.gymform.camera

import com.gymform.exercise.ExerciseConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Evaluation result for camera placement, lighting, and pose framing.
 */
data class GuideState(
    val ok: Boolean,
    val messages: List<String>,
    val averageLuminance: Float = 0f,
    val deviceTiltDegrees: Float = 0f
)

/**
 * Frame-level inputs evaluated by [CameraGuide].
 */
data class CameraFrameEvaluationInput(
    val averageLuminance: Float,
    val deviceTiltDegrees: Float
)

/**
 * Evaluates whether the camera setup is ready for recording and form analysis.
 */
interface CameraGuide {
    fun evaluate(config: ExerciseConfig, input: CameraFrameEvaluationInput): GuideState
}

/**
 * Pure Kotlin helpers for computing Y-plane luminance and accelerometer device tilt.
 */
object LuminanceAndTiltCalculator {
    const val MIN_ACCEPTABLE_LUMINANCE = 55f
    const val MAX_ACCEPTABLE_LUMINANCE = 240f
    const val MAX_TILT_DEGREES = 20f

    /**
     * Computes average luminance [0f, 255f] from a Y-plane byte buffer.
     * Uses [sampleStep] to keep per-frame overhead negligible.
     */
    fun computeAverageLuminance(
        yPlaneBytes: ByteArray,
        activeLength: Int = yPlaneBytes.size,
        sampleStep: Int = 8
    ): Float {
        val length = activeLength.coerceAtMost(yPlaneBytes.size)
        if (length <= 0) return 0f
        val step = sampleStep.coerceAtLeast(1)
        var sum = 0L
        var count = 0
        var index = 0
        while (index < length) {
            sum += (yPlaneBytes[index].toInt() and 0xFF)
            count++
            index += step
        }
        return if (count == 0) 0f else sum.toFloat() / count.toFloat()
    }

    /**
     * Estimates lateral roll tilt in degrees from upright (0 deg = upright portrait).
     */
    fun computeUprightTiltDegrees(ax: Float, ay: Float, az: Float): Float {
        val norm = sqrt(ax * ax + ay * ay + az * az)
        if (norm < 1f) return 0f
        val angleRad = atan2(abs(ax).toDouble(), abs(ay).toDouble())
        return Math.toDegrees(angleRad).toFloat()
    }
}

/**
 * GĐ1 CameraGuide implementation checking lighting and device tilt.
 * Pose landmark framing and viewing-angle checks are plugged in at GĐ2.
 */
@Singleton
class DefaultCameraGuide @Inject constructor() : CameraGuide {

    override fun evaluate(
        config: ExerciseConfig,
        input: CameraFrameEvaluationInput
    ): GuideState {
        val issues = mutableListOf<String>()

        if (input.averageLuminance < LuminanceAndTiltCalculator.MIN_ACCEPTABLE_LUMINANCE) {
            issues.add("Ánh sáng yếu — hãy bật thêm đèn hoặc quay ở nơi sáng hơn")
        } else if (input.averageLuminance > LuminanceAndTiltCalculator.MAX_ACCEPTABLE_LUMINANCE) {
            issues.add("Hình ảnh quá chói — tránh hướng camera thẳng vào đèn/nắng")
        }

        if (input.deviceTiltDegrees > LuminanceAndTiltCalculator.MAX_TILT_DEGREES) {
            issues.add("Máy bị nghiêng ${input.deviceTiltDegrees.toInt()}° — giữ máy thẳng đứng (${config.cameraAngle.heightDescription.lowercase()})")
        }

        return GuideState(
            ok = issues.isEmpty(),
            messages = issues,
            averageLuminance = input.averageLuminance,
            deviceTiltDegrees = input.deviceTiltDegrees
        )
    }
}
