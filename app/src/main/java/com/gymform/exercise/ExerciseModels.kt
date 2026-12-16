package com.gymform.exercise

/**
 * Viewing orientation expected for camera placement validation and guidance.
 */
enum class ViewingAngle {
    SIDE,
    DIAGONAL_45,
    SIDE_OR_DIAGONAL,
    FRONT
}

/**
 * Camera height relative to the athlete.
 */
enum class CameraHeight {
    HIP_LEVEL,
    BENCH_LEVEL,
    LOW_HIP_LEVEL
}

/**
 * Severity levels for form errors; drives rep score penalty and high-risk warnings.
 */
enum class Severity(val penalty: Int) {
    LOW(5),
    MEDIUM(15),
    HIGH(30)
}

/**
 * Repetition phase during which a [FormRule] is evaluated.
 */
enum class FormPhase {
    DOWN,
    BOTTOM,
    UP,
    ANY
}

/**
 * Three landmark indices (a - b - c) forming an angle at vertex [b].
 */
data class LandmarkTriplet(
    val a: Int,
    val b: Int,
    val c: Int
)

/**
 * Camera setup specification used both for UI placement guides and automated CameraGuide checks.
 */
data class CameraAngleSpec(
    val viewingAngle: ViewingAngle,
    val angleDescription: String,
    val cameraHeight: CameraHeight,
    val heightDescription: String,
    val distanceDescription: String,
    val requiredLandmarks: List<Int>,
    val framingHint: String
)

/**
 * Rep-counting signal configuration using hysteresis thresholds and minimum rep duration.
 */
data class RepSignal(
    val primaryTriplet: LandmarkTriplet,
    val secondaryTriplet: LandmarkTriplet? = null,
    val downThresholdDeg: Float,
    val upThresholdDeg: Float,
    val minRepDurationMs: Long = 800L
)

/**
 * Data-driven geometric predicates evaluated by FormAnalyzer without exercise-specific code.
 */
sealed interface RuleCondition {
    data class MinAngleGreaterThan(
        val primary: LandmarkTriplet,
        val secondary: LandmarkTriplet? = null,
        val thresholdDeg: Float
    ) : RuleCondition

    data class EndAngleLessThan(
        val primary: LandmarkTriplet,
        val secondary: LandmarkTriplet? = null,
        val thresholdDeg: Float
    ) : RuleCondition

    data class AngleGreaterThan(
        val primary: LandmarkTriplet,
        val secondary: LandmarkTriplet? = null,
        val thresholdDeg: Float
    ) : RuleCondition

    data class SegmentVerticalAngleGreaterThan(
        val topLandmark: Int,
        val bottomLandmark: Int,
        val altTopLandmark: Int? = null,
        val altBottomLandmark: Int? = null,
        val thresholdDeg: Float
    ) : RuleCondition

    data class HorizontalDistanceRatioLessThan(
        val firstA: Int,
        val firstB: Int,
        val secondA: Int,
        val secondB: Int,
        val thresholdRatio: Float
    ) : RuleCondition

    data class LandmarkBaselineLiftGreaterThan(
        val landmark: Int,
        val altLandmark: Int? = null,
        val maxLiftNormalized: Float
    ) : RuleCondition

    data class SpineAngleDeviationGreaterThan(
        val topLandmark: Int,
        val midLandmark: Int,
        val bottomLandmark: Int,
        val altTopLandmark: Int? = null,
        val altMidLandmark: Int? = null,
        val altBottomLandmark: Int? = null,
        val maxDeviationDeg: Float
    ) : RuleCondition

    data class LeftRightAngleDiffGreaterThan(
        val leftTriplet: LandmarkTriplet,
        val rightTriplet: LandmarkTriplet,
        val maxDiffDeg: Float
    ) : RuleCondition

    data class HipRisesBeforeShoulder(
        val hipLandmark: Int,
        val shoulderLandmark: Int,
        val altHipLandmark: Int? = null,
        val altShoulderLandmark: Int? = null,
        val maxHipToShoulderRatio: Float
    ) : RuleCondition

    data class HorizontalGapGreaterThan(
        val firstLandmark: Int,
        val secondLandmark: Int,
        val altFirstLandmark: Int? = null,
        val altSecondLandmark: Int? = null,
        val maxNormalizedGap: Float
    ) : RuleCondition
}

/**
 * Single data-driven form rule for an exercise.
 */
data class FormRule(
    val id: String,
    val name: String,
    val severity: Severity,
    val condition: RuleCondition,
    val phase: FormPhase,
    val fixTip: String,
    val drills: List<String>
)

/**
 * Complete data-driven definition of an exercise.
 */
data class ExerciseConfig(
    val id: String,
    val name: String,
    val cameraAngle: CameraAngleSpec,
    val repSignal: RepSignal,
    val rules: List<FormRule>
)
