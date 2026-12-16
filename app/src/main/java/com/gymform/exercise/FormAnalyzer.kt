package com.gymform.exercise

import com.gymform.pose.AngleCalculator
import com.gymform.pose.PosePoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Single timestamped form violation detected within a repetition.
 */
data class FormErrorEvent(
    val ruleId: String,
    val ruleName: String,
    val severity: Severity,
    val timestampMs: Long,
    val repIndex: Int,
    val fixTip: String,
    val drills: List<String>,
    val highSeverityWarning: String? = null
)

/**
 * Form evaluation summary for a single repetition.
 */
data class RepFormReport(
    val repIndex: Int,
    val score: Int,
    val errors: List<FormErrorEvent>
)

/**
 * Aggregated set-level fix item prioritized when occurring in >= 30% of reps.
 */
data class PrioritizedFixItem(
    val ruleId: String,
    val ruleName: String,
    val severity: Severity,
    val repOccurrenceCount: Int,
    val totalReps: Int,
    val occurrenceRatio: Float,
    val isPriority: Boolean,
    val fixTip: String,
    val drills: List<String>,
    val highSeverityWarning: String?
)

/**
 * Complete form analysis report for a set.
 */
data class SetFormReport(
    val setIndex: Int,
    val averageScore: Int,
    val repReports: List<RepFormReport>,
    val allErrors: List<FormErrorEvent>,
    val prioritizedFixes: List<PrioritizedFixItem>
)

/**
 * Data-driven form analyzer executing [ExerciseConfig.rules] without hardcoded exercise names.
 * - Ignores landmarks with visibility < 0.5
 * - Requires >= 3 consecutive violating frames for per-frame rules
 * - Scores each rep: 100 - (LOW 5, MEDIUM 15, HIGH 30), clamped to [0, 100]
 * - Prioritizes fixes appearing in >= 30% of reps in a set
 * - Emits reduce-weight / stop-if-pain warning on HIGH severity errors
 */
@Singleton
class FormAnalyzer @Inject constructor() {

    companion object {
        const val MIN_VISIBILITY = 0.5f
        const val MIN_CONSECUTIVE_FRAMES = 3
        const val PRIORITY_REP_RATIO = 0.30f
        const val HIGH_SEVERITY_WARNING =
            "Cảnh báo mức CAO: Hãy giảm tạ ngay và dừng tập nếu cảm thấy đau."
    }

    fun analyzeRep(config: ExerciseConfig, rep: CompletedRep): RepFormReport {
        val triggeredErrors = mutableListOf<FormErrorEvent>()

        config.rules.forEach { rule ->
            val triggerTimestamp = evaluateRuleForRep(rule, rep)
            if (triggerTimestamp != null) {
                val warning = if (rule.severity == Severity.HIGH) HIGH_SEVERITY_WARNING else null
                triggeredErrors.add(
                    FormErrorEvent(
                        ruleId = rule.id,
                        ruleName = rule.name,
                        severity = rule.severity,
                        timestampMs = triggerTimestamp,
                        repIndex = rep.repIndex,
                        fixTip = rule.fixTip,
                        drills = rule.drills,
                        highSeverityWarning = warning
                    )
                )
            }
        }

        val penalty = triggeredErrors.sumOf { it.severity.penalty }
        val score = (100 - penalty).coerceIn(0, 100)
        return RepFormReport(
            repIndex = rep.repIndex,
            score = score,
            errors = triggeredErrors
        )
    }

    fun analyzeSet(config: ExerciseConfig, set: CompletedSet): SetFormReport {
        val repReports = set.reps.map { analyzeRep(config, it) }
        val allErrors = repReports.flatMap { it.errors }.sortedBy { it.timestampMs }
        val totalReps = set.reps.size.coerceAtLeast(1)
        val avgScore = if (repReports.isEmpty()) 100 else repReports.map { it.score }.average().toInt()

        val grouped = allErrors.groupBy { it.ruleId }
        val fixes = grouped.map { (ruleId, events) ->
            val sample = events.first()
            val distinctReps = events.map { it.repIndex }.distinct().size
            val ratio = distinctReps.toFloat() / totalReps.toFloat()
            PrioritizedFixItem(
                ruleId = ruleId,
                ruleName = sample.ruleName,
                severity = sample.severity,
                repOccurrenceCount = distinctReps,
                totalReps = set.reps.size,
                occurrenceRatio = ratio,
                isPriority = ratio >= PRIORITY_REP_RATIO,
                fixTip = sample.fixTip,
                drills = sample.drills,
                highSeverityWarning = sample.highSeverityWarning
            )
        }.sortedWith(
            compareByDescending<PrioritizedFixItem> { it.isPriority }
                .thenByDescending { it.severity.penalty }
                .thenByDescending { it.repOccurrenceCount }
        )

        return SetFormReport(
            setIndex = set.setIndex,
            averageScore = avgScore,
            repReports = repReports,
            allErrors = allErrors,
            prioritizedFixes = fixes
        )
    }

    private fun evaluateRuleForRep(rule: FormRule, rep: CompletedRep): Long? {
        val snapshots = rep.snapshots
        if (snapshots.isEmpty()) return null

        return when (val cond = rule.condition) {
            is RuleCondition.MinAngleGreaterThan ->
                evalMinAngleGreaterThan(cond, snapshots, rep.bottomMs)
            is RuleCondition.EndAngleLessThan ->
                evalEndAngleLessThan(cond, snapshots, rep.endMs)
            else ->
                evalConsecutiveFrameRule(rule.phase, cond, snapshots)
        }
    }

    private fun evalMinAngleGreaterThan(
        cond: RuleCondition.MinAngleGreaterThan,
        snapshots: List<RepFrameSnapshot>,
        bottomMs: Long
    ): Long? {
        val visibleAngles = snapshots.mapNotNull { snap ->
            val landmarks = snap.poseFrame?.landmarks ?: return@mapNotNull null
            AngleCalculator.selectBestTripletAngle(
                landmarks = landmarks,
                primary = cond.primary,
                secondary = cond.secondary,
                minVisibility = MIN_VISIBILITY
            )
        }
        if (visibleAngles.size < MIN_CONSECUTIVE_FRAMES) return null
        val minAngle = visibleAngles.minOrNull() ?: return null
        return if (minAngle > cond.thresholdDeg) bottomMs else null
    }

    private fun evalEndAngleLessThan(
        cond: RuleCondition.EndAngleLessThan,
        snapshots: List<RepFrameSnapshot>,
        endMs: Long
    ): Long? {
        val visibleAngles = snapshots.mapNotNull { snap ->
            val landmarks = snap.poseFrame?.landmarks ?: return@mapNotNull null
            AngleCalculator.selectBestTripletAngle(
                landmarks = landmarks,
                primary = cond.primary,
                secondary = cond.secondary,
                minVisibility = MIN_VISIBILITY
            )
        }
        if (visibleAngles.size < MIN_CONSECUTIVE_FRAMES) return null
        val finalAngle = visibleAngles.lastOrNull() ?: return null
        return if (finalAngle < cond.thresholdDeg) endMs else null
    }

    private fun evalConsecutiveFrameRule(
        phaseFilter: FormPhase,
        cond: RuleCondition,
        snapshots: List<RepFrameSnapshot>
    ): Long? {
        val baselineSpineAngle = if (cond is RuleCondition.SpineAngleDeviationGreaterThan) {
            findInitialSpineAngle(cond, snapshots)
        } else null

        val baselineLandmarkY = if (cond is RuleCondition.LandmarkBaselineLiftGreaterThan) {
            findInitialLandmarkY(cond, snapshots)
        } else null

        val bottomYPair = if (cond is RuleCondition.HipRisesBeforeShoulder) {
            findLowestHipAndShoulderY(cond, snapshots)
        } else null

        var streak = 0
        var firstStreakTimestamp: Long? = null

        for (snap in snapshots) {
            if (phaseFilter != FormPhase.ANY && snap.phase != phaseFilter) {
                continue
            }
            val landmarks = snap.poseFrame?.landmarks
            val violated: Boolean? = if (landmarks == null) {
                null
            } else {
                evaluateFramePredicate(
                    cond = cond,
                    landmarks = landmarks,
                    baselineSpineAngle = baselineSpineAngle,
                    baselineLandmarkY = baselineLandmarkY,
                    bottomYPair = bottomYPair
                )
            }

            if (violated == true) {
                if (streak == 0) {
                    firstStreakTimestamp = snap.timestampMs
                }
                streak++
                if (streak >= MIN_CONSECUTIVE_FRAMES) {
                    return firstStreakTimestamp ?: snap.timestampMs
                }
            } else {
                streak = 0
                firstStreakTimestamp = null
            }
        }
        return null
    }

    /**
     * Returns true if violated, false if valid, or null if required landmarks are < 0.5 visibility.
     */
    private fun evaluateFramePredicate(
        cond: RuleCondition,
        landmarks: List<PosePoint>,
        baselineSpineAngle: Float?,
        baselineLandmarkY: Float?,
        bottomYPair: Pair<Float, Float>?
    ): Boolean? {
        return when (cond) {
        is RuleCondition.AngleGreaterThan -> {
            val angle = AngleCalculator.selectBestTripletAngle(
                landmarks, cond.primary, cond.secondary, MIN_VISIBILITY
            ) ?: return null
            angle > cond.thresholdDeg
        }

        is RuleCondition.SegmentVerticalAngleGreaterThan -> {
            val top = AngleCalculator.selectBestPoint(
                landmarks, cond.topLandmark, cond.altTopLandmark, MIN_VISIBILITY
            ) ?: return null
            val bottom = AngleCalculator.selectBestPoint(
                landmarks, cond.bottomLandmark, cond.altBottomLandmark, MIN_VISIBILITY
            ) ?: return null
            AngleCalculator.verticalDeviationDegrees(top, bottom) > cond.thresholdDeg
        }

        is RuleCondition.HorizontalDistanceRatioLessThan -> {
            val fA = landmarks.getOrNull(cond.firstA)?.takeIf { it.visibility >= MIN_VISIBILITY } ?: return null
            val fB = landmarks.getOrNull(cond.firstB)?.takeIf { it.visibility >= MIN_VISIBILITY } ?: return null
            val sA = landmarks.getOrNull(cond.secondA)?.takeIf { it.visibility >= MIN_VISIBILITY } ?: return null
            val sB = landmarks.getOrNull(cond.secondB)?.takeIf { it.visibility >= MIN_VISIBILITY } ?: return null
            val secondGap = AngleCalculator.horizontalDistance(sA, sB)
            if (secondGap < 0.02f) return false
            val firstGap = AngleCalculator.horizontalDistance(fA, fB)
            (firstGap / secondGap) < cond.thresholdRatio
        }

        is RuleCondition.LandmarkBaselineLiftGreaterThan -> {
            val baseY = baselineLandmarkY ?: return null
            val pt = AngleCalculator.selectBestPoint(
                landmarks, cond.landmark, cond.altLandmark, MIN_VISIBILITY
            ) ?: return null
            // Screen Y decreases as landmark lifts upward
            (baseY - pt.y) > cond.maxLiftNormalized
        }

        is RuleCondition.SpineAngleDeviationGreaterThan -> {
            val baseAngle = baselineSpineAngle ?: return null
            val currentAngle = computeSpineAngle(cond, landmarks) ?: return null
            abs(currentAngle - baseAngle) > cond.maxDeviationDeg
        }

        is RuleCondition.LeftRightAngleDiffGreaterThan -> {
            val leftAngle = AngleCalculator.tripletAngleOrNull(landmarks, cond.leftTriplet, MIN_VISIBILITY)
                ?: return null
            val rightAngle = AngleCalculator.tripletAngleOrNull(landmarks, cond.rightTriplet, MIN_VISIBILITY)
                ?: return null
            abs(leftAngle - rightAngle) > cond.maxDiffDeg
        }

        is RuleCondition.HipRisesBeforeShoulder -> {
            val (bottomHipY, bottomShoulderY) = bottomYPair ?: return null
            val hip = AngleCalculator.selectBestPoint(
                landmarks, cond.hipLandmark, cond.altHipLandmark, MIN_VISIBILITY
            ) ?: return null
            val shoulder = AngleCalculator.selectBestPoint(
                landmarks, cond.shoulderLandmark, cond.altShoulderLandmark, MIN_VISIBILITY
            ) ?: return null
            val hipRise = bottomHipY - hip.y
            val shoulderRise = bottomShoulderY - shoulder.y
            if (hipRise <= 0.02f) return false
            (hipRise / shoulderRise.coerceAtLeast(0.005f)) > cond.maxHipToShoulderRatio
        }

        is RuleCondition.HorizontalGapGreaterThan -> {
            val p1 = AngleCalculator.selectBestPoint(
                landmarks, cond.firstLandmark, cond.altFirstLandmark, MIN_VISIBILITY
            ) ?: return null
            val p2 = AngleCalculator.selectBestPoint(
                landmarks, cond.secondLandmark, cond.altSecondLandmark, MIN_VISIBILITY
            ) ?: return null
            AngleCalculator.horizontalDistance(p1, p2) > cond.maxNormalizedGap
        }

        is RuleCondition.MinAngleGreaterThan,
        is RuleCondition.EndAngleLessThan -> false
        }
    }

    private fun findInitialLandmarkY(
        cond: RuleCondition.LandmarkBaselineLiftGreaterThan,
        snapshots: List<RepFrameSnapshot>
    ): Float? {
        for (snap in snapshots) {
            val lm = snap.poseFrame?.landmarks ?: continue
            val pt = AngleCalculator.selectBestPoint(lm, cond.landmark, cond.altLandmark, MIN_VISIBILITY)
            if (pt != null) return pt.y
        }
        return null
    }

    private fun findInitialSpineAngle(
        cond: RuleCondition.SpineAngleDeviationGreaterThan,
        snapshots: List<RepFrameSnapshot>
    ): Float? {
        for (snap in snapshots) {
            val lm = snap.poseFrame?.landmarks ?: continue
            val angle = computeSpineAngle(cond, lm)
            if (angle != null) return angle
        }
        return null
    }

    private fun computeSpineAngle(
        cond: RuleCondition.SpineAngleDeviationGreaterThan,
        landmarks: List<PosePoint>
    ): Float? {
        val primary = LandmarkTriplet(cond.topLandmark, cond.midLandmark, cond.bottomLandmark)
        val secondary = if (cond.altTopLandmark != null && cond.altMidLandmark != null && cond.altBottomLandmark != null) {
            LandmarkTriplet(cond.altTopLandmark, cond.altMidLandmark, cond.altBottomLandmark)
        } else null
        return AngleCalculator.selectBestTripletAngle(landmarks, primary, secondary, MIN_VISIBILITY)
    }

    private fun findLowestHipAndShoulderY(
        cond: RuleCondition.HipRisesBeforeShoulder,
        snapshots: List<RepFrameSnapshot>
    ): Pair<Float, Float>? {
        var maxHipY = Float.MIN_VALUE
        var shoulderYAtLowestHip = 0f
        var found = false
        for (snap in snapshots) {
            val lm = snap.poseFrame?.landmarks ?: continue
            val hip = AngleCalculator.selectBestPoint(lm, cond.hipLandmark, cond.altHipLandmark, MIN_VISIBILITY)
            val shoulder = AngleCalculator.selectBestPoint(lm, cond.shoulderLandmark, cond.altShoulderLandmark, MIN_VISIBILITY)
            if (hip != null && shoulder != null && hip.y > maxHipY) {
                maxHipY = hip.y
                shoulderYAtLowestHip = shoulder.y
                found = true
            }
        }
        return if (found) maxHipY to shoulderYAtLowestHip else null
    }
}
