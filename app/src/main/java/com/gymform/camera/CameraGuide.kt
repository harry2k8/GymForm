package com.gymform.camera

import com.gymform.exercise.ExerciseConfig
import com.gymform.exercise.PoseLandmarkIndices
import com.gymform.exercise.ViewingAngle
import com.gymform.pose.AngleCalculator
import com.gymform.pose.PoseFrame
import com.gymform.pose.PosePoint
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
    val deviceTiltDegrees: Float = 0f,
    val estimatedViewingAngle: ViewingAngle? = null
)

/**
 * Frame-level inputs evaluated by [CameraGuide].
 */
data class CameraFrameEvaluationInput(
    val averageLuminance: Float,
    val deviceTiltDegrees: Float,
    val poseFrame: PoseFrame? = null,
    val requirePose: Boolean = false
)

/**
 * Evaluates whether the camera setup is ready for recording and form analysis.
 */
interface CameraGuide {
    fun evaluate(config: ExerciseConfig, input: CameraFrameEvaluationInput): GuideState
}

/**
 * Pure Kotlin helpers for computing Y-plane luminance, accelerometer device tilt,
 * and pose-based viewing angle estimation.
 */
object LuminanceAndTiltCalculator {
    const val MIN_ACCEPTABLE_LUMINANCE = 55f
    const val MAX_ACCEPTABLE_LUMINANCE = 240f
    const val MAX_TILT_DEGREES = 20f
    const val MIN_LANDMARK_VISIBILITY = 0.5f
    const val FRAME_MARGIN_MIN = 0.04f
    const val FRAME_MARGIN_MAX = 0.96f

    /**
     * Computes average luminance [0f, 255f] from a Y-plane byte buffer.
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

    /**
     * Estimates camera viewing angle from shoulder-width to torso-length ratio.
     */
    fun estimateViewingAngle(landmarks: List<PosePoint>): ViewingAngle? {
        val ls = landmarks.getOrNull(PoseLandmarkIndices.LEFT_SHOULDER) ?: return null
        val rs = landmarks.getOrNull(PoseLandmarkIndices.RIGHT_SHOULDER) ?: return null
        val lh = landmarks.getOrNull(PoseLandmarkIndices.LEFT_HIP) ?: return null
        val rh = landmarks.getOrNull(PoseLandmarkIndices.RIGHT_HIP) ?: return null
        if (minOf(ls.visibility, rs.visibility, lh.visibility, rh.visibility) < MIN_LANDMARK_VISIBILITY) {
            return null
        }

        val midShoulder = PosePoint((ls.x + rs.x) / 2f, (ls.y + rs.y) / 2f)
        val midHip = PosePoint((lh.x + rh.x) / 2f, (lh.y + rh.y) / 2f)
        val torsoLength = AngleCalculator.euclideanDistance(midShoulder, midHip)
        if (torsoLength < 1e-4f) return null

        val shoulderWidth = AngleCalculator.euclideanDistance(ls, rs)
        val ratio = shoulderWidth / torsoLength
        return when {
            ratio <= 0.30f -> ViewingAngle.SIDE
            ratio <= 0.58f -> ViewingAngle.DIAGONAL_45
            else -> ViewingAngle.FRONT
        }
    }

    fun isViewingAngleAcceptable(expected: ViewingAngle, actual: ViewingAngle): Boolean =
        when (expected) {
            ViewingAngle.SIDE -> actual == ViewingAngle.SIDE
            ViewingAngle.DIAGONAL_45 -> actual == ViewingAngle.DIAGONAL_45
            ViewingAngle.SIDE_OR_DIAGONAL ->
                actual == ViewingAngle.SIDE || actual == ViewingAngle.DIAGONAL_45
            ViewingAngle.FRONT -> actual == ViewingAngle.FRONT
        }
}

/**
 * Evaluates lighting, device tilt, required landmark visibility >= 0.5,
 * framing margins, and estimated viewing angle from [ExerciseConfig.cameraAngle].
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

        var estimatedAngle: ViewingAngle? = null
        val pose = input.poseFrame
        if (pose == null) {
            if (input.requirePose) {
                issues.add("Chưa thấy người trong khung hình — ${config.cameraAngle.framingHint.lowercase()}")
            }
        } else {
            val landmarks = pose.landmarks
            val required = config.cameraAngle.requiredLandmarks
            val missingCount = required.count { idx ->
                (landmarks.getOrNull(idx)?.visibility ?: 0f) < LuminanceAndTiltCalculator.MIN_LANDMARK_VISIBILITY
            }
            if (missingCount > 0) {
                issues.add("Chưa thấy đủ các khớp bắt buộc ($missingCount khớp bị khuất) — lùi ra xa hoặc chỉnh lại góc máy")
            }

            val nearEdge = required.any { idx ->
                val pt = landmarks.getOrNull(idx) ?: return@any false
                if (pt.visibility < LuminanceAndTiltCalculator.MIN_LANDMARK_VISIBILITY) return@any false
                pt.x < LuminanceAndTiltCalculator.FRAME_MARGIN_MIN ||
                    pt.x > LuminanceAndTiltCalculator.FRAME_MARGIN_MAX ||
                    pt.y < LuminanceAndTiltCalculator.FRAME_MARGIN_MIN ||
                    pt.y > LuminanceAndTiltCalculator.FRAME_MARGIN_MAX
            }
            if (nearEdge) {
                issues.add("Cơ thể quá sát mép khung — hãy lùi ra xa hơn")
            }

            estimatedAngle = LuminanceAndTiltCalculator.estimateViewingAngle(landmarks)
            if (estimatedAngle != null &&
                !LuminanceAndTiltCalculator.isViewingAngleAcceptable(
                    expected = config.cameraAngle.viewingAngle,
                    actual = estimatedAngle
                )
            ) {
                issues.add("Góc quay chưa phù hợp — hãy đặt máy ${config.cameraAngle.angleDescription.lowercase()}")
            }
        }

        return GuideState(
            ok = issues.isEmpty(),
            messages = issues,
            averageLuminance = input.averageLuminance,
            deviceTiltDegrees = input.deviceTiltDegrees,
            estimatedViewingAngle = estimatedAngle
        )
    }
}
