package com.gymform.exercise

import com.gymform.pose.PoseFrame
import com.gymform.pose.PosePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormAnalyzerTest {

    private val repo = DefaultExerciseRepository()
    private val analyzer = FormAnalyzer()
    private val squat = repo.getExerciseById("squat")!!
    private val bench = repo.getExerciseById("bench_press")!!
    private val deadlift = repo.getExerciseById("deadlift")!!

    private fun baseLandmarks(): MutableList<PosePoint> {
        val lm = MutableList(33) { PosePoint(0.5f, 0.5f, visibility = 0.95f) }
        // Clean upright standing side-profile defaults
        lm[PoseLandmarkIndices.LEFT_EAR] = PosePoint(0.50f, 0.14f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_EAR] = PosePoint(0.50f, 0.14f, visibility = 0.95f)
        lm[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.50f, 0.25f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.50f, 0.25f, visibility = 0.95f)
        lm[PoseLandmarkIndices.LEFT_ELBOW] = PosePoint(0.50f, 0.38f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_ELBOW] = PosePoint(0.50f, 0.38f, visibility = 0.95f)
        lm[PoseLandmarkIndices.LEFT_WRIST] = PosePoint(0.50f, 0.50f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_WRIST] = PosePoint(0.50f, 0.50f, visibility = 0.95f)
        lm[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.50f, 0.52f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.50f, 0.52f, visibility = 0.95f)
        lm[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.50f, 0.72f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.50f, 0.72f, visibility = 0.95f)
        lm[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.50f, 0.90f, visibility = 0.95f)
        lm[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.50f, 0.90f, visibility = 0.95f)
        return lm
    }

    private fun cleanSquatSnapshot(ts: Long, phase: FormPhase, kneeAngleDeg: Float = 90f): RepFrameSnapshot {
        val lm = baseLandmarks()
        // Set knee geometry: hip(0.42, 0.62) -> knee(0.55, 0.72) -> ankle(0.50, 0.90) ~ 90-100 deg when needed
        if (kneeAngleDeg < 110f) {
            lm[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.72f, visibility = 0.95f)
            lm[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.40f, 0.72f, visibility = 0.95f)
            lm[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.42f, 0.45f, visibility = 0.95f)
            lm[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.42f, 0.45f, visibility = 0.95f)
            lm[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.58f, 0.72f, visibility = 0.95f)
            lm[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.58f, 0.72f, visibility = 0.95f)
            lm[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.58f, 0.90f, visibility = 0.95f)
            lm[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.58f, 0.90f, visibility = 0.95f)
        }
        return RepFrameSnapshot(ts, phase, kneeAngleDeg, PoseFrame(ts, lm, 480, 640))
    }

    @Test
    fun consecutiveFrameFilter_andLowVisibilityGuard_preventFalsePositives() {
        // Only 2 consecutive frames of forward lean (< 3) + 1 low-visibility frame -> must NOT trigger
        val s1 = cleanSquatSnapshot(0L, FormPhase.DOWN, 140f)
        val lm2 = s1.poseFrame!!.landmarks.toMutableList()
        lm2[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.75f, 0.70f, visibility = 0.95f)
        lm2[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.75f, 0.70f, visibility = 0.95f)

        val f2 = RepFrameSnapshot(100L, FormPhase.DOWN, 120f, PoseFrame(100L, lm2, 480, 640))
        val f3 = RepFrameSnapshot(200L, FormPhase.DOWN, 110f, PoseFrame(200L, lm2, 480, 640))
        val lowVis = lm2.toMutableList().apply {
            this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.75f, 0.70f, visibility = 0.3f)
            this[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.75f, 0.70f, visibility = 0.3f)
        }
        val f4LowVis = RepFrameSnapshot(300L, FormPhase.BOTTOM, 90f, PoseFrame(300L, lowVis, 480, 640))

        val rep = CompletedRep(1, 0L, 300L, 600L, 90f, 170f, listOf(s1, f2, f3, f4LowVis))
        val report = analyzer.analyzeRep(squat, rep)
        assertFalse(report.errors.any { it.ruleId == "squat_excessive_forward_lean" })
    }

    @Test
    fun squatRules_detectAllFiveViolationsAndScoreCorrectly() {
        // 1. Insufficient depth (min knee angle > 100°)
        val shallowSnaps = listOf(120f, 108f, 105f, 110f).mapIndexed { i, ang ->
            val lm = baseLandmarks().apply {
                this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.45f, 0.62f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.45f, 0.62f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.55f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.55f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.50f, 0.90f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.50f, 0.90f, visibility = 0.95f)
            }
            RepFrameSnapshot(i * 100L, FormPhase.BOTTOM, ang, PoseFrame(i * 100L, lm, 480, 640))
        }
        val shallowReport = analyzer.analyzeRep(squat, CompletedRep(1, 0L, 200L, 400L, 105f, 165f, shallowSnaps))
        assertTrue(shallowReport.errors.any { it.ruleId == "squat_insufficient_depth" })
        assertEquals(85, shallowReport.score) // 100 - 15 (MEDIUM)

        // 2. Forward lean > 50°
        val leanSnaps = (0..3).map { i ->
            val lm = baseLandmarks().apply {
                this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.40f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.75f, 0.68f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.75f, 0.68f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.58f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.58f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.58f, 0.90f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.58f, 0.90f, visibility = 0.95f)
            }
            RepFrameSnapshot(i * 100L, FormPhase.BOTTOM, 90f, PoseFrame(i * 100L, lm, 480, 640))
        }
        val leanReport = analyzer.analyzeRep(squat, CompletedRep(1, 0L, 200L, 400L, 90f, 170f, leanSnaps))
        assertTrue(leanReport.errors.any { it.ruleId == "squat_excessive_forward_lean" })

        // 3. Knee valgus (knee gap / ankle gap < 0.8, HIGH severity, deep squat)
        val valgusSnaps = (0..3).map { i ->
            val lm = baseLandmarks().apply {
                this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.60f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.48f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.52f, 0.72f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.40f, 0.90f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.60f, 0.90f, visibility = 0.95f)
            }
            RepFrameSnapshot(i * 100L, FormPhase.BOTTOM, 90f, PoseFrame(i * 100L, lm, 480, 640))
        }
        val valgusReport = analyzer.analyzeRep(squat, CompletedRep(1, 0L, 200L, 400L, 90f, 170f, valgusSnaps))
        val valgusErr = valgusReport.errors.firstOrNull { it.ruleId == "squat_knee_valgus" }
        assertNotNull(valgusErr)
        assertNotNull(valgusErr!!.highSeverityWarning)
        assertEquals(70, valgusReport.score) // 100 - 30 (HIGH)

        // 4. Heel lift (ankle y rises significantly relative to baseline)
        val heelSnaps = (0..3).map { i ->
            val lm = baseLandmarks().apply {
                val ankleY = if (i == 0) 0.90f else 0.84f
                this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.50f, ankleY, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.50f, ankleY, visibility = 0.95f)
            }
            RepFrameSnapshot(i * 100L, FormPhase.DOWN, 100f, PoseFrame(i * 100L, lm, 480, 640))
        }
        val heelReport = analyzer.analyzeRep(squat, CompletedRep(1, 0L, 200L, 400L, 90f, 170f, heelSnaps))
        assertTrue(heelReport.errors.any { it.ruleId == "squat_heel_lift" })

        // 5. Butt wink (spine/hip angle changes sharply at bottom relative to start)
        val buttSnaps = (0..3).map { i ->
            val lm = baseLandmarks().apply {
                if (i == 0) {
                    this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.50f, 0.25f, visibility = 0.95f)
                    this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.50f, 0.52f, visibility = 0.95f)
                    this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.50f, 0.72f, visibility = 0.95f)
                } else {
                    // Sharp flexion (> 18° deviation)
                    this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.65f, 0.52f, visibility = 0.95f)
                    this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.62f, visibility = 0.95f)
                    this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.55f, 0.72f, visibility = 0.95f)
                }
                this[PoseLandmarkIndices.RIGHT_SHOULDER] = this[PoseLandmarkIndices.LEFT_SHOULDER]
                this[PoseLandmarkIndices.RIGHT_HIP] = this[PoseLandmarkIndices.LEFT_HIP]
                this[PoseLandmarkIndices.RIGHT_KNEE] = this[PoseLandmarkIndices.LEFT_KNEE]
            }
            RepFrameSnapshot(i * 100L, FormPhase.BOTTOM, 85f, PoseFrame(i * 100L, lm, 480, 640))
        }
        val buttReport = analyzer.analyzeRep(squat, CompletedRep(1, 0L, 200L, 400L, 85f, 170f, buttSnaps))
        assertTrue(buttReport.errors.any { it.ruleId == "squat_butt_wink" })
    }

    @Test
    fun benchPressRules_detectElbowFlareHipLiftAsymmetryAndShortRom() {
        val snaps = (0..3).map { i ->
            val lm = baseLandmarks().apply {
                // Horizontal body on bench; flare shoulder angle > 80°
                this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.30f, if (i == 0) 0.60f else 0.54f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_HIP] = this[PoseLandmarkIndices.LEFT_HIP]
                this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.60f, 0.60f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_SHOULDER] = PosePoint(0.60f, 0.60f, visibility = 0.95f)
                // Elbow straight above/beyond shoulder -> angle hip-shoulder-elbow ~ 110° (> 80°)
                this[PoseLandmarkIndices.LEFT_ELBOW] = PosePoint(0.70f, 0.45f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_WRIST] = PosePoint(0.82f, 0.35f, visibility = 0.95f) // ~170° left elbow
                // Right elbow bent much tighter (~ 115°) -> diff > 15° and min angle > 100°
                this[PoseLandmarkIndices.RIGHT_ELBOW] = PosePoint(0.70f, 0.45f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_WRIST] = PosePoint(0.60f, 0.35f, visibility = 0.95f)
            }
            RepFrameSnapshot(i * 100L, FormPhase.BOTTOM, 115f, PoseFrame(i * 100L, lm, 480, 640))
        }
        val report = analyzer.analyzeRep(bench, CompletedRep(1, 0L, 200L, 400L, 115f, 160f, snaps))
        val ids = report.errors.map { it.ruleId }
        assertTrue(ids.contains("bench_elbow_flare"))
        assertTrue(ids.contains("bench_hip_lift"))
        assertTrue(ids.contains("bench_asymmetric_press"))
        assertTrue(ids.contains("bench_short_rom"))
    }

    @Test
    fun deadliftRules_detectRoundedBackHipsShootUpBarTooFarAndIncompleteLockout() {
        val snaps = mutableListOf<RepFrameSnapshot>()
        // Frame 0: good setup at bottom (lowest hip y = 0.72f)
        val setupLm = baseLandmarks().apply {
            this[PoseLandmarkIndices.LEFT_EAR] = PosePoint(0.65f, 0.40f, visibility = 0.95f)
            this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.55f, 0.52f, visibility = 0.95f)
            this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.72f, visibility = 0.95f)
            this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.55f, 0.75f, visibility = 0.95f)
            this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.52f, 0.90f, visibility = 0.95f)
            this[PoseLandmarkIndices.LEFT_WRIST] = PosePoint(0.70f, 0.80f, visibility = 0.95f) // bar far from ankle (0.18 > 0.12)
            this[PoseLandmarkIndices.RIGHT_EAR] = this[PoseLandmarkIndices.LEFT_EAR]
            this[PoseLandmarkIndices.RIGHT_SHOULDER] = this[PoseLandmarkIndices.LEFT_SHOULDER]
            this[PoseLandmarkIndices.RIGHT_HIP] = this[PoseLandmarkIndices.LEFT_HIP]
            this[PoseLandmarkIndices.RIGHT_KNEE] = this[PoseLandmarkIndices.LEFT_KNEE]
            this[PoseLandmarkIndices.RIGHT_ANKLE] = this[PoseLandmarkIndices.LEFT_ANKLE]
            this[PoseLandmarkIndices.RIGHT_WRIST] = this[PoseLandmarkIndices.LEFT_WRIST]
        }
        snaps.add(RepFrameSnapshot(0L, FormPhase.BOTTOM, 95f, PoseFrame(0L, setupLm, 480, 640)))

        // Frames 1..3 (UP): back rounds sharply, hip shoots up (0.72 -> 0.58) while shoulder barely moves (0.52 -> 0.51),
        // bar stays far, and final hip angle stops at 166° (< 170°)
        (1..3).forEach { i ->
            val upLm = setupLm.toMutableList().apply {
                this[PoseLandmarkIndices.LEFT_EAR] = PosePoint(0.55f, 0.65f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_SHOULDER] = PosePoint(0.55f, 0.51f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.40f, 0.58f, visibility = 0.95f)
                this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.32f, 0.74f, visibility = 0.95f)
                this[PoseLandmarkIndices.RIGHT_EAR] = this[PoseLandmarkIndices.LEFT_EAR]
                this[PoseLandmarkIndices.RIGHT_SHOULDER] = this[PoseLandmarkIndices.LEFT_SHOULDER]
                this[PoseLandmarkIndices.RIGHT_HIP] = this[PoseLandmarkIndices.LEFT_HIP]
                this[PoseLandmarkIndices.RIGHT_KNEE] = this[PoseLandmarkIndices.LEFT_KNEE]
            }
            snaps.add(RepFrameSnapshot(i * 200L, FormPhase.UP, 166f, PoseFrame(i * 200L, upLm, 480, 640)))
        }

        val report = analyzer.analyzeRep(deadlift, CompletedRep(1, 0L, 0L, 600L, 95f, 166f, snaps))
        val ids = report.errors.map { it.ruleId }
        assertTrue(ids.contains("deadlift_rounded_back"))
        assertTrue(ids.contains("deadlift_hips_shoot_up"))
        assertTrue(ids.contains("deadlift_bar_too_far"))
        assertTrue(ids.contains("deadlift_incomplete_lockout"))
    }

    @Test
    fun analyzeSet_prioritizesErrorsOccurringInAtLeast30PercentOfReps() {
        val cleanRep = { idx: Int ->
            CompletedRep(idx, 0L, 200L, 400L, 90f, 170f, (0..3).map { cleanSquatSnapshot(it * 100L, FormPhase.BOTTOM) })
        }
        val shallowRep = { idx: Int ->
            val snaps = (0..3).map { i ->
                val lm = baseLandmarks().apply {
                    this[PoseLandmarkIndices.LEFT_HIP] = PosePoint(0.45f, 0.62f, visibility = 0.95f)
                    this[PoseLandmarkIndices.RIGHT_HIP] = PosePoint(0.45f, 0.62f, visibility = 0.95f)
                    this[PoseLandmarkIndices.LEFT_KNEE] = PosePoint(0.55f, 0.72f, visibility = 0.95f)
                    this[PoseLandmarkIndices.RIGHT_KNEE] = PosePoint(0.55f, 0.72f, visibility = 0.95f)
                    this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.50f, 0.90f, visibility = 0.95f)
                    this[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.50f, 0.90f, visibility = 0.95f)
                }
                RepFrameSnapshot(i * 100L, FormPhase.BOTTOM, 108f, PoseFrame(i * 100L, lm, 480, 640))
            }
            CompletedRep(idx, 0L, 200L, 400L, 108f, 165f, snaps)
        }
        val heelRep = { idx: Int ->
            val snaps = (0..3).map { i ->
                val lm = baseLandmarks().apply {
                    val ankleY = if (i == 0) 0.90f else 0.84f
                    this[PoseLandmarkIndices.LEFT_ANKLE] = PosePoint(0.50f, ankleY, visibility = 0.95f)
                    this[PoseLandmarkIndices.RIGHT_ANKLE] = PosePoint(0.50f, ankleY, visibility = 0.95f)
                }
                RepFrameSnapshot(i * 100L, FormPhase.DOWN, 100f, PoseFrame(i * 100L, lm, 480, 640))
            }
            CompletedRep(idx, 0L, 200L, 400L, 90f, 170f, snaps)
        }

        // 5 reps total: 2 shallow (40% >= 30% -> priority), 1 heel lift (20% < 30% -> non-priority)
        val set = CompletedSet(
            setIndex = 1,
            reps = listOf(shallowRep(1), shallowRep(2), heelRep(3), cleanRep(4), cleanRep(5)),
            startMs = 0L,
            endMs = 5000L,
            restSecondsBeforeSet = 0L
        )
        val setReport = analyzer.analyzeSet(squat, set)
        assertEquals(2, setReport.prioritizedFixes.size)
        val first = setReport.prioritizedFixes[0]
        val second = setReport.prioritizedFixes[1]
        assertEquals("squat_insufficient_depth", first.ruleId)
        assertTrue(first.isPriority)
        assertEquals("squat_heel_lift", second.ruleId)
        assertFalse(second.isPriority)
    }
}
