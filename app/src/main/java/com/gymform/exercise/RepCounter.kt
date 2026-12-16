package com.gymform.exercise

import com.gymform.pose.AngleCalculator
import com.gymform.pose.PoseFrame
import kotlin.math.abs

/**
 * State machine phases for repetition counting with hysteresis.
 */
enum class RepPhaseState {
    IDLE,
    DOWN,
    UP
}

/**
 * Frame snapshot captured during a repetition for downstream FormAnalyzer evaluation.
 */
data class RepFrameSnapshot(
    val timestampMs: Long,
    val phase: FormPhase,
    val primaryAngleDeg: Float,
    val poseFrame: PoseFrame?
)

/**
 * Completed repetition telemetry produced by [RepCounter].
 */
data class CompletedRep(
    val repIndex: Int,
    val startMs: Long,
    val bottomMs: Long,
    val endMs: Long,
    val minAngleDeg: Float,
    val endAngleDeg: Float,
    val snapshots: List<RepFrameSnapshot>
)

/**
 * Completed set summary produced automatically on inactivity or manually by user action.
 */
data class CompletedSet(
    val setIndex: Int,
    val reps: List<CompletedRep>,
    val startMs: Long,
    val endMs: Long,
    val restSecondsBeforeSet: Long
)

/**
 * Events emitted per processed angle/pose sample.
 */
sealed interface RepCounterEvent {
    data object None : RepCounterEvent
    data class RepCompleted(val rep: CompletedRep, val totalRepsInSet: Int) : RepCounterEvent
    data class RepDiscardedTooFast(val durationMs: Long) : RepCounterEvent
    data class SetCompleted(val set: CompletedSet) : RepCounterEvent
}

/**
 * Data-driven repetition and set state machine:
 * IDLE -> DOWN (angle < downThresholdDeg) -> UP (angle > upThresholdDeg) => rep++ -> IDLE.
 *
 * Uses dual-threshold hysteresis, minimum rep duration filtering, and inactivity-based
 * set auto-completion. Zero exercise names are hardcoded.
 */
class RepCounter(
    private val config: ExerciseConfig,
    private val setInactivityTimeoutMs: Long = DEFAULT_SET_INACTIVITY_TIMEOUT_MS,
    private val movementEpsilonDeg: Float = DEFAULT_MOVEMENT_EPSILON_DEG
) {
    companion object {
        const val DEFAULT_SET_INACTIVITY_TIMEOUT_MS = 8_000L
        const val DEFAULT_MOVEMENT_EPSILON_DEG = 5f
    }

    private val signal: RepSignal = config.repSignal

    var state: RepPhaseState = RepPhaseState.IDLE
        private set
    var currentAngleDeg: Float? = null
        private set

    private val currentSetReps = mutableListOf<CompletedRep>()
    private val completedSetsList = mutableListOf<CompletedSet>()

    private var potentialDescentStartMs: Long? = null
    private var repStartMs: Long = 0L
    private var bottomMs: Long = 0L
    private var minAngleDeg: Float = Float.MAX_VALUE
    private val activeRepSnapshots = mutableListOf<RepFrameSnapshot>()

    private var currentSetStartMs: Long? = null
    private var lastSetEndMs: Long? = null
    private var currentSetRestSeconds: Long = 0L

    private var lastSignificantMovementMs: Long = -1L
    private var lastMovementReferenceAngle: Float? = null

    val currentRepsCount: Int
        get() = currentSetReps.size

    val currentReps: List<CompletedRep>
        get() = currentSetReps.toList()

    val completedSets: List<CompletedSet>
        get() = completedSetsList.toList()

    val currentSetNumber: Int
        get() = completedSetsList.size + 1

    /**
     * Convenience entry point extracting the tracked joint angle from [poseFrame] via [ExerciseConfig.repSignal].
     */
    fun onPoseFrame(poseFrame: PoseFrame?): RepCounterEvent {
        if (poseFrame == null) {
            return onAngleSample(angleDeg = null, timestampMs = System.currentTimeMillis(), poseFrame = null)
        }
        val angle = AngleCalculator.selectBestTripletAngle(
            landmarks = poseFrame.landmarks,
            primary = signal.primaryTriplet,
            secondary = signal.secondaryTriplet
        )
        return onAngleSample(angleDeg = angle, timestampMs = poseFrame.timestampMs, poseFrame = poseFrame)
    }

    /**
     * Processes a single angle measurement at [timestampMs] (monotonic).
     */
    fun onAngleSample(
        angleDeg: Float?,
        timestampMs: Long,
        poseFrame: PoseFrame? = null
    ): RepCounterEvent {
        currentAngleDeg = angleDeg

        if (angleDeg == null) {
            return checkInactivity(timestampMs)
        }

        trackMovement(angleDeg, timestampMs)

        when (state) {
            RepPhaseState.IDLE -> {
                if (angleDeg < signal.downThresholdDeg) {
                    val startMs = potentialDescentStartMs ?: timestampMs
                    if (currentSetStartMs == null) {
                        currentSetStartMs = startMs
                        lastSetEndMs?.let { prevEnd ->
                            currentSetRestSeconds = ((startMs - prevEnd) / 1000L).coerceAtLeast(0L)
                        }
                    }
                    state = RepPhaseState.DOWN
                    repStartMs = startMs
                    bottomMs = timestampMs
                    minAngleDeg = angleDeg
                    activeRepSnapshots.clear()
                    activeRepSnapshots.add(
                        RepFrameSnapshot(timestampMs, FormPhase.DOWN, angleDeg, poseFrame)
                    )
                    potentialDescentStartMs = null
                } else {
                    if (angleDeg < signal.upThresholdDeg) {
                        if (potentialDescentStartMs == null) {
                            potentialDescentStartMs = timestampMs
                        }
                    } else {
                        potentialDescentStartMs = null
                    }
                    return checkInactivity(timestampMs)
                }
            }

            RepPhaseState.DOWN -> {
                val prevMin = minAngleDeg
                if (angleDeg < minAngleDeg) {
                    minAngleDeg = angleDeg
                    bottomMs = timestampMs
                }
                val framePhase = when {
                    angleDeg <= minAngleDeg + 5f -> FormPhase.BOTTOM
                    angleDeg > prevMin + 8f -> FormPhase.UP
                    else -> FormPhase.DOWN
                }
                activeRepSnapshots.add(
                    RepFrameSnapshot(timestampMs, framePhase, angleDeg, poseFrame)
                )

                if (angleDeg > signal.upThresholdDeg) {
                    state = RepPhaseState.UP
                    val durationMs = timestampMs - repStartMs
                    val result = if (durationMs >= signal.minRepDurationMs) {
                        val rep = CompletedRep(
                            repIndex = currentSetReps.size + 1,
                            startMs = repStartMs,
                            bottomMs = bottomMs,
                            endMs = timestampMs,
                            minAngleDeg = minAngleDeg,
                            endAngleDeg = angleDeg,
                            snapshots = activeRepSnapshots.toList()
                        )
                        currentSetReps.add(rep)
                        RepCounterEvent.RepCompleted(rep, currentSetReps.size)
                    } else {
                        RepCounterEvent.RepDiscardedTooFast(durationMs)
                    }
                    resetActiveRepToIdle()
                    return result
                }

                return checkInactivity(timestampMs)
            }

            RepPhaseState.UP -> {
                state = RepPhaseState.IDLE
            }
        }

        return RepCounterEvent.None
    }

    /**
     * Manually ends the current set (if any reps were performed) and prepares for the next set.
     */
    fun endCurrentSet(endedAtMs: Long = System.currentTimeMillis()): CompletedSet? {
        resetActiveRepToIdle()
        potentialDescentStartMs = null
        if (currentSetReps.isEmpty()) {
            currentSetStartMs = null
            return null
        }
        val set = CompletedSet(
            setIndex = completedSetsList.size + 1,
            reps = currentSetReps.toList(),
            startMs = currentSetStartMs ?: currentSetReps.first().startMs,
            endMs = endedAtMs,
            restSecondsBeforeSet = currentSetRestSeconds
        )
        completedSetsList.add(set)
        currentSetReps.clear()
        currentSetStartMs = null
        lastSetEndMs = endedAtMs
        currentSetRestSeconds = 0L
        lastSignificantMovementMs = endedAtMs
        return set
    }

    fun reset() {
        resetActiveRepToIdle()
        potentialDescentStartMs = null
        currentSetReps.clear()
        completedSetsList.clear()
        currentSetStartMs = null
        lastSetEndMs = null
        currentSetRestSeconds = 0L
        lastSignificantMovementMs = -1L
        lastMovementReferenceAngle = null
        currentAngleDeg = null
    }

    private fun trackMovement(angleDeg: Float, timestampMs: Long) {
        val ref = lastMovementReferenceAngle
        if (ref == null || abs(angleDeg - ref) >= movementEpsilonDeg) {
            lastMovementReferenceAngle = angleDeg
            lastSignificantMovementMs = timestampMs
        }
    }

    private fun checkInactivity(timestampMs: Long): RepCounterEvent {
        if (lastSignificantMovementMs < 0L) return RepCounterEvent.None
        if (timestampMs - lastSignificantMovementMs < setInactivityTimeoutMs) {
            return RepCounterEvent.None
        }

        // Mid-rep timeout: abandon incomplete rep
        if (state == RepPhaseState.DOWN) {
            resetActiveRepToIdle()
        }
        potentialDescentStartMs = null

        val completed = endCurrentSet(endedAtMs = lastSignificantMovementMs)
        return if (completed != null) {
            RepCounterEvent.SetCompleted(completed)
        } else {
            lastSignificantMovementMs = timestampMs
            RepCounterEvent.None
        }
    }

    private fun resetActiveRepToIdle() {
        state = RepPhaseState.IDLE
        minAngleDeg = Float.MAX_VALUE
        activeRepSnapshots.clear()
    }
}
