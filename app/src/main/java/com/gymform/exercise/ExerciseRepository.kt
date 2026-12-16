package com.gymform.exercise

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides data-driven [ExerciseConfig] definitions for supported exercises.
 */
interface ExerciseRepository {
    fun getExercises(): List<ExerciseConfig>
    fun getExerciseById(id: String): ExerciseConfig?
}

@Singleton
class DefaultExerciseRepository @Inject constructor() : ExerciseRepository {

    private val configs: List<ExerciseConfig> = listOf(
        buildSquatConfig(),
        buildBenchPressConfig(),
        buildDeadliftConfig()
    )

    override fun getExercises(): List<ExerciseConfig> = configs

    override fun getExerciseById(id: String): ExerciseConfig? =
        configs.firstOrNull { it.id == id }

    private fun buildSquatConfig(): ExerciseConfig = ExerciseConfig(
        id = "squat",
        name = "Squat",
        cameraAngle = CameraAngleSpec(
            viewingAngle = ViewingAngle.SIDE_OR_DIAGONAL,
            angleDescription = "Chéo 45° hoặc ngang bên hông",
            cameraHeight = CameraHeight.HIP_LEVEL,
            heightDescription = "Đặt máy cao ngang hông",
            distanceDescription = "Cách người khoảng 2–2.5m để thấy toàn thân từ đầu tới chân",
            requiredLandmarks = listOf(
                PoseLandmarkIndices.LEFT_SHOULDER,
                PoseLandmarkIndices.RIGHT_SHOULDER,
                PoseLandmarkIndices.LEFT_HIP,
                PoseLandmarkIndices.RIGHT_HIP,
                PoseLandmarkIndices.LEFT_KNEE,
                PoseLandmarkIndices.RIGHT_KNEE,
                PoseLandmarkIndices.LEFT_ANKLE,
                PoseLandmarkIndices.RIGHT_ANKLE
            ),
            framingHint = "Đứng lùi ra xa để thấy trọn toàn thân từ vai tới cổ chân"
        ),
        repSignal = RepSignal(
            primaryTriplet = LandmarkTriplet(
                PoseLandmarkIndices.LEFT_HIP,
                PoseLandmarkIndices.LEFT_KNEE,
                PoseLandmarkIndices.LEFT_ANKLE
            ),
            secondaryTriplet = LandmarkTriplet(
                PoseLandmarkIndices.RIGHT_HIP,
                PoseLandmarkIndices.RIGHT_KNEE,
                PoseLandmarkIndices.RIGHT_ANKLE
            ),
            downThresholdDeg = 110f,
            upThresholdDeg = 160f,
            minRepDurationMs = 800L
        ),
        rules = listOf(
            FormRule(
                id = "squat_insufficient_depth",
                name = "Không đủ sâu",
                severity = Severity.MEDIUM,
                condition = RuleCondition.MinAngleGreaterThan(
                    primary = LandmarkTriplet(
                        PoseLandmarkIndices.LEFT_HIP,
                        PoseLandmarkIndices.LEFT_KNEE,
                        PoseLandmarkIndices.LEFT_ANKLE
                    ),
                    secondary = LandmarkTriplet(
                        PoseLandmarkIndices.RIGHT_HIP,
                        PoseLandmarkIndices.RIGHT_KNEE,
                        PoseLandmarkIndices.RIGHT_ANKLE
                    ),
                    thresholdDeg = 100f
                ),
                phase = FormPhase.BOTTOM,
                fixTip = "Giảm tạ, squat với hộp làm mốc và tăng linh hoạt cổ chân/hông.",
                drills = listOf("Box Squat", "Ankle Dorsiflexion Stretch", "Goblet Squat Pause")
            ),
            FormRule(
                id = "squat_excessive_forward_lean",
                name = "Gập thân quá nhiều",
                severity = Severity.MEDIUM,
                condition = RuleCondition.SegmentVerticalAngleGreaterThan(
                    topLandmark = PoseLandmarkIndices.LEFT_SHOULDER,
                    bottomLandmark = PoseLandmarkIndices.LEFT_HIP,
                    altTopLandmark = PoseLandmarkIndices.RIGHT_SHOULDER,
                    altBottomLandmark = PoseLandmarkIndices.RIGHT_HIP,
                    thresholdDeg = 50f
                ),
                phase = FormPhase.ANY,
                fixTip = "Giữ ngực cao, siết core trước khi xuống, thử Goblet hoặc Front Squat.",
                drills = listOf("Goblet Squat", "Front Squat", "Tempo Squat 3-1-1")
            ),
            FormRule(
                id = "squat_knee_valgus",
                name = "Gối chụm vào trong",
                severity = Severity.HIGH,
                condition = RuleCondition.HorizontalDistanceRatioLessThan(
                    firstA = PoseLandmarkIndices.LEFT_KNEE,
                    firstB = PoseLandmarkIndices.RIGHT_KNEE,
                    secondA = PoseLandmarkIndices.LEFT_ANKLE,
                    secondB = PoseLandmarkIndices.RIGHT_ANKLE,
                    thresholdRatio = 0.8f
                ),
                phase = FormPhase.ANY,
                fixTip = "Giảm tạ, đeo dây kháng lực quanh gối và chủ động đẩy gối theo hướng mũi chân.",
                drills = listOf("Banded Squat", "Clamshell", "Slow Eccentric Squat")
            ),
            FormRule(
                id = "squat_heel_lift",
                name = "Gót nhấc lên",
                severity = Severity.MEDIUM,
                condition = RuleCondition.LandmarkBaselineLiftGreaterThan(
                    landmark = PoseLandmarkIndices.LEFT_ANKLE,
                    altLandmark = PoseLandmarkIndices.RIGHT_ANKLE,
                    maxLiftNormalized = 0.03f
                ),
                phase = FormPhase.ANY,
                fixTip = "Kéo giãn cổ chân, dồn đều lực vào giữa bàn chân thay vì mũi chân.",
                drills = listOf("Wall Ankle Mobility", "Heel-Elevated Goblet Squat")
            ),
            FormRule(
                id = "squat_butt_wink",
                name = "Lưng dưới tròn ở đáy",
                severity = Severity.HIGH,
                condition = RuleCondition.SpineAngleDeviationGreaterThan(
                    topLandmark = PoseLandmarkIndices.LEFT_SHOULDER,
                    midLandmark = PoseLandmarkIndices.LEFT_HIP,
                    bottomLandmark = PoseLandmarkIndices.LEFT_KNEE,
                    altTopLandmark = PoseLandmarkIndices.RIGHT_SHOULDER,
                    altMidLandmark = PoseLandmarkIndices.RIGHT_HIP,
                    altBottomLandmark = PoseLandmarkIndices.RIGHT_KNEE,
                    maxDeviationDeg = 18f
                ),
                phase = FormPhase.BOTTOM,
                fixTip = "Giảm độ sâu về mức kiểm soát được và tăng linh hoạt gập hông.",
                drills = listOf("90/90 Hip Stretch", "Box Squat to Controlled Depth")
            )
        )
    )

    private fun buildBenchPressConfig(): ExerciseConfig = ExerciseConfig(
        id = "bench_press",
        name = "Bench Press",
        cameraAngle = CameraAngleSpec(
            viewingAngle = ViewingAngle.SIDE,
            angleDescription = "Ngang cạnh ghế",
            cameraHeight = CameraHeight.BENCH_LEVEL,
            heightDescription = "Đặt máy cao ngang mặt ghế",
            distanceDescription = "Cách ghế khoảng 1.5–2m để thấy rõ vai – khuỷu – cổ tay và hông",
            requiredLandmarks = listOf(
                PoseLandmarkIndices.LEFT_SHOULDER,
                PoseLandmarkIndices.RIGHT_SHOULDER,
                PoseLandmarkIndices.LEFT_ELBOW,
                PoseLandmarkIndices.RIGHT_ELBOW,
                PoseLandmarkIndices.LEFT_WRIST,
                PoseLandmarkIndices.RIGHT_WRIST,
                PoseLandmarkIndices.LEFT_HIP,
                PoseLandmarkIndices.RIGHT_HIP
            ),
            framingHint = "Đặt máy ngang cạnh ghế, cao ngang mặt ghế để thấy vai, khuỷu và cổ tay"
        ),
        repSignal = RepSignal(
            primaryTriplet = LandmarkTriplet(
                PoseLandmarkIndices.LEFT_SHOULDER,
                PoseLandmarkIndices.LEFT_ELBOW,
                PoseLandmarkIndices.LEFT_WRIST
            ),
            secondaryTriplet = LandmarkTriplet(
                PoseLandmarkIndices.RIGHT_SHOULDER,
                PoseLandmarkIndices.RIGHT_ELBOW,
                PoseLandmarkIndices.RIGHT_WRIST
            ),
            downThresholdDeg = 90f,
            upThresholdDeg = 155f,
            minRepDurationMs = 700L
        ),
        rules = listOf(
            FormRule(
                id = "bench_elbow_flare",
                name = "Khuỷu mở quá rộng",
                severity = Severity.HIGH,
                condition = RuleCondition.AngleGreaterThan(
                    primary = LandmarkTriplet(
                        PoseLandmarkIndices.LEFT_HIP,
                        PoseLandmarkIndices.LEFT_SHOULDER,
                        PoseLandmarkIndices.LEFT_ELBOW
                    ),
                    secondary = LandmarkTriplet(
                        PoseLandmarkIndices.RIGHT_HIP,
                        PoseLandmarkIndices.RIGHT_SHOULDER,
                        PoseLandmarkIndices.RIGHT_ELBOW
                    ),
                    thresholdDeg = 80f
                ),
                phase = FormPhase.ANY,
                fixTip = "Thu khuỷu khoảng 45–70° so với thân người và siết bả vai về sau.",
                drills = listOf("Dumbbell Neutral-Grip Press", "Scapular Retraction Practice")
            ),
            FormRule(
                id = "bench_hip_lift",
                name = "Mông nhấc khỏi ghế",
                severity = Severity.MEDIUM,
                condition = RuleCondition.LandmarkBaselineLiftGreaterThan(
                    landmark = PoseLandmarkIndices.LEFT_HIP,
                    altLandmark = PoseLandmarkIndices.RIGHT_HIP,
                    maxLiftNormalized = 0.035f
                ),
                phase = FormPhase.ANY,
                fixTip = "Giảm tạ và đặt bàn chân bám chắc xuống sàn thay vì đẩy hông lên.",
                drills = listOf("Feet-Up Bench Press (Light)", "Leg Drive Setup Drill")
            ),
            FormRule(
                id = "bench_asymmetric_press",
                name = "Hai tay đẩy lệch",
                severity = Severity.MEDIUM,
                condition = RuleCondition.LeftRightAngleDiffGreaterThan(
                    leftTriplet = LandmarkTriplet(
                        PoseLandmarkIndices.LEFT_SHOULDER,
                        PoseLandmarkIndices.LEFT_ELBOW,
                        PoseLandmarkIndices.LEFT_WRIST
                    ),
                    rightTriplet = LandmarkTriplet(
                        PoseLandmarkIndices.RIGHT_SHOULDER,
                        PoseLandmarkIndices.RIGHT_ELBOW,
                        PoseLandmarkIndices.RIGHT_WRIST
                    ),
                    maxDiffDeg = 15f
                ),
                phase = FormPhase.ANY,
                fixTip = "Giảm tạ và tập thêm tạ đơn để cân bằng lực hai tay.",
                drills = listOf("Alternating Dumbbell Bench Press", "Tempo Push-up")
            ),
            FormRule(
                id = "bench_short_rom",
                name = "Biên độ ngắn",
                severity = Severity.LOW,
                condition = RuleCondition.MinAngleGreaterThan(
                    primary = LandmarkTriplet(
                        PoseLandmarkIndices.LEFT_SHOULDER,
                        PoseLandmarkIndices.LEFT_ELBOW,
                        PoseLandmarkIndices.LEFT_WRIST
                    ),
                    secondary = LandmarkTriplet(
                        PoseLandmarkIndices.RIGHT_SHOULDER,
                        PoseLandmarkIndices.RIGHT_ELBOW,
                        PoseLandmarkIndices.RIGHT_WRIST
                    ),
                    thresholdDeg = 100f
                ),
                phase = FormPhase.BOTTOM,
                fixTip = "Hạ thanh tạ gần chạm ngực có kiểm soát trước khi đẩy lên.",
                drills = listOf("Spoto Press", "2-Second Pause Bench Press")
            )
        )
    )

    private fun buildDeadliftConfig(): ExerciseConfig = ExerciseConfig(
        id = "deadlift",
        name = "Deadlift",
        cameraAngle = CameraAngleSpec(
            viewingAngle = ViewingAngle.SIDE,
            angleDescription = "Ngang bên hông",
            cameraHeight = CameraHeight.LOW_HIP_LEVEL,
            heightDescription = "Đặt máy thấp ngang hông",
            distanceDescription = "Cách người khoảng 2–2.5m để thấy toàn thân và đường đi thanh tạ",
            requiredLandmarks = listOf(
                PoseLandmarkIndices.LEFT_SHOULDER,
                PoseLandmarkIndices.RIGHT_SHOULDER,
                PoseLandmarkIndices.LEFT_WRIST,
                PoseLandmarkIndices.RIGHT_WRIST,
                PoseLandmarkIndices.LEFT_HIP,
                PoseLandmarkIndices.RIGHT_HIP,
                PoseLandmarkIndices.LEFT_KNEE,
                PoseLandmarkIndices.RIGHT_KNEE,
                PoseLandmarkIndices.LEFT_ANKLE,
                PoseLandmarkIndices.RIGHT_ANKLE
            ),
            framingHint = "Hạ máy thấp ngang hông và đặt ngang bên hông để thấy toàn thân"
        ),
        repSignal = RepSignal(
            primaryTriplet = LandmarkTriplet(
                PoseLandmarkIndices.LEFT_SHOULDER,
                PoseLandmarkIndices.LEFT_HIP,
                PoseLandmarkIndices.LEFT_KNEE
            ),
            secondaryTriplet = LandmarkTriplet(
                PoseLandmarkIndices.RIGHT_SHOULDER,
                PoseLandmarkIndices.RIGHT_HIP,
                PoseLandmarkIndices.RIGHT_KNEE
            ),
            downThresholdDeg = 110f,
            upThresholdDeg = 165f,
            minRepDurationMs = 900L
        ),
        rules = listOf(
            FormRule(
                id = "deadlift_rounded_back",
                name = "Cong lưng",
                severity = Severity.HIGH,
                condition = RuleCondition.SpineAngleDeviationGreaterThan(
                    topLandmark = PoseLandmarkIndices.LEFT_EAR,
                    midLandmark = PoseLandmarkIndices.LEFT_SHOULDER,
                    bottomLandmark = PoseLandmarkIndices.LEFT_HIP,
                    altTopLandmark = PoseLandmarkIndices.RIGHT_EAR,
                    altMidLandmark = PoseLandmarkIndices.RIGHT_SHOULDER,
                    altBottomLandmark = PoseLandmarkIndices.RIGHT_HIP,
                    maxDeviationDeg = 16f
                ),
                phase = FormPhase.ANY,
                fixTip = "Giảm tạ ngay, siết lưng và core, tập Romanian Deadlift nhẹ để học hip hinge.",
                drills = listOf("Romanian Deadlift (Light)", "PVC Pipe Hip Hinge", "Bird-Dog")
            ),
            FormRule(
                id = "deadlift_hips_shoot_up",
                name = "Hông lên trước vai",
                severity = Severity.MEDIUM,
                condition = RuleCondition.HipRisesBeforeShoulder(
                    hipLandmark = PoseLandmarkIndices.LEFT_HIP,
                    shoulderLandmark = PoseLandmarkIndices.LEFT_SHOULDER,
                    altHipLandmark = PoseLandmarkIndices.RIGHT_HIP,
                    altShoulderLandmark = PoseLandmarkIndices.RIGHT_SHOULDER,
                    maxHipToShoulderRatio = 1.6f
                ),
                phase = FormPhase.UP,
                fixTip = "Đẩy sàn bằng chân khi bắt đầu kéo và giữ ngực cao cùng nhịp với hông.",
                drills = listOf("Paused Deadlift at Knee", "Tempo Deadlift")
            ),
            FormRule(
                id = "deadlift_bar_too_far",
                name = "Thanh xa người",
                severity = Severity.MEDIUM,
                condition = RuleCondition.HorizontalGapGreaterThan(
                    firstLandmark = PoseLandmarkIndices.LEFT_WRIST,
                    secondLandmark = PoseLandmarkIndices.LEFT_ANKLE,
                    altFirstLandmark = PoseLandmarkIndices.RIGHT_WRIST,
                    altSecondLandmark = PoseLandmarkIndices.RIGHT_ANKLE,
                    maxNormalizedGap = 0.12f
                ),
                phase = FormPhase.ANY,
                fixTip = "Kéo thanh tạ sát ống chân và đùi trong suốt chuyển động.",
                drills = listOf("Lat Engagement Band Pullover", "Slow Pull from Floor")
            ),
            FormRule(
                id = "deadlift_incomplete_lockout",
                name = "Không duỗi hết hông",
                severity = Severity.LOW,
                condition = RuleCondition.EndAngleLessThan(
                    primary = LandmarkTriplet(
                        PoseLandmarkIndices.LEFT_SHOULDER,
                        PoseLandmarkIndices.LEFT_HIP,
                        PoseLandmarkIndices.LEFT_KNEE
                    ),
                    secondary = LandmarkTriplet(
                        PoseLandmarkIndices.RIGHT_SHOULDER,
                        PoseLandmarkIndices.RIGHT_HIP,
                        PoseLandmarkIndices.RIGHT_KNEE
                    ),
                    thresholdDeg = 170f
                ),
                phase = FormPhase.UP,
                fixTip = "Siết mông ở đỉnh chuyển động để khóa hông thẳng, tránh ngả lưng quá.",
                drills = listOf("Glute Bridge", "Rack Pull Lockout Practice")
            )
        )
    )
}
